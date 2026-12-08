package pianoanchor.feature.practice

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.TimeZone
import pianoanchor.core.model.BarRange
import pianoanchor.core.model.MidiDevice
import pianoanchor.core.model.MidiDeviceUnavailableException
import pianoanchor.core.model.MidiEvent
import pianoanchor.core.model.MidiNote
import pianoanchor.core.model.MidiTransport
import pianoanchor.core.model.Passage
import pianoanchor.core.model.RunMode
import pianoanchor.core.ports.MidiDiscoveryPort
import pianoanchor.core.ports.MidiInputPort
import pianoanchor.engine.Tunables
import pianoanchor.engine.content.Curriculum
import pianoanchor.engine.content.NoteText
import pianoanchor.engine.content.Passages
import pianoanchor.engine.guidance.slice
import pianoanchor.engine.learner.LearnerModel
import pianoanchor.engine.lesson.NoteLabelsUseCase
import pianoanchor.engine.matcher.TempoRung
import pianoanchor.engine.midi.PianoAutoConnect
import pianoanchor.testing.FakeAttemptRepository
import pianoanchor.testing.FakeCalibrationRepository
import pianoanchor.testing.FakeClock
import pianoanchor.testing.FakeLearnerRepository
import pianoanchor.testing.FakeMetronome
import pianoanchor.testing.FakePiano
import pianoanchor.testing.FakeSettingsRepository
import pianoanchor.testing.FakeWallClock
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

/**
 * A dropped piano pauses the screen, not the learner's place (`docs/protocols/ble-midi.md`, "Resume after a drop"):
 * the partial take is discarded, the screen waits for the same piano and prepares the same passage, mode and rung.
 * CDE is written at 80 BPM: at 85 % a beat is 882 ms, at 70 % 1071 ms.
 */
@Suppress("LargeClass") // one harness for the whole drop-and-resume story
@OptIn(ExperimentalCoroutinesApi::class)
class PracticeViewModelRecoveryTest {
    private val dispatcher = StandardTestDispatcher()
    private val clock = FakeClock(5_000_000_000)
    private var piano = FakePiano(clock).apply { inputOnly = true }
    private val attempts = FakeAttemptRepository()
    private val settings = FakeSettingsRepository()
    private val metronome = FakeMetronome(clock)
    private val learner = LearnerModel(Curriculum.graph, FakeLearnerRepository())
    private var connectGate: CompletableDeferred<Unit>? = null
    private var failConnect = false
    private var connectCalls = 0
    private var connectCancelled = false
    private val discovery by lazy {
        object : MidiDiscoveryPort by piano {
            override suspend fun connect(device: MidiDevice) {
                connectCalls++
                if (failConnect) throw MidiDeviceUnavailableException(device.id)
                try {
                    connectGate?.await()
                } catch (e: CancellationException) {
                    connectCancelled = true
                    throw e
                }
                piano.connect(device)
            }
        }
    }
    private val autoConnect by lazy { PianoAutoConnect(discovery, piano, settings) }
    private val c4 = MidiNote(60)
    private val d4 = MidiNote(62)
    private val e4 = MidiNote(64)
    private val f4 = MidiNote(65)
    private val ms = 1_000_000L
    private val loopBars = BarRange(1, 1)
    private var ids = 0
    private val opened = mutableListOf<PracticeViewModel>()

    @BeforeTest
    fun setUp() = Dispatchers.setMain(dispatcher)

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    /** The piano, but its readers can be made to fail to open while it stays listed (a Ready that is stale). */
    private var failOpens = false
    private val input by lazy {
        object : MidiInputPort by piano {
            override fun events(device: MidiDevice): Flow<MidiEvent> =
                if (failOpens) flow { throw MidiDeviceUnavailableException(device.id) } else piano.events(device)
        }
    }

