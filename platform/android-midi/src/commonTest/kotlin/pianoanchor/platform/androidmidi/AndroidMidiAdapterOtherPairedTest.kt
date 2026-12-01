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
        assertTrue(classifyBonded(leOrDual = true, serviceUuids = emptyList()) == BondedKind.MAY_BE_MIDI)
    }

    @Test
    fun `bonded LE with null uuids is other paired`() {
        assertTrue(classifyBonded(leOrDual = true, serviceUuids = null) == BondedKind.MAY_BE_MIDI)
    }

    @Test
    fun `classic-only bonded device is never offered`() {
        assertEquals(BondedKind.NOT_OFFERED, classifyBonded(leOrDual = false, serviceUuids = null))
        assertEquals(BondedKind.NOT_OFFERED, classifyBonded(leOrDual = false, serviceUuids = emptyList()))
        assertEquals(
            BondedKind.NOT_OFFERED,
            classifyBonded(leOrDual = false, serviceUuids = listOf(BLE_MIDI_SERVICE_UUID)),
        )
    }

    @Test
    fun `bonded with the MIDI uuid is known, not other paired`() =
        runTest {
            system.bonded = listOf(BluetoothAdvertisement(address, "Acme MIDI"))
            val adapter = AndroidMidiAdapter(system, backgroundScope)
            assertEquals(listOf(device), adapter.known())
            assertEquals(emptyList(), adapter.otherPaired())
            assertEquals(
                BondedKind.KNOWN_MIDI,
                classifyBonded(leOrDual = true, serviceUuids = listOf(BLE_MIDI_SERVICE_UUID.lowercase())),
            )
        }

    @Test
    fun `the classes are disjoint and a device with only other services is not offered`() {
        val other = listOf("0000180F-0000-1000-8000-00805F9B34FB")
        assertEquals(BondedKind.NOT_OFFERED, classifyBonded(leOrDual = true, serviceUuids = other))
        assertEquals(
            BondedKind.KNOWN_MIDI,
            classifyBonded(leOrDual = true, serviceUuids = other + BLE_MIDI_SERVICE_UUID),
        )
        val kinds = listOf(null, emptyList(), other, listOf(BLE_MIDI_SERVICE_UUID)).map { classifyBonded(true, it) }
        assertEquals(
            listOf(BondedKind.MAY_BE_MIDI, BondedKind.MAY_BE_MIDI, BondedKind.NOT_OFFERED, BondedKind.KNOWN_MIDI),
            kinds,
        )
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
