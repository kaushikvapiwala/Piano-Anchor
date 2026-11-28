package pianoanchor.engine.progress

import pianoanchor.core.model.Attempt
import pianoanchor.core.model.Passage
import pianoanchor.core.model.Strictness
import pianoanchor.engine.guidance.WeakSpot
import pianoanchor.engine.profile
import kotlin.math.abs

private const val NANOS_PER_MS = 1_000_000L
private const val MIDDLE_PAIR = 2

/** How far off the beat a take's notes typically were: the "140 → 35 ms" under "Day 1 vs today". Pure. */
public object TimingMiss {
    /**
     * The median absolute timing deviation, in whole ms, of [attempt]'s notes (of [passage]) matched at their exact
     * pitch, latency-corrected and judged by the standard strictness (the analysis [TakeLane] uses). With an even
     * count the mean of the middle two, rounded half up. Null for a wait-mode take (it has no tempo) and for a take
     * with no such note.
     */
    public fun typicalMs(
        passage: Passage,
        attempt: Attempt,
    ): Int? {
        val analysis = WeakSpot.analyse(passage, attempt, Strictness.STANDARD.profile())
        val deviations =
            analysis
                ?.matches
                .orEmpty()
                .filter { it.played?.pitch == it.at.pitch }
                .mapNotNull { it.onsetDeviationNanos }
                .map { abs(it) }
                .sorted()
        return if (deviations.isEmpty()) null else medianMs(deviations)
    }

    /** The median of the sorted [deviations] (nanos) in whole ms, the mean of the middle two rounded half up. */
    private fun medianMs(deviations: List<Long>): Int {
        val middle = deviations.size / MIDDLE_PAIR
        // Twice the median, so that a half millisecond survives until the rounding.
        val doubled =
            if (deviations.size % MIDDLE_PAIR == 1) {
                deviations[middle] * MIDDLE_PAIR
            } else {
                deviations[middle - 1] + deviations[middle]
            }
        return ((doubled + NANOS_PER_MS) / (MIDDLE_PAIR * NANOS_PER_MS)).toInt()
    }
}
