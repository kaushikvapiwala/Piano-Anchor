package pianoanchor.platform.androidmidi

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import pianoanchor.core.model.BluetoothUnavailableException.Reason
import pianoanchor.core.model.MidiDevice
import pianoanchor.core.model.MidiTransport
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class AndroidMidiAdapterOtherPairedTest {
    private val system = FakeMidiSystem()
    private val address = "AA:BB:CC:DD:EE:01"
    private val device = MidiDevice("ble:$address", "Acme MIDI", MidiTransport.BLUETOOTH)

    @Test
    fun `bonded LE with empty uuids is other paired`() {
        assertTrue(mayBeUnrecordedMidi(leOrDual = true, serviceUuids = emptyList()))
    }

    @Test
    fun `bonded LE with null uuids is other paired`() {
        assertTrue(mayBeUnrecordedMidi(leOrDual = true, serviceUuids = null))
    }

    @Test
    fun `classic-only bonded device is never offered`() {
        assertFalse(mayBeUnrecordedMidi(leOrDual = false, serviceUuids = null))
        assertFalse(mayBeUnrecordedMidi(leOrDual = false, serviceUuids = emptyList()))
    }

    @Test
    fun `bonded with the MIDI uuid is known, not other paired`() =
        runTest {
            system.bonded = listOf(BluetoothAdvertisement(address, "Acme MIDI"))
            val adapter = AndroidMidiAdapter(system, backgroundScope)
            assertEquals(listOf(device), adapter.known())
            assertEquals(emptyList(), adapter.otherPaired())
            assertFalse(mayBeUnrecordedMidi(leOrDual = true, serviceUuids = listOf("03b80e5a")))
        }

    @Test
    fun `other paired leaves out the last piano and repeats`() =
        runTest {
            val twin = BluetoothAdvertisement(address, "Acme MIDI")
            val fresh = BluetoothAdvertisement("AA:BB:CC:DD:EE:02", "Fresh")
            system.otherBonded = listOf(twin, twin, fresh)
            val adapter = AndroidMidiAdapter(system, backgroundScope, lastPiano = { device })
            assertEquals(listOf(fresh.toDevice()), adapter.otherPaired())
        }

    @Test
    fun `without connect permission other paired is empty`() =
        runTest {
            system.otherBonded = listOf(BluetoothAdvertisement(address, "Acme MIDI"))
            system.bluetoothState = Reason.PERMISSION_DENIED
            assertEquals(emptyList(), AndroidMidiAdapter(system, backgroundScope).otherPaired())
        }

    @Test
    fun `an other paired device that answers as MIDI is listed after connect`() =
        runTest {
            system.otherBonded = listOf(BluetoothAdvertisement(address, "Acme MIDI"))
            system.advertise(BluetoothAdvertisement(address, "Acme MIDI"))
            val adapter = AndroidMidiAdapter(system, backgroundScope)
            adapter.connect(adapter.otherPaired().single())
            assertTrue(device in adapter.inputDevices.first())
            assertEquals(emptyList(), adapter.otherPaired())
        }
}
