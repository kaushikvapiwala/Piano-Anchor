package pianoanchor.app

import android.content.ActivityNotFoundException
import androidx.activity.result.ActivityResultLauncher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.plus
import pianoanchor.core.model.MidiDevice
import pianoanchor.engine.midi.BackgroundRelease
import pianoanchor.engine.midi.PianoAutoConnect

/**
 * The app's lifecycle hooks for [PianoAutoConnect], in [scope] (the life of the process): in the foreground it tries
 * to connect a Bluetooth piano, after a while in the background it lets every Bluetooth piano go so the phone and
 * other apps can reach it (never while a system screen the app opened is showing). The timing is
 * [BackgroundRelease]; see `docs/protocols/ble-midi.md`.
 */
class AutoConnectHost(
    private val autoConnect: PianoAutoConnect,
    private val scope: CoroutineScope,
) {
    // Timer, start and release on the main thread, as forget() and the permission callbacks are: PianoAutoConnect's
    // loop field is not shared across threads. The loop itself still runs in [scope].
    private val background =
        BackgroundRelease(
            scope + Dispatchers.Main.immediate,
            start = { autoConnect.start(scope) },
            release = autoConnect::stop,
        )

    /** The app came to the foreground. */
    fun onForeground() = background.onForeground()

    /** The Bluetooth permission was just answered: starts the loop now, as the app is already in front. */
    fun start() = autoConnect.start(scope)

    /** The app left the foreground: the piano is let go after the grace period, unless a system screen is open. */
    fun onBackground() = background.onBackground()

    /** The app is about to open a system screen for a result (picker, permission); pair it with [endExternal]. */
    fun beginExternal() = background.beginExternal()

    /** The system screen returned, or failed to open. */
    fun endExternal() = background.endExternal()

    /** Forgets [device] and restarts the loop in [scope], so the loop outlives the screen that asked. */
    suspend fun forget(device: MidiDevice) = autoConnect.forget(device, scope)
}

/** Launches [launcher] with [input] while holding the piano; the launcher's result callback calls `endExternal`. */
fun <I> AutoConnectHost.launchHolding(
    launcher: ActivityResultLauncher<I>,
    input: I,
) {
    beginExternal()
    try {
        launcher.launch(input)
    } catch (e: ActivityNotFoundException) {
        endExternal()
        throw e
    }
}
