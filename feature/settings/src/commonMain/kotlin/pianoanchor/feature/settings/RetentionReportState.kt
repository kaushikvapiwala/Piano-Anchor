package pianoanchor.feature.settings

import pianoanchor.engine.learner.RetentionSummary

/**
 * What the retention report screen shows: the [summary] once loaded (null until then and after a failed read), and
 * whether the reviews couldn't be read ([storageFailed]), which shows the error card with Retry.
 */
public data class RetentionReportState(
    val summary: RetentionSummary? = null,
    val storageFailed: Boolean = false,
)
