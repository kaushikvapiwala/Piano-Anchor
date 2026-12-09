package pianoanchor.feature.lesson

import androidx.compose.runtime.Composable
import pianoanchor.core.model.MidiTransport
import pianoanchor.engine.midi.RecoveryView
import pianoanchor.ui.shell.PianoRecoveryOverlay

/** The reconnect dialog of the lesson and the quiz while [recovery] is set (`PianoRecoveryOverlay`). */
@Composable
internal fun RecoveryDialog(
    recovery: RecoveryView?,
    onReconnectNow: () -> Unit,
    onOpenPianos: (() -> Unit)?,
    onBack: () -> Unit,
) {
    PianoRecoveryOverlay(
        recovering = recovery != null,
        dialog = recovery?.dialog == true,
        pianoName = recovery?.device?.name.orEmpty(),
        usb = recovery?.device?.transport == MidiTransport.USB,
        offerPianos = recovery?.offerPianos == true,
        reconnecting = false,
        onReconnectNow = onReconnectNow,
        onOpenPianos = onOpenPianos,
        onBack = onBack,
    )
}
