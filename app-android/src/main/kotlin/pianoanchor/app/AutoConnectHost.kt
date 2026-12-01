package pianoanchor.app

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import pianoanchor.core.model.MidiDevice
import pianoanchor.engine.midi.PianoAutoConnect

/**
 * The app's lifecycle hooks for [PianoAutoConnect], in [scope] (the life of the process): in the foreground it tries
 * to connect a Bluetooth piano, in the background it lets every Bluetooth piano go so the phone and other apps can
 * reach it. No logic of its own; see `docs/protocols/ble-midi.md`.
 */
class AutoConnectHost(
    private val autoConnect: PianoAutoConnect,
    private val scope: CoroutineScope,
) {
    /** The app came to the foreground, or the Bluetooth permission was just answered. */
    fun onForeground() = autoConnect.start(scope)

    /**
     * The app left the foreground. Started undispatched so the loop is cancelled before a quick return to the
     * foreground can call [onForeground]; the disconnecting that follows is awaited by that next start.
     */
    fun onBackground() {
        scope.launch(start = CoroutineStart.UNDISPATCHED) { autoConnect.stop() }
    }

    /** Forgets [device] and restarts the loop in [scope], so the loop outlives the screen that asked. */
    suspend fun forget(device: MidiDevice) = autoConnect.forget(device, scope)
}
