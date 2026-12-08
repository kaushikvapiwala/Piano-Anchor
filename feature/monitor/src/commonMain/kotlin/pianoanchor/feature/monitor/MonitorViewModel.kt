package pianoanchor.feature.monitor

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import pianoanchor.core.model.BluetoothUnavailableException
import pianoanchor.core.model.ControlChange
import pianoanchor.core.model.InputOpened
import pianoanchor.core.model.Instrument
import pianoanchor.core.model.InstrumentIdentity
import pianoanchor.core.model.LinkDropped
import pianoanchor.core.model.LinkResumed
import pianoanchor.core.model.MidiDevice
import pianoanchor.core.model.MidiDeviceUnavailableException
import pianoanchor.core.model.MidiEvent
import pianoanchor.core.model.NoteOff
import pianoanchor.core.model.NoteOn
import pianoanchor.core.model.StorageUnavailableException
import pianoanchor.core.model.SysEx
import pianoanchor.core.ports.ClockPort
import pianoanchor.core.ports.InstrumentRepositoryPort
import pianoanchor.core.ports.MidiDiscoveryPort
import pianoanchor.core.ports.MidiInputPort
import pianoanchor.core.ports.MidiOutputPort
import pianoanchor.core.ports.SettingsRepositoryPort
import pianoanchor.engine.Tunables
import pianoanchor.engine.kit.ContributionKit
import pianoanchor.engine.kit.ContributionKitCodec
import pianoanchor.engine.midi.AutoConnectState
import pianoanchor.engine.midi.PianoAutoConnect
import pianoanchor.engine.midi.ready
import kotlin.time.Clock
import kotlin.time.Instant

private const val SYSEX_FRAME_BYTES = 2

/** How long "FP-30X is your piano." stays on screen. */
private const val CONFIRMED_SHOWN_MS = 3_000L

/**
 * The note monitor: shows live messages from the selected piano, reopens it after a drop and records a session as a
 * JSONL fixture (`fixtures/SCHEMA.md`). On every connect it asks the piano who it is (MIDI Identity Request,
 * `docs/protocols/midi-identity.md`) and stores it in [instruments]; if storing fails it still shows the piano, with
 * [MonitorError.STORAGE], and MIDI keeps flowing. [clock] times messages; [wallClock] gives the recording start time
 * and when a piano was seen; [appVersion] goes into the contribution kit.
 * [autoConnect] is the app's automatic connect: its state shows in [MonitorState.autoConnect]. Connect and Try as
 * piano connect through it (`connectChosen`) and then start the first-note check: nothing is remembered as `lastPiano`
 * in [settings] before the first note. [forgetPiano] is Forget: it disconnects the piano and keeps it in
 * `Settings.forgottenPianos`, and restarts the automatic connect in a scope that outlives this ViewModel.
 */
