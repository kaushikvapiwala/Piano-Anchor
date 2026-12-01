package pianoanchor.platform.storage

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.db.SqlDriver
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.toLocalDateTime
import pianoanchor.core.model.Attempt
import pianoanchor.core.model.AttemptSummary
import pianoanchor.core.model.Band
import pianoanchor.core.model.BarRange
import pianoanchor.core.model.ChordIncomplete
import pianoanchor.core.model.HintLevel
import pianoanchor.core.model.MatchEvent
import pianoanchor.core.model.MidiNote
import pianoanchor.core.model.PassageComplete
import pianoanchor.core.model.PlayedNote
import pianoanchor.core.model.RunMode
import pianoanchor.core.model.StepCorrect
import pianoanchor.core.model.WrongNote
import pianoanchor.core.ports.AttemptRepositoryPort
import pianoanchor.platform.storage.db.AttemptQueries
import pianoanchor.platform.storage.db.Attempt_event
import pianoanchor.platform.storage.db.Attempt_note
import pianoanchor.platform.storage.db.PianoAnchorDatabase
import kotlin.time.Instant
import pianoanchor.platform.storage.db.Attempt as AttemptRow

// attempt_event.kind values, one per MatchEvent subtype (the table's CHECK relies on them).
private const val STEP_CORRECT = "step_correct"
private const val WRONG_NOTE = "wrong_note"
private const val CHORD_INCOMPLETE = "chord_incomplete"
private const val PASSAGE_COMPLETE = "passage_complete"
private const val NOTE_SEPARATOR = ","
private const val NANOS_PER_MINUTE = 60_000_000_000L
private const val NANOS_PER_HALF_MINUTE = NANOS_PER_MINUTE / 2

/**
 * [AttemptRepositoryPort] in the on-device SQLite database. [driver] comes from `createPianoAnchorDatabaseDriver`
 * (schema created, foreign keys on); every query runs on [dispatcher] (`Dispatchers.IO` in the app). An attempt, its
 * events and its played notes are written in one transaction. [Attempt.startedAt] is stored as epoch milliseconds, so
 * anything finer is dropped.
 */
