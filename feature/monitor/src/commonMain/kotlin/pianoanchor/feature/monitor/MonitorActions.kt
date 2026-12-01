package pianoanchor.feature.monitor

import pianoanchor.core.model.MidiDevice

/**
 * What the user can do on the [MonitorScreen]; the composition root wires these to the ViewModel and platform.
 * A null [onPractice] or [onCalibrate] hides its button (e.g. while the onboarding is open); a null [onBack] hides the
 * back button.
 */
public data class MonitorActions(
    val onSelect: (MidiDevice) -> Unit = {},
    val onScan: () -> Unit = {},
    val onCheckPiano: (MidiDevice) -> Unit = {},
    val onConnect: (MidiDevice) -> Unit = {},
    val onTryAsPiano: (MidiDevice) -> Unit = {},
    val onToggleOtherPaired: () -> Unit = {},
    val onForget: () -> Unit = {},
    val onStartRecording: () -> Unit = {},
    val onStopRecording: () -> Unit = {},
    val onExport: () -> Unit = {},
    val onSaveKit: () -> Unit = {},
    val onOpenSettings: () -> Unit = {},
    val onEnableBluetooth: () -> Unit = {},
    val onOpenBluetoothSettings: () -> Unit = {},
    val onDismissError: () -> Unit = {},
    val onSetSustainPedal: (Boolean) -> Unit = {},
    val onBack: (() -> Unit)? = null,
    val onPractice: ((MidiDevice) -> Unit)? = {},
    val onCalibrate: ((MidiDevice) -> Unit)? = {},
)
