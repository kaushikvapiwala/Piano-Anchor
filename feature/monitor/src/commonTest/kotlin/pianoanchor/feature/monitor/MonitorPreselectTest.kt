package pianoanchor.feature.monitor

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import pianoanchor.core.model.MidiDevice
import pianoanchor.engine.midi.AutoConnectState
import pianoanchor.engine.midi.PianoAutoConnect
import pianoanchor.testing.FakeClock
import pianoanchor.testing.FakeInstrumentRepository
import pianoanchor.testing.FakePiano
import pianoanchor.testing.FakeSettingsRepository
import pianoanchor.testing.FakeWallClock
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

/** Pianos: the ready piano is selected for the learner until they choose one themself. */
@OptIn(ExperimentalCoroutinesApi::class)
class MonitorPreselectTest {
    private val dispatcher = StandardTestDispatcher()
    private val clock = FakeClock(1_000_000_000)
    private val piano = FakePiano(clock)
    private val settings = FakeSettingsRepository()
    private val autoConnect = PianoAutoConnect(piano, piano, settings)

    @BeforeTest
    fun setUp() = Dispatchers.setMain(dispatcher)

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.monitor(): MonitorViewModel =
        MonitorViewModel(
            piano,
            piano,
            piano,
            autoConnect,
            {},
            FakeInstrumentRepository(),
            settings,
            clock,
            FakeWallClock(Instant.parse("2026-11-12T10:00:00Z")),
            "test",
        ).also { runCurrent() }

    @Test
    fun `a Ready piano is selected when none was chosen`() =
        runTest(dispatcher) {
            val vm = monitor()
            assertNull(vm.state.value.selected)

            autoConnect.start(backgroundScope)
            runCurrent()

            assertEquals(AutoConnectState.Ready(piano.device), vm.state.value.autoConnect)
            assertEquals(piano.device, vm.state.value.selected)
            assertEquals(Connection.CONNECTED, vm.state.value.connection)
            assertFalse(vm.state.value.userChose)
        }

    @Test
    fun `an explicit choice is kept when Ready arrives`() =
        runTest(dispatcher) {
            val vm = monitor()
            val chosen = MidiDevice("usb:other", "Other Piano")
            vm.select(chosen)
            runCurrent()

            autoConnect.start(backgroundScope)
            runCurrent()

            assertEquals(chosen, vm.state.value.selected)
            assertTrue(vm.state.value.userChose)
        }

    @Test
    fun `preselect leaves a device that practice holds closed alone`() =
        runTest(dispatcher) {
            val vm = monitor()
            autoConnect.start(backgroundScope)
            runCurrent()
            vm.setDeviceOpen(false)

            piano.unplug()
            runCurrent()
            piano.plugIn()
            runCurrent()

            assertEquals(Connection.NONE, vm.state.value.connection)
            assertEquals(0, piano.openReaders)
        }
}