    private fun TestScope.practice(
        rung: TempoRung = TempoRung.P85,
        mode: RunMode = RunMode.PRACTICE,
        spot: BarRange? = null,
        guidedStep: Boolean = false,
        recovers: Boolean = true,
        passage: Passage = Passages.CDE,
    ): PracticeViewModel {
        autoConnect.start(backgroundScope)
        runCurrent()
        return PracticeViewModel(
            piano.device,
            spot?.let { passage.slice(it) } ?: passage,
            input,
            piano,
            attempts,
            FakeCalibrationRepository(),
            metronome,
            clock,
            FakeWallClock(Instant.parse("2026-11-13T09:00:00Z")),
            learner,
            TimeZone.UTC,
            settings,
            NoteLabelsUseCase(settings, attempts, learner, TimeZone.UTC),
            rung,
            mode,
            spot,
            pieceId = Passages.CDE.id,
            climbs = !guidedStep,
            guidedStep = guidedStep,
            autoConnect = autoConnect.takeIf { recovers },
            analysisDispatcher = dispatcher,
        ) {
            "attempt-${++ids}"
        }.also {
            opened += it
            runCurrent()
        }
    }

    private fun runRecovery(body: suspend TestScope.() -> Unit) =
        runTest(dispatcher) {
            try {
                body()
            } finally {
                opened.forEach { it.close() }
            }
        }

    private fun TestScope.advance(millis: Long) {
        repeat((millis / 50).toInt()) {
            clock.advanceNanos(50 * ms)
            advanceTimeBy(50)
            runCurrent()
        }
    }

    private fun TestScope.awaitCountIn(vm: PracticeViewModel) {
        repeat(COUNT_IN_POLL_LIMIT) { if (vm.state.value.phase != RunPhase.COUNT_IN) advance(COUNT_IN_POLL_MS) }
        assertEquals(RunPhase.COUNT_IN, vm.state.value.phase)
    }

    /** The piano is unplugged and the screen has noticed. */
    private fun TestScope.drop() {
        piano.unplug()
        runCurrent()
    }

    /** The piano is plugged in again and the auto-connect has listed it. */
    private fun TestScope.relist() {
        piano.plugIn()
        runCurrent()
    }

    /** The short wait the screen makes before it reopens the piano, and the probe that the piano opens. */
    private fun TestScope.settle() {
        advanceTimeBy(Tunables.RESUME_RETRY_MS + PROBE_MS)
        runCurrent()
    }

    private fun TestScope.comeBack() {
        relist()
        settle()
    }

    private fun TestScope.pedalTap() {
        piano.play(byteArrayOf(0xB0.toByte(), 64, 127))
        runCurrent()
        piano.play(byteArrayOf(0xB0.toByte(), 64, 0))
        runCurrent()
    }

    /** A timed take of the passage at [beatMs], played note by note and left to finish. */
    private fun TestScope.timedTake(
        vm: PracticeViewModel,
        beatMs: Long,
        plays: List<MidiNote> = listOf(c4, d4, e4),
    ) {
        if (vm.state.value.phase == RunPhase.PREPARED) vm.startPreparedRun()
        runCurrent()
        awaitCountIn(vm)
        val beats = if (beatMs > 1_000) COUNT_IN_BEATS else 4
        advance(Tunables.TEMPO_COUNT_IN_LEAD_MS + beats * beatMs)
        var elapsed = 0L
        plays.forEachIndexed { step, note ->
            advance(step * beatMs - elapsed)
            val held = if (note == e4) 2 * beatMs else beatMs * 72 / 100 / 50 * 50
            piano.press(note)
            runCurrent()
            advance(held)
            piano.release(note)
            runCurrent()
            elapsed = step * beatMs + held
        }
        advance(maxOf(0, 4 * beatMs - elapsed))
        repeat(COUNT_IN_POLL_LIMIT) { if (vm.state.value.phase == RunPhase.PLAYING) advance(COUNT_IN_POLL_MS) }
        runCurrent()
    }

