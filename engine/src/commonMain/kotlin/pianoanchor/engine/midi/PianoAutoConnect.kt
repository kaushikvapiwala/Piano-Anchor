package pianoanchor.engine.midi

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import pianoanchor.core.model.BluetoothUnavailableException
import pianoanchor.core.model.BluetoothUnavailableException.Reason
import pianoanchor.core.model.MidiDevice
import pianoanchor.core.model.MidiDeviceUnavailableException
import pianoanchor.core.model.MidiTransport
import pianoanchor.core.model.StorageUnavailableException
import pianoanchor.core.ports.MidiDiscoveryPort
import pianoanchor.core.ports.MidiInputPort
import pianoanchor.core.ports.SettingsRepositoryPort
import pianoanchor.engine.Tunables

/** What [PianoAutoConnect] is doing, as the screens show it. */
public sealed interface AutoConnectState {
    /** Not trying, or waiting (for Bluetooth, or between rounds) with nothing to show. */
    public data object Idle : AutoConnectState

    /** A connect to [device] is running. */
    public data class Connecting(
        val device: MidiDevice,
    ) : AutoConnectState

    /** [device] is listed (connected here, or by another path such as USB). */
    public data class Connected(
        val device: MidiDevice,
    ) : AutoConnectState

    /**
     * [device] has failed to open [attempts] times in a row (at least `Tunables.AUTO_CONNECT_HINT_ATTEMPTS`): the
     * screens say it can't be reached and suggest removing a stale pairing. The attempts go on meanwhile.
     */
    public data class Failing(
        val device: MidiDevice,
        val attempts: Int,
    ) : AutoConnectState

    /** The Bluetooth permissions are missing: nothing is tried until the host calls `start` again after a grant. */
    public data object NeedsPermission : AutoConnectState
}

/**
 * Connects a Bluetooth piano by itself while the app is in the foreground, and lets go of every Bluetooth piano when
 * it leaves it (see `docs/protocols/ble-midi.md`). One helper for Today, Pianos and the app's lifecycle hook.
 *
 * [start] tries until some piano is listed in [inputs]: the piano remembered in [settings] first, then each of
 * [MidiDiscoveryPort.known], each attempt bounded by the port's own timeout. After a whole round fails it waits
 * (`Tunables.AUTO_CONNECT_RETRY_INITIAL_MS`, doubling up to `AUTO_CONNECT_RETRY_MAX_MS`) and tries again, and it ends,
 * Connected, as soon as a piano is listed. While Bluetooth is off or the platform can't scan it only waits: that is
 * not a failed attempt. Without the Bluetooth permissions it ends with [AutoConnectState.NeedsPermission] and tries
 * nothing, so a missing permission never costs an attempt or opens a prompt by itself.
 *
 * Once a piano is listed it keeps watching: when none is listed any more (the link dropped for good, or it was let
 * go) it goes back to trying, with the backoff starting over. Call [start] and [stop] from one thread (the main
 * thread); the waits run on the coroutine clock of the scope given to [start].
 */
