package pianoanchor.app

import android.Manifest
import android.content.ComponentName
import android.content.pm.PackageManager
import android.media.midi.MidiDevice
import android.media.midi.MidiDeviceInfo
import android.media.midi.MidiDeviceStatus
import android.media.midi.MidiInputPort
import android.media.midi.MidiManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.WindowManager
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.koin.mp.KoinPlatform
import pianoanchor.core.model.MidiNote
import pianoanchor.core.ports.ProfileRepositoryPort
import pianoanchor.core.ports.SettingsRepositoryPort
import pianoanchor.engine.Tunables
import pianoanchor.engine.content.Passages
import pianoanchor.feature.monitor.resources.monitor_instrument_model
import pianoanchor.feature.monitor.resources.monitor_practice
import pianoanchor.feature.monitor.resources.monitor_select_device
import pianoanchor.feature.monitor.resources.monitor_status_connected
import pianoanchor.feature.practice.resources.practice_climb_again
import pianoanchor.feature.practice.resources.practice_last_key_correct
import pianoanchor.ui.shell.resources.nav_pianos
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import pianoanchor.feature.monitor.resources.Res as MonitorRes
import pianoanchor.feature.practice.resources.Res as PracticeRes
import pianoanchor.ui.shell.resources.Res as ShellRes

/** The learner the test practises as. */
private const val TEST_LEARNER = "Test"

/** How long a step may take on a cold emulator: listing the device, opening it, a screen change. */
private const val UI_TIMEOUT_MS = 20_000L
private const val NOTE_ON = 0x90
private const val NOTE_OFF = 0x80
private const val VELOCITY = 80
private const val RELEASE_VELOCITY = 0
private const val APP_READ_PORT = 0

/**
 * How long the first note of a run waits for the screen before it is played again. A note sent in the instant
 * between the app opening the port and connecting its receiver is dropped, never delivered late.
 */
private const val FIRST_NOTE_RETRY_MS = 2_000L

/** How long the test piano waits before it tries again to open the piano the MIDI service turned down. */
private const val OPEN_RETRY_MS = 500L

/**
 * The Phase 1 walking skeleton end to end, through the real Android MIDI stack, Koin wiring and SQLite: the monitor
 * finds and identifies [VirtualPianoService], practice follows C-D-E sent to its control port, and the climb banner
 * counts the clean runs. Drives the app only through its UI; the orchestrator's `clearPackageData` starts it with an
 * empty database.
 */
@RunWith(AndroidJUnit4::class)
class WalkingSkeletonEndToEndTest {
    @get:Rule(order = 0)
    val permissions: GrantPermissionRule =
        GrantPermissionRule.grant(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)

    /**
     * The app opens on the onboarding until it is finished: this test starts from Today, as after it. A fresh install
     * has no learner until onboarding's name step, and settings belong to the active learner, so make one first.
     */
    @get:Rule(order = 1)
    val onboarded: ExternalResource =
        object : ExternalResource() {
            override fun before() {
                runBlocking {
                    val profiles = KoinPlatform.getKoin().get<ProfileRepositoryPort>()
                    if (profiles.profiles.first().isEmpty()) profiles.create(TEST_LEARNER)
                    KoinPlatform.getKoin().get<SettingsRepositoryPort>().update {
                        it.copy(
                            onboarded = true,
                        )
                    }
                }
            }
        }

    @get:Rule(order = 2)
    val compose = createAndroidComposeRule<MainActivity>()

    private lateinit var piano: TestPiano

    @Before
    fun openPiano() {
        val manager = midiManager()
        // A test piano still listed belongs to an earlier test: the MIDI service drops it some time after
        // the component is disabled. Opening it would hand the app a device about to vanish.
        compose.waitUntil(UI_TIMEOUT_MS) { findTestPiano(manager) == null }
        setVirtualPianoEnabled(true)
        // The MIDI service registers the device shortly after the service is enabled.
        compose.waitUntil(UI_TIMEOUT_MS) { findTestPiano(manager) != null }
        piano = TestPiano(manager, checkNotNull(findTestPiano(manager)))
    }

    @After
    fun closePiano() {
        if (::piano.isInitialized) piano.close()
        setVirtualPianoEnabled(false)
        // Leave no test piano behind for the next test (see openPiano).
        val manager = midiManager()
        compose.waitUntil(UI_TIMEOUT_MS) { findTestPiano(manager) == null }
    }

