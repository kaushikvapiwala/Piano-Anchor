package pianoanchor.feature.practice

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
import pianoanchor.core.model.MidiNote
import pianoanchor.core.model.MidiTransport
import pianoanchor.core.model.RunMode
import pianoanchor.engine.Tunables
import pianoanchor.engine.content.Curriculum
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
@OptIn(ExperimentalCoroutinesApi::class)
class PracticeViewModelRecoveryTest {
    private val dispatcher = StandardTestDispatcher()
    private val clock = FakeClock(5_000_000_000)
    private val piano = FakePiano(clock).apply { inputOnly = true }
    private val attempts = FakeAttemptRepository()
    private val settings = FakeSettingsRepository()
    private val metronome = FakeMetronome(clock)
    private val learner = LearnerModel(Curriculum.graph, FakeLearnerRepository())
    private val autoConnect = PianoAutoConnect(piano, piano, settings)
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

    private fun TestScope.practice(
        rung: TempoRung = TempoRung.P85,
        mode: RunMode = RunMode.PRACTICE,
        spot: BarRange? = null,
        guidedStep: Boolean = false,
    ): PracticeViewModel {
        autoConnect.start(backgroundScope)
        runCurrent()
        return PracticeViewModel(
            piano.device,
            spot?.let { Passages.CDE.slice(it) } ?: Passages.CDE,
            piano,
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
            autoConnect = autoConnect,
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

    /** [relist], then the short wait the screen makes before it reopens the piano. */
    private fun TestScope.comeBack() {
        relist()
        advanceTimeBy(Tunables.RESUME_RETRY_MS)
        runCurrent()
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
            assertEquals(0, state.currentStep)
            assertEquals(RunPhase.READY, state.phase)
            assertEquals(1, piano.openReaders)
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
            assertEquals(Recovery(piano.device, offerPianos = true), vm.state.value.recovery)

            vm.dropped()

            assertEquals(PracticeConnection.RECOVERING, vm.state.value.connection)
            assertEquals(Recovery(piano.device, offerPianos = true), vm.state.value.recovery)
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
            advanceTimeBy(Tunables.RESUME_RETRY_MS)
            runCurrent()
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

            advanceTimeBy(Tunables.RESUME_RETRY_MS)
            runCurrent()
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
            assertEquals(TapPhase.Cue, vm.state.value.tap)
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

    @Test
    fun `a pedal held when the link dropped does not block the first tap after resume`() =
        runRecovery {
            settings.update { it.copy(pedalControlOn = true) }
            val vm = practice()
            piano.play(byteArrayOf(0xB0.toByte(), 64, 127)) // pedal down; its release is lost with the link
            runCurrent()
            drop()
            comeBack()
            assertEquals(RunPhase.PREPARED, vm.state.value.phase)

            pedalTap()
            awaitCountIn(vm)
        }

    private companion object {
        val OTHER = MidiDevice("ble:AA:BB:CC:DD:EE:09", "Other Piano", MidiTransport.BLUETOOTH)
        const val PAUSE_POLL_LIMIT = 40
        const val P85_BEAT_MS = 882L
        const val P70_BEAT_MS = 1_071L
    }
}
