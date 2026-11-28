package pianoanchor.feature.songs

import pianoanchor.engine.content.PieceView

/** What the user can do on the [SongsScreen]; the composition root wires these to the ViewModel and navigation. */
public data class SongsActions(
    val onOpen: (PieceView) -> Unit = {},
    val onToday: () -> Unit = {},
    val onProgress: () -> Unit = {},
    val onPianos: () -> Unit = {},
    val onSettings: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onOpenTakes: (String) -> Unit = {},
    val onPlay: (String) -> Unit = {},
    val onStop: () -> Unit = {},
    val onCloseTakes: () -> Unit = {},
    val onRetryTakes: () -> Unit = {},
)
