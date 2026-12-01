package pianoanchor.engine.midi

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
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
    /** Not trying, or waiting (for Bluetooth scan failure, or between rounds) with nothing to show. */
    public data object Idle : AutoConnectState

    /** A connect to [device] is running. */
    public data class Connecting(
        val device: MidiDevice,
    ) : AutoConnectState

    /** The selected piano ([device]) is listed: the one input screens read. Was `Connected`. */
    public data class Ready(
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

    /** Bluetooth is off (Reason.BLUETOOTH_OFF): nothing is tried until it comes back; no attempt is counted. */
    public data object BluetoothOff : AutoConnectState

    /** Several inputs are listed and none is remembered: the learner chooses ([candidates] in listing order). */
    public data class Ambiguous(
        val candidates: List<MidiDevice>,
    ) : AutoConnectState

    /**
     * The remembered [device] is not listed, and either can't be connected from here (not Bluetooth) or another input
     * ([alternative], the first listed one) is listed. Bluetooth attempts on [device] go on meanwhile.
     */
    public data class Unavailable(
        val device: MidiDevice,
        val alternative: MidiDevice?,
    ) : AutoConnectState
}

/** The piano screens read now: the [AutoConnectState.Ready] device, else null. */
public val AutoConnectState.ready: MidiDevice? get() = (this as? AutoConnectState.Ready)?.device

/**
 * Selects the piano screens read and connects a Bluetooth piano by itself while the app is in the foreground,
 * letting go of every Bluetooth piano when it leaves it (see `docs/protocols/ble-midi.md`). One helper for Today,
 * the session, Songs, Pianos and the lifecycle hook.
 *
 * Selection rules, re-evaluated whenever listed inputs or `Settings.lastPiano` change while started:
 * - remembered and listed (by id) → [AutoConnectState.Ready];
 * - nothing remembered, one listed → [AutoConnectState.Ready] (without writing to settings);
 * - nothing remembered, two or more listed → [AutoConnectState.Ambiguous] (no connect attempt);
 * - remembered, not listed, Bluetooth → retries only the remembered piano with backoff; while another input is
 *   listed, reports [AutoConnectState.Unavailable] in place of Idle/Connecting/Failing;
 * - remembered, not listed, not Bluetooth → [AutoConnectState.Unavailable] (nothing tried);
 * - nothing remembered, nothing listed → retries over [MidiDiscoveryPort.known] with backoff.
 */
