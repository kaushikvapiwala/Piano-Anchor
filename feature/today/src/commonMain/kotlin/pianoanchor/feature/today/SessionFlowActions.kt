package pianoanchor.feature.today

/** What the user can do on the [SessionFlowScreen]. */
public data class SessionFlowActions(
    val onPause: () -> Unit = {},
    val onResume: () -> Unit = {},
    val onSkip: () -> Unit = {},
    val onGoNow: () -> Unit = {},
    val onPlayAlternative: () -> Unit = {},
    val onDone: () -> Unit = {},
)
