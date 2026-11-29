package pianoanchor.feature.today

import pianoanchor.core.model.Release

/**
 * What the user can do on the [TodayScreen]; the composition root wires these to the ViewModel and navigation.
 * [onAllowBluetooth] asks for the Bluetooth permissions (the chip's "Allow Bluetooth").
 * [onOpenLesson] opens the lesson of a path node (the composition root sends it to Pianos when no piano is connected).
 * [onStartSession] starts the session without the card indices in its argument (the trim view's switched-off steps).
 */
public data class TodayActions(
    val onStartSession: (skipped: Set<Int>) -> Unit = {},
    val onOpenLesson: (skillId: String) -> Unit = {},
    val onSongs: () -> Unit = {},
    val onProgress: () -> Unit = {},
    val onPianos: () -> Unit = {},
    val onAllowBluetooth: () -> Unit = {},
    val onSettings: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onSeeRelease: (Release) -> Unit = {},
    val onDismissUpdate: () -> Unit = {},
    val onPauseWeek: () -> Unit = {},
)
