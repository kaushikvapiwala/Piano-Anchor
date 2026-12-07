package pianoanchor.engine.midi

import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import pianoanchor.core.model.MidiDevice
import pianoanchor.engine.Tunables

/**
 * What a screen shows while it waits for a dropped piano: [device] is the piano waited for; [dialog] is true once
 * the wait has lasted `RECONNECT_DIALOG_DELAY_MS`; [offerPianos] once it has lasted `RESUME_HELP_AFTER_MS`.
 */
public data class RecoveryView(
    val device: MidiDevice,
    val dialog: Boolean,
    val offerPianos: Boolean,
)

/**
 * Waits until [autoConnect] has [device] Ready again (matched by id) and [opens] succeeds, and returns the device as
 * now listed. The Ready may be stale (the drop is not on the list yet, or the reopen fails), so each Ready waits
 * `Tunables.RESUME_RETRY_MS`, must still hold and must open; otherwise the wait goes on. What to show is reported
 * through [onView]: at once (chip only), the dialog after `RECONNECT_DIALOG_DELAY_MS`, the Pianos offer after
 * `RESUME_HELP_AFTER_MS` from the start. Cancel the calling job to give up (the screen closes, or Pianos opens).
 * Shared by the screens that need the piano (practice, lesson, quiz).
 */
public suspend fun awaitSamePiano(
    autoConnect: StateFlow<AutoConnectState>,
    device: MidiDevice,
    opens: suspend (MidiDevice) -> Boolean,
    onView: (RecoveryView) -> Unit,
): MidiDevice =
    coroutineScope {
        onView(RecoveryView(device, dialog = false, offerPianos = false))
        val dialog =
            launch {
                delay(Tunables.RECONNECT_DIALOG_DELAY_MS)
                onView(RecoveryView(device, dialog = true, offerPianos = false))
            }
        val help =
            launch {
                delay(Tunables.RESUME_HELP_AFTER_MS)
                onView(RecoveryView(device, dialog = true, offerPianos = true))
            }
        var found: MidiDevice?
        do {
            autoConnect.map { it.ready }.first { it?.id == device.id }
            delay(Tunables.RESUME_RETRY_MS)
            found = autoConnect.value.ready?.takeIf { it.id == device.id && opens(it) }
        } while (found == null)
        dialog.cancel()
        help.cancel()
        found
    }