@Suppress("TooManyFunctions") // One method per port read.
public class SqlAttemptRepositoryAdapter(
    driver: SqlDriver,
    private val dispatcher: CoroutineDispatcher,
) : AttemptRepositoryPort {
    private val queries = PianoAnchorDatabase(driver).attemptQueries

    override suspend fun save(attempt: Attempt): Unit =
        withContext(dispatcher) {
            storage("save") {
                queries.transaction {
                    require(queries.selectById(attempt.id).executeAsOneOrNull() == null) {
                        "attempt ${attempt.id} is already stored"
                    }
                    queries.insertAttempt(
                        id = attempt.id,
                        passage_id = attempt.passageId,
                        device_id = attempt.deviceId,
                        started_at_ms = attempt.startedAt.toEpochMilliseconds(),
                        duration_nanos = attempt.durationNanos,
                        step_count = attempt.stepCount.toLong(),
                        wrong_notes = attempt.wrongNotes.toLong(),
                        incomplete_chords = attempt.incompleteChords.toLong(),
                        accuracy = attempt.accuracy,
                        band = attempt.band.name,
                        tempo_bpm = attempt.tempoBpm?.toLong(),
                        latency_offset_nanos = attempt.latencyOffsetNanos,
                        hint_level = attempt.hintLevel.name,
                        hint_shown = if (attempt.hintShown) 1L else 0L,
                        mode = attempt.mode.name,
                        spot_first_bar = attempt.spot?.first?.toLong(),
                        spot_last_bar = attempt.spot?.last?.toLong(),
                        pedal_presses = attempt.pedalPresses.toLong(),
                    )
                    queries.insertChildren(attempt)
                }
            }
        }

    override suspend fun get(id: String): Attempt? =
        withContext(dispatcher) {
            storage("get") {
                queries.transactionWithResult { queries.selectById(id).executeAsOneOrNull()?.let(::withEvents) }
            }
        }

    override fun recent(
        passageId: String,
        limit: Int,
    ): Flow<List<Attempt>> {
        require(limit > 0) { "limit ($limit) must be positive" }
        // Re-runs after every write to `attempt`; one transaction reads the rows and their events together.
        return queries
            .selectRecent(passageId, limit.toLong())
            .asFlow()
            .map { query ->
                withContext(dispatcher) {
                    queries.transactionWithResult { query.executeAsList().map(::withEvents) }
                }
            }.storage("recent")
    }

    override suspend fun countStartedBefore(
        passageId: String,
        before: Instant,
    ): Int =
        withContext(dispatcher) {
            storage("countStartedBefore") {
                queries.countStartedBefore(passageId, before.toEpochMilliseconds()).executeAsOne().toInt()
            }
        }

    override suspend fun cleanTempos(passageId: String): Set<Int> =
        withContext(dispatcher) {
            storage("cleanTempos") {
                queries
                    .selectCleanTempos(passageId)
                    .executeAsList()
                    .mapTo(LinkedHashSet()) { it.toInt() }
            }
        }

    override suspend fun hasCleanWaitRun(passageId: String): Boolean =
        withContext(dispatcher) {
            storage("hasCleanWaitRun") { queries.countCleanWaitRuns(passageId).executeAsOne() > 0 }
        }

    override suspend fun firstCleanUnaidedWaitRun(
        passageId: String,
        minPedalPresses: Int,
    ): Instant? =
        withContext(dispatcher) {
            storage("firstCleanUnaidedWaitRun") {
                queries
                    .selectFirstCleanUnaidedWaitStart(passageId, minPedalPresses.toLong())
                    .executeAsOne()
                    .MIN
                    ?.let(Instant::fromEpochMilliseconds)
            }
        }

    override suspend fun firstCleanRun(passageId: String): Instant? =
        withContext(dispatcher) {
            storage("firstCleanRun") {
                queries
                    .selectFirstCleanStart(passageId)
                    .executeAsOne()
                    .MIN
                    ?.let(Instant::fromEpochMilliseconds)
            }
        }

    override suspend fun cleanMemoryRuns(passageId: String): List<Instant> =
        withContext(dispatcher) {
            storage("cleanMemoryRuns") {
                queries.selectCleanMemoryStarts(passageId).executeAsList().map(Instant::fromEpochMilliseconds)
            }
        }

    override suspend fun lastMemoryRun(passageId: String): Instant? =
        withContext(dispatcher) {
            storage("lastMemoryRun") {
                queries
                    .selectLastMemoryStart(passageId)
                    .executeAsOne()
                    .MAX
                    ?.let(Instant::fromEpochMilliseconds)
            }
        }

    override suspend fun lastPlayed(passageId: String): Instant? =
        withContext(dispatcher) {
            storage("lastPlayed") {
                queries
                    .selectLastStarted(passageId)
                    .executeAsOne()
                    .MAX
                    ?.let(Instant::fromEpochMilliseconds)
            }
        }

    override suspend fun practiceDays(
        from: LocalDate,
        zone: TimeZone,
    ): Set<LocalDate> =
        withContext(dispatcher) {
            storage("practiceDays") {
                queries
                    .selectStartedSince(from.atStartOfDayIn(zone).toEpochMilliseconds())
                    .executeAsList()
                    .mapTo(LinkedHashSet()) { Instant.fromEpochMilliseconds(it).toLocalDateTime(zone).date }
            }
        }

    override suspend fun firstFullRun(passageId: String): Attempt? =
        withContext(dispatcher) {
            storage("firstFullRun") {
                queries.transactionWithResult {
                    queries.selectFirstFullRun(passageId).executeAsOneOrNull()?.let(::withEvents)
                }
            }
        }

    override suspend fun latestFullRun(passageId: String): Attempt? =
        withContext(dispatcher) {
            storage("latestFullRun") {
                queries.transactionWithResult {
                    queries.selectLatestFullRun(passageId).executeAsOneOrNull()?.let(::withEvents)
                }
            }
        }

    override suspend fun passagesWithFullRun(): Set<String> =
        withContext(dispatcher) {
            storage("passagesWithFullRun") { queries.selectPassagesWithFullRun().executeAsList().toSet() }
        }

    override suspend fun fullRunsBetween(
        passageId: String,
        from: Instant,
        until: Instant,
    ): List<Attempt> =
        withContext(dispatcher) {
            storage("fullRunsBetween") {
                queries.transactionWithResult {
                    queries
                        .selectFullRunsBetween(passageId, from.toEpochMilliseconds(), until.toEpochMilliseconds())
                        .executeAsList()
                        .map(::withEvents)
                }
            }
        }

    override suspend fun minutesByDay(
        from: LocalDate,
        zone: TimeZone,
    ): Map<LocalDate, Int> =
        withContext(dispatcher) {
            storage("minutesByDay") {
                queries
                    .selectDurationsSince(from.atStartOfDayIn(zone).toEpochMilliseconds())
                    .executeAsList()
                    .groupBy({ Instant.fromEpochMilliseconds(it.started_at_ms).toLocalDateTime(zone).date }) {
                        it.duration_nanos
                    }.mapValues { (_, nanos) -> ((nanos.sum() + NANOS_PER_HALF_MINUTE) / NANOS_PER_MINUTE).toInt() }
            }
        }

    override suspend fun summariesWithPassagePrefix(prefix: String): List<AttemptSummary> {
        require(prefix.isNotBlank()) { "prefix must not be blank" }
        return withContext(dispatcher) {
            storage("summariesWithPassagePrefix") {
                val upper = prefixUpperBound(prefix)
                if (upper == null) {
                    queries.selectSummariesByPrefixFrom(prefix, ::toSummary).executeAsList()
                } else {
                    queries.selectSummariesInPrefixRange(prefix, upper, ::toSummary).executeAsList()
                }
            }
        }
    }

    private fun withEvents(row: AttemptRow) = queries.toAttempt(row)
}

