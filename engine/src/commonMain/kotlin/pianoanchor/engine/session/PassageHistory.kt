package pianoanchor.engine.session

import kotlinx.datetime.TimeZone
import pianoanchor.core.model.Passage
import pianoanchor.core.ports.AttemptRepositoryPort
import pianoanchor.engine.content.Memorised
import pianoanchor.engine.matcher.TempoRung
import kotlin.time.Instant

/**
 * What the learner has played of one passage: when it was last played, the tempos (BPM) of its CLEAN timed runs and
 * whether a wait-mode run was CLEAN ([cleanWait]). [firstCleanUnaidedWait] is when the first CLEAN wait-mode run with
 * no hint shown started, null when there is none: what passes a course concept ([firstCleanUnaidedPedalWait] for one
 * that uses the pedal as music).
 */
public data class PassageHistory(
    val lastPlayed: Instant?,
    val cleanTempos: Set<Int>,
    val cleanWait: Boolean = false,
    val firstCleanUnaidedWait: Instant? = null,
    val firstCleanRun: Instant? = null,
    val cleanMemoryRuns: List<Instant> = emptyList(),
    val lastMemoryRun: Instant? = null,
    /**
     * The first clean unaided wait-mode run with at least as many pedal presses as the passage has pedal marks;
     * equals [firstCleanUnaidedWait] for a passage without marks.
     */
    val firstCleanUnaidedPedalWait: Instant? = firstCleanUnaidedWait,
)

/**
 * The [PassageHistory] of each of [passages], keyed by passage id: the one loader Today and Songs share.
 *
 * @throws pianoanchor.core.model.StorageUnavailableException when the store can't be read.
 */
public suspend fun AttemptRepositoryPort.passageHistories(passages: Iterable<Passage>): Map<String, PassageHistory> =
    passages.associate { passage ->
        val first = firstCleanUnaidedWaitRun(passage.id)
        // A passage with pedal marks asks again for the first run that pressed the pedal at every mark.
        val firstPedal =
            if (passage.pedal.isEmpty()) first else firstCleanUnaidedWaitRun(passage.id, passage.pedal.size)
        passage.id to
            PassageHistory(
                lastPlayed(passage.id),
                cleanTempos(passage.id),
                hasCleanWaitRun(passage.id),
                first,
                firstCleanRun(passage.id),
                cleanMemoryRuns(passage.id),
                lastMemoryRun(passage.id),
                firstPedal,
            )
    }

/** Whether [history] has a CLEAN run of [passage] at [rung] (a CLEAN wait-mode run for [TempoRung.WAIT]). */
internal fun isClean(
    passage: Passage,
    history: PassageHistory?,
    rung: TempoRung,
): Boolean {
    val bpm = rung.bpm(passage)
    return history != null && if (bpm == null) history.cleanWait else bpm in history.cleanTempos
}

/** The highest rung of the tempo ladder with a CLEAN run of [passage] in [history], null when none. */
internal fun highestClean(
    passage: Passage,
    history: PassageHistory?,
): TempoRung? = TempoRung.entries.lastOrNull { isClean(passage, history, it) }

/** The rung to play next above [highestClean]: WAIT when none is clean, null when the top rung is. */
internal fun nextRung(highestClean: TempoRung?): TempoRung? =
    if (highestClean == null) TempoRung.WAIT else TempoRung.entries.getOrNull(highestClean.ordinal + 1)

/**
 * Whether a clean run with the notes exists, the P100 rung is clean and the piece is still awaiting a clean
 * later-day recall.
 */
internal fun memoryReady(
    passage: Passage,
    history: PassageHistory?,
    zone: TimeZone,
): Boolean =
    history != null && history.firstCleanRun != null && isClean(passage, history, TempoRung.P100) &&
        !Memorised.of(history.firstCleanRun, history.cleanMemoryRuns, zone)