    @Test
    fun `a drop mid-run saves no attempt and shows Reconnecting`() =
        runRecovery {
            val vm = practice()
            awaitCountIn(vm)
            advance(Tunables.TEMPO_COUNT_IN_LEAD_MS + COUNT_IN_BEATS * P85_BEAT_MS)
            piano.press(c4)
            runCurrent()
            drop()

            val state = vm.state.value
            assertEquals(PracticeConnection.RECOVERING, state.connection)
            assertEquals(Recovery(piano.device, offerPianos = false), state.recovery)
            assertEquals(RunPhase.READY, state.phase)
            assertNull(state.finishedAttemptId)
            assertNull(attempts.get("attempt-1"))
            assertNull(metronome.running.value)
            assertEquals(0, piano.openReaders)
        }

    @Test
    fun `a drop during the count-in stops the click`() =
        runRecovery {
            val vm = practice()
            awaitCountIn(vm)
            assertNotNull(metronome.running.value)
            drop()

            assertEquals(PracticeConnection.RECOVERING, vm.state.value.connection)
            assertNull(metronome.running.value)
        }

    @Test
    fun `a drop in Wait keeps the rung`() =
        runRecovery {
            val vm = practice(TempoRung.WAIT)
            advance(300)
            piano.press(c4)
            runCurrent()
            piano.release(c4)
            runCurrent()
            assertEquals(1, vm.state.value.currentStep)
            drop()

            assertEquals(PracticeConnection.RECOVERING, vm.state.value.connection)
            assertEquals(TempoRung.WAIT, vm.state.value.rung)
            assertNull(attempts.get("attempt-1"))

            comeBack()
            val state = vm.state.value
            assertEquals(PracticeConnection.CONNECTED, state.connection)
            assertNull(state.recovery)
            assertEquals(TempoRung.WAIT, state.rung)
            assertEquals(1, state.currentStep)
            assertEquals(RunPhase.READY, state.phase)
            assertEquals(1, piano.openReaders)
        }

    private fun TestScope.tap(note: MidiNote) {
        piano.press(note)
        runCurrent()
        piano.release(note)
        runCurrent()
    }

    @Test
    fun `a Wait drop at step 2 resumes at step 2`() =
        runRecovery {
            val vm = practice(TempoRung.WAIT)
            advance(300)
            tap(c4)
            piano.press(d4) // still held when the link drops
            runCurrent()
            assertEquals(2, vm.state.value.currentStep)
            drop()
            advance(AWAY_MS)
            comeBack()

            assertEquals(2, vm.state.value.currentStep)
            assertEquals(PracticeConnection.CONNECTED, vm.state.value.connection)
            assertNull(attempts.get("attempt-1"))
            tap(e4)
            advance(Tunables.WAIT_MODE_RELEASE_TIMEOUT_MS)
            // The same run, graded as one take; the time the piano was away is neither a pause nor a held D.
            val notes = checkNotNull(attempts.get("attempt-1")).playedNotes
            val d = notes.single { it.pitch == d4 }
            val e = notes.single { it.pitch == e4 }
            assertTrue(d.upNanos - d.downNanos < AWAY_MS * ms / 2)
            assertTrue(e.downNanos - d.downNanos < AWAY_MS * ms / 2)
        }

    @Test
    fun `a chord half played at a drop is played again whole`() =
        runRecovery {
            val chords = Passages.CDE.copy(steps = NoteText.parse("C4q [D4 E4]q C4h", Passages.CDE.timeSignature))
            val vm = practice(TempoRung.WAIT, passage = chords)
            advance(300)
            tap(c4)
            piano.press(d4) // half the chord, held when the link drops
            runCurrent()
            drop()
            advance(AWAY_MS)
            comeBack()

            piano.press(e4)
            runCurrent()
            assertEquals(1, vm.state.value.currentStep) // E alone does not finish the chord, and is no mistake
            piano.press(d4)
            runCurrent()
            assertEquals(2, vm.state.value.currentStep)
            tap(c4)
            advance(Tunables.WAIT_MODE_RELEASE_TIMEOUT_MS)
            assertEquals(0, checkNotNull(attempts.get("attempt-1")).incompleteChords)
        }

    @Test
    fun `a Wait drop before the first note starts at step 0`() =
        runRecovery {
            val vm = practice(TempoRung.WAIT)
            advance(300)
            drop()
            comeBack()

            assertEquals(0, vm.state.value.currentStep)
            assertEquals(PracticeConnection.CONNECTED, vm.state.value.connection)
        }