public class PianoAutoConnect(
    private val discovery: MidiDiscoveryPort,
    private val inputs: MidiInputPort,
    private val settings: SettingsRepositoryPort,
) {
    private val mutableState = MutableStateFlow<AutoConnectState>(AutoConnectState.Idle)

    /** What the screens show: idle, connecting, connected, failing or needing the permission. */
    public val state: StateFlow<AutoConnectState> = mutableState.asStateFlow()

    private val lifecycle = Mutex() // held by [stop], which a new loop waits for before it begins
    private var loop: Job? = null
    private val tried = mutableSetOf<MidiDevice>() // Bluetooth pianos a connect was started for; touched by the loop

    /** Starts (or keeps) trying until a piano is listed; returns at once. Idempotent while a loop is running. */
    public fun start(scope: CoroutineScope) {
        if (loop?.isActive == true) return
        loop =
            scope.launch {
                lifecycle.withLock { } // a stop that is still disconnecting finishes first
                run()
            }
    }

    /**
     * Stops trying and disconnects every Bluetooth piano it connected, and any other Bluetooth piano that is listed
     * (Pianos and onboarding connect through the same port), so the phone and other apps can reach them again. Wired
     * pianos are left alone. Suspends until closed.
     */
    public suspend fun stop() {
        // Not cancellable: the host calls it as the app leaves the foreground, where its scope may be cancelled.
        withContext(NonCancellable) {
            // Cancelled before the lock, so a start that comes in while another stop is still disconnecting does not
            // mistake the dying loop for a running one.
            val running = loop
            loop = null
            running?.cancel()
            lifecycle.withLock {
                running?.join()
                val listed = inputs.inputDevices.first().filter { it.transport == MidiTransport.BLUETOOTH }
                (tried + listed).forEach { discovery.disconnect(it) }
                tried.clear()
                mutableState.value = AutoConnectState.Idle
            }
        }
    }

    private suspend fun run() {
        var waitMs = Tunables.AUTO_CONNECT_RETRY_INITIAL_MS
        val failures = mutableMapOf<String, Int>()
        var finished = false
        while (!finished) {
            val listed = inputs.inputDevices.first().firstOrNull()
            if (listed != null) {
                connected(listed)
                inputs.inputDevices.first { it.isEmpty() } // keep watching: a piano that goes away is tried again
                failures.clear()
                waitMs = Tunables.AUTO_CONNECT_RETRY_INITIAL_MS
            } else {
                val result = round(failures)
                finished = result == Round.STOP
                if (result == Round.RETRY) {
                    // A piano that gets listed meanwhile (USB, another screen) ends the wait.
                    val appeared = withTimeoutOrNull(waitMs) { inputs.inputDevices.first { it.isNotEmpty() } }
                    if (appeared == null) waitMs = minOf(waitMs * 2, Tunables.AUTO_CONNECT_RETRY_MAX_MS)
                }
            }
        }
    }

    /** One pass over the candidates; [Round.STOP] when the permission is missing, [Round.CONNECTED] on success. */
    private suspend fun round(failures: MutableMap<String, Int>): Round {
        blockedReason()?.let { return blocked(it) }
        val last = lastPiano()?.takeIf { it.transport == MidiTransport.BLUETOOTH }
        val candidates = (listOfNotNull(last) + discovery.known()).distinctBy { it.id }
        if (candidates.isEmpty()) mutableState.value = AutoConnectState.Idle
        return candidates.firstNotNullOfOrNull { attempt(it, failures) } ?: Round.RETRY
    }

    /** Why Bluetooth can't be used right now, or null. The scan is only started to be refused: no radio scan runs. */
    private suspend fun blockedReason(): Reason? =
        try {
            discovery.scan().first()
            null
        } catch (e: BluetoothUnavailableException) {
            e.reason
        }

    /** Connects [device]: CONNECTED on success, STOP without permission, RETRY if Bluetooth is off, null on failure. */
    private suspend fun attempt(
        device: MidiDevice,
        failures: MutableMap<String, Int>,
    ): Round? {
        val before = failures[device.id] ?: 0
        // A piano already reported as failing stays "failing" while it is tried again, instead of flickering.
        if (before < Tunables.AUTO_CONNECT_HINT_ATTEMPTS) mutableState.value = AutoConnectState.Connecting(device)
        tried += device
        return try {
            discovery.connect(device)
            remember(device)
            connected(device)
            Round.CONNECTED
        } catch (_: MidiDeviceUnavailableException) {
            val attempts = before + 1
            failures[device.id] = attempts
            mutableState.value =
                if (attempts >= Tunables.AUTO_CONNECT_HINT_ATTEMPTS) {
                    AutoConnectState.Failing(device, attempts)
                } else {
                    AutoConnectState.Idle
                }
            null
        } catch (e: BluetoothUnavailableException) {
            blocked(e.reason)
        }
    }

    private fun blocked(reason: Reason): Round =
        if (reason == Reason.PERMISSION_DENIED) {
            mutableState.value = AutoConnectState.NeedsPermission
            Round.STOP
        } else {
            mutableState.value = AutoConnectState.Idle // off or not scannable right now: wait, nothing was attempted
            Round.RETRY
        }

    private fun connected(device: MidiDevice) {
        mutableState.value = AutoConnectState.Connected(device)
    }

    private suspend fun lastPiano(): MidiDevice? =
        try {
            settings.settings.first().lastPiano
        } catch (_: StorageUnavailableException) {
            null
        }

    private suspend fun remember(device: MidiDevice) {
        try {
            settings.update { it.copy(lastPiano = device) }
        } catch (_: StorageUnavailableException) {
            // The piano works now; the next start just won't try it first.
        }
    }

    private enum class Round { STOP, RETRY, CONNECTED }
}
