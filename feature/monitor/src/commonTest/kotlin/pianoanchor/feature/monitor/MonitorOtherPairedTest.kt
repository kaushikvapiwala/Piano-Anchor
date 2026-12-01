package pianoanchor.feature.monitor

import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import pianoanchor.core.model.BluetoothUnavailableException.Reason
import pianoanchor.core.model.MidiDevice
import pianoanchor.core.model.MidiTransport
import pianoanchor.core.ports.MidiDiscoveryPort
import pianoanchor.engine.Tunables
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
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

/** Pianos: persistent Forget, explicit Connect and "Try as piano" on devices the platform has no MIDI service for. */
@OptIn(ExperimentalCoroutinesApi::class)
class MonitorOtherPairedTest {
    private val dispatcher = StandardTestDispatcher()
    private val clock = FakeClock(1_000_000_000)
    private val piano = FakePiano(clock)
    private val settings = FakeSettingsRepository()
    private val autoConnect = PianoAutoConnect(piano, piano, settings)
    private val ble = MidiDevice("ble:AA:BB:CC:DD:EE:01", "FP-30X", MidiTransport.BLUETOOTH)
    private val other = MidiDevice("ble:AA:BB:CC:DD:EE:02", "Mystery", MidiTransport.BLUETOOTH)

    @BeforeTest
    fun setUp() = Dispatchers.setMain(dispatcher)

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.monitor(discovery: MidiDiscoveryPort = piano): MonitorViewModel =
        MonitorViewModel(
            piano,
            piano,
            discovery,
            autoConnect,
            { autoConnect.forget(it, backgroundScope) },
            FakeInstrumentRepository(),
            settings,
            clock,
            FakeWallClock(Instant.parse("2026-11-12T10:00:00Z")),
            "test",
        ).also { runCurrent() }

    @Test
    fun `forget persists the exclusion`() =
        runTest(dispatcher) {
            piano.bonded = listOf(ble)
            settings.update { it.copy(lastPiano = ble) }
            val vm = monitor()
            vm.forget()
            runCurrent()

            assertEquals(setOf(ble.id), settings.settings.first().forgottenPianos)
            assertNull(settings.settings.first().lastPiano)
            assertEquals(listOf(ble), vm.state.value.paired) // stays under "Paired with this phone"
            vm.cancelCheck()
        }

    @Test
    fun `connect of a forgotten piano clears it and starts the first-note check`() =
        runTest(dispatcher) {
            piano.bonded = listOf(ble)
            settings.update { it.copy(forgottenPianos = setOf(ble.id)) }
            val vm = monitor()
            vm.connect(ble)
            runCurrent()

            assertEquals(emptySet(), settings.settings.first().forgottenPianos)
            assertEquals(PianoCheck.Waiting(ble), vm.state.value.check)
            assertEquals(ble, vm.state.value.selected)
            vm.cancelCheck()
        }

    @Test
    fun `try as piano success lists it and starts the check`() =
        runTest(dispatcher) {
            piano.otherPaired = listOf(other)
            piano.advertised = listOf(other)
            val vm = monitor()
            assertEquals(listOf(other), vm.state.value.otherPaired)

            vm.tryAsPiano(other)
            runCurrent()

            assertTrue(other in vm.state.value.devices)
            assertEquals(PianoCheck.Waiting(other), vm.state.value.check)
            assertEquals(emptyList(), vm.state.value.otherPaired)
            assertNull(vm.state.value.notMidi)
            vm.cancelCheck()
        }

    @Test
    fun `try as piano failure shows the not-a-MIDI-piano card and keeps the row`() =
        runTest(dispatcher) {
            piano.otherPaired = listOf(other)
            val vm = monitor()
            vm.tryAsPiano(other)
            runCurrent()

            assertEquals(other, vm.state.value.notMidi)
            assertNull(vm.state.value.error)
            assertNull(vm.state.value.selected)
            assertEquals(listOf(other), vm.state.value.otherPaired)

            val calls = piano.connectCalls.size
            advanceTimeBy(Tunables.AUTO_CONNECT_RETRY_MAX_MS * 2) // no background reconnect loop
            assertEquals(calls, piano.connectCalls.size)

            vm.dismissError()
            assertNull(vm.state.value.notMidi)
        }

    @Test
    fun `try as piano with Bluetooth off keeps the Bluetooth card`() =
        runTest(dispatcher) {
            piano.otherPaired = listOf(other)
            val vm = monitor()
            piano.bluetoothProblem = Reason.BLUETOOTH_OFF
            vm.tryAsPiano(other)
            runCurrent()

            assertEquals(MonitorError.BLUETOOTH_OFF, vm.state.value.error)
            assertNull(vm.state.value.notMidi)
        }

    @Test
    fun `a plain connect that fails keeps the unavailable card`() =
        runTest(dispatcher) {
            val vm = monitor()
            vm.connect(other)
            runCurrent()

            assertEquals(MonitorError.DEVICE_UNAVAILABLE, vm.state.value.error)
            assertNull(vm.state.value.notMidi)
        }

    @Test
    fun `other paired list excludes known`() =
        runTest(dispatcher) {
            piano.bonded = listOf(ble)
            val vm =
                monitor(
                    object : MidiDiscoveryPort by piano {
                        override suspend fun otherPaired() = listOf(ble, other)
                    },
                )
            assertEquals(listOf(other), vm.state.value.otherPaired)
        }

    @Test
    fun `the group is closed at first and toggles`() =
        runTest(dispatcher) {
            val vm = monitor()
            assertEquals(false, vm.state.value.otherPairedOpen)
            vm.toggleOtherPaired()
            assertEquals(true, vm.state.value.otherPairedOpen)
            vm.toggleOtherPaired()
            assertEquals(false, vm.state.value.otherPairedOpen)
        }

    @Test
    fun `a scan refreshes the group`() =
        runTest(dispatcher) {
            val vm = monitor()
            piano.otherPaired = listOf(other)
            vm.scanBluetooth()
            runCurrent()
            advanceTimeBy(Tunables.BLE_SCAN_TIMEOUT_MS + 1)
            assertEquals(listOf(other), vm.state.value.otherPaired)
        }

    @Test
    fun `opening the group refreshes it`() =
        runTest(dispatcher) {
            val vm = monitor()
            piano.otherPaired = listOf(other)
            vm.toggleOtherPaired()
            runCurrent()
            assertEquals(listOf(other), vm.state.value.otherPaired)
        }

    @Test
    fun `the auto-connect loop outlives the ViewModel after a forget`() =
        runTest(dispatcher) {
            piano.unplug()
            piano.bonded = listOf(ble)
            settings.update { it.copy(lastPiano = ble) }
            val vm = monitor()
            vm.forget()
            runCurrent()
            vm.viewModelScope.cancel() // the screen is gone, as when the ViewModel is cleared

            piano.plugIn()
            runCurrent()

            assertEquals(AutoConnectState.Ready(piano.device), autoConnect.state.value)
        }
}
