package pianoanchor.feature.lesson

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import pianoanchor.core.model.MidiDevice
import pianoanchor.core.model.MidiDeviceUnavailableException
import pianoanchor.core.model.MidiTransport
import pianoanchor.core.ports.MidiInputPort
import pianoanchor.engine.midi.PianoAutoConnect
import pianoanchor.engine.midi.RecoveryView
import pianoanchor.engine.midi.awaitSamePiano

private const val OPEN_PROBE_MS = 100L

/**
 * The wait for a dropped [device] that the lesson and the quiz share (`docs/protocols/ble-midi.md`, "Resume after a
 * drop"): [begin] waits with [awaitSamePiano] and reports what to show through [onView] (null once it ends), then calls
 * [onBack] with no reader open. Within one drop the help shown only grows: a wait restarted after Pianos keeps its
 * dialog and its Pianos offer.
 */
internal class PianoRecovery(
    private val scope: CoroutineScope,
    private val device: MidiDevice,
    private val autoConnect: PianoAutoConnect,
    private val input: MidiInputPort,
    private val onView: (RecoveryView?) -> Unit,
    private val onBack: () -> Unit,
) {
    private var wait: Job? = null
    private var attempt: Job? = null
    private var shown: RecoveryView? = null

    /** Whether a drop is being waited out (false while Pianos is on top, and when the piano is back). */
    val waiting: Boolean get() = wait != null

    /** Starts a fresh drop. */
    fun begin() {
        shown = null
        startWait()
    }

    private fun startWait() {
        wait =
            scope.launch {
                awaitSamePiano(autoConnect.state, device, { opens() }) { view ->
                    val old = shown?.takeIf { it.device.id == view.device.id }
                    val merged =
                        RecoveryView(
                            view.device,
                            dialog = view.dialog || old?.dialog == true,
                            offerPianos = view.offerPianos || old?.offerPianos == true,
                        )
                    shown = merged
                    onView(merged)
                }
                wait = null
                attempt?.cancel()
                shown = null
                onView(null)
                onBack()
            }
    }

    /** Whether the piano opens now: a probe reader that stays open for a moment, closed before the real one opens. */
    private suspend fun opens(): Boolean =
        try {
            withTimeoutOrNull(OPEN_PROBE_MS) { input.events(device).collect { } } == null
        } catch (_: MidiDeviceUnavailableException) {
            false
        }

    /** "Reconnect now" (Bluetooth pianos only): asks [PianoAutoConnect.connectChosen] once; a failure shows nothing. */
    fun reconnectNow() {
        if (wait == null || device.transport == MidiTransport.USB || attempt?.isActive == true) return
        attempt =
            scope.launch {
                try {
                    autoConnect.connectChosen(device)
                } catch (_: Exception) {
                    // The automatic wait goes on.
                }
            }
    }

    /** Pianos opens on top: stops waiting (no reader may open under it). False, doing nothing, when not waiting. */
    fun openPianos(): Boolean {
        val current = wait ?: return false
        attempt?.cancel()
        current.cancel()
        wait = null
        return true
    }

    /** Pianos closed again: waits once more if the drop is not over. */
    fun pianosClosed() {
        if (shown != null && wait == null) startWait()
    }

    /** Gives up (the screen closes); returns once the wait's probe reader, if open, is closed. */
    suspend fun cancelAndJoin() {
        attempt?.cancelAndJoin()
        wait?.cancelAndJoin()
        wait = null
    }
}
