package pianoanchor.platform.storage

import app.cash.sqldelight.db.SqlDriver
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import pianoanchor.core.model.Attempt
import pianoanchor.core.model.CalibrationEntry
import pianoanchor.core.model.ProfileData
import pianoanchor.core.model.ProgressSnapshot
import pianoanchor.core.model.Replacement
import pianoanchor.core.model.SNAPSHOT_FORMAT
import pianoanchor.core.model.SettingEntry
import pianoanchor.core.model.SkillState
import pianoanchor.core.model.Tombstone
import pianoanchor.core.ports.SnapshotStorePort
import pianoanchor.platform.storage.db.AttemptQueries
import pianoanchor.platform.storage.db.LearnerQueries
import pianoanchor.platform.storage.db.PianoAnchorDatabase
import kotlin.time.Instant

/**
 * [SnapshotStorePort] in the on-device SQLite database: [export] reads every table sync carries and [update] reads,
 * transforms and writes them all back in one transaction, so a failed update leaves the old data and no write slips in
 * between. [update] leaves which learner is
 * active, when each was last active and the per-phone settings alone. [driver] comes from
 * `createPianoAnchorDatabaseDriver`; every query runs on [dispatcher] (`Dispatchers.IO` in the app). Instants are
 * stored as epoch milliseconds, so anything finer is dropped. Lists come out in the order the port documents: by id,
 * reviews by skill and day.
 */
public class SqlSnapshotStoreAdapter(
    driver: SqlDriver,
    private val dispatcher: CoroutineDispatcher,
) : SnapshotStorePort {
    private val database = PianoAnchorDatabase(driver)

    override suspend fun export(): ProgressSnapshot =
        withContext(dispatcher) {
            storage("export") { database.transactionWithResult { read() } }
        }

    override suspend fun update(change: (ProgressSnapshot) -> Replacement): Unit =
        withContext(dispatcher) {
            storage("update") {
                database.transaction {
                    val replacement = change(read())
                    write(replacement.snapshot, replacement.states)
                }
            }
        }

    override suspend fun rekeyProfile(
        fromId: String,
        toId: String,
    ): Unit =
        withContext(dispatcher) {
            storage("rekey") {
                database.transaction {
                    val queries = database.profileQueries
                    if (queries.profileExists(fromId).executeAsOne()) {
                        require(!queries.profileExists(toId).executeAsOne()) { "a learner $toId exists already" }
                        queries.rekeyProfileRow(toId, fromId)
                        queries.rekeyAttempts(toId, fromId)
                        queries.rekeyReviews(toId, fromId)
                        queries.rekeySkillStates(toId, fromId)
                        queries.rekeySettings(toId, fromId)
                    }
                }
            }
        }

    private fun read(): ProgressSnapshot {
        val settings =
            database.settingsQueries
                .selectLearnerRows()
                .executeAsList()
                .groupBy { it.profile_id }
        val profiles =
            database.profileQueries.selectRows(::toProfile).executeAsList().map { profile ->
                ProfileData(
                    profile = profile,
                    attempts =
                        database.attemptQueries
                            .selectByProfile(profile.id)
                            .executeAsList()
                            .map(database.attemptQueries::toAttempt),
                    reviews = database.learnerQueries.selectReviewsOfProfile(profile.id, ::toReview).executeAsList(),
                    settings =
                        settings[profile.id].orEmpty().map {
                            SettingEntry(it.key, it.text_value, Instant.fromEpochMilliseconds(it.changed_at_ms))
                        },
                )
            }
        return ProgressSnapshot(
            format = SNAPSHOT_FORMAT,
            profiles = profiles,
            instruments = database.instrumentQueries.selectAll(::toInstrument).executeAsList(),
            calibrations =
                database.calibrationQueries
                    .selectAll { deviceId, offset, updatedMs ->
                        CalibrationEntry(deviceId, offset, Instant.fromEpochMilliseconds(updatedMs))
                    }.executeAsList(),
            tombstones =
                database.profileQueries
                    .selectTombstones { id, deletedMs -> Tombstone(id, Instant.fromEpochMilliseconds(deletedMs)) }
                    .executeAsList(),
        )
    }

    private fun write(
        snapshot: ProgressSnapshot,
        states: Map<String, List<SkillState>>,
    ) {
        val profileQueries = database.profileQueries
        val flags =
            profileQueries
                .selectFlags {
                    id,
                    active,
                    lastActive,
                    ->
                    id to (active to lastActive)
                }.executeAsList()
                .toMap()
        clear()
        snapshot.profiles.forEach { data ->
            val profile = data.profile
            val (active, lastActive) = flags[profile.id] ?: (0L to profile.createdAt.toEpochMilliseconds())
            profileQueries.insertRow(
                profile.id,
                profile.name,
                profile.createdAt.toEpochMilliseconds(),
                profile.updatedAt.toEpochMilliseconds(),
                active,
                lastActive,
            )
            data.attempts.forEach { database.attemptQueries.insertFor(profile.id, it) }
            data.reviews.forEach {
                database.learnerQueries.insertReviewFor(
                    profile.id,
                    it.skillId,
                    it.day.toString(),
                    it.rating.name,
                    it.attemptId,
                    if (it.unaided) 1L else 0L,
                )
            }
            data.settings.forEach {
                database.settingsQueries.insertLearnerRow(
                    profile.id,
                    it.key,
                    it.value,
                    it.changedAt.toEpochMilliseconds(),
                )
            }
            states[profile.id].orEmpty().forEach { database.learnerQueries.insertState(profile.id, it) }
        }
        profileQueries.activateOldestIfNoneActive()
        snapshot.instruments.forEach { database.instrumentQueries.store(it, replaceIdentity = true) }
        snapshot.calibrations.forEach {
            database.calibrationQueries.setOffset(it.deviceId, it.offsetNanos, it.updatedAt.toEpochMilliseconds())
        }
        snapshot.tombstones.forEach { profileQueries.insertTombstone(it.profileId, it.deletedAt.toEpochMilliseconds()) }
    }

    /** Removes every row [write] puts back; the per-phone settings and the learner flags are read before. */
    private fun clear() {
        database.attemptQueries.deleteAllNotes()
        database.attemptQueries.deleteAllEvents()
        database.attemptQueries.deleteAllAttempts()
        database.learnerQueries.deleteAllReviews()
        database.learnerQueries.deleteAllStates()
        database.settingsQueries.deleteLearnerRows()
        database.instrumentQueries.deleteAll()
        database.calibrationQueries.deleteAll()
        database.profileQueries.deleteAll()
        database.profileQueries.deleteTombstones()
    }
}

private fun AttemptQueries.insertFor(
    profileId: String,
    attempt: Attempt,
) {
    insertAttemptFor(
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
        profile_id = profileId,
        pedal_presses = attempt.pedalPresses.toLong(),
    )
    insertChildren(attempt)
}

private fun LearnerQueries.insertState(
    profileId: String,
    state: SkillState,
) = insertStateFor(
    profile_id = profileId,
    skill_id = state.skillId,
    stability = state.memory.stability,
    difficulty = state.memory.difficulty,
    introduced_day = state.introducedDay.toString(),
    last_review_day = state.lastReviewDay.toString(),
    due_day = state.dueDay.toString(),
    clean_cold_checks = state.cleanColdChecks.toLong(),
    recalled_cold_checks = state.recalledColdChecks.toLong(),
    unaided_recalled_checks = state.unaidedRecalledChecks.toLong(),
    learned = if (state.learned) 1L else 0L,
)
