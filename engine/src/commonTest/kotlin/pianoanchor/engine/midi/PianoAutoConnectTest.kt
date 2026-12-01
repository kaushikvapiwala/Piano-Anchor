package pianoanchor.engine.midi

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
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
    fun `listed piano gives Ready without connecting`() =
        runTest {
            started()
            assertEquals(AutoConnectState.Ready(piano.device), autoConnect.state.value)
            assertTrue(piano.connectCalls.isEmpty())
        }

    @Test
    fun `a remembered Bluetooth piano is the only one tried`() =
        runTest {
            unplugged()
            settings.update { it.copy(lastPiano = last) }
            piano.bonded = listOf(bonded, otherBonded)
            started()
            assertEquals(listOf(last), piano.connectCalls)
            assertEquals(AutoConnectState.Idle, autoConnect.state.value)
            advance(Tunables.AUTO_CONNECT_RETRY_INITIAL_MS * 3)
            assertEquals(AutoConnectState.Failing(last, Tunables.AUTO_CONNECT_HINT_ATTEMPTS), autoConnect.state.value)
            assertEquals(listOf(last, last, last), piano.connectCalls)
        }

    @Test
    fun `nothing remembered tries known pianos`() =
        runTest {
            unplugged()
            piano.bonded = listOf(bonded, otherBonded)
            started()
            assertEquals(listOf(bonded), piano.connectCalls)
            assertEquals(AutoConnectState.Ready(bonded), autoConnect.state.value)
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
    fun `a piano that appears while waiting ends the loop as Ready`() =
        runTest {
            unplugged()
            started()
            piano.plugIn()
            runCurrent()
            assertEquals(AutoConnectState.Ready(piano.device), autoConnect.state.value)
            advance(Tunables.AUTO_CONNECT_RETRY_MAX_MS * 2)
            assertTrue(piano.connectCalls.isEmpty())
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
            assertEquals(AutoConnectState.BluetoothOff, autoConnect.state.value)
            piano.bluetoothProblem = null
            piano.advertised = listOf(last)
            advance(Tunables.AUTO_CONNECT_RETRY_MAX_MS)
            assertEquals(AutoConnectState.Ready(last), autoConnect.state.value)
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
            piano.advertised = listOf(last)
            started() // the permission was granted: the host starts it again
            assertEquals(AutoConnectState.Ready(last), autoConnect.state.value)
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
    fun `piano unlisted after Ready tries again`() =
        runTest {
            unplugged()
            piano.bonded = listOf(bonded)
            started()
            assertEquals(AutoConnectState.Ready(bonded), autoConnect.state.value)
            assertEquals(1, piano.connectCalls.size)

            piano.disconnect(bonded) // the link is gone and nothing lists a piano any more
            runCurrent()

            assertEquals(2, piano.connectCalls.size)
            assertEquals(AutoConnectState.Ready(bonded), autoConnect.state.value)
        }

    @Test
    fun `a loop whose scope was cancelled is started again`() =
        runTest {
            val lifetime = Job()
            autoConnect.start(CoroutineScope(coroutineContext + lifetime))
            runCurrent()
            assertEquals(AutoConnectState.Ready(piano.device), autoConnect.state.value)
            lifetime.cancel()
            unplugged()

            autoConnect.start(backgroundScope)
            runCurrent()

            assertEquals(AutoConnectState.Idle, autoConnect.state.value)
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
            assertEquals(AutoConnectState.Ready(bonded), autoConnect.state.value)
        }

    @Test
    fun `a wired last piano is not tried`() =
        runTest {
            unplugged()
            settings.update { it.copy(lastPiano = MidiDevice("usb:A/B/C", "Wired", MidiTransport.USB)) }
            started()
            assertTrue(piano.connectCalls.isEmpty())
        }

    @Test
    fun `the only listed piano is Ready and not remembered`() =
        runTest {
            started()
            assertEquals(AutoConnectState.Ready(piano.device), autoConnect.state.value)
            assertEquals(null, settings.settings.first().lastPiano)
        }

    @Test
    fun `the remembered piano wins over another listed one`() =
        runTest {
            settings.update { it.copy(lastPiano = bonded) }
            piano.bonded = listOf(bonded)
            started()
            assertEquals(listOf(bonded), piano.connectCalls)
            assertEquals(AutoConnectState.Ready(bonded), autoConnect.state.value)
        }

    @Test
    fun `the selected piano dropping while another stays listed is not replaced`() =
        runTest {
            settings.update { it.copy(lastPiano = bonded) }
            piano.bonded = listOf(bonded)
            started()
            piano.bonded = emptyList() // it can't be reopened while dropped
            piano.drop(bonded, backgroundScope)
            runCurrent()
            assertEquals(AutoConnectState.Unavailable(bonded, piano.device), autoConnect.state.value)
            advance(Tunables.BLE_RECONNECT_INITIAL_MS)
            assertEquals(AutoConnectState.Ready(bonded), autoConnect.state.value)
        }

    @Test
    fun `two listed pianos and none remembered is Ambiguous`() =
        runTest {
            piano.bonded = listOf(bonded)
            piano.connect(bonded) // another screen connected it: USB and BLE both listed
            started()
            assertEquals(AutoConnectState.Ambiguous(listOf(piano.device, bonded)), autoConnect.state.value)
            assertEquals(listOf(bonded), piano.connectCalls)
        }

    @Test
    fun `use selects a listed piano and remembers it`() =
        runTest {
            piano.bonded = listOf(bonded)
            piano.connect(bonded)
            started()
            autoConnect.use(bonded)
            runCurrent()
            assertEquals(AutoConnectState.Ready(bonded), autoConnect.state.value)
            assertEquals(bonded, settings.settings.first().lastPiano)
        }

    @Test
    fun `a remembered USB piano that is unplugged is Unavailable and nothing is connected`() =
        runTest {
            settings.update { it.copy(lastPiano = piano.device) }
            unplugged()
            piano.bonded = listOf(bonded)
            started()
            assertEquals(AutoConnectState.Unavailable(piano.device, null), autoConnect.state.value)
            assertTrue(piano.connectCalls.isEmpty())
            piano.plugIn()
            runCurrent()
            assertEquals(AutoConnectState.Ready(piano.device), autoConnect.state.value)
        }

    @Test
    fun `an invalid remembered piano never becomes Ready`() =
        runTest {
            unplugged()
            settings.update { it.copy(lastPiano = last) } // stale: not bonded, not advertised
            started()
            advance(Tunables.AUTO_CONNECT_RETRY_MAX_MS)
            assertTrue(autoConnect.state.value.ready == null)
        }

    @Test
    fun `ready extension returns the Ready device and null otherwise`() {
        assertEquals(piano.device, AutoConnectState.Ready(piano.device).ready)
        assertEquals(null, AutoConnectState.Idle.ready)
    }

    @Test
    fun `use leaves selection unchanged when settings store fails`() =
        runTest {
            piano.bonded = listOf(bonded)
            piano.connect(bonded)
            started()
            settings.failing = true
            autoConnect.use(bonded)
            runCurrent()
            settings.failing = false
            assertEquals(null, settings.settings.first().lastPiano)
        }

    @Test
    fun `scan failure while an alternative is listed keeps Unavailable`() =
        runTest {
            settings.update { it.copy(lastPiano = last) }
            piano.bluetoothProblem = Reason.SCAN_FAILED
            started()
            assertEquals(AutoConnectState.Unavailable(last, piano.device), autoConnect.state.value)
        }

    @Test
    fun `a connect that finishes after another piano was selected does not overwrite lastPiano`() =
        runTest {
            unplugged()
            piano.bonded = listOf(bonded)
            val racing =
                object : pianoanchor.core.ports.MidiDiscoveryPort by piano {
                    override suspend fun connect(device: MidiDevice) {
                        settings.update { it.copy(lastPiano = last) }
                        piano.connect(device)
                    }
                }
            val connect = PianoAutoConnect(racing, piano, settings)
            connect.start(backgroundScope)
            runCurrent()

            assertEquals(last, settings.settings.first().lastPiano)
        }

    @Test
    fun `a forgotten piano is never tried`() =
        runTest {
            unplugged()
            settings.update { it.copy(forgottenPianos = setOf(bonded.id)) }
            piano.bonded = listOf(bonded, otherBonded)
            started()
            assertEquals(listOf(otherBonded), piano.connectCalls)
        }

    @Test
    fun `a forgotten last piano is skipped while absent and ready when already listed`() =
        runTest {
            unplugged()
            settings.update { it.copy(lastPiano = bonded, forgottenPianos = setOf(bonded.id)) }
            piano.bonded = listOf(bonded)
            started()
            assertEquals(AutoConnectState.Idle, autoConnect.state.value)
            assertTrue(piano.connectCalls.isEmpty())

            piano.connect(bonded)
            runCurrent()
            assertEquals(AutoConnectState.Ready(bonded), autoConnect.state.value)
        }

    @Test
    fun `a forgotten input listed outside auto connect is skipped until selected`() =
        runTest {
            unplugged()
            settings.update { it.copy(forgottenPianos = setOf(bonded.id)) }
            piano.bonded = listOf(bonded, otherBonded)
            piano.connect(bonded)
            started()
            assertEquals(listOf(bonded, otherBonded), piano.connectCalls)
            assertEquals(AutoConnectState.Ready(otherBonded), autoConnect.state.value)
        }

    @Test
    fun `forget disconnects even if there was no saved piano`() =
        runTest {
            unplugged()
            piano.bonded = listOf(bonded)
            piano.connect(bonded)
            started()
            autoConnect.forget(bonded, backgroundScope)
            runCurrent()

            assertTrue(listed().isEmpty())
            assertEquals(null, settings.settings.first().lastPiano)
            assertEquals(setOf(bonded.id), settings.settings.first().forgottenPianos)
        }

    @Test
    fun `forget disconnects even when the settings write fails`() =
        runTest {
            piano.bonded = listOf(bonded)
            piano.connect(bonded)
            started()
            settings.failing = true
            autoConnect.forget(bonded, backgroundScope)
            runCurrent()

            assertEquals(listOf(piano.device), listed())
            settings.failing = false
            assertTrue(
                settings.settings
                    .first()
                    .forgottenPianos
                    .isEmpty(),
            )
        }

    @Test
    fun `forget leaves a different selected piano connected`() =
        runTest {
            piano.bonded = listOf(bonded)
            piano.connect(bonded)
            settings.update { it.copy(lastPiano = piano.device) }
            started()
            autoConnect.forget(bonded, backgroundScope)
            runCurrent()

            assertEquals(listOf(piano.device), listed())
            assertEquals(piano.device, settings.settings.first().lastPiano)
            assertEquals(AutoConnectState.Ready(piano.device), autoConnect.state.value)
        }

    @Test
    fun `an automatic connect that finishes after exclusion does not remember the piano`() =
        runTest {
            unplugged()
            piano.bonded = listOf(bonded)
            val racing =
                object : pianoanchor.core.ports.MidiDiscoveryPort by piano {
                    override suspend fun connect(device: MidiDevice) {
                        settings.update { it.copy(forgottenPianos = setOf(device.id)) }
                        piano.connect(device)
                    }
                }
            val connect = PianoAutoConnect(racing, piano, settings)
            connect.start(backgroundScope)
            runCurrent()

            assertEquals(null, settings.settings.first().lastPiano)
            assertEquals(AutoConnectState.Idle, connect.state.value)
        }

    @Test
    fun `forget disconnects, clears the last piano and keeps the exclusion`() =
        runTest {
            unplugged()
            settings.update { it.copy(lastPiano = bonded) }
            piano.bonded = listOf(bonded)
            started()
            autoConnect.forget(bonded, backgroundScope)
            runCurrent()
            val stored = settings.settings.first()
            assertEquals(null, stored.lastPiano)
            assertEquals(setOf(bonded.id), stored.forgottenPianos)
            assertTrue(listed().none { it.id == bonded.id })
            advance(Tunables.AUTO_CONNECT_RETRY_MAX_MS)
            assertEquals(1, piano.connectCalls.size)
        }

    @Test
    fun `forget survives leaving and coming back`() =
        runTest {
            unplugged()
            settings.update { it.copy(lastPiano = bonded) }
            piano.bonded = listOf(bonded)
            started()
            autoConnect.forget(bonded, backgroundScope)
            autoConnect.stop()
            autoConnect.start(backgroundScope)
            runCurrent()
            assertEquals(1, piano.connectCalls.size)
        }

    @Test
    fun `an explicit connection owns its device while automatic discovery is completing`() =
        runTest {
            unplugged()
            piano.bonded = listOf(bonded)
            val allowConnect = CompletableDeferred<Unit>()
            lateinit var connect: PianoAutoConnect
            var manualStarted = false
            val racing =
                object : pianoanchor.core.ports.MidiDiscoveryPort by piano {
                    override suspend fun known(): List<MidiDevice> {
                        val devices = piano.known()
                        if (!manualStarted) {
                            manualStarted = true
                            backgroundScope.launch(start = CoroutineStart.UNDISPATCHED) {
                                connect.connectChosen(bonded)
                            }
                        }
                        return devices
                    }

                    override suspend fun connect(device: MidiDevice) {
                        allowConnect.await()
                        piano.connect(device)
                    }
                }
            connect = PianoAutoConnect(racing, piano, settings)
            connect.start(backgroundScope)
            runCurrent()
            assertEquals(AutoConnectState.Idle, connect.state.value)

            allowConnect.complete(Unit)
            runCurrent()
            assertEquals(listOf(bonded), piano.connectCalls)
            assertEquals(null, settings.settings.first().lastPiano)
            assertEquals(AutoConnectState.Ready(bonded), connect.state.value)
        }

    @Test
    fun `an explicit connect clears the exclusion without remembering`() =
        runTest {
            unplugged()
            settings.update { it.copy(forgottenPianos = setOf(bonded.id)) }
            piano.bonded = listOf(bonded)
            started()
            autoConnect.connectChosen(bonded)
            runCurrent()
            val stored = settings.settings.first()
            assertEquals(emptySet(), stored.forgottenPianos)
            assertEquals(null, stored.lastPiano)
            assertEquals(AutoConnectState.Ready(bonded), autoConnect.state.value)
        }
}
