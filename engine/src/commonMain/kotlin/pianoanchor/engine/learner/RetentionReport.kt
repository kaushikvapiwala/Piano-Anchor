package pianoanchor.engine.learner

import pianoanchor.engine.Tunables

/** One predicted-recall bin: reviews whose predicted recall fell in [fromPercent, toPercent). */
public data class RetentionBin(
    val fromPercent: Int,
    /** 101 for the top bin, so 100% falls inside it. */
    val toPercent: Int,
    val reviews: Int,
    /** 0..1; a bin with no reviews has 0.0 (never NaN) and is not drawn. */
    val meanPredicted: Double,
    /** The share recalled, 0..1; 0.0 when [reviews] is 0. */
    val observed: Double,
) {
    /** Too few reviews to trust the dot: drawn hollow. */
    val sparse: Boolean get() = reviews < Tunables.RETENTION_MIN_BIN_REVIEWS
}

/** The retention report: how well the scheduler's recall predictions matched what the learner recalled. */
public data class RetentionSummary(
    val qualifyingReviews: Int,
    /** Always one per bin of `Tunables.RETENTION_BIN_EDGES_PERCENT`, in order. */
    val bins: List<RetentionBin>,
    /** Over all qualifying reviews; 0.0 when none. */
    val meanPredicted: Double,
    /** Over all qualifying reviews; 0.0 when none. */
    val observed: Double,
) {
    /** Enough qualifying reviews for the sentence and chart to mean something. */
    val enough: Boolean get() = qualifyingReviews >= Tunables.RETENTION_MIN_REVIEWS
}

/** One qualifying review: the recall the scheduler predicted just before it, and whether the learner recalled. */
internal data class RetentionSample(
    val predicted: Double,
    val recalled: Boolean,
)

private const val PERCENT = 100.0

/** Sorts [samples] into the retention bins and averages them (`docs/algorithms/learner-model.md`). */
internal fun summarizeRetention(samples: List<RetentionSample>): RetentionSummary {
    val edges = Tunables.RETENTION_BIN_EDGES_PERCENT
    val byBin =
        samples.groupBy { sample ->
            (0 until edges.size - 2).count { sample.predicted >= edges[it + 1] / PERCENT }
        }
    val bins =
        (0 until edges.size - 1).map { index ->
            val inBin = byBin[index].orEmpty()
            RetentionBin(edges[index], edges[index + 1], inBin.size, inBin.meanPredicted(), inBin.observed())
        }
    return RetentionSummary(samples.size, bins, samples.meanPredicted(), samples.observed())
}

private fun List<RetentionSample>.meanPredicted(): Double = if (isEmpty()) 0.0 else sumOf { it.predicted } / size

private fun List<RetentionSample>.observed(): Double = if (isEmpty()) 0.0 else count { it.recalled }.toDouble() / size