    @Test
    fun playsCdeTwiceAndCountsRuns() {
        // Today is the start screen; the monitor is behind its Pianos entry. Wait for it: when the piano is already
        // registered, @Before returns before Today has replaced the start route.
        val pianos = text(ShellRes.string.nav_pianos)
        awaitText(pianos)
        compose.onNodeWithText(pianos).performClick()
        val select = text(MonitorRes.string.monitor_select_device, piano.name)
        compose.waitUntil(UI_TIMEOUT_MS) {
            compose.onAllNodesWithContentDescription(select).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithContentDescription(select).performClick()
        awaitText(text(MonitorRes.string.monitor_status_connected, piano.name))
        awaitText(
            text(
                MonitorRes.string.monitor_instrument_model,
                TEST_PIANO_FAMILY.toString(),
                TEST_PIANO_MODEL.toString(),
                TEST_PIANO_VERSION.joinToString("."),
            ),
        )

        playCde { compose.onNodeWithText(text(MonitorRes.string.monitor_practice)).performClick() }
        assertCleanRun(cleanInARow = 1)

        // The ladder climbs on the practice screen: the next run is already armed behind the banner, and its first
        // key (still judged correct, as the notes below check) ends the banner.
        playCde(openPractice = null)
        assertCleanRun(cleanInARow = 2)
    }

    @Test
    fun keepsTheScreenOnWhileTheAppIsOpen() {
        // The phone sits on the music rest for the whole session, so the app keeps it awake in the foreground.
        val flags = compose.activity.window.attributes.flags
        assertTrue(flags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON != 0)
    }

    /**
     * [openPractice], waits until practice reads the piano (so no note is lost), then plays C-D-E. With no
     * [openPractice] the screen is already armed for the next run: the first note is sent until it shows.
     */
    private fun playCde(openPractice: (() -> Unit)?) {
        if (openPractice != null) {
            val opens = piano.appReadOpens
            openPractice()
            compose.waitUntil(UI_TIMEOUT_MS) { piano.appReadOpens > opens }
        }
        val notes = Passages.CDE.steps.flatMap { it.pitches }
        playFirst(notes.first())
        notes.drop(1).dropLast(1).forEach { note ->
            piano.play(note)
            awaitText(correct(note))
        }
        piano.play(notes.last()) // the last note finishes the run: the climb banner follows
    }

    /** Plays [note] until the screen shows it correct: the app may connect its receiver just after opening the port. */
    private fun playFirst(note: MidiNote) {
        val shown = correct(note)
        val deadline = SystemClock.uptimeMillis() + UI_TIMEOUT_MS
        while (true) {
            piano.play(note)
            try {
                return compose.waitUntil(FIRST_NOTE_RETRY_MS) { hasText(shown) }
            } catch (timeout: ComposeTimeoutException) {
                if (SystemClock.uptimeMillis() > deadline) throw timeout
            }
        }
    }

    private fun correct(note: MidiNote) = text(PracticeRes.string.practice_last_key_correct, note.name)

    /** Waits for the "Clean · n of 3" banner a clean run leaves, which is shown over the staff. */
    private fun assertCleanRun(cleanInARow: Int) {
        val banner =
            text(PracticeRes.string.practice_climb_again, cleanInARow.toString(), Tunables.LADDER_CLEAN_RUNS.toString())
        awaitText(banner)
        compose.onNodeWithText(banner).assertIsDisplayed()
    }

    /** Waits for [text]; on timeout the failure carries the screen's semantics tree, as CI has no screenshot. */
    private fun awaitText(text: String) {
        try {
            compose.waitUntil(UI_TIMEOUT_MS) { hasText(text) }
        } catch (timeout: ComposeTimeoutException) {
            throw AssertionError("\"$text\" not shown within $UI_TIMEOUT_MS ms. On screen: ${screenTexts()}", timeout)
        }
    }

    /** Every text and content description on screen, in order, joined with " | ". */
    private fun screenTexts(): String =
        compose
            .onAllNodes(SemanticsMatcher("any node") { true }, useUnmergedTree = true)
            .fetchSemanticsNodes()
            .flatMap { node ->
                node.config.getOrElse(SemanticsProperties.Text) { emptyList() }.map { it.text } +
                    node.config.getOrElse(SemanticsProperties.ContentDescription) { emptyList() }
            }.joinToString(" | ")

    private fun hasText(text: String) = compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    private fun text(
        resource: StringResource,
        vararg args: Any,
    ): String = runBlocking { getString(resource, *args) }
}

/**
 * Enables or disables the debug app's [VirtualPianoService], which the manifest ships disabled so that a debug
 * install lists no test piano. The test runs as the app, so it may change its own component.
 */
private fun setVirtualPianoEnabled(enabled: Boolean) {
    val app = InstrumentationRegistry.getInstrumentation().targetContext
    val state =
        if (enabled) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
    app.packageManager.setComponentEnabledSetting(
        ComponentName(app, VirtualPianoService::class.java),
        state,
        PackageManager.DONT_KILL_APP,
    )
}

/**
 * The test's side of [VirtualPianoService]: plays notes into its control port and counts how often the app opens
 * the output port it reads ([appReadOpens]), from the device status the MIDI service reports.
 */
private class TestPiano(
    private val manager: MidiManager,
    private val info: MidiDeviceInfo,
) : AutoCloseable {
    private val handler = Handler(Looper.getMainLooper())
    private val readOpens = AtomicInteger()
    private var appReaders = 0
    private val statusCallback =
        object : MidiManager.DeviceCallback() {
            override fun onDeviceStatusChanged(status: MidiDeviceStatus) {
                if (status.deviceInfo.id != info.id) return
                val readers = status.getOutputPortOpenCount(APP_READ_PORT)
                if (readers > appReaders) readOpens.incrementAndGet()
                appReaders = readers
            }
        }
    private val device: MidiDevice
    private val control: MidiInputPort

    /** The name Android lists the piano under. */
    val name: String = TEST_PIANO_NAME

    /** How many times the app has opened the port it reads notes from since this was created. */
    val appReadOpens: Int get() = readOpens.get()

    init {
        @Suppress("DEPRECATION") // the executor overload needs API 33; minSdk is 31
        manager.registerDeviceCallback(statusCallback, handler)
        try {
            val opened = openDevice()
            control =
                opened.openInputPort(TEST_PIANO_CONTROL_PORT) ?: run {
                    opened.close()
                    error("Control port is busy")
                }
            device = opened
        } catch (e: IllegalStateException) {
            manager.unregisterDeviceCallback(statusCallback)
            throw e
        }
    }

    /** A key press and release of [note]. */
    fun play(note: MidiNote) {
        send(NOTE_ON, note, VELOCITY)
        send(NOTE_OFF, note, RELEASE_VELOCITY)
    }

    override fun close() {
        manager.unregisterDeviceCallback(statusCallback)
        control.close()
        device.close()
    }

    private fun send(
        status: Int,
        note: MidiNote,
        velocity: Int,
    ) {
        val message = byteArrayOf(status.toByte(), note.number.toByte(), velocity.toByte())
        control.send(message, 0, message.size)
    }

    /**
     * Opens the piano, trying again while the MIDI service turns the open down: it does so for opens that race
     * another client's (Today opens the piano for its pedal control the moment it is connected).
     */
    private fun openDevice(): MidiDevice {
        val deadline = SystemClock.uptimeMillis() + UI_TIMEOUT_MS
        while (true) {
            tryOpenDevice()?.let { return it }
            check(SystemClock.uptimeMillis() < deadline) { "The test piano could not be opened" }
            SystemClock.sleep(OPEN_RETRY_MS)
        }
    }

    private fun tryOpenDevice(): MidiDevice? {
        val opened = CountDownLatch(1)
        var result: MidiDevice? = null
        manager.openDevice(info, {
            result = it
            opened.countDown()
        }, handler)
        check(opened.await(UI_TIMEOUT_MS, TimeUnit.MILLISECONDS)) { "The test piano did not open" }
        return result
    }
}

/** The [VirtualPianoService] device once the MIDI service lists it. */
private fun midiManager(): MidiManager =
    checkNotNull(InstrumentationRegistry.getInstrumentation().context.getSystemService(MidiManager::class.java)) {
        "No MIDI service"
    }

private fun findTestPiano(manager: MidiManager): MidiDeviceInfo? {
    @Suppress("DEPRECATION") // getDevicesForTransport needs API 33; minSdk is 31
    val devices = manager.devices
    return devices.firstOrNull {
        it.type == MidiDeviceInfo.TYPE_VIRTUAL &&
            it.properties.getString(MidiDeviceInfo.PROPERTY_NAME) == TEST_PIANO_NAME
    }
}
