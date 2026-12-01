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
import pianoanchor.core.model.Settings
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
 * Selection rules, re-evaluated when listed inputs, the remembered piano, or exclusions change:
 * - forgotten pianos are skipped, except for a remembered piano already listed;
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
    private val manualConnection = Mutex()
    private val choosing = MutableStateFlow<String?>(null)
    private var loop: Job? = null
    private val tried = mutableSetOf<MidiDevice>() // Bluetooth pianos a connect was started for; touched by the loop

    /**
     * Starts (or keeps) watching and trying; returns at once. Idempotent while a loop is running: a loop whose scope
     * was cancelled does not count, so the next foreground or permission grant restarts it.
     */
    public fun start(scope: CoroutineScope) {
        val running = loop
        if (running?.isActive == true && mutableState.value != AutoConnectState.NeedsPermission) return
        running?.cancel()
        loop =
            scope.launch {
                running?.join()
                lifecycle.withLock { } // a stop that is still disconnecting finishes first
                val preferences = settings.settings.catch { emit(Settings()) }
                combine(inputs.inputDevices, preferences, choosing) { listed, stored, explicit ->
                    val excluded = stored.forgottenPianos + listOfNotNull(explicit)
                    val eligible = listed.filter { it.id !in excluded || it.id == stored.lastPiano?.id }
                    Selection(eligible, stored.lastPiano, excluded)
                }.distinctUntilChanged()
                    .collectLatest { selection -> handle(selection) }
            }
    }

    /**
     * Stops trying and disconnects every Bluetooth piano it connected, and any other Bluetooth piano that is listed
     * (Pianos and onboarding connect through the same port), so the phone and other apps can reach them again. Wired
     * pianos are left alone. Suspends until closed.
     */
    public suspend fun stop(): Unit =
        stopLoop {
            val listed = inputs.inputDevices.first().filter { it.transport == MidiTransport.BLUETOOTH }
            (tried + listed).forEach { discovery.disconnect(it) }
            tried.clear()
        }

    /** Stops the automatic loop, then disconnects and excludes [device] before starting again in [scope]. */
    public suspend fun forget(
        device: MidiDevice,
        scope: CoroutineScope,
    ) {
        manualConnection.withLock {
            stopLoop {
                discovery.disconnect(device)
                tried.removeAll { it.id == device.id }
                settings.updateSelection {
                    it.copy(
                        lastPiano = it.lastPiano?.takeUnless { last -> last.id == device.id },
                        forgottenPianos = it.forgottenPianos + device.id,
                    )
                }
            }
            start(scope)
        }
    }

    /** Gives [device] an explicit connection. The first-note check can select it afterwards. */
    public suspend fun connectChosen(device: MidiDevice) {
        manualConnection.withLock {
            choosing.value = device.id
            try {
                settings.updateSelection { it.copy(forgottenPianos = it.forgottenPianos - device.id) }
                discovery.connect(device)
            } finally {
                choosing.value = null
            }
        }
    }

    private suspend fun stopLoop(disconnect: suspend () -> Unit) {
        // Not cancellable: the host calls it as the app leaves the foreground, where its scope may be cancelled.
        withContext(NonCancellable) {
            // Cancelled before the lock, so a start that comes in while another stop is still disconnecting does not
            // mistake the dying loop for a running one.
            val running = loop
            loop = null
            running?.cancel()
            lifecycle.withLock {
                running?.join()
                try {
                    disconnect()
                } finally {
                    mutableState.value = AutoConnectState.Idle
                }
            }
        }
    }

    /**
     * The learner chose [device] (a listed input): remembers it as `Settings.lastPiano`, so it becomes the selected
     * piano. A storage failure leaves the selection unchanged. Never connects anything.
     */
    public suspend fun use(device: MidiDevice): Unit = settings.updateSelection { it.copy(lastPiano = device) }

    private suspend fun handle(selection: Selection) {
        val listed = selection.listed
        val last = selection.last
        val match = last?.let { listed.firstOrNull { it.id == last.id } }
        when {
            match != null -> {
                mutableState.value = AutoConnectState.Ready(match)
            }

            last != null && last.id !in selection.excluded -> {
                val alternative = listed.firstOrNull()
                if (last.transport == MidiTransport.BLUETOOTH) {
                    retryBluetooth(last, alternative, selection.excluded)
                } else {
                    mutableState.value = AutoConnectState.Unavailable(last, alternative)
                }
            }

            listed.isEmpty() -> {
                retryBluetooth(null, null, selection.excluded)
            }

            listed.size == 1 -> {
                mutableState.value = AutoConnectState.Ready(listed.single())
            }

            else -> {
                mutableState.value = AutoConnectState.Ambiguous(listed)
            }
        }
    }

    private suspend fun retryBluetooth(
        remembered: MidiDevice?,
        alternative: MidiDevice?,
        excluded: Set<String>,
    ) {
        var waitMs = Tunables.AUTO_CONNECT_RETRY_INITIAL_MS
        val failures = mutableMapOf<String, Int>()
        while (true) {
            val result = round(remembered, alternative, failures, excluded)
            if (result != Round.RETRY) break
            // The outer collectLatest cancels the wait when the inputs, selection, or exclusions change.
            withTimeoutOrNull(waitMs) { awaitCancellation() }
            waitMs = minOf(waitMs * 2, Tunables.AUTO_CONNECT_RETRY_MAX_MS)
        }
    }

    /** One pass over the candidates; [Round.STOP] when done/blocked on permission, [Round.RETRY] otherwise. */
    private suspend fun round(
        remembered: MidiDevice?,
        alternative: MidiDevice?,
        failures: MutableMap<String, Int>,
        excluded: Set<String>,
    ): Round {
        val reason = discovery.blockedReason()
        return if (reason != null) {
            blocked(reason, remembered, alternative)
        } else {
            val available = if (remembered == null) discovery.known() else listOf(remembered)
            val candidates = available.filter { it.id !in excluded && it.id != choosing.value }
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
                            saved =
                                stored.lastPiano == null && device.id !in stored.forgottenPianos &&
                                device.id != choosing.value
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
        val excluded: Set<String>,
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

private suspend fun SettingsRepositoryPort.updateSelection(change: (Settings) -> Settings) {
    try {
        update(change)
    } catch (_: StorageUnavailableException) {
        // The connection action still works when the change can't be persisted.
    }
}

/** Why Bluetooth can't be used right now, or null. The scan is only started to be refused: no radio scan runs. */
private suspend fun MidiDiscoveryPort.blockedReason(): Reason? =
    try {
        scan().first()
        null
    } catch (e: BluetoothUnavailableException) {
        e.reason
    }
