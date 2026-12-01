package pianoanchor.feature.monitor

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import pianoanchor.core.model.MidiDevice
import pianoanchor.core.model.MidiEvent
import pianoanchor.core.model.MidiNote
import pianoanchor.core.model.MidiTransport
import pianoanchor.core.model.NoteOn
import pianoanchor.core.ports.MidiInputPort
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
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.time.Instant

private const val SUSTAIN_ON = 0xB0
private const val SUSTAIN = 64
private const val PEDAL_DOWN = 127
private const val CONFIRMED_SHOWN_MS = 3_000L

/** Choosing a piano on Pianos and confirming it with a first note. */
@OptIn(ExperimentalCoroutinesApi::class)
class MonitorFirstNoteCheckTest {
    private val dispatcher = StandardTestDispatcher()
    private val clock = FakeClock(1_000_000_000)
    private val piano = FakePiano(clock)
    private val settings = FakeSettingsRepository()
    private val autoConnect = PianoAutoConnect(piano, piano, settings)
    private val wired = piano.device
    private val ble = MidiDevice("ble:AA:BB:CC:DD:EE:01", "FP-30X", MidiTransport.BLUETOOTH)

    @BeforeTest
    fun setUp() = Dispatchers.setMain(dispatcher)

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    /** Counts the `events` flows that are open at once. */
    private class CountingInput(
        private val inner: MidiInputPort,
    ) : MidiInputPort by inner {
        var open = 0
        var mostOpen = 0

        override fun events(device: MidiDevice): Flow<MidiEvent> =
            inner
                .events(device)
                .onStart {
                    open++
                    mostOpen = maxOf(mostOpen, open)
                }.onCompletion { open-- }
    }

    private fun TestScope.monitor(input: MidiInputPort = piano): MonitorViewModel {
        val vm =
            MonitorViewModel(
                input,
                piano,
                piano,
                autoConnect,
                {},
                FakeInstrumentRepository(),
                settings,
                clock,
                FakeWallClock(Instant.parse("2026-11-12T10:00:00Z")),
                "test",
            )
        runCurrent()
        return vm
    }

    private suspend fun TestScope.listBoth() {
        piano.bonded = listOf(ble)
        piano.connect(ble)
        autoConnect.start(backgroundScope)
        runCurrent()
    }

    @Test
    fun `a note from the checked piano remembers it`() =
        runTest(dispatcher) {
            listBoth()
            val vm = monitor()
            vm.checkPiano(wired)
            runCurrent()
            assertEquals(PianoCheck.Waiting(wired), vm.state.value.check)

            piano.press(MidiNote(60))
            runCurrent()

            assertEquals(PianoCheck.Confirmed(wired), vm.state.value.check)
            assertEquals(wired, settings.settings.first().lastPiano)
            advanceTimeBy(CONFIRMED_SHOWN_MS + 1)
            assertNull(vm.state.value.check)
            vm.cancelCheck()
        }

    @Test
    fun `a note from another input does not confirm`() =
        runTest(dispatcher) {
            listBoth()
            val vm = monitor()
            vm.checkPiano(ble)
            runCurrent()

            piano.press(MidiNote(60)) // the wired piano plays, the checked input is silent
            runCurrent()

            assertEquals(PianoCheck.Waiting(ble), vm.state.value.check)
            assertNull(settings.settings.first().lastPiano)
            vm.cancelCheck()
        }

    @Test
    fun `a pedal message does not confirm`() =
        runTest(dispatcher) {
            listBoth()
            val vm = monitor()
            vm.checkPiano(wired)
            runCurrent()

            piano.play(byteArrayOf(SUSTAIN_ON.toByte(), SUSTAIN.toByte(), PEDAL_DOWN.toByte()))
            runCurrent()

            assertEquals(PianoCheck.Waiting(wired), vm.state.value.check)
            assertNull(settings.settings.first().lastPiano)
            vm.cancelCheck()
        }

    @Test
    fun `no note in 20 s gives NoNotes and nothing remembered`() =
        runTest(dispatcher) {
            listBoth()
            val vm = monitor()
            vm.checkPiano(wired)
            runCurrent()

            advanceTimeBy(Tunables.FIRST_NOTE_CHECK_MS - 1)
            assertEquals(PianoCheck.Waiting(wired), vm.state.value.check)
            advanceTimeBy(2)

            assertEquals(PianoCheck.NoNotes(wired), vm.state.value.check)
            assertNull(settings.settings.first().lastPiano)
            vm.cancelCheck()
        }

