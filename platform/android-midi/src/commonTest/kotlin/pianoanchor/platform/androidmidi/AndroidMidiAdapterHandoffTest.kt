package pianoanchor.platform.androidmidi

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import pianoanchor.core.model.ControlChange
import pianoanchor.core.model.InputOpened
import pianoanchor.core.model.LinkDropped
import pianoanchor.core.model.LinkResumed
import pianoanchor.core.model.MidiDevice
import pianoanchor.core.model.MidiEvent
import pianoanchor.core.model.MidiTransport
import pianoanchor.core.model.NoteOff
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

/** The receiver of a link stays open across readers, so running status survives a handoff between screens. */
@OptIn(ExperimentalCoroutinesApi::class)
class AndroidMidiAdapterHandoffTest {
    private val system = FakeMidiSystem(PIANO)
    private val adapter = AndroidMidiAdapter(system, CoroutineScope(Job()))
    private val piano =
        MidiDevice(id = "usb:Acme/Stage Piano/SN1", name = "Acme Stage Piano", transport = MidiTransport.USB)

    private fun TestScope.collect(): MutableList<MidiEvent> {
        val events = mutableListOf<MidiEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            adapter.events(piano).filter { it !is InputOpened }.toList(events)
        }
        return events
    }

    private suspend fun TestScope.connectedBleAdapter(): AndroidMidiAdapter {
        val ble = AndroidMidiAdapter(system, backgroundScope)
        system.advertise(BluetoothAdvertisement(BLE_ADDRESS, BLE_PIANO.name))
        ble.scan().first { BLE_PIANO in it }
        ble.connect(BLE_PIANO)
        return ble
    }

    @Test
    fun runningStatusSurvivesAReaderHandoffOnTheSameLink() =
        runTest {
            val first = mutableListOf<MidiEvent>()
            val a =
                backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { adapter.events(piano).toList(first) }
            system.deliver(PIANO.systemId, SUSTAIN_DOWN)
            a.cancel()
            system.deliver(PIANO.systemId, byteArrayOf(64, 27)) // running status: no reader is attached
            val second = mutableListOf<MidiEvent>()
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { adapter.events(piano).toList(second) }
            system.deliver(PIANO.systemId, byteArrayOf(64, 0))
            assertIs<InputOpened>(second[0])
            assertEquals(0, assertIs<ControlChange>(second[1]).value)
            assertEquals(2, second.size)
        }

    @Test
    fun aStatusByteInTheGapIsHonoured() =
        runTest {
            val a =
                backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { adapter.events(piano).collect {} }
            system.deliver(PIANO.systemId, SUSTAIN_DOWN)
            a.cancel()
            system.deliver(PIANO.systemId, NOTE_ON_C4) // 90 3C 64 while nobody reads
            val events = collect()
            system.deliver(PIANO.systemId, byteArrayOf(60, 0)) // a note again, not the sustain pedal
            assertEquals(60, assertIs<NoteOff>(events.single()).note.number)
        }

    @Test
    fun aNewLinkDropsRunningStatus() =
        runTest {
            val ble = connectedBleAdapter()
            val a =
                backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { ble.events(BLE_PIANO).collect {} }
            val first = system.devices.value.single { it.bluetoothAddress == BLE_ADDRESS }
            system.deliver(first.systemId, SUSTAIN_DOWN)
            a.cancel()
            system.dropBluetooth(BLE_ADDRESS)
            ble.connect(BLE_PIANO)
            val reopened = system.devices.value.single { it.bluetoothAddress == BLE_ADDRESS }
            val events = mutableListOf<MidiEvent>()
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
                ble.events(BLE_PIANO).filter { it !is InputOpened }.toList(events)
            }
            system.deliver(reopened.systemId, byteArrayOf(64, 0))
            assertEquals(emptyList(), events)
        }

    @Test
    fun eventsStartWithInputOpenedAndItFollowsLinkResumed() =
        runTest {
            val ble = connectedBleAdapter()
            val events = mutableListOf<MidiEvent>()
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { ble.events(BLE_PIANO).toList(events) }
            assertIs<InputOpened>(events.single())
            system.dropBluetooth(BLE_ADDRESS)
            system.devices.first { list -> list.any { it.bluetoothAddress == BLE_ADDRESS } }
            assertIs<LinkDropped>(events[1])
            assertIs<LinkResumed>(events[2])
            assertIs<InputOpened>(events[3])
            assertEquals(4, events.size)
        }

    @Test
    fun aLinkThatClosesWhileOpeningEndsTheFlowAndClosesItsPort() =
        runTest {
            system.inputsCloseAtOnce = true
            assertEquals(listOf<MidiEvent>(InputOpened(0)), adapter.events(piano).toList())
            assertEquals(1, system.inputsClosed.get())
        }

    @Test
    fun theNextReaderOpensAFreshPortAfterOneClosedWhileOpening() =
        runTest {
            system.inputsCloseAtOnce = true
            adapter.events(piano).toList()
            system.inputsCloseAtOnce = false
            val events = collect()
            system.deliver(PIANO.systemId, NOTE_ON_C4)
            assertEquals(1, events.size)
            assertEquals(2, system.inputsOpened.get())
        }

    @Test
    fun aBadRangeWithNoReaderClosesTheLink() =
        runTest {
            backgroundScope
                .launch(UnconfinedTestDispatcher(testScheduler)) { adapter.events(piano).collect {} }
                .cancel()
            system.deliver(PIANO.systemId, NOTE_ON_C4, offset = 0, count = NOTE_ON_C4.size + 1)
            assertEquals(1, system.inputsClosed.get())
        }

    @Test
    fun aReceiverOfAnEarlierSystemDeviceIsReplaced() =
        runTest {
            backgroundScope
                .launch(
                    UnconfinedTestDispatcher(testScheduler),
                ) { adapter.events(piano).collect {} }
                .cancel()
            system.unlist(PIANO.systemId) // gone without telling its input
            val replug = PIANO.copy(systemId = 2)
            system.plugIn(replug)
            val events = collect()
            system.deliver(replug.systemId, NOTE_ON_C4)
            assertEquals(1, events.size)
            assertEquals(1, system.inputsClosed.get())
        }

    @Test
    fun aLateClosedCallbackDoesNotCloseThePortTwice() =
        runTest {
            backgroundScope
                .launch(
                    UnconfinedTestDispatcher(testScheduler),
                ) { adapter.events(piano).collect {} }
                .cancel()
            system.unplug(PIANO.systemId)
            system.tellClosedAgain(PIANO.systemId)
            assertEquals(1, system.inputsClosed.get())
        }

    @Test
    fun releasingADeviceClosesItsReceiverOnce() =
        runTest {
            val ble = connectedBleAdapter()
            backgroundScope
                .launch(
                    UnconfinedTestDispatcher(testScheduler),
                ) { ble.events(BLE_PIANO).collect {} }
                .cancel()
            ble.disconnect(BLE_PIANO)
            assertEquals(1, system.inputsClosed.get())
        }

    @Test
    fun rawBytesAreLoggedForThreeSecondsAfterAReaderStarts() =
        runTest {
            var now = 0L
            val lines = mutableListOf<String>()
            val logging =
                AndroidMidiAdapter(system, CoroutineScope(Job()), rawLog = { lines += it }, nanoTime = { now })
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { logging.events(piano).collect {} }
            system.deliver(PIANO.systemId, byteArrayOf(0xB0.toByte(), 64, 5))
            now = 3_000_000_001L
            system.deliver(PIANO.systemId, byteArrayOf(64, 0))
            assertEquals(1, lines.size)
            assertEquals("b0 40 05", lines.single().substringAfter(' '))
        }

    private companion object {
        const val BLE_ADDRESS = "AA:BB:CC:DD:EE:01"
        val BLE_PIANO = MidiDevice("ble:$BLE_ADDRESS", "Acme MIDI", MidiTransport.BLUETOOTH)
        val NOTE_ON_C4 = byteArrayOf(0x90.toByte(), 60, 100)
        val SUSTAIN_DOWN = byteArrayOf(0xB0.toByte(), 64, 127)
    }
}