private fun AttemptQueries.insertMatchEvent(
    attemptId: String,
    seq: Int,
    event: MatchEvent,
) {
    val (kind, note, missing) =
        when (event) {
            is StepCorrect -> {
                Triple(STEP_CORRECT, null, null)
            }

            is WrongNote -> {
                Triple(WRONG_NOTE, event.note.number.toLong(), null)
            }

            is ChordIncomplete -> {
                Triple(
                    CHORD_INCOMPLETE,
                    null,
                    event.missing
                        .map { it.number }
                        .sorted()
                        .joinToString(NOTE_SEPARATOR),
                )
            }

            is PassageComplete -> {
                Triple(PASSAGE_COMPLETE, null, null)
            }
        }
    insertEvent(attemptId, seq.toLong(), kind, event.timestampNanos, event.stepIndex.toLong(), note, missing)
}

// The table's CHECK sets note exactly for wrong notes and missing exactly for incomplete chords.
private fun toMatchEvent(row: Attempt_event): MatchEvent {
    val t = row.t_nanos
    val step = row.step_index.toInt()
    return when (row.kind) {
        STEP_CORRECT -> StepCorrect(t, step)
        WRONG_NOTE -> WrongNote(t, step, MidiNote(row.note!!.toInt()))
        CHORD_INCOMPLETE -> ChordIncomplete(t, step, notes(row.missing!!))
        PASSAGE_COMPLETE -> PassageComplete(t, step)
        else -> error("attempt ${row.attempt_id} event ${row.seq}: unknown kind ${row.kind}")
    }
}

private fun toPlayedNote(row: Attempt_note) =
    PlayedNote(
        pitch = MidiNote(row.pitch.toInt()),
        velocity = row.velocity.toInt(),
        downNanos = row.down_nanos,
        upNanos = row.up_nanos,
        soundingEndNanos = row.sounding_end_nanos,
    )

private fun notes(missing: String): Set<MidiNote> =
    if (missing.isEmpty()) emptySet() else missing.split(NOTE_SEPARATOR).map { MidiNote(it.toInt()) }.toSet()

private fun toSummary(
    id: String,
    passageId: String,
    startedAtMs: Long,
    band: String,
) = AttemptSummary(id, passageId, Instant.fromEpochMilliseconds(startedAtMs), Band.valueOf(band))

/**
 * The smallest string above every string starting with [prefix]: the prefix with its last character incremented, or
 * null when that character is the highest one or next to a surrogate (an incremented surrogate would not compare in
 * the same order in UTF-8 and UTF-16).
 */
internal fun prefixUpperBound(prefix: String): String? {
    val last = prefix.last()
    if (last == Char.MAX_VALUE || last.isSurrogate() || (last + 1).isSurrogate()) return null
    return prefix.dropLast(1) + (last + 1)
}

/** [row] with its events and played notes read from the same database. */
internal fun AttemptQueries.toAttempt(row: AttemptRow) =
    Attempt(
        id = row.id,
        passageId = row.passage_id,
        deviceId = row.device_id,
        startedAt = Instant.fromEpochMilliseconds(row.started_at_ms),
        durationNanos = row.duration_nanos,
        stepCount = row.step_count.toInt(),
        wrongNotes = row.wrong_notes.toInt(),
        incompleteChords = row.incomplete_chords.toInt(),
        accuracy = row.accuracy,
        band = Band.valueOf(row.band),
        events = selectEvents(row.id).executeAsList().map(::toMatchEvent),
        tempoBpm = row.tempo_bpm?.toInt(),
        playedNotes = selectNotes(row.id).executeAsList().map(::toPlayedNote),
        latencyOffsetNanos = row.latency_offset_nanos,
        hintLevel = HintLevel.valueOf(row.hint_level),
        hintShown = row.hint_shown != 0L,
        mode = RunMode.valueOf(row.mode),
        spot = row.spot_last_bar?.let { last -> row.spot_first_bar?.let { BarRange(it.toInt(), last.toInt()) } },
        pedalPresses = row.pedal_presses.toInt(),
    )

/** Writes the events and played notes of [attempt], whose own row is already there. */
internal fun AttemptQueries.insertChildren(attempt: Attempt) {
    attempt.events.forEachIndexed { seq, event -> insertMatchEvent(attempt.id, seq, event) }
    attempt.playedNotes.forEachIndexed { seq, note ->
        insertNote(
            attempt.id,
            seq.toLong(),
            note.pitch.number.toLong(),
            note.velocity.toLong(),
            note.downNanos,
            note.upNanos,
            note.soundingEndNanos,
        )
    }
}
