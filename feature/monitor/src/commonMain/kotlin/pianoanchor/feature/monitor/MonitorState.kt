package pianoanchor.feature.monitor

import pianoanchor.core.model.Instrument
import pianoanchor.core.model.MidiDevice
import pianoanchor.engine.midi.AutoConnectState

/**
 * What the note monitor shows. [devices] are listed inputs (USB and connected Bluetooth); [scanned] are Bluetooth
 * pianos found by the last scan that are not listed yet; [log] holds the newest `Tunables.MONITOR_LOG_LINES` lines,
 * newest first; [recordedCount] counts the messages in the current recording. [instrument] is the stored record of
 * the selected piano once it has been identified (or did not answer) after connecting. [lastPiano] is the piano Today
 * reconnects on start (it can be forgotten), or null. [known] are the pianos the platform already knows (paired with
 * the phone) that are not listed; [paired] is what the screen offers under "Paired with this phone": those plus
 * [lastPiano], without anything listed. [autoConnect] is what the app's automatic connect is doing: when it is
 * `Failing` the screen explains how to fix a stale pairing. [choose] are the candidates of `Ambiguous` (the card asks
 * which piano is being played); [otherPaired] are paired Bluetooth devices the platform has no MIDI service for (shown
 * in a group that is open when [otherPairedOpen]; "Try as piano" connects one; [notMidi] is the one that just did not
 * answer as a MIDI piano); [check] is the first-note check of the piano just chosen, or null.
 */
public data class MonitorState(
    val devices: List<MidiDevice> = emptyList(),
    val scanned: List<MidiDevice> = emptyList(),
    val scanning: Boolean = false,
    val selected: MidiDevice? = null,
    /** True once the learner picked a piano themself; until then [selected] follows the ready piano. */
    val userChose: Boolean = false,
    val connection: Connection = Connection.NONE,
    val log: List<LogLine> = emptyList(),
    val recording: Boolean = false,
    val recordedCount: Int = 0,
    val error: MonitorError? = null,
    val instrument: Instrument? = null,
    val lastPiano: MidiDevice? = null,
    val known: List<MidiDevice> = emptyList(),
    val otherPaired: List<MidiDevice> = emptyList(),
    val otherPairedOpen: Boolean = false,
    val notMidi: MidiDevice? = null,
    val autoConnect: AutoConnectState = AutoConnectState.Idle,
    val choose: List<MidiDevice> = emptyList(),
    val check: PianoCheck? = null,
    /**
     * True after a Bluetooth scan ended with no new piano while no piano is listed; cleared when a scan starts or a
     * piano appears.
     */
    val sleepHint: Boolean = false,
) {
    /** Pianos to offer as "Paired with this phone": [known] and the [lastPiano], without any that is listed. */
    val paired: List<MidiDevice>
        get() = (known + listOfNotNull(lastPiano)).distinctBy { it.id }.filter { p -> devices.none { it.id == p.id } }
}

/** The first-note check of a chosen piano: its first Note On remembers it. Nothing is remembered before that. */
public sealed interface PianoCheck {
    /** Waiting for a key on [device] ("Play any key on FP-30X."). */
    public data class Waiting(
        val device: MidiDevice,
    ) : PianoCheck

    /** A note arrived: [device] is remembered ("FP-30X is your piano."); shown for a few seconds. */
    public data class Confirmed(
        val device: MidiDevice,
    ) : PianoCheck

    /** No note came within `Tunables.FIRST_NOTE_CHECK_MS`: nothing is remembered ("Try another piano."). */
    public data class NoNotes(
        val device: MidiDevice,
    ) : PianoCheck
}

/** The link to the selected device. */
public enum class Connection {
    /** No device is open. */
    NONE,

    /** The selected device is being connected (Bluetooth); it is open once the connect succeeds, else [NONE]. */
    CONNECTING,

    /** Messages from the selected device arrive. */
    CONNECTED,

    /**
     * The selected device dropped; the monitor reopens it when it is listed again. If it is not open
     * `Tunables.MONITOR_RECONNECT_GIVE_UP_MS` after the drop, the monitor gives up: [NONE] with
     * [MonitorError.DEVICE_UNAVAILABLE].
     */
    RECONNECTING,
}

/** A problem the screen explains, with an action where one helps. */
public enum class MonitorError {
    /** Bluetooth permission is missing: the screen offers the app settings. */
    BLUETOOTH_PERMISSION,

    /** Bluetooth is off: the screen offers to turn it on. */
    BLUETOOTH_OFF,

    /** The platform could not run the scan right now (not Bluetooth being off): try again in a few seconds. */
    SCAN_FAILED,

    /** The chosen device is not (or no longer) available. */
    DEVICE_UNAVAILABLE,

    /** The recording reached `Tunables.MONITOR_RECORDING_MAX_MS` and stopped. */
    RECORDING_LIMIT,

    /** Storing the piano failed: it is shown but forgotten when the app closes. */
    STORAGE,
}

/**
 * One log line: [text] such as "C4 ↓ 100" (empty for a [gap]), [millis] since the device was selected. A [gap] line
 * marks where the device dropped and came back.
 */
public data class LogLine(
    val text: String,
    val millis: Long,
    val gap: Boolean = false,
)
