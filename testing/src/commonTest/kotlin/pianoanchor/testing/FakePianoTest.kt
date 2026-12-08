package pianoanchor.testing

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import pianoanchor.core.model.BluetoothUnavailableException
import pianoanchor.core.model.InputOpened
import pianoanchor.core.model.LinkDropped
import pianoanchor.core.model.LinkResumed
import pianoanchor.core.model.MidiDevice
import pianoanchor.core.model.MidiDeviceUnavailableException
import pianoanchor.core.model.MidiEvent
import pianoanchor.core.model.MidiNote
import pianoanchor.core.model.NoteOff
import pianoanchor.core.model.NoteOn
import pianoanchor.core.model.SysEx
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class FakePianoTest {
    private val c4 = MidiNote.MIDDLE_C

    @Test
    fun droppingTheLinkResumesOpenFlowsAndIsIgnoredWhileUnplugged() =
        runTest {
            val piano = FakePiano()
            val events = collect(piano)
            piano.press(c4)
            piano.dropLink()
            assertEquals(listOf(NoteOn(0, 0, c4, 64), LinkDropped(0), LinkResumed(0)), events)
            piano.unplug()
            piano.dropLink() // not connected: nothing to resume
            assertEquals(3, events.size)
        }

    @Test
    fun messagesPlayWhileTheLinkIsLostReachNobody() =
        runTest {
            val piano = FakePiano()
            val events = collect(piano)
            piano.loseLink()
            piano.press(c4)
            piano.resumeLink()
            piano.press(c4)
            assertEquals(listOf(LinkDropped(0), LinkResumed(0), NoteOn(0, 0, c4, 64)), events)
        }

    @Test
    fun aLinkDropsAndResumesOnlyOnceEach() =
        runTest {
            val piano = FakePiano()
            val events = collect(piano)
            piano.resumeLink() // not lost: nothing to resume
            piano.loseLink()
            piano.loseLink() // already lost
            piano.resumeLink()
            piano.resumeLink() // already back
            assertEquals(listOf(LinkDropped(0), LinkResumed(0)), events)
        }

    @Test
    fun aLostLinkThatStaysGoneIsFreshWhenPluggedInAgain() =
        runTest {
            val piano = FakePiano()
            piano.loseLink()
            piano.unplug()
            piano.plugIn()
            val events = collect(piano)
            piano.press(c4)
            assertEquals(listOf<MidiEvent>(NoteOn(0, 0, c4, 64)), events)
        }

    @Test
    fun aRenameKeepsTheIdAndOpenReadersAndUnplugStillRemovesIt() =
        runTest {
            val piano = FakePiano()
            val events = collect(piano)
            piano.rename("Renamed")
            assertEquals(listOf(piano.device.copy(name = "Renamed")), piano.inputDevices.first())
            piano.press(c4)
            assertEquals(listOf<MidiEvent>(NoteOn(0, 0, c4, 64)), events)
            piano.plugIn() // already listed under its id: not listed twice
            assertEquals(1, piano.inputDevices.first().size)
            piano.unplug()
            assertTrue(piano.inputDevices.first().isEmpty())
        }

    @Test
    fun eventsStartWithInputOpenedAndItFollowsLinkResumed() =
        runTest {
            val piano = FakePiano()
            val events = mutableListOf<MidiEvent>()
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
                piano.events(piano.device).toList(events)
            }
            assertEquals(listOf<MidiEvent>(InputOpened(0)), events)
            piano.dropLink()
            assertEquals(listOf(InputOpened(0), LinkDropped(0), LinkResumed(0), InputOpened(0)), events)
            assertEquals(1, piano.opens)
        }

    @Test
    fun inputOpenedWaitsForTheOpenDelay() =
        runTest {
            val piano = FakePiano().apply { openDelayMs = 50 }
            val events = mutableListOf<MidiEvent>()
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
                piano.events(piano.device).toList(events)
            }
            piano.press(c4) // while the port is still opening: dropped
            assertTrue(events.isEmpty())
            testScheduler.advanceTimeBy(51)
            testScheduler.runCurrent()
            assertEquals(listOf<MidiEvent>(InputOpened(0)), events)
        }

    @Test
    fun openReadersCountsTheFlowsBeingCollected() =
        runTest(UnconfinedTestDispatcher()) {
            val piano = FakePiano()
            assertEquals(0, piano.openReaders)
            val reader = launch { piano.events(piano.device).collect { } }
            assertEquals(1, piano.openReaders)
            reader.cancel()
            assertEquals(0, piano.openReaders)
        }

    @Test
    fun pressAndReleaseEmitNoteEvents() =
        runTest {
            val piano = FakePiano()
            val events = collect(piano)
            piano.press(c4, velocity = 90, channel = 2)
            piano.release(c4, velocity = 30, channel = 2)
            piano.press(c4)
            piano.release(c4)
            assertEquals(NoteOn(0, 2, c4, 90), events[0])
            assertEquals(NoteOff(0, 2, c4, 30), events[1])
            assertEquals(DEFAULT_VELOCITY, (events[2] as NoteOn).velocity)
            assertEquals(DEFAULT_VELOCITY, (events[3] as NoteOff).velocity)
        }

    @Test
    fun eventsAreStampedWithTheFakeClock() =
        runTest {
            val piano = FakePiano()
            val events = collect(piano)
            piano.press(c4)
            piano.clock.advanceNanos(1_000_000)
            piano.press(c4)
            assertEquals(1_000_000, events[1].timestampNanos - events[0].timestampNanos)
        }

    @Test
    fun replyIsPlayedBackAsInput() =
        runTest {
            val piano = FakePiano()
            val reply = listOf(0x7E, 0x10, 0x06, 0x02)
            piano.replyTo = { request ->
                if (request.size == IDENTITY_REQUEST.size) {
                    byteArrayOf(0xF0.toByte()) + reply.map { it.toByte() } + byteArrayOf(0xF7.toByte())
                } else {
                    null
                }
            }
            val events = collect(piano)
            piano.send(piano.device, byteArrayOf(0x90.toByte(), 60, 100))
            assertTrue(events.isEmpty())
            piano.send(piano.device, IDENTITY_REQUEST)
            assertEquals(reply, assertIs<SysEx>(events.single()).payload)
        }

    @Test
    fun sentKeepsCopies() =
        runTest {
            val piano = FakePiano()
            val bytes = byteArrayOf(0x90.toByte(), 60, 100)
            piano.send(piano.device, bytes)
            bytes[1] = 61
            piano.sent[0][2] = 1
            assertEquals(listOf<Byte>(0x90.toByte(), 60, 100), piano.sent[0].toList())
        }

    @Test
    fun plugInListsDeviceAgainAndResetsParser() =
        runTest {
            val piano = FakePiano()
            piano.play(byteArrayOf(0x90.toByte(), 60))
            piano.unplug()
            piano.plugIn()
            assertEquals(listOf(piano.device), piano.inputDevices.first())
            val events = collect(piano)
            piano.play(byteArrayOf(0x90.toByte(), 62, 100))
            assertEquals(1, events.size)
            assertEquals(MidiNote(62), (events.single() as NoteOn).note)
        }

    @Test
    fun bytesPlayedWithoutCollectorAreDropped() =
        runTest {
            val piano = FakePiano()
            piano.press(c4)
            val events = collect(piano)
            assertTrue(events.isEmpty())
            piano.release(c4)
            assertEquals(1, events.size)
        }

    @Test
    fun bytesPlayedWhileUnpluggedAreIgnored() =
        runTest {
            val piano = FakePiano()
            piano.unplug()
            piano.press(c4)
            piano.plugIn()
            val events = collect(piano)
            piano.release(c4)
            assertEquals(1, events.size)
        }

    @Test
    fun unpluggedDeviceCannotBeOpenedOrSentTo() =
        runTest {
            val piano = FakePiano()
            piano.unplug()
            assertFailsWith<MidiDeviceUnavailableException> { piano.events(piano.device).first() }
            assertFailsWith<MidiDeviceUnavailableException> {
                piano.send(piano.device, byteArrayOf(0x90.toByte(), 60, 100))
            }
            assertTrue(piano.sent.isEmpty())
        }

    @Test
    fun badBytesRejectedEvenWhenUnplugged() =
        runTest {
            val piano = FakePiano()
            piano.unplug()
            assertFailsWith<IllegalArgumentException> { piano.send(piano.device, byteArrayOf()) }
            assertFailsWith<IllegalArgumentException> { piano.send(piano.device, byteArrayOf(60, 100)) }
        }

    @Test
    fun customDeviceIsListed() =
        runTest {
            val custom = MidiDevice("x", "X")
            assertEquals(listOf(custom), FakePiano(device = custom).outputDevices.first())
        }

    @Test
    fun inputOnlyDeviceIsNotAnOutput() =
        runTest {
            val piano = FakePiano()
            piano.inputOnly = true
            assertEquals(listOf(piano.device), piano.inputDevices.first())
            assertTrue(piano.outputDevices.first().isEmpty())
            assertFailsWith<MidiDeviceUnavailableException> { piano.send(piano.device, IDENTITY_REQUEST) }
            piano.inputOnly = false
            assertEquals(listOf(piano.device), piano.outputDevices.first())
        }

    @Test
    fun inputOnlyAppliesToTheWiredDeviceOnly() =
        runTest {
            val piano = FakePiano()
            val ble = MidiDevice(id = "ble:1", name = "BLE")
            piano.advertised = listOf(ble)
            piano.scan().first { ble in it }
            piano.connect(ble)
            piano.inputOnly = true
            assertEquals(listOf(ble), piano.outputDevices.first())
            piano.send(ble, IDENTITY_REQUEST)
            assertEquals(1, piano.sent.size)
        }

    @Test
    fun failingSendsThrowAndSendNothing() =
        runTest {
            val piano = FakePiano()
            piano.failSends = true
            assertFailsWith<MidiDeviceUnavailableException> { piano.send(piano.device, IDENTITY_REQUEST) }
            assertTrue(piano.sent.isEmpty())
        }

    @Test
    fun outOfRangeChannelOrVelocityIsRejected() {
        val piano = FakePiano()
        assertFailsWith<IllegalArgumentException> { piano.press(c4, channel = 16) }
        assertFailsWith<IllegalArgumentException> { piano.press(c4, channel = -1) }
        assertFailsWith<IllegalArgumentException> { piano.release(c4, velocity = 128) }
        assertFailsWith<IllegalArgumentException> { piano.release(c4, velocity = -1) }
    }

    @Test
    fun replyScriptCannotChangeTheSentHistory() =
        runTest {
            val piano = FakePiano()
            piano.replyTo = { request ->
                request[1] = 0
                null
            }
            piano.send(piano.device, IDENTITY_REQUEST)
            assertContentEquals(IDENTITY_REQUEST, piano.sent.single())
        }

    @Test
    fun collectorThatStopsEarlyDoesNotBreakPlayback() =
        runTest {
            val piano = FakePiano()
            var firstOnly: List<MidiEvent> = emptyList()
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
                firstOnly = piano.events(piano.device).take(1).toList()
            }
            val events = collect(piano)
            piano.press(c4)
            piano.release(c4)
            assertEquals(1, firstOnly.size)
            assertEquals(2, events.size)
        }

    private fun TestScope.collect(piano: FakePiano): MutableList<MidiEvent> {
        val events = mutableListOf<MidiEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            piano.events(piano.device).collect { if (it !is InputOpened) events.add(it) }
        }
        return events
    }

    @Test
    fun connectDoesNotOpenAdvertisedDevicesWithoutAScanUnlessTheyAreBluetooth() =
        runTest {
            val piano = FakePiano()
            val usb = MidiDevice("usb:A/B/1", "Wired")
            piano.advertised = listOf(usb)
            assertFailsWith<MidiDeviceUnavailableException> { piano.connect(usb) }
        }

    @Test
    fun connectingADroppedDeviceListsItAtOnceAndCancelsTheReconnect() =
        runTest {
            val piano = FakePiano()
            val ble = MidiDevice(id = "ble:1", name = "BLE")
            piano.advertised = listOf(ble)
            piano.scan().first { ble in it }
            piano.connect(ble)
            piano.drop(ble, backgroundScope)
            piano.connect(ble)
            piano.disconnect(ble)
            advanceUntilIdle()
            assertEquals(listOf(piano.device), piano.inputDevices.first())
        }

    @Test
    fun wiredNotesDoNotReachTheEventsOfAConnectedBluetoothDevice() =
        runTest {
            val piano = FakePiano()
            val ble = MidiDevice(id = "ble:1", name = "BLE")
            piano.advertised = listOf(ble)
            piano.scan().first { ble in it }
            piano.connect(ble)
            val bleEvents = mutableListOf<MidiEvent>()
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
                piano.events(ble).filter { it !is InputOpened }.toList(bleEvents)
            }
            piano.press(c4)
            assertTrue(bleEvents.isEmpty())
        }

    @Test
    fun aConnectProblemFailsConnectButNotScanOrKnown() =
        runTest {
            val piano = FakePiano()
            val ble = MidiDevice(id = "ble:1", name = "BLE")
            piano.bonded = listOf(ble)
            piano.connectProblem = BluetoothUnavailableException.Reason.SCAN_FAILED
            piano.scan().first()
            assertEquals(listOf(ble), piano.known())
            val failure = assertFailsWith<BluetoothUnavailableException> { piano.connect(ble) }
            assertEquals(BluetoothUnavailableException.Reason.SCAN_FAILED, failure.reason)
        }

    @Test
    fun knownIsEmptyWhileBluetoothIsUnusableAndLeavesOutListedDevices() =
        runTest {
            val piano = FakePiano()
            val ble = MidiDevice(id = "ble:1", name = "BLE")
            piano.bonded = listOf(ble, piano.device)
            assertEquals(listOf(ble), piano.known())
            piano.bluetoothProblem = BluetoothUnavailableException.Reason.BLUETOOTH_OFF
            assertEquals(emptyList(), piano.known())
        }

    private companion object {
        val IDENTITY_REQUEST = byteArrayOf(0xF0.toByte(), 0x7E, 0x7F, 0x06, 0x01, 0xF7.toByte())
    }
}