    @Test
    fun `leaving cancels the check`() =
        runTest(dispatcher) {
            listBoth()
            val vm = monitor()
            vm.checkPiano(wired)
            runCurrent()

            vm.cancelCheck()
            piano.press(MidiNote(60))
            advanceTimeBy(Tunables.FIRST_NOTE_CHECK_MS + 1)

            assertNull(vm.state.value.check)
            assertNull(settings.settings.first().lastPiano)
        }

    @Test
    fun `releasing the device for another screen cancels the check`() =
        runTest(dispatcher) {
            listBoth()
            val vm = monitor()
            vm.checkPiano(wired)
            runCurrent()

            vm.setDeviceOpen(false)

            assertNull(vm.state.value.check)
        }

    @Test
    fun `choosing another device replaces the check`() =
        runTest(dispatcher) {
            listBoth()
            val vm = monitor()
            vm.checkPiano(wired)
            runCurrent()

            vm.select(ble)
            runCurrent()
            advanceTimeBy(Tunables.FIRST_NOTE_CHECK_MS + 1)

            assertNull(vm.state.value.check)
        }

    @Test
    fun `Ambiguous fills choose`() =
        runTest(dispatcher) {
            assertEquals(emptyList(), monitor().state.value.choose)
            listBoth()
            val vm = monitor()

            assertIs<AutoConnectState.Ambiguous>(vm.state.value.autoConnect)
            assertEquals(listOf(wired, ble), vm.state.value.choose)

            piano.press(MidiNote(60)) // no check running: nothing is remembered by a stray note
            vm.checkPiano(wired)
            runCurrent()
            piano.press(MidiNote(60))
            runCurrent()

            assertEquals(emptyList(), vm.state.value.choose)
            vm.cancelCheck()
        }

    @Test
    fun `the check uses one reader`() =
        runTest(dispatcher) {
            listBoth()
            val counting = CountingInput(piano)
            val vm = monitor(counting)
            vm.checkPiano(wired)
            runCurrent()
            piano.press(MidiNote(60))
            runCurrent()

            assertEquals(1, counting.mostOpen)
            vm.cancelCheck()
        }

    @Test
    fun `a remembered piano is not re-checked`() =
        runTest(dispatcher) {
            settings.update { it.copy(lastPiano = wired) }
            listBoth()
            val vm = monitor()

            vm.checkPiano(wired)
            runCurrent()

            assertNull(vm.state.value.check)
            assertEquals(wired, vm.state.value.selected)
        }

    @Test
    fun `leaving right after the note still remembers the piano`() =
        runTest(dispatcher) {
            listBoth()
            val vm = monitor()
            vm.checkPiano(wired)
            runCurrent()
            piano.press(MidiNote(60))
            runCurrent()

            vm.setDeviceOpen(false)
            runCurrent()

            assertEquals(wired, settings.settings.first().lastPiano)
        }

    @Test
    fun `choosing another piano right after the note still remembers the first`() =
        runTest(dispatcher) {
            listBoth()
            val vm = monitor()
            vm.checkPiano(wired)
            runCurrent()
            piano.press(MidiNote(60))
            runCurrent()
            vm.select(ble)
            runCurrent()

            assertEquals(wired, settings.settings.first().lastPiano)
        }

    @Test
    fun `checking the piano that is already open keeps one reader`() =
        runTest(dispatcher) {
            listBoth()
            val counting = CountingInput(piano)
            val vm = monitor(counting)
            vm.select(wired)
            runCurrent()
            vm.checkPiano(wired)
            runCurrent()
            vm.checkPiano(ble)
            runCurrent()
            vm.checkPiano(wired)
            runCurrent()

            assertEquals(1, counting.mostOpen)
            vm.cancelCheck()
        }

    @Test
    fun `a note that arrives with the session opening confirms`() =
        runTest(dispatcher) {
            listBoth()
            val eager =
                object : MidiInputPort by piano {
                    override fun events(device: MidiDevice): Flow<MidiEvent> =
                        flow {
                            emit(NoteOn(clock.nowNanos(), 0, MidiNote(60), 90))
                            awaitCancellation() // a flow that ended would count as a drop and reopen at once
                        }
                }
            val vm = monitor(eager)
            vm.checkPiano(wired)
            runCurrent()

            assertEquals(PianoCheck.Confirmed(wired), vm.state.value.check)
        }
}
