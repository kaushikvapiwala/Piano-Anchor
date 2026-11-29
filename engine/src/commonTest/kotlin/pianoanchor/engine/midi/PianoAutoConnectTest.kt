package pianoanchor.engine.midi

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import pianoanchor.core.model.BluetoothUnavailableException.Reason
import pianoanchor.core.model.MidiDevice
import pianoanchor.core.model.MidiTransport
import pianoanchor.engine.Tunables
import pianoanchor.testing.FakePiano
import pianoanchor.testing.FakeSettingsRepository
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class PianoAutoConnectTest {
    private val last = MidiDevice("ble:AA:BB:CC:DD:EE:01", "Last Piano", MidiTransport.BLUETOOTH)
    private val bonded = MidiDevice("ble:AA:BB:CC:DD:EE:02", "Bonded Piano", MidiTransport.BLUETOOTH)
    private val otherBonded = MidiDevice("ble:AA:BB:CC:DD:EE:03", "Other Piano", MidiTransport.BLUETOOTH)
    private val piano = FakePiano()
    private val settings = FakeSettingsRepository()
    private val autoConnect = PianoAutoConnect(piano, piano, settings)

    /** No wired piano listed, as when the learner arrives with only a Bluetooth piano. */
    private fun unplugged() = piano.unplug()

    private suspend fun listed() = piano.inputDevices.first()

    private fun TestScope.advance(millis: Long) {
        advanceTimeBy(millis)
        runCurrent()
    }

    private fun TestScope.started(): PianoAutoConnect {
        autoConnect.start(backgroundScope)
        runCurrent()
        return autoConnect
    }

    @Test
    fun `listed piano gives Connected without connecting`() =
        runTest {
            started()
            assertEquals(AutoConnectState.Connected(piano.device), autoConnect.state.value)
            assertTrue(piano.connectCalls.isEmpty())
        }

    @Test
    fun `last piano first, then known`() =
        runTest {
            unplugged()
            settings.update { it.copy(lastPiano = last) }
            piano.bonded = listOf(bonded, otherBonded) // the last piano is not openable: the round moves on
            started()
            assertEquals(listOf(last, bonded), piano.connectCalls)
            assertEquals(AutoConnectState.Connected(bonded), autoConnect.state.value)
        }

    @Test
    fun `round fails so it retries with backoff`() =
        runTest {
            unplugged()
            settings.update { it.copy(lastPiano = last) }
            started()
            assertEquals(1, piano.connectCalls.size)
            advance(Tunables.AUTO_CONNECT_RETRY_INITIAL_MS - 1)
            assertEquals(1, piano.connectCalls.size)
            advance(1)
            assertEquals(2, piano.connectCalls.size)
            advance(2 * Tunables.AUTO_CONNECT_RETRY_INITIAL_MS)
            assertEquals(3, piano.connectCalls.size)
            // The wait doubles up to the cap, then stays there.
            advance(Tunables.AUTO_CONNECT_RETRY_MAX_MS * 10)
            val calls = piano.connectCalls.size
            advance(Tunables.AUTO_CONNECT_RETRY_MAX_MS)
            assertEquals(calls + 1, piano.connectCalls.size)
        }

    @Test
    fun `a piano that appears while waiting ends the loop as Connected`() =
        runTest {
            unplugged()
            settings.update { it.copy(lastPiano = last) }
            started()
            piano.plugIn()
            runCurrent()
            assertEquals(AutoConnectState.Connected(piano.device), autoConnect.state.value)
            advance(Tunables.AUTO_CONNECT_RETRY_MAX_MS * 2)
            assertEquals(1, piano.connectCalls.size)
        }

    @Test
    fun `Bluetooth off so it waits and counts no attempt`() =
        runTest {
            unplugged()
            settings.update { it.copy(lastPiano = last) }
            piano.bluetoothProblem = Reason.BLUETOOTH_OFF
            started()
            advance(Tunables.AUTO_CONNECT_RETRY_MAX_MS * 20)
            assertTrue(piano.connectCalls.isEmpty())
            assertEquals(AutoConnectState.Idle, autoConnect.state.value)
            piano.bluetoothProblem = null
            piano.advertised = listOf(last)
            advance(Tunables.AUTO_CONNECT_RETRY_MAX_MS)
            assertEquals(AutoConnectState.Connected(last), autoConnect.state.value)
        }

    @Test
    fun `Bluetooth that turns off during a connect waits without counting`() =
        runTest {
            unplugged()
            settings.update { it.copy(lastPiano = last) }
            piano.advertised = listOf(last)
            piano.connectProblem = Reason.SCAN_FAILED
            started()
            repeat(Tunables.AUTO_CONNECT_HINT_ATTEMPTS + 1) { advance(Tunables.AUTO_CONNECT_RETRY_MAX_MS) }
            assertTrue(autoConnect.state.value !is AutoConnectState.Failing)
        }

    @Test
    fun `three failures give Failing`() =
        runTest {
            unplugged()
            settings.update { it.copy(lastPiano = last) }
            started()
            assertEquals(AutoConnectState.Idle, autoConnect.state.value)
            advance(Tunables.AUTO_CONNECT_RETRY_INITIAL_MS * 3)
            assertEquals(
                AutoConnectState.Failing(last, Tunables.AUTO_CONNECT_HINT_ATTEMPTS),
                autoConnect.state.value,
            )
            advance(Tunables.AUTO_CONNECT_RETRY_INITIAL_MS * 4)
            assertEquals(AutoConnectState.Failing(last, 4), autoConnect.state.value)
        }

    @Test
    fun `missing permission gives NeedsPermission with no connect attempts`() =
        runTest {
            unplugged()
            settings.update { it.copy(lastPiano = last) }
            piano.bonded = listOf(bonded)
            piano.bluetoothProblem = Reason.PERMISSION_DENIED
            started()
            advance(Tunables.AUTO_CONNECT_RETRY_MAX_MS)
            assertEquals(AutoConnectState.NeedsPermission, autoConnect.state.value)
            assertTrue(piano.connectCalls.isEmpty())
            piano.bluetoothProblem = null
            started() // the permission was granted: the host starts it again
            assertEquals(AutoConnectState.Connected(bonded), autoConnect.state.value)
        }

    @Test
    fun `a connect refused for permission mid round gives NeedsPermission`() =
        runTest {
            unplugged()
            settings.update { it.copy(lastPiano = last) }
            piano.connectProblem = Reason.PERMISSION_DENIED
            started()
            assertEquals(AutoConnectState.NeedsPermission, autoConnect.state.value)
        }

    @Test
    fun `stop disconnects only Bluetooth pianos it connected`() =
        runTest {
            unplugged()
            piano.bonded = listOf(bonded)
            started()
            assertEquals(listOf(bonded), listed())
            piano.plugIn() // a wired piano is listed too and must stay
            autoConnect.stop()
            assertEquals(listOf(piano.device), listed())
            assertEquals(AutoConnectState.Idle, autoConnect.state.value)
        }

    @Test
    fun `stop also lets go of a Bluetooth piano another screen connected`() =
        runTest {
            unplugged()
            piano.advertised = listOf(bonded)
            piano.connect(bonded)
            autoConnect.stop()
            assertTrue(listed().isEmpty())
        }

    @Test
    fun `stop ends the loop and start begins a new one`() =
        runTest {
            unplugged()
            settings.update { it.copy(lastPiano = last) }
            started()
            autoConnect.stop()
            advance(Tunables.AUTO_CONNECT_RETRY_MAX_MS * 2)
            assertEquals(1, piano.connectCalls.size)
            started()
            assertEquals(2, piano.connectCalls.size)
        }

    @Test
    fun `piano unlisted after Connected tries again`() =
        runTest {
            unplugged()
            piano.bonded = listOf(bonded)
            started()
            assertEquals(AutoConnectState.Connected(bonded), autoConnect.state.value)
            assertEquals(1, piano.connectCalls.size)

            piano.disconnect(bonded) // the link is gone and nothing lists a piano any more
            runCurrent()

            assertEquals(2, piano.connectCalls.size)
            assertEquals(AutoConnectState.Connected(bonded), autoConnect.state.value)
        }

    @Test
    fun `start twice is one loop`() =
        runTest {
            unplugged()
            settings.update { it.copy(lastPiano = last) }
            started()
            started()
            assertEquals(1, piano.connectCalls.size)
        }

    @Test
    fun `success stores lastPiano`() =
        runTest {
            unplugged()
            piano.bonded = listOf(bonded)
            started()
            assertEquals(bonded, settings.settings.first().lastPiano)
        }

    @Test
    fun `an unreadable settings store still lets known pianos connect`() =
        runTest {
            unplugged()
            piano.bonded = listOf(bonded)
            settings.failing = true
            started()
            assertEquals(AutoConnectState.Connected(bonded), autoConnect.state.value)
        }

    @Test
    fun `a wired last piano is not tried`() =
        runTest {
            unplugged()
            settings.update { it.copy(lastPiano = MidiDevice("usb:A/B/C", "Wired", MidiTransport.USB)) }
            started()
            assertTrue(piano.connectCalls.isEmpty())
        }
}