    private fun TestScope.reconnectingVm(): PracticeViewModel {
        val vm = practice(TempoRung.WAIT)
        drop()
        return vm
    }

    @Test
    fun `reconnectNow asks connectChosen once and shows reconnecting`() =
        runRecovery {
            val vm = reconnectingVm()
            connectGate = CompletableDeferred()
            vm.reconnectNow()
            runCurrent()

            assertEquals(1, connectCalls)
            assertTrue(checkNotNull(vm.state.value.recovery).reconnecting)
            vm.reconnectNow() // one runs already
            runCurrent()
            assertEquals(1, connectCalls)

            checkNotNull(connectGate).complete(Unit)
            runCurrent()
            assertFalse(checkNotNull(vm.state.value.recovery).reconnecting)
        }

    @Test
    fun `reconnectNow on a USB piano does nothing`() =
        runRecovery {
            piano = FakePiano(clock, MidiDevice("usb:A", "USB piano", MidiTransport.USB)).apply { inputOnly = true }
            val vm = reconnectingVm()
            vm.reconnectNow()
            runCurrent()
            assertEquals(0, connectCalls)
        }

    @Test
    fun `reconnectNow outside recovery does nothing`() =
        runRecovery {
            val vm = practice(TempoRung.WAIT)
            vm.reconnectNow()
            runCurrent()
            assertEquals(0, connectCalls)
        }

    @Test
    fun `a failing reconnectNow keeps waiting`() =
        runRecovery {
            val vm = reconnectingVm()
            failConnect = true
            vm.reconnectNow()
            runCurrent()

            assertEquals(PracticeConnection.RECOVERING, vm.state.value.connection)
            assertFalse(checkNotNull(vm.state.value.recovery).reconnecting)
            failConnect = false
            comeBack()
            assertEquals(PracticeConnection.CONNECTED, vm.state.value.connection)
        }

    @Test
    fun `opening Pianos cancels a running reconnectNow`() =
        runRecovery {
            val vm = reconnectingVm()
            connectGate = CompletableDeferred()
            vm.reconnectNow()
            runCurrent()
            assertTrue(vm.openPianos())
            runCurrent()

            assertTrue(connectCancelled)
            assertFalse(checkNotNull(vm.state.value.recovery).reconnecting)
        }

    @Test
    fun `the same piano Ready again prepares the same passage and rung`() =
        runRecovery {
            val vm = practice(TempoRung.P85, RunMode.PERFORM)
            awaitCountIn(vm)
            drop()
            comeBack()

            val state = vm.state.value
            assertEquals(PracticeConnection.CONNECTED, state.connection)
            assertEquals(RunPhase.PREPARED, state.phase)
            assertEquals(TempoRung.P85, state.rung)
            assertEquals(RunMode.PERFORM, state.mode)
            assertEquals(Passages.CDE, state.passage)
            assertEquals(RepairBanner.PianoBack(piano.device.name, 85), state.repair)
            assertNull(metronome.running.value)
            assertNull(attempts.get("attempt-1"))
        }

    @Test
    fun `pedal after recovery starts one fresh count-in`() =
        runRecovery {
            settings.update { it.copy(pedalControlOn = true) }
            val vm = practice()
            awaitCountIn(vm)
            drop()
            comeBack()
            assertEquals(RunPhase.PREPARED, vm.state.value.phase)
            assertEquals(true, vm.canStartPreparedRunWithPedal.value)

            pedalTap()
            awaitCountIn(vm)
            assertNotNull(metronome.running.value)
            assertEquals(1, piano.openReaders)
        }

    @Test
    fun `a second drop signal is ignored`() =
        runRecovery {
            val vm = practice()
            drop()
            advance(Tunables.RESUME_HELP_AFTER_MS)
            assertEquals(Recovery(piano.device, offerPianos = true, dialog = true), vm.state.value.recovery)

            vm.dropped()

            assertEquals(PracticeConnection.RECOVERING, vm.state.value.connection)
            assertEquals(Recovery(piano.device, offerPianos = true, dialog = true), vm.state.value.recovery)
        }

