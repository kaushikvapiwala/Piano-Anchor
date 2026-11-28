package pianoanchor.feature.settings

import pianoanchor.engine.learner.RetentionBin
import pianoanchor.engine.learner.RetentionSummary

/** A summary of [qualifying] reviews with two drawn bins (one filled, one hollow) and empty ones between. */
internal fun retentionSummaryOf(qualifying: Int): RetentionSummary =
    RetentionSummary(
        qualifyingReviews = qualifying,
        bins =
            listOf(
                RetentionBin(0, 70, 0, 0.0, 0.0),
                RetentionBin(70, 80, 0, 0.0, 0.0),
                RetentionBin(80, 90, 14, 0.85, 0.82),
                RetentionBin(90, 95, 0, 0.0, 0.0),
                RetentionBin(95, 101, 1, 0.92, 0.90),
            ),
        meanPredicted = 0.88,
        observed = 0.85,
    )
