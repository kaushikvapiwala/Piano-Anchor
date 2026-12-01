package pianoanchor.feature.monitor

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import pianoanchor.engine.Tunables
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

/** The Pianos switch that says whether the selected piano has a sustain pedal. */
@OptIn(ExperimentalCoroutinesApi::class)
class MonitorSustainPedalTest {
    private val dispatcher = StandardTestDispatcher()
    private val clock = FakeClock(1_000_000_000)
    private val piano = FakePiano(clock)
    private val instruments = FakeInstrumentRepository()
    private val wallClock = FakeWallClock(Instant.parse("2026-11-12T10:00:00Z"))

    @BeforeTest
    fun setUp() = Dispatchers.setMain(dispatcher)

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.identified(): MonitorViewModel =
        MonitorViewModel(
            piano,
            piano,
            piano,
            PianoAutoConnect(piano, piano, FakeSettingsRepository()),
            {},
            instruments,
            FakeSettingsRepository(),
            clock,
            wallClock,
            APP_VERSION,
        ).also {
            runCurrent()
            it.select(piano.device)
            runCurrent()
            advanceTimeBy(Tunables.IDENTITY_REPLY_TIMEOUT_MS)
            runCurrent()
        }

    @Test
    fun turningTheSwitchOffStoresNo() =
        runTest(dispatcher) {
            val vm = identified()
            vm.setSustainPedal(false)
            runCurrent()

            assertEquals(false, instruments.get(piano.device.id)?.sustainPedal)
            assertEquals(
                false,
                vm.state.value.instrument
                    ?.sustainPedal,
            )
        }

    @Test
    fun turningItOnAgainStoresYes() =
        runTest(dispatcher) {
            val vm = identified()
            vm.setSustainPedal(false)
            runCurrent()
            vm.setSustainPedal(true)
            runCurrent()

            assertEquals(true, instruments.get(piano.device.id)?.sustainPedal)
            assertEquals(
                true,
                vm.state.value.instrument
                    ?.sustainPedal,
            )
        }

    @Test
    fun aStorageFailureKeepsTheStoredValue() =
        runTest(dispatcher) {
            val vm = identified()
            val before = vm.state.value.instrument
            instruments.failing = true
            vm.setSustainPedal(false)
            runCurrent()
            instruments.failing = false

            assertEquals(before, vm.state.value.instrument)
            assertEquals(true, instruments.get(piano.device.id)?.sustainPedal)
        }

    @Test
    fun withNoPianoSelectedItDoesNothing() =
        runTest(dispatcher) {
            val vm =
                MonitorViewModel(
                    piano,
                    piano,
                    piano,
                    PianoAutoConnect(piano, piano, FakeSettingsRepository()),
                    {},
                    instruments,
                    FakeSettingsRepository(),
                    clock,
                    wallClock,
                    APP_VERSION,
                )
            runCurrent()
            vm.setSustainPedal(false)
            runCurrent()

            assertNull(vm.state.value.instrument)
            assertNull(instruments.get(piano.device.id))
        }
}

private const val APP_VERSION = "0.1.0"
