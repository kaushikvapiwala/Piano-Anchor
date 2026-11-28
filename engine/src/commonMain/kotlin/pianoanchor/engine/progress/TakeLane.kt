package pianoanchor.engine.progress

import pianoanchor.core.model.Attempt
import pianoanchor.core.model.PLAYED_NOTE_ORDER
import pianoanchor.core.model.Passage
import pianoanchor.core.model.Strictness
import pianoanchor.core.model.StrictnessProfile
import pianoanchor.engine.analysis.PerformanceAnalysis
import pianoanchor.engine.analysis.timingToleranceNanos
import pianoanchor.engine.calibration.LatencyCalibration
import pianoanchor.engine.guidance.WeakSpot
import pianoanchor.engine.profile
import kotlin.math.abs

private const val NANOS_PER_MS = 1_000_000L
private const val NANOS_PER_MINUTE = 60_000_000_000.0

/** One played note of a take on the timing lane: [offsetMs] after the first note and whether it was [onBeat]. */
public data class LaneDot(
    val offsetMs: Long,
    val onBeat: Boolean,
)

/** The timing lane of a take in "Day 1 vs today" (`docs/algorithms/take-replay.md`). Pure. */
public object TakeLane {
    /**
     * A dot per played note of [attempt] (of [passage]), in time order. A note of a timed run is off the beat when it
     * starts further from where the tempo puts its score note than the early/late band of [strictness] (as the Results
     * timing tile judges it); every note of a wait-mode run, which has no beat, and every note that matches no score
     * note is on the beat. Empty for a take with no notes.
     */
    public fun dots(
        passage: Passage,
        attempt: Attempt,
        strictness: StrictnessProfile = Strictness.STANDARD.profile(),
        // The same analysis the Results timing tile and the recap tip use; null only for an untimed take with no notes.
    ): List<LaneDot> = dots(attempt, WeakSpot.analyse(passage, attempt, strictness), strictness)

    /** [dots] from the [strictness] [analysis] of [attempt] (null for a take with none): no second pass. */
    public fun dots(
        attempt: Attempt,
        analysis: PerformanceAnalysis?,
        strictness: StrictnessProfile,
    ): List<LaneDot> {
        val notes = LatencyCalibration.corrected(attempt.playedNotes, attempt.latencyOffsetNanos)
        val sorted = notes.sortedWith(PLAYED_NOTE_ORDER)
        val origin = sorted.firstOrNull()?.downNanos
        if (analysis == null || origin == null) return emptyList()
        val tolerance = attempt.tempoBpm?.let { timingToleranceNanos(NANOS_PER_MINUTE / it, strictness) }
        val deviations =
            analysis.matches
                .mapNotNull { match -> match.played?.let { it to match.onsetDeviationNanos } }
                .toMap()
        return sorted.map { note ->
            val deviation = deviations[note]
            LaneDot(
                offsetMs = (note.downNanos - origin) / NANOS_PER_MS,
                onBeat = tolerance == null || deviation == null || abs(deviation) <= tolerance,
            )
        }
    }
}