    @Test
    fun `Open Pianos appears after 15 s`() =
        runRecovery {
            val vm = practice()
            drop()
            advanceTimeBy(Tunables.RESUME_HELP_AFTER_MS - 1)
            runCurrent()
            assertEquals(
                false,
                vm.state.value.recovery
                    ?.offerPianos,
            )

            advanceTimeBy(1)
            runCurrent()
            assertEquals(
                true,
                vm.state.value.recovery
                    ?.offerPianos,
            )
            assertEquals(PracticeConnection.RECOVERING, vm.state.value.connection)
        }

    @Test
    fun `a different piano Ready does not resume`() =
        runRecovery {
            val vm = practice()
            drop()
            piano.advertised = listOf(OTHER)
            piano.bonded = listOf(OTHER)
            piano.connect(OTHER)
            runCurrent()
            advance(Tunables.RESUME_HELP_AFTER_MS)

            assertEquals(PracticeConnection.RECOVERING, vm.state.value.connection)
            assertEquals(
                piano.device,
                vm.state.value.recovery
                    ?.device,
            )
            assertEquals(0, piano.openReaders)
        }

    @Test
    fun `back while recovering saves nothing`() =
        runRecovery {
            val vm = practice()
            awaitCountIn(vm)
            drop()
            vm.close()
            comeBack()
            advance(Tunables.RESUME_HELP_AFTER_MS)

            assertEquals(PracticeConnection.RECOVERING, vm.state.value.connection)
            assertNull(attempts.get("attempt-1"))
            assertEquals(0, piano.openReaders)
        }

    @Test
    fun `one reader after resume`() =
        runRecovery {
            practice(TempoRung.WAIT)
            assertEquals(1, piano.openReaders)
            drop()
            assertEquals(0, piano.openReaders)
            comeBack()
            assertEquals(1, piano.openReaders)
            drop()
            comeBack()
            assertEquals(1, piano.openReaders)
        }

    @Test
    fun `a spot loop resumes as the loop`() =
        runRecovery {
            val vm = practice(spot = loopBars)
            val loop = vm.state.value.spotLoop
            val rung = vm.state.value.rung
            awaitCountIn(vm)
            drop()
            comeBack()

            val state = vm.state.value
            assertEquals(RunPhase.PREPARED, state.phase)
            assertEquals(rung, state.rung)
            assertEquals(loop, state.spotLoop)
            assertEquals(Passages.CDE.slice(loopBars), state.passage)
        }

    @Test
    fun `guided repair counters survive the drop`() =
        runRecovery {
            val vm = practice(guidedStep = true)
            timedTake(vm, P85_BEAT_MS, listOf(c4, f4, e4))
            assertEquals(RunPhase.PREPARED, vm.state.value.phase)
            val loop = vm.state.value.spotLoop
            timedTake(vm, P70_BEAT_MS, listOf(c4, f4, e4))
            assertNull(vm.state.value.stuck)
            assertEquals(RunPhase.PREPARED, vm.state.value.phase)
            drop()
            comeBack()
            assertEquals(
                loop?.bars,
                vm.state.value.spotLoop
                    ?.bars,
            )

            timedTake(vm, P70_BEAT_MS, listOf(c4, f4, e4))
            assertNull(vm.state.value.stuck)
            timedTake(vm, P70_BEAT_MS, listOf(c4, f4, e4))
            assertNotNull(vm.state.value.stuck)
        }

    @Test
    fun `the dialog flag waits for the reconnect dialog delay`() =
        runRecovery {
            val vm = practice()
            drop()
            advanceTimeBy(Tunables.RECONNECT_DIALOG_DELAY_MS - 1)
            runCurrent()
            assertEquals(Recovery(piano.device, offerPianos = false, dialog = false), vm.state.value.recovery)
            advanceTimeBy(1)
            runCurrent()
            assertEquals(Recovery(piano.device, offerPianos = false, dialog = true), vm.state.value.recovery)
        }

