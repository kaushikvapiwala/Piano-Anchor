package pianoanchor.feature.monitor

import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CompletableDeferred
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
import kotlin.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class MonitorPairedPianosTest {
    private val dispatcher = StandardTestDispatcher()
    private val clock = FakeClock(1_000_000_000)
    private val piano = FakePiano(clock)
    private val settings = FakeSettingsRepository()
    private val autoConnect = PianoAutoConnect(piano, piano, settings)
    private val paired = MidiDevice("ble:AA:BB:CC:DD:EE:02", "Paired Piano", MidiTransport.BLUETOOTH)
    private val remembered = MidiDevice("ble:AA:BB:CC:DD:EE:01", "Old Piano", MidiTransport.BLUETOOTH)

    @BeforeTest
    fun setUp() = Dispatchers.setMain(dispatcher)

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.monitor(discovery: MidiDiscoveryPort = piano): MonitorViewModel =
        MonitorViewModel(
            piano,
            piano,
            discovery,
            if (discovery === piano) autoConnect else PianoAutoConnect(discovery, piano, settings),
            FakeInstrumentRepository(),
            settings,
            clock,
            FakeWallClock(Instant.parse("2026-11-12T10:00:00Z")),
            "test",
        ).also { runCurrent() }

    @Test
    fun knownPianosAreOfferedWithoutAScan() =
        runTest(dispatcher) {
            piano.bonded = listOf(paired)
            assertEquals(listOf(paired), monitor().state.value.paired)
        }

    @Test
    fun theRememberedPianoIsOfferedEvenWhenNothingElseKnowsIt() =
        runTest(dispatcher) {
            settings.update { it.copy(lastPiano = remembered) }
            assertEquals(listOf(remembered), monitor().state.value.paired)
        }

    @Test
    fun aListedPianoIsNotOfferedAsPaired() =
        runTest(dispatcher) {
            piano.bonded = listOf(paired)
            val vm = monitor()
            vm.connect(paired)
            runCurrent()
            assertEquals(emptyList(), vm.state.value.paired)
        }

    @Test
    fun theRowShowsConnectingWhileTheConnectRuns() =
        runTest(dispatcher) {
            piano.bonded = listOf(paired)
            val gate = CompletableDeferred<Unit>()
            val vm =
                monitor(
                    object : MidiDiscoveryPort by piano {
                        override suspend fun connect(device: MidiDevice) {
                            gate.await()
                            piano.connect(device)
                        }
                    },
                )
            vm.connect(paired)
            runCurrent()
            assertEquals(Connection.CONNECTING, vm.state.value.connection)
            assertEquals(paired, vm.state.value.selected)

            gate.complete(Unit)
            runCurrent()

            assertEquals(Connection.CONNECTED, vm.state.value.connection)
        }

    @Test
    fun aFailedConnectLeavesNothingSelectedAndExplainsIt() =
        runTest(dispatcher) {
            val vm = monitor()
            vm.connect(remembered)
            runCurrent()
            assertEquals(Connection.NONE, vm.state.value.connection)
            assertNull(vm.state.value.selected)
            assertEquals(MonitorError.DEVICE_UNAVAILABLE, vm.state.value.error)
        }

    @Test
    fun aFailedConnectKeepsTheSessionOfAnotherSelectedPiano() =
        runTest(dispatcher) {
            val vm = monitor()
            vm.select(piano.device)
            runCurrent()
            vm.connect(remembered)
            runCurrent()
            assertEquals(Connection.CONNECTED, vm.state.value.connection)
            assertEquals(piano.device, vm.state.value.selected)
        }

    @Test
    fun forgettingAnUnlistedRememberedPianoClearsIt() =
        runTest(dispatcher) {
            settings.update { it.copy(lastPiano = remembered) }
            val vm = monitor()
            vm.forget()
            runCurrent()
            assertNull(settings.settings.first().lastPiano)
            assertEquals(emptyList(), vm.state.value.paired)
            vm.viewModelScope.cancel() // stops the loop `forget` restarts
        }

    @Test
    fun forgettingStopsTheAutoConnectLoopSoItDoesNotGrabThePianoAgain() =
        runTest(dispatcher) {
            piano.unplug()
            settings.update { it.copy(lastPiano = remembered) }
            val vm = monitor()
            autoConnect.start(backgroundScope)
            runCurrent()
            val calls = piano.connectCalls.size
            vm.forget()
            runCurrent()
            advanceTimeBy(Tunables.AUTO_CONNECT_RETRY_MAX_MS * 2)
            assertEquals(calls, piano.connectCalls.size)
            vm.viewModelScope.cancel() // stops the loop `forget` restarts
        }

    @Test
    fun repeatedFailuresShowTheStalePairingState() =
        runTest(dispatcher) {
            piano.unplug()
            settings.update { it.copy(lastPiano = remembered) }
            val vm = monitor()
            autoConnect.start(backgroundScope)
            advanceTimeBy(Tunables.AUTO_CONNECT_RETRY_INITIAL_MS * Tunables.AUTO_CONNECT_HINT_ATTEMPTS)
            runCurrent()
            assertEquals(
                AutoConnectState.Failing(remembered, Tunables.AUTO_CONNECT_HINT_ATTEMPTS),
                vm.state.value.autoConnect,
            )
        }

    @Test
    fun aScanThePlatformCouldNotRunIsNotReportedAsBluetoothOff() =
        runTest(dispatcher) {
            piano.bluetoothProblem = Reason.SCAN_FAILED
            val vm = monitor()
            vm.scanBluetooth()
            runCurrent()
            assertEquals(MonitorError.SCAN_FAILED, vm.state.value.error)
        }

    @Test
    fun theSettingsAreNotRequiredToListKnownPianos() =
        runTest(dispatcher) {
            settings.failing = true
            piano.bonded = listOf(paired)
            assertEquals(listOf(paired), monitor().state.value.paired)
        }
}