@Suppress("TooManyFunctions") // One small function per user action, as in the other ViewModels.
public class MonitorViewModel(
    private val input: MidiInputPort,
    output: MidiOutputPort,
    private val discovery: MidiDiscoveryPort,
    private val autoConnect: PianoAutoConnect,
    private val forgetPiano: suspend (MidiDevice) -> Unit,
    private val instruments: InstrumentRepositoryPort,
    private val settings: SettingsRepositoryPort,
    private val clock: ClockPort,
    private val wallClock: Clock,
    private val appVersion: String,
) : ViewModel() {
    private val mutableState = MutableStateFlow(MonitorState())
    public val state: StateFlow<MonitorState> = mutableState.asStateFlow()

    private var session: Job? = null
    private var released: MidiDevice? = null
    private var scan: Job? = null
    private var pedalWrite: Job? = null
    private var checkTimer: Job? = null
    private var selectedAtNanos = 0L
    private val recorder = FixtureRecorder()
    private var recordedDeviceId: String? = null
    private val identifier = InstrumentIdentifier(output, instruments, wallClock)

    init {
        viewModelScope.launch {
            input.inputDevices.collect { devices ->
                mutableState.update { it.copy(devices = devices, sleepHint = it.sleepHint && devices.isEmpty()) }
                refreshKnown()
            }
        }
        viewModelScope.launch {
            autoConnect.state.collect { connect ->
                mutableState.update {
                    it.copy(
                        autoConnect = connect,
                        choose = (connect as? AutoConnectState.Ambiguous)?.candidates.orEmpty(),
                    )
                }
                preselect(connect)
            }
        }
        viewModelScope.launch {
            try {
                settings.settings.collect { stored -> mutableState.update { it.copy(lastPiano = stored.lastPiano) } }
            } catch (_: StorageUnavailableException) {
                // Without storage no piano is remembered, so none is offered for forgetting.
            }
        }
    }

    /** Shows [device]'s messages from now on, with a fresh log; stops (but keeps) a running recording. */
    public fun select(device: MidiDevice): Unit = open(device, check = false, chosen = true)

    /**
     * Selects the piano the automatic connect has ready, so the learner need not tap it. It follows `Ready` until the
     * learner chooses a piano themself ([MonitorState.userChose]); it leaves a device that practice holds closed alone.
     */
    private fun preselect(connect: AutoConnectState) {
        val device = connect.ready ?: return
        val current = state.value
        if (current.userChose || released != null || current.selected?.id == device.id) return
        open(device, check = false, chosen = false)
    }

    /**
     * Opens [device]'s session. The previous session is closed before the new one opens (an input has one reader).
     * With [check], the first-note check is armed before the session starts, so no first note can be missed.
     */
    private fun open(
        device: MidiDevice,
        check: Boolean,
        chosen: Boolean,
    ) {
        cancelCheck()
        val previous = session
        previous?.cancel()
        released = null
        selectedAtNanos = clock.nowNanos()
        mutableState.update {
            it.copy(
                selected = device,
                userChose = it.userChose || chosen,
                connection = Connection.NONE,
                log = emptyList(),
                recording = false,
                error = null,
                instrument = null,
            )
        }
        if (check) {
            mutableState.update { it.copy(check = PianoCheck.Waiting(device)) }
            checkTimer =
                viewModelScope.launch {
                    delay(Tunables.FIRST_NOTE_CHECK_MS)
                    mutableState.update { it.copy(check = PianoCheck.NoNotes(device)) }
                }
        }
        session =
            viewModelScope.launch {
                previous?.join()
                monitor(device)
            }
    }

    /**
     * `false` closes the selected device, keeping it selected, so another screen (practice) can open it: an input
     * has one reader at a time, so this returns once the device is closed. `true` reopens a device closed this way,
     * with a fresh log; otherwise it does nothing.
     */
    public suspend fun setDeviceOpen(open: Boolean) {
        if (!open) cancelCheck()
        if (open) {
            released?.let { open(it, check = false, chosen = false) }
            return
        }
        val device = state.value.selected ?: return
        session?.cancelAndJoin()
        session = null
        released = device
        mutableState.update { it.copy(connection = Connection.NONE) }
    }

    /**
     * Starts the first-note check on listed [device]: selects it (its note-log session is the only reader) and
     * remembers it with `autoConnect.use` on its first Note On, or ends as [PianoCheck.NoNotes] after
     * `Tunables.FIRST_NOTE_CHECK_MS`. A remembered piano is only selected, never re-checked.
     */
    public fun checkPiano(device: MidiDevice): Unit =
        open(device, check = device.id != state.value.lastPiano?.id, chosen = true)

    /** Ends the first-note check without remembering anything. */
    public fun cancelCheck() {
        checkTimer?.cancel()
        checkTimer = null
        mutableState.update { it.copy(check = null) }
    }

    private fun confirm(device: MidiDevice) {
        checkTimer?.cancel()
        mutableState.update { it.copy(check = PianoCheck.Confirmed(device)) }
        // Not tied to the check: leaving Pianos right after the note must not cancel the save.
        viewModelScope.launch { autoConnect.use(device) }
        checkTimer =
            viewModelScope.launch {
                delay(CONFIRMED_SHOWN_MS)
                mutableState.update { it.copy(check = null) }
            }
    }

    /** Scans for Bluetooth pianos into [MonitorState.scanned]; ignored while a scan runs. */
    public fun scanBluetooth() {
        if (scan?.isActive == true) return
        scan =
            viewModelScope.launch {
                refreshKnown() // the permission may have just been granted
                mutableState.update {
                    it.copy(
                        scanning = true,
                        scanned = emptyList(),
                        sleepHint = false,
                        error =
                            it.error.takeUnless { e ->
                                e in
                                    BLUETOOTH_ERRORS
                            },
                    )
                }
                var ranToTheEnd = false
                try {
                    discovery.scan().collect { found -> mutableState.update { it.copy(scanned = found) } }
                    ranToTheEnd = true
                    refreshKnown()
                } catch (e: BluetoothUnavailableException) {
                    mutableState.update { it.copy(error = e.toMonitorError()) }
                } finally {
                    // The hint is for a scan that ran to its end and found nothing: a failed scan has its own error
                    // card, and a cancelled one (the screen closed) never finished looking.
                    mutableState.update {
                        it.copy(
                            scanning = false,
                            sleepHint =
                                ranToTheEnd && it.scanned.isEmpty() && it.devices.isEmpty(),
                        )
                    }
                }
            }
    }

    /**
     * Connects a [device] found by [scanBluetooth] or paired with the phone ([MonitorState.paired]) as the learner's
     * explicit choice (`autoConnect.connectChosen`, which also clears a Forget), then starts the first-note check on
     * it: nothing is remembered before its first note. It is selected at once with [Connection.CONNECTING] while the
     * connect runs; if that fails, the piano that was selected before is selected again.
     */
    public fun connect(device: MidiDevice): Unit = choose(device, tryAsPiano = false)

    /**
     * Like [connect] for a device of [MonitorState.otherPaired], whose services the platform never recorded as MIDI.
     * If it does not answer as a MIDI piano, [MonitorState.notMidi] names it and its row stays.
     */
    public fun tryAsPiano(device: MidiDevice): Unit = choose(device, tryAsPiano = true)

    private fun choose(
        device: MidiDevice,
        tryAsPiano: Boolean,
    ) {
        viewModelScope.launch {
            val previous = state.value.selected?.takeIf { released == null }
            cancelCheck()
            session?.cancelAndJoin() // an input has one reader: the old one closes before the next opens
            session = null
            released = null
            mutableState.update {
                it.copy(
                    selected = device,
                    userChose = true,
                    connection = Connection.CONNECTING,
                    log = emptyList(),
                    recording = false,
                    error = null,
                    notMidi = null,
                    instrument = null,
                )
            }
            val error =
                try {
                    autoConnect.connectChosen(device)
                    null
                } catch (e: BluetoothUnavailableException) {
                    e.toMonitorError()
                } catch (_: MidiDeviceUnavailableException) {
                    MonitorError.DEVICE_UNAVAILABLE
                }
            if (error != null) {
                val notAPiano = tryAsPiano && error == MonitorError.DEVICE_UNAVAILABLE
                mutableState.update {
                    it.copy(
                        selected = null,
                        connection = Connection.NONE,
                        error = error.takeUnless { notAPiano },
                        notMidi = device.takeIf { notAPiano },
                    )
                }
                previous?.let(::select)
                // Lets go of a half-open device, so no reconnect keeps running for it; the state is already settled.
                if (notAPiano) discovery.disconnect(device)
                return@launch
            }
            mutableState.update { it.copy(scanned = it.scanned - device) }
            refreshKnown()
            checkPiano(device)
        }
    }

    /** Opens or closes the group "Other paired Bluetooth devices" (closed at first). */
    public fun toggleOtherPaired() {
        val opening = !state.value.otherPairedOpen
        mutableState.update { it.copy(otherPairedOpen = opening) }
        if (opening) viewModelScope.launch { refreshKnown() }
    }

    /**
     * Forgets the remembered piano ([MonitorState.lastPiano]): deselects it if it is selected, then
     * `autoConnect.forget` disconnects it and keeps it excluded, also after a restart, until it is connected again
     * explicitly. Does nothing when none is remembered.
     */
    public fun forget() {
        val device = state.value.lastPiano ?: return
        viewModelScope.launch {
            if (state.value.selected?.id == device.id) {
                // End the session first: a monitor that outlives its device would show "dropped, reconnecting".
                session?.cancelAndJoin()
                session = null
                released = null
                mutableState.update { it.copy(selected = null, connection = Connection.NONE, instrument = null) }
            }
            forgetPiano(device)
            refreshKnown()
        }
    }

    /** Reads the pianos the platform knows, and the other paired devices that are not among them. */
    private suspend fun refreshKnown() {
        val known = discovery.known()
        val other = discovery.otherPaired().filter { o -> known.none { it.id == o.id } }
        mutableState.update { it.copy(known = known, otherPaired = other) }
    }

    /**
     * Stores [has] as the selected piano's pedal setting (does nothing with none selected), and shows it in
     * [MonitorState.instrument] (a later call cancels an earlier write that is still running). A store that can't be
     * read or written leaves the shown record as it was.
     */
    public fun setSustainPedal(has: Boolean) {
        val device = state.value.selected ?: return
        pedalWrite?.cancel() // fast toggles: the last one wins
        pedalWrite =
            viewModelScope.launch {
                try {
                    val now = wallClock.now()
                    instruments.setSustainPedal(device.id, has, now)
                    mutableState.update { state ->
                        if (state.selected?.id == device.id) {
                            state.copy(instrument = state.instrument?.copy(sustainPedal = has, updatedAt = now))
                        } else {
                            state
                        }
                    }
                } catch (_: StorageUnavailableException) {
                    // The switch snaps back to the stored value: the state was not changed.
                }
            }
    }

    /** Starts a new recording (discarding the previous one); times count from its first message. */
    public fun startRecording() {
        recordedDeviceId = state.value.selected?.id
        recorder.start(
            deviceName =
                state.value.selected
                    ?.name
                    .orEmpty(),
            recordedAt = Instant.fromEpochSeconds(wallClock.now().epochSeconds).toString(),
        )
        mutableState.update { it.copy(recording = true, recordedCount = 0, error = null) }
    }

    public fun stopRecording() {
        mutableState.update { it.copy(recording = false) }
    }

    /** The recording as fixture JSONL, or null when nothing was recorded. */
    public fun exportJsonl(): String? = recorder.jsonl()

    /** The contribution kit for the current recording, or null when nothing was recorded. */
    public fun exportKit(): String? =
        recorder.fixture()?.let {
            ContributionKitCodec.encode(
                ContributionKit(appVersion, kitIdentity(state.value.instrument, recordedDeviceId), it),
            )
        }

    public fun dismissError() {
        mutableState.update { it.copy(error = null, notMidi = null) }
    }

    private suspend fun monitor(device: MidiDevice): Unit =
        coroutineScope {
            try {
                collect(device)
            } catch (_: MidiDeviceUnavailableException) {
                return@coroutineScope mutableState.update { it.unavailable() }
            }
            var giveUp: Job? = null
            while (true) {
                // events() completed: the device dropped. Mark the gap, then reopen it as soon as it is listed.
                giveUp?.cancel()
                val gap = LogLine("", clock.nowNanos().millisAfter(selectedAtNanos), gap = true)
                mutableState.update { it.copy(connection = Connection.RECONNECTING).withLine(gap) }
                giveUp =
                    launch {
                        delay(Tunables.MONITOR_RECONNECT_GIVE_UP_MS)
                        // Not open by now (an open still pending counts once it fails): the adapter has stopped
                        // reconnecting. Once the device is open, this waits until the next drop cancels it.
                        state.first { it.connection == Connection.RECONNECTING }
                        mutableState.update { it.unavailable() }
                        this@coroutineScope.cancel()
                    }
                do {
                    input.inputDevices.first { device.isListedIn(it) }
                    val reopened =
                        try {
                            collect(device) // returns when it drops again
                            true
                        } catch (_: MidiDeviceUnavailableException) {
                            // Listed but not openable (a stale list): wait for the list to change, then try again.
                            mutableState.update { it.copy(connection = Connection.RECONNECTING) }
                            input.inputDevices.drop(1).first()
                            false
                        }
                } while (!reopened)
            }
        }

    /** Shows [device]'s messages until it drops; identifies it once its messages flow. */
    private suspend fun collect(device: MidiDevice): Unit =
        coroutineScope {
            var identifying: Job? = null
            try {
                input
                    .events(device)
                    .onStart {
                        mutableState.update { it.copy(connection = Connection.CONNECTED) }
                        identifying =
                            this@coroutineScope.launch {
                                val identified = identifier.identify(device)
                                mutableState.update {
                                    it.copy(
                                        instrument = identified.instrument,
                                        error = if (identified.saved) it.error else MonitorError.STORAGE,
                                    )
                                }
                            }
                    }.collect(::onEvent)
            } finally {
                identifying?.cancel() // dropped before the reply or the timeout: the reconnect asks again
            }
        }

    private fun onEvent(event: MidiEvent) {
        // A dropped or reopened link, or an opened input: the monitor shows only what the piano sent.
        if (event is LinkDropped || event is LinkResumed || event is InputOpened) return
        mutableState.update {
            it.withLine(
                LogLine(event.describe(), event.timestampNanos.millisAfter(selectedAtNanos)),
            )
        }
        identifier.offer(event)
        val waiting = state.value.check as? PianoCheck.Waiting
        if (event is NoteOn && waiting != null && waiting.device.id == state.value.selected?.id) confirm(waiting.device)
        if (!state.value.recording) return
        if (recorder.add(event)) {
            mutableState.update { it.copy(recordedCount = recorder.count) }
        } else {
            mutableState.update { it.copy(recording = false, error = MonitorError.RECORDING_LIMIT) }
        }
    }
}