    @Test
    fun `a wait restarted after Pianos keeps the dialog and the Pianos offer`() =
        runRecovery {
            val vm = practice()
            drop()
            advance(Tunables.RESUME_HELP_AFTER_MS)
            assertTrue(vm.openPianos())

            vm.pianosClosed()
            runCurrent()

            assertEquals(Recovery(piano.device, offerPianos = true, dialog = true), vm.state.value.recovery)
        }

    @Test
    fun `pianos open on top of the screen wait no more until they close`() =
        runRecovery {
            val vm = practice()
            assertFalse(vm.openPianos()) // nothing is waited for yet
            drop()
            assertTrue(vm.openPianos())
            assertFalse(vm.openPianos()) // the wait is already stopped
            comeBack()
            assertEquals(PracticeConnection.RECOVERING, vm.state.value.connection)
            assertEquals(0, piano.openReaders)

            vm.pianosClosed()
            vm.pianosClosed() // already waiting again: no second wait
            settle()
            assertEquals(PracticeConnection.CONNECTED, vm.state.value.connection)
            assertEquals(RunPhase.PREPARED, vm.state.value.phase)
            assertEquals(1, piano.openReaders)

            vm.pianosClosed() // not recovering: nothing to wait for
            assertEquals(1, piano.openReaders)
            assertFalse(vm.openPianos()) // the screen reads the piano again: Pianos must not open under it
        }

    @Test
    fun `a drop while the piano stays Ready resumes after the short wait`() =
        runRecovery {
            val vm = practice(TempoRung.WAIT)
            piano.unplug()
            piano.plugIn() // listed again before anyone looked: Ready never changes
            runCurrent()
            assertEquals(PracticeConnection.RECOVERING, vm.state.value.connection)
            assertEquals(0, piano.openReaders)

            settle()
            assertEquals(PracticeConnection.CONNECTED, vm.state.value.connection)
            assertEquals(1, piano.openReaders)
        }

    @Test
    fun `a Ready that does not last is waited out again`() =
        runRecovery {
            val vm = practice(TempoRung.WAIT)
            drop()
            relist()
            advanceTimeBy(Tunables.RESUME_RETRY_MS / 2)
            drop() // gone again before the short wait ended
            advanceTimeBy(Tunables.RESUME_RETRY_MS)
            runCurrent()
            assertEquals(PracticeConnection.RECOVERING, vm.state.value.connection)

            comeBack()
            assertEquals(PracticeConnection.CONNECTED, vm.state.value.connection)
            assertEquals(1, piano.openReaders)
        }

    @Test
    fun `a dropped tap run returns to the Tap cue`() =
        runRecovery {
            val vm = practice()
            vm.startTap()
            advance(Tunables.TEMPO_COUNT_IN_LEAD_MS + 100)
            assertEquals(1, piano.openReaders)
            drop()

            assertEquals(PracticeConnection.RECOVERING, vm.state.value.connection)
            assertNull(vm.state.value.tap)
            assertNull(attempts.get("attempt-1"))
            comeBack()
            assertEquals(PracticeConnection.CONNECTED, vm.state.value.connection)
            assertEquals(TapPhase.Cue(), vm.state.value.tap)
            assertEquals(TempoRung.P85, vm.state.value.rung)
            assertEquals(0, piano.openReaders)
        }

    @Test
    fun `a screen that arms itself arms the resumed take again after a silent one`() =
        runRecovery {
            val vm = practice()
            drop()
            comeBack()
            assertEquals(RunPhase.PREPARED, vm.state.value.phase)

            timedTake(vm, P85_BEAT_MS, emptyList())
            advance(Tunables.TEMPO_AUTO_START_DELAY_MS)

            assertNull(vm.state.value.repair)
            assertEquals(false, vm.state.value.phase == RunPhase.PREPARED)
        }

    @Test
    fun `a drop while paused ends the pause`() =
        runRecovery {
            val vm = practice()
            repeat(PAUSE_POLL_LIMIT) { if (!vm.state.value.paused) advance(10_000) }
            assertTrue(vm.state.value.paused)
            drop()

            assertEquals(PracticeConnection.RECOVERING, vm.state.value.connection)
            assertEquals(false, vm.state.value.paused)
        }

