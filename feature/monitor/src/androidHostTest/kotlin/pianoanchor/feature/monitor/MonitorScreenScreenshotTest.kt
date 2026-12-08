package pianoanchor.feature.monitor

import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import pianoanchor.core.model.Instrument
import pianoanchor.core.model.InstrumentIdentity
import pianoanchor.core.model.MidiDevice
import pianoanchor.core.model.MidiTransport
import pianoanchor.engine.midi.AutoConnectState
import pianoanchor.ui.shell.PianoAnchorTheme
import kotlin.time.Instant

/**
 * Golden screenshots of the note monitor in light and dark. `./gradlew :feature:monitor:recordRoborazziAndroidHostTest`
 * rewrites them under `feature/monitor/screenshots/`; fastCheck verifies them.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [SDK], qualifiers = "w915dp-h412dp-land-xxhdpi")
class MonitorScreenScreenshotTest {
    private val usbPiano = MidiDevice(id = "usb-1", name = "Digital Piano (USB)")
    private val blePiano = MidiDevice(id = "ble-1", name = "FP-30X", transport = MidiTransport.BLUETOOTH)
    private val seen = Instant.fromEpochSeconds(1_794_000_000)
    private val log =
        listOf(
            LogLine("E4 ↑ 64", 1_450),
            LogLine("E4 ↓ 88", 1_210),
            LogLine("CC64 127", 1_005),
            LogLine("D4 ↑ 64", 980),
            LogLine("D4 ↓ 92", 720),
            LogLine("C4 ↑ 64", 480),
            LogLine("C4 ↓ 100", 240),
        )

    private fun capture(
        name: String,
        state: MonitorState,
    ) {
        for (dark in listOf(false, true)) {
            val theme = if (dark) "dark" else "light"
            captureRoboImage("screenshots/MonitorScreen_${name}_$theme.png") {
                PianoAnchorTheme(darkTheme = dark) { MonitorScreen(state, MonitorActions()) }
            }
        }
    }

    @Test
    fun empty() = capture("empty", MonitorState())

    @Test
    fun sleepHint() = capture("sleep_hint", MonitorState(sleepHint = true))

    @Test
    fun scanning() = capture("scanning", MonitorState(devices = listOf(usbPiano), scanning = true))

    @Test
    fun devicesAndScanResults() =
        capture(
            "devices",
            MonitorState(devices = listOf(usbPiano), scanned = listOf(blePiano), scanning = false),
        )

    @Test
    fun rememberedPianoWithForget() =
        capture(
            "forget",
            MonitorState(devices = listOf(usbPiano, blePiano), lastPiano = blePiano),
        )

    private val mystery = MidiDevice(id = "ble:BB", name = "Mystery Keys")

    @Test
    fun otherPairedCollapsed() =
        capture("other_paired_collapsed", MonitorState(devices = listOf(usbPiano), otherPaired = listOf(mystery)))

    @Test
    fun otherPairedExpanded() =
        capture(
            "other_paired_expanded",
            MonitorState(devices = listOf(usbPiano), otherPaired = listOf(mystery), otherPairedOpen = true),
        )

    @Test
    fun notMidiCard() =
        capture(
            "not_midi",
            MonitorState(
                devices = listOf(usbPiano),
                otherPaired = listOf(mystery),
                otherPairedOpen = true,
                notMidi = mystery,
            ),
        )

    @Test
    fun pairedPianosWithConnectingRow() =
        capture(
            "paired",
            MonitorState(
                devices = listOf(usbPiano),
                known = listOf(blePiano, MidiDevice(id = "ble-2", name = "CDP-S160")),
                lastPiano = blePiano,
                selected = MidiDevice(id = "ble-2", name = "CDP-S160"),
                connection = Connection.CONNECTING,
            ),
        )

    @Test
    fun cantReachHint() =
        capture(
            "cant_reach",
            MonitorState(
                known = listOf(blePiano),
                lastPiano = blePiano,
                autoConnect = AutoConnectState.Failing(blePiano, 3),
            ),
        )

    @Test
    fun choosePianoCard() =
        capture(
            "choose",
            MonitorState(
                devices = listOf(usbPiano, blePiano),
                autoConnect = AutoConnectState.Ambiguous(listOf(usbPiano, blePiano)),
                choose = listOf(usbPiano, blePiano),
            ),
        )

    @Test
    fun firstNoteCheckWaiting() =
        capture(
            "check_waiting",
            MonitorState(
                devices = listOf(usbPiano, blePiano),
                selected = blePiano,
                connection = Connection.CONNECTED,
                check = PianoCheck.Waiting(blePiano),
            ),
        )

    @Test
    fun firstNoteCheckNoNotes() =
        capture(
            "check_no_notes",
            MonitorState(
                devices = listOf(usbPiano, blePiano),
                selected = blePiano,
                connection = Connection.CONNECTED,
                check = PianoCheck.NoNotes(blePiano),
            ),
        )

    @Test
    fun scanFailed() = capture("scan_failed", MonitorState(error = MonitorError.SCAN_FAILED))

    @Test
    fun connectedWithLog() =
        capture(
            "connected",
            MonitorState(
                devices = listOf(usbPiano, blePiano),
                selected = blePiano,
                connection = Connection.CONNECTED,
                instrument =
                    Instrument(
                        deviceId = blePiano.id,
                        name = blePiano.name,
                        identity =
                            InstrumentIdentity(
                                listOf(0x41),
                                family = 0x19,
                                model = 2,
                                version = listOf(1, 0, 3, 0),
                            ),
                        firstSeen = seen,
                        lastSeen = seen,
                    ),
                log = log,
                recording = true,
                recordedCount = 7,
            ),
        )

    @Test
    fun reconnecting() =
        capture(
            "reconnecting",
            MonitorState(
                devices = listOf(usbPiano),
                selected = blePiano,
                connection = Connection.RECONNECTING,
                log = listOf(LogLine("", 3_000, gap = true)) + log,
                recordedCount = 7,
            ),
        )

    @Test
    fun permissionError() =
        capture(
            "permission_error",
            MonitorState(devices = listOf(usbPiano), error = MonitorError.BLUETOOTH_PERMISSION),
        )

    @Test
    fun storageError() =
        capture(
            "storage_error",
            MonitorState(
                devices = listOf(usbPiano),
                selected = usbPiano,
                connection = Connection.CONNECTED,
                error = MonitorError.STORAGE,
                instrument = Instrument(usbPiano.id, usbPiano.name, identity = null, firstSeen = seen, lastSeen = seen),
            ),
        )
}

/** Android API level the screenshots render with (the newest Robolectric supports). */
private const val SDK = 36