/** [instrument]'s identity if it is the piano the recording came from ([recordedDeviceId]), else null. */
internal fun kitIdentity(
    instrument: Instrument?,
    recordedDeviceId: String?,
): InstrumentIdentity? = instrument?.takeIf { it.deviceId == recordedDeviceId }?.identity

/** Adds [line] at the top of the log, keeping the newest `Tunables.MONITOR_LOG_LINES`. */
private fun MonitorState.withLine(line: LogLine) = copy(log = (listOf(line) + log).take(Tunables.MONITOR_LOG_LINES))

/** Milliseconds from [start] to this monotonic time, both in nanoseconds. */
private fun Long.millisAfter(start: Long) = (this - start) / NANOS_PER_MILLI

private val BLUETOOTH_ERRORS =
    setOf(MonitorError.BLUETOOTH_PERMISSION, MonitorError.BLUETOOTH_OFF, MonitorError.SCAN_FAILED)

private fun MidiDevice.isListedIn(devices: List<MidiDevice>) = devices.any { it.id == id }

private fun MonitorState.unavailable() = copy(connection = Connection.NONE, error = MonitorError.DEVICE_UNAVAILABLE)

private fun BluetoothUnavailableException.toMonitorError() =
    when (reason) {
        BluetoothUnavailableException.Reason.PERMISSION_DENIED -> MonitorError.BLUETOOTH_PERMISSION
        BluetoothUnavailableException.Reason.BLUETOOTH_OFF -> MonitorError.BLUETOOTH_OFF
        BluetoothUnavailableException.Reason.SCAN_FAILED -> MonitorError.SCAN_FAILED
    }

/** The log text of [this], e.g. "C4 ↓ 100", "C4 ↑ 64", "CC64 127", "SysEx 6 bytes" (whole message length). */
internal fun MidiEvent.describe(): String =
    when (this) {
        is NoteOn -> "${note.name} ↓ $velocity"
        is NoteOff -> "${note.name} ↑ $velocity"
        is ControlChange -> "CC$controller $value"
        is SysEx -> "SysEx ${payload.size + SYSEX_FRAME_BYTES} bytes"
        is LinkDropped -> "Link dropped"
        is LinkResumed -> "Link resumed"
        is InputOpened -> "Input opened"
    }