    private fun TestScope.pedal(value: Int) {
        piano.play(byteArrayOf(0xB0.toByte(), 64, value.toByte()))
        runCurrent()
    }

    @Test
    fun `a pedal held when the link dropped needs a release before the first tap starts`() =
        runRecovery {
            settings.update { it.copy(pedalControlOn = true) }
            val vm = practice()
            pedal(127) // down; its release may be lost with the link
            drop()
            comeBack()
            assertEquals(RunPhase.PREPARED, vm.state.value.phase)

            pedal(90) // a wobble, not a release
            pedal(0) // the release itself
            assertEquals(RunPhase.PREPARED, vm.state.value.phase)

            pedalTap() // the first genuine tap after a full release
            awaitCountIn(vm)
        }

    @Test
    fun `a failing reopen keeps one help deadline and the Reconnecting banner`() =
        runRecovery {
            val vm = practice(TempoRung.WAIT)
            failOpens = true
            piano.unplug()
            piano.plugIn() // listed again at once: Ready never changes, but nothing opens
            runCurrent()

            repeat(Tunables.RESUME_HELP_AFTER_MS.toInt() / 1_000 - 1) {
                advanceTimeBy(1_000)
                runCurrent()
                assertEquals(PracticeConnection.RECOVERING, vm.state.value.connection)
                assertEquals(
                    false,
                    vm.state.value.recovery
                        ?.offerPianos,
                )
                assertNull(vm.state.value.repair)
            }
            advanceTimeBy(1_000)
            runCurrent()
            assertEquals(
                true,
                vm.state.value.recovery
                    ?.offerPianos,
            )
            advanceTimeBy(3_000)
            runCurrent()
            assertEquals(Recovery(piano.device, offerPianos = true, dialog = true), vm.state.value.recovery)
            assertEquals(PracticeConnection.RECOVERING, vm.state.value.connection)

            failOpens = false
            settle()
            settle()
            assertEquals(PracticeConnection.CONNECTED, vm.state.value.connection)
            assertEquals(1, piano.openReaders)
        }

    @Test
    fun `the Tap cue waits for the piano to open and keeps the key letters`() =
        runRecovery {
            val vm = practice()
            val labels = vm.state.value.noteLabels
            assertNotNull(labels)
            vm.startTap()
            advance(Tunables.TEMPO_COUNT_IN_LEAD_MS + 100)
            failOpens = true
            drop()
            relist()
            advanceTimeBy(3 * Tunables.RESUME_RETRY_MS)
            runCurrent()
            assertEquals(PracticeConnection.RECOVERING, vm.state.value.connection)
            assertNull(vm.state.value.tap)

            failOpens = false
            settle()
            settle()
            assertEquals(TapPhase.Cue(), vm.state.value.tap)
            assertEquals(labels, vm.state.value.noteLabels)
        }

    @Test
    fun `a tap run that drops on a screen that cannot recover keeps the loop streak`() =
        runRecovery {
            val vm = practice(guidedStep = true, recovers = false)
            timedTake(vm, P85_BEAT_MS, listOf(c4, f4, e4))
            timedTake(vm, P70_BEAT_MS) // a clean loop take: one in the streak
            assertEquals(
                1,
                vm.state.value.spotLoop
                    ?.cleanLoops,
            )

            vm.startTap()
            advance(Tunables.TEMPO_COUNT_IN_LEAD_MS + 100)
            piano.unplug()
            runCurrent()

            assertEquals(PracticeConnection.DISCONNECTED, vm.state.value.connection)
            assertEquals(
                1,
                vm.state.value.spotLoop
                    ?.cleanLoops,
            )
        }

    private companion object {
        val OTHER = MidiDevice("ble:AA:BB:CC:DD:EE:09", "Other Piano", MidiTransport.BLUETOOTH)
        const val PAUSE_POLL_LIMIT = 40
        const val PROBE_MS = 200L
        const val AWAY_MS = 10_000L
        const val P85_BEAT_MS = 882L
        const val P70_BEAT_MS = 1_071L
    }
}
