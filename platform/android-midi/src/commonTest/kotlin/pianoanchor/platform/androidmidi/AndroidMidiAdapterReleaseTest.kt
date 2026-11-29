package pianoanchor.platform.androidmidi

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import pianoanchor.core.model.BluetoothUnavailableException
import pianoanchor.core.model.MidiDevice
import pianoanchor.core.model.MidiDeviceUnavailableException
import pianoanchor.core.model.MidiTransport
import pianoanchor.engine.Tunables
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Letting a Bluetooth piano go (senders, hung opens, give-up), and the pianos the phone already knows. */
@OptIn(ExperimentalCoroutinesApi::class)
class AndroidMidiAdapterReleaseTest {
    private val system = FakeMidiSystem(PIANO)
    private val piano =
        MidiDevice(id = "usb:Acme/Stage Piano/SN1", name = "Acme Stage Piano", transport = MidiTransport.USB)

    private fun TestScope.bleAdapter() = AndroidMidiAdapter(system, backgroundScope)

    private suspend fun AndroidMidiAdapter.isListed(device: MidiDevice = BLE_PIANO) = device in inputDevices.first()

    /** Advertises, scans and connects [BLE_PIANO]. */
    private suspend fun TestScope.connectedBleAdapter(): AndroidMidiAdapter {
        val ble = bleAdapter()
        system.advertise(BluetoothAdvertisement(BLE_ADDRESS, BLE_PIANO.name))
        ble.scan().first { BLE_PIANO in it }
        ble.connect(BLE_PIANO)
        return ble
    }

    @Test
    fun `disconnect closes the output sender opened for the identity request`() =
        runTest {
            val ble = connectedBleAdapter()
            ble.send(BLE_PIANO, NOTE_ON_C4)
            ble.disconnect(BLE_PIANO)
            assertEquals(1, system.outputsOpened.get())
            assertEquals(1, system.outputsClosed.get())
            assertEquals(1, system.bluetoothClosed.get())
        }