public class PianoAutoConnect(
    private val discovery: MidiDiscoveryPort,
    private val inputs: MidiInputPort,
    private val settings: SettingsRepositoryPort,
) {
    private val mutableState = MutableStateFlow<AutoConnectState>(AutoConnectState.Idle)

    /**
     * What the screens show: idle, connecting, ready, failing, needing permission, Bluetooth off, ambiguous or
     * unavailable.
     */
    public val state: StateFlow<AutoConnectState> = mutableState.asStateFlow()

    private val lifecycle = Mutex() // held by [stop], which a new loop waits for before it begins
    private var loop: Job? = null
    private val tried = mutableSetOf<MidiDevice>() // Bluetooth pianos a connect was started for; touched by the loop

    /** Starts (or keeps) watching and trying; returns at once. Idempotent while a loop is running. */
    public fun start(scope: CoroutineScope) {
        val running = loop
        if (running != null && mutableState.value != AutoConnectState.NeedsPermission) return
        running?.cancel()
        loop =
            scope.launch {
                running?.join()
                lifecycle.withLock { } // a stop that is still disconnecting finishes first
                val lastPianoFlow =
                    settings.settings
                        .map<_, MidiDevice?> { it.lastPiano }
                        .catch { emit(null) }
                combine(inputs.inputDevices, lastPianoFlow) { listed, last -> Selection(listed, last) }
                    .distinctUntilChanged()
                    .collectLatest { selection -> handle(selection) }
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

    /**
     * The learner chose [device] (a listed input): remembers it as `Settings.lastPiano`, so it becomes the selected
     * piano. A storage failure leaves the selection unchanged. Never connects anything.
     */
    public suspend fun use(device: MidiDevice) {
        try {
            settings.update { it.copy(lastPiano = device) }
        } catch (_: StorageUnavailableException) {
            // Selection stays unchanged when settings can't be written.
        }
    }

    private suspend fun handle(selection: Selection) {
        val listed = selection.listed
        val last = selection.last
        if (last != null) {
            val match = listed.firstOrNull { it.id == last.id }
            if (match != null) {
                mutableState.value = AutoConnectState.Ready(match)
            } else if (last.transport == MidiTransport.BLUETOOTH) {
                retryBluetooth(remembered = last, alternative = listed.firstOrNull())
            } else {
                mutableState.value = AutoConnectState.Unavailable(last, listed.firstOrNull())
            }
        } else {
            when (listed.size) {
                0 -> retryBluetooth(remembered = null, alternative = null)
                1 -> mutableState.value = AutoConnectState.Ready(listed.single())
                else -> mutableState.value = AutoConnectState.Ambiguous(listed)
            }
        }
    }

    private suspend fun retryBluetooth(
        remembered: MidiDevice?,
        alternative: MidiDevice?,
    ) {
        var waitMs = Tunables.AUTO_CONNECT_RETRY_INITIAL_MS
        val failures = mutableMapOf<String, Int>()
        while (true) {
            val result = round(remembered, alternative, failures)
            if (result != Round.RETRY) break
            // Waiting ends early when the outer collectLatest cancels on an input or lastPiano change.
            withTimeoutOrNull(waitMs) { awaitCancellation() }
            waitMs = minOf(waitMs * 2, Tunables.AUTO_CONNECT_RETRY_MAX_MS)
        }
    }

    /** One pass over the candidates; [Round.STOP] when done/blocked on permission, [Round.RETRY] otherwise. */
    private suspend fun round(
        remembered: MidiDevice?,
        alternative: MidiDevice?,
        failures: MutableMap<String, Int>,
    ): Round {
        val reason = blockedReason()
        return if (reason != null) {
            blocked(reason, remembered, alternative)
        } else {
            val candidates = if (remembered != null) listOf(remembered) else discovery.known()
            if (candidates.isEmpty()) {
                mutableState.value = AutoConnectState.Idle
                Round.RETRY
            } else {
                candidates.firstNotNullOfOrNull {
                    attempt(it, remembered, alternative, failures)
                } ?: Round.RETRY
            }
        }
    }

    /** Why Bluetooth can't be used right now, or null. The scan is only started to be refused: no radio scan runs. */
    private suspend fun blockedReason(): Reason? =
        try {
            discovery.scan().first()
            null
        } catch (e: BluetoothUnavailableException) {
            e.reason
        }

    /** Connects [device]: STOP on success or missing permission, RETRY if Bluetooth turns off, null on failure. */
    private suspend fun attempt(
        device: MidiDevice,
        remembered: MidiDevice?,
        alternative: MidiDevice?,
        failures: MutableMap<String, Int>,
    ): Round? {
        val before = failures[device.id] ?: 0
        // A piano already reported as failing stays "failing" while it is tried again, instead of flickering.
        if (before < Tunables.AUTO_CONNECT_HINT_ATTEMPTS) {
            mutableState.value = unavailableOr(remembered, alternative, AutoConnectState.Connecting(device))
        }
        tried += device
        return try {
            discovery.connect(device)
            val ready =
                if (remembered != null) {
                    true
                } else {
                    var saved = true
                    try {
                        settings.update { stored ->
                            saved = stored.lastPiano == null
                            if (saved) stored.copy(lastPiano = device) else stored
                        }
                    } catch (_: StorageUnavailableException) {
                        // The piano works now; the next start just won't try it first.
                    }
                    saved
                }
            if (ready) mutableState.value = AutoConnectState.Ready(device)
            Round.STOP
        } catch (_: MidiDeviceUnavailableException) {
            val attempts = before + 1
            failures[device.id] = attempts
            val fallback =
                if (attempts >= Tunables.AUTO_CONNECT_HINT_ATTEMPTS) {
                    AutoConnectState.Failing(device, attempts)
                } else {
                    AutoConnectState.Idle
                }
            mutableState.value = unavailableOr(remembered, alternative, fallback)
            null
        } catch (e: BluetoothUnavailableException) {
            blocked(e.reason, remembered, alternative)
        }
    }

    private fun blocked(
        reason: Reason,
        remembered: MidiDevice?,
        alternative: MidiDevice?,
    ): Round =
        when (reason) {
            Reason.PERMISSION_DENIED -> {
                mutableState.value = AutoConnectState.NeedsPermission
                Round.STOP
            }

            Reason.BLUETOOTH_OFF -> {
                mutableState.value = AutoConnectState.BluetoothOff
                Round.RETRY
            }

            Reason.SCAN_FAILED -> {
                mutableState.value = unavailableOr(remembered, alternative, AutoConnectState.Idle)
                Round.RETRY
            }
        }

    private data class Selection(
        val listed: List<MidiDevice>,
        val last: MidiDevice?,
    )

    private enum class Round { STOP, RETRY }
}

private fun unavailableOr(
    remembered: MidiDevice?,
    alternative: MidiDevice?,
    fallback: AutoConnectState,
): AutoConnectState =
    if (remembered != null && alternative != null) {
        AutoConnectState.Unavailable(remembered, alternative)
    } else {
        fallback
    }
