package pianoanchor.engine.progress

import pianoanchor.core.model.Attempt
import pianoanchor.core.model.Passage
import pianoanchor.core.model.Strictness
import pianoanchor.engine.analysis.PerformanceAnalysis
import pianoanchor.engine.grading.ResultsSummary
import pianoanchor.engine.guidance.WeakSpot
import pianoanchor.engine.profile
import kotlin.math.abs
import kotlin.math.roundToInt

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
    ): Int? = typicalMs(WeakSpot.analyse(passage, attempt, Strictness.STANDARD.profile()))

    /** [typicalMs] from the standard-strictness [analysis] of the take (null for a take with none): no second pass. */
    public fun typicalMs(analysis: PerformanceAnalysis?): Int? {
        val deviations =
            analysis
                ?.let(ResultsSummary::exactMatches)
                .orEmpty()
                .mapNotNull { (match, _) -> match.onsetDeviationNanos }
                .map { abs(it) }
                .sorted()
        // The ms are not negative, so roundToInt rounds half up.
        return if (deviations.isEmpty()) null else ResultsSummary.median(deviations).roundToInt()
    }
}