    @Test
    fun `disconnect ends open events flows of that device`() =
        runTest {
            val ble = connectedBleAdapter()
            var completed = false
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
                ble.events(BLE_PIANO).collect {}
                completed = true
            }
            assertFalse(completed)
            val start = currentTime
            ble.disconnect(BLE_PIANO)
            assertTrue(completed)
            assertEquals(start, currentTime)
            assertEquals(1, system.inputsClosed.get())
        }

    @Test
    fun `disconnect leaves the input of another device open`() =
        runTest {
            val ble = connectedBleAdapter()
            var completed = false
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
                ble.events(piano).collect {}
                completed = true
            }
            ble.disconnect(BLE_PIANO)
            assertFalse(completed)
        }

    @Test
    fun `disconnect leaves the senders of other devices open`() =
        runTest {
            val ble = connectedBleAdapter()
            ble.send(BLE_PIANO, NOTE_ON_C4)
            ble.send(piano, NOTE_ON_C4)
            ble.disconnect(BLE_PIANO)
            assertEquals(1, system.outputsClosed.get())
            ble.send(piano, SUSTAIN_DOWN)
            assertEquals(2, system.outputsOpened.get())
        }

    @Test
    fun `keeper giving up closes senders`() =
        runTest {
            val ble = connectedBleAdapter()
            ble.send(BLE_PIANO, NOTE_ON_C4)
            system.opensSucceed = false
            system.dropBluetooth(BLE_ADDRESS)
            advanceTimeBy(Tunables.BLE_RECONNECT_GIVE_UP_MS + 1)
            assertEquals(1, system.outputsClosed.get())
        }

    @Test
    fun `open that never answers times out with MidiDeviceUnavailableException`() =
        runTest {
            val ble = bleAdapter()
            system.advertise(BluetoothAdvertisement(BLE_ADDRESS, BLE_PIANO.name))
            system.bluetoothOpenGate = CompletableDeferred()
            val start = currentTime
            assertFailsWith<MidiDeviceUnavailableException> { ble.connect(BLE_PIANO) }
            assertEquals(Tunables.BLE_OPEN_TIMEOUT_MS, currentTime - start)
        }

    @Test
    fun `disconnect does not wait for a hung open`() =
        runTest {
            val ble = bleAdapter()
            system.advertise(BluetoothAdvertisement(BLE_ADDRESS, BLE_PIANO.name))
            val gate = CompletableDeferred<Unit>()
            system.bluetoothOpenGate = gate
            val connecting = async { runCatching { ble.connect(BLE_PIANO) } }
            runCurrent()
            val start = currentTime
            ble.disconnect(BLE_PIANO)
            assertEquals(start, currentTime)
            gate.complete(Unit) // the late answer opens the device, which must not stay open or kept
            assertTrue(connecting.await().exceptionOrNull() is MidiDeviceUnavailableException)
            assertEquals(1, system.bluetoothClosed.get())
            assertFalse(ble.isListed())
        }

    @Test
    fun `known lists bonded MIDI pianos and last piano, not listed ones`() =
        runTest {
            val bondedAddress = "AA:BB:CC:DD:EE:02"
            val listedAddress = "AA:BB:CC:DD:EE:03"
            val lastDevice = MidiDevice("ble:AA:BB:CC:DD:EE:04", "Old Piano", MidiTransport.BLUETOOTH)
            system.bonded =
                listOf(
                    BluetoothAdvertisement(bondedAddress, "Bonded Piano"),
                    BluetoothAdvertisement(listedAddress, "Listed Piano"),
                )
            system.plugIn(
                SystemDevice(7, Transport.BLUETOOTH, 1, 1, bluetoothAddress = listedAddress, name = "Listed Piano"),
            )
            val ble = AndroidMidiAdapter(system, backgroundScope, lastPiano = { lastDevice })
            assertEquals(
                listOf(MidiDevice("ble:$bondedAddress", "Bonded Piano", MidiTransport.BLUETOOTH), lastDevice),
                ble.known(),
            )
        }

    @Test
    fun `known does not list the last piano twice and ignores a wired last piano`() =
        runTest {
            system.bonded = listOf(BluetoothAdvertisement(BLE_ADDRESS, null))
            val twice = AndroidMidiAdapter(system, backgroundScope, lastPiano = { BLE_PIANO })
            assertEquals(listOf(MidiDevice(BLE_PIANO.id, FALLBACK_DEVICE_NAME, MidiTransport.BLUETOOTH)), twice.known())
            val wired = AndroidMidiAdapter(system, backgroundScope, lastPiano = { piano })
            assertEquals(1, wired.known().size)
        }

    @Test
    fun `known without connect permission is empty`() =
        runTest {
            system.bonded = listOf(BluetoothAdvertisement(BLE_ADDRESS, "Acme MIDI"))
            system.bluetoothState = BluetoothUnavailableException.Reason.PERMISSION_DENIED
            val ble = AndroidMidiAdapter(system, backgroundScope, lastPiano = { BLE_PIANO })
            assertTrue(ble.known().isEmpty())
        }

    @Test
    fun `a bonded piano connects without advertising`() =
        runTest {
            system.bonded = listOf(BluetoothAdvertisement(BLE_ADDRESS, BLE_PIANO.name))
            val ble = bleAdapter()
            ble.connect(ble.known().single())
            assertTrue(ble.isListed())
        }

    @Test
    fun `reconnect waits while Bluetooth is off do not count toward give up`() =
        runTest {
            val ble = connectedBleAdapter()
            system.bluetoothState = BluetoothUnavailableException.Reason.BLUETOOTH_OFF
            system.dropBluetooth(BLE_ADDRESS)
            advanceTimeBy(2 * Tunables.BLE_RECONNECT_GIVE_UP_MS)
            system.bluetoothState = null
            system.devices.first { list -> list.any { it.bluetoothAddress == BLE_ADDRESS } }
            assertTrue(ble.isListed())
        }

    @Test
    fun `Bluetooth that goes off during the backoff wait is not opened into`() =
        runTest {
            val ble = connectedBleAdapter()
            system.dropBluetooth(BLE_ADDRESS)
            advanceTimeBy(Tunables.BLE_RECONNECT_INITIAL_MS / 2)
            system.bluetoothState = BluetoothUnavailableException.Reason.BLUETOOTH_OFF
            advanceTimeBy(Tunables.BLE_RECONNECT_INITIAL_MS)
            assertEquals(1, system.bluetoothOpened.get())
            system.bluetoothState = null
            system.devices.first { list -> list.any { it.bluetoothAddress == BLE_ADDRESS } }
            assertTrue(ble.isListed())
        }

    @Test
    fun `an open that hangs during a reopen is bounded and retried`() =
        runTest {
            val ble = connectedBleAdapter()
            system.bluetoothOpenGate = CompletableDeferred()
            system.dropBluetooth(BLE_ADDRESS)
            advanceTimeBy(Tunables.BLE_RECONNECT_INITIAL_MS + Tunables.BLE_OPEN_TIMEOUT_MS + 1)
            system.bluetoothOpenGate = null
            system.devices.first { list -> list.any { it.bluetoothAddress == BLE_ADDRESS } }
            assertTrue(ble.isListed())
        }

    private companion object {
        const val BLE_ADDRESS = "AA:BB:CC:DD:EE:01"
        val BLE_PIANO = MidiDevice("ble:$BLE_ADDRESS", "Acme MIDI", MidiTransport.BLUETOOTH)
        val NOTE_ON_C4 = byteArrayOf(0x90.toByte(), 60, 100)
        val SUSTAIN_DOWN = byteArrayOf(0xB0.toByte(), 64, 127)
    }
}
