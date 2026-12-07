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
import pianoanchor.core.model.MidiNote
import pianoanchor.core.model.RunMode
import pianoanchor.engine.Tunables
import pianoanchor.engine.content.Curriculum
import pianoanchor.engine.content.Passages
import pianoanchor.engine.guidance.slice
import pianoanchor.engine.learner.LearnerModel
import pianoanchor.engine.lesson.NoteLabelsUseCase
import pianoanchor.engine.matcher.ClimbStep
import pianoanchor.engine.matcher.TempoRung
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
 * The tempo ladder climbs on the practice screen (`docs/algorithms/guidance.md`, "Ladder climb"). CDE is written at
 * 80 BPM: at 60 % a beat is 1250 ms, at 100 % 750 ms.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class PracticeViewModelClimbTest {
    private val dispatcher = StandardTestDispatcher()
    private val clock = FakeClock(5_000_000_000)
    private val piano = FakePiano(clock).apply { inputOnly = true }
    private val attempts = FakeAttemptRepository()
    private val settings = FakeSettingsRepository()
    private val metronome = FakeMetronome(clock)
    private val learner = LearnerModel(Curriculum.graph, FakeLearnerRepository())
    private val c4 = MidiNote(60)
    private val d4 = MidiNote(62)
    private val e4 = MidiNote(64)
    private val f4 = MidiNote(65)
    private val ms = 1_000_000L
    private val bannerMs = Tunables.LADDER_BANNER_MS
    private val autoStartMs = Tunables.TEMPO_AUTO_START_DELAY_MS
    private var ids = 0
    private val opened = mutableListOf<PracticeViewModel>()

    @BeforeTest
    fun setUp() = Dispatchers.setMain(dispatcher)

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.practice(
        rung: TempoRung = TempoRung.WAIT,
        mode: RunMode = RunMode.PRACTICE,
        guidedStep: Boolean = false,
        climbs: Boolean = !guidedStep,
        spot: BarRange? = null,
    ): PracticeViewModel =
        PracticeViewModel(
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
            climbs = climbs,
            guidedStep = guidedStep,
            spot = spot,
            pieceId = Passages.CDE.id,
            analysisDispatcher = dispatcher,
        ) {
            "attempt-${++ids}"
        }.also {
            opened += it
            runCurrent()
        }

    private fun runClimbs(body: suspend TestScope.() -> Unit) =
        runTest(dispatcher) {
            try {
                body()
            } finally {
                opened.forEach { it.close() }
            }
        }

    private fun TestScope.advance(ms: Long) {
        repeat((ms / 50).toInt()) {
            clock.advanceNanos(50 * this@PracticeViewModelClimbTest.ms)
            advanceTimeBy(50)
            runCurrent()
        }
    }

    private fun TestScope.press(note: MidiNote) {
        piano.press(note)
        piano.release(note)
        runCurrent()
    }

    /** A wait-mode run of C, D, E with [wrong] a wrong key first. */
    private fun TestScope.waitRun(wrong: MidiNote? = null) {
        wrong?.let {
            advance(300)
            press(it)
        }
        listOf(c4, d4, e4).forEach {
            advance(300)
            press(it)
        }
    }

    private val maxWaitSteps = 400

    /** The lead and the count-in: two bars of 4/4 below 60 pulses a minute (a beat over a second), else one. */
    private fun countInMs(beatMs: Long) =
        Tunables.TEMPO_COUNT_IN_LEAD_MS + (if (beatMs > 1_000) COUNT_IN_BEATS else 4) * beatMs

    @Test
    fun `a spot loop shows the strip even where the run does not climb`() =
        runClimbs {
            val vm = practice(climbs = false, spot = BarRange(1, 1))

            assertTrue(vm.state.value.stripEligible)
            assertFalse(practice(climbs = false).state.value.stripEligible)
        }

    @Test
    fun `clean guided Wait prepares first timed rung and explicit start is idempotent`() =
        runClimbs {
            settings.update { it.copy(pedalControlOn = false) }
            val vm = practice(guidedStep = true)
            waitRun()
            advance(autoStartMs + 1_000)

            assertEquals(TempoRung.P60, vm.state.value.rung)
            assertEquals(RunPhase.PREPARED, vm.state.value.phase)
            assertEquals(setOf(TempoRung.WAIT), vm.state.value.climbedFrom)
            assertTrue(vm.state.value.stripEligible)
            assertNotNull(attempts.get("attempt-1"))
            assertNull(metronome.running.value)
            assertFalse(vm.canStartPreparedRunWithPedal.value)

            vm.startPreparedRun()
            vm.startPreparedRun()
            runCurrent()
            assertEquals(RunPhase.READY, vm.state.value.phase)
            assertNull(metronome.running.value)

            advance(Tunables.TEMPO_AUTO_START_DELAY_MS)
            assertEquals(RunPhase.COUNT_IN, vm.state.value.phase)
            assertNotNull(metronome.running.value)
        }

    @Test
    fun `the safe Start key is swallowed until a fresh release starts once`() =
        runClimbs {
            val startKey = MidiNote(108)
            settings.update { it.copy(startKey = startKey.number, pedalControlOn = false) }
            val vm = practice(guidedStep = true)
            waitRun()
            assertEquals(RunPhase.PREPARED, vm.state.value.phase)
            assertEquals(startKey.number, vm.preparedStartKey.value)

            piano.release(startKey)
            piano.press(startKey)
            runCurrent()
            assertEquals(RunPhase.PREPARED, vm.state.value.phase)
            assertFalse(startKey in vm.state.value.keysDown)
            assertFalse(startKey in vm.state.value.wrongKeys)
            piano.release(startKey)
            runCurrent()
            assertEquals(RunPhase.READY, vm.state.value.phase)
            assertNull(vm.preparedStartKey.value)
            press(startKey)
            assertEquals(RunPhase.READY, vm.state.value.phase)
        }

    @Test
    fun `Start remains available when the assignment could collide with the music`() =
        runClimbs {
            settings.update { it.copy(startKey = c4.number, pedalControlOn = false) }
            val vm = practice(guidedStep = true)
            waitRun()
            assertEquals(RunPhase.PREPARED, vm.state.value.phase)
            assertNull(vm.preparedStartKey.value)
            piano.press(c4)
            runCurrent()
            assertTrue(c4 in vm.state.value.keysDown)
            piano.release(c4)
            runCurrent()
            assertEquals(RunPhase.PREPARED, vm.state.value.phase)
            vm.startPreparedRun()
            runCurrent()
            assertEquals(RunPhase.READY, vm.state.value.phase)
        }

    @Test
    fun `link recovery discards a partial Start key tap`() =
        runClimbs {
            val key = MidiNote(108)
            settings.update { it.copy(startKey = key.number) }
            val vm = practice(guidedStep = true)
            waitRun()
            piano.press(key)
            runCurrent()
            piano.dropLink()
            piano.release(key)
            runCurrent()
            assertEquals(RunPhase.PREPARED, vm.state.value.phase)
            press(key)
            assertEquals(RunPhase.READY, vm.state.value.phase)
        }

    @Test
    fun `fresh pedal release starts the prepared rung without starting on the press`() =
        runClimbs {
            val vm = practice(guidedStep = true)
            waitRun()
            runCurrent()
            assertEquals(RunPhase.PREPARED, vm.state.value.phase)
            assertEquals(true, vm.canStartPreparedRunWithPedal.value)

            piano.press(f4)
            runCurrent()
            piano.release(f4)
            runCurrent()
            assertEquals(RunPhase.PREPARED, vm.state.value.phase)
            assertNull(metronome.running.value)

            piano.play(byteArrayOf(0xB0.toByte(), 64, 127))
            runCurrent()
            assertEquals(RunPhase.PREPARED, vm.state.value.phase)
            piano.play(byteArrayOf(0xB0.toByte(), 64, 0))
            runCurrent()
            assertEquals(RunPhase.READY, vm.state.value.phase)
            assertFalse(vm.canStartPreparedRunWithPedal.value)
        }

    @Test
    fun `a pedal held through Wait completion must release before a fresh tap can start`() =
        runClimbs {
            val vm = practice(guidedStep = true)
            advance(300)
            press(c4)
            advance(300)
            press(d4)
            advance(300)
            piano.press(e4)
            runCurrent()
            piano.play(byteArrayOf(0xB0.toByte(), 64, 127))
            runCurrent()
            piano.release(e4)
            runCurrent()
            advance(Tunables.WAIT_MODE_RELEASE_TIMEOUT_MS)
            assertEquals(RunPhase.PREPARED, vm.state.value.phase)

            piano.play(byteArrayOf(0xB0.toByte(), 64, 127))
            runCurrent()
            assertEquals(RunPhase.PREPARED, vm.state.value.phase)
            piano.play(byteArrayOf(0xB0.toByte(), 64, 0))
            runCurrent()
            assertEquals(RunPhase.PREPARED, vm.state.value.phase)
            piano.play(byteArrayOf(0xB0.toByte(), 64, 127))
            runCurrent()
            piano.play(byteArrayOf(0xB0.toByte(), 64, 0))
            runCurrent()
            assertEquals(RunPhase.READY, vm.state.value.phase)
        }

    @Test
    fun `dirty guided Wait keeps the existing results flow`() =
        runClimbs {
            val vm = practice(guidedStep = true)
            waitRun(wrong = f4)
            runCurrent()

            assertEquals(TempoRung.WAIT, vm.state.value.rung)
            assertEquals(RunPhase.READY, vm.state.value.phase)
            assertEquals("attempt-1", vm.state.value.finishedAttemptId)
            assertFalse(vm.canStartPreparedRunWithPedal.value)
        }

    @Test
    fun `retrying a clean guided Wait save enters prepared readiness`() =
        runClimbs {
            val vm = practice(guidedStep = true)
            attempts.failing = true
            waitRun()
            assertTrue(vm.state.value.saveFailed)

            attempts.failing = false
            vm.retrySave()
            runCurrent()

            assertNotNull(attempts.get("attempt-1"))
            assertEquals(TempoRung.P60, vm.state.value.rung)
            assertEquals(RunPhase.PREPARED, vm.state.value.phase)
        }

    @Test
    fun `cancelling prepared readiness by changing rung ignores later start intent`() =
        runClimbs {
            val vm = practice(guidedStep = true)
            waitRun()
            runCurrent()
            assertEquals(RunPhase.PREPARED, vm.state.value.phase)

            vm.selectRung(TempoRung.P70)
            runCurrent()
            vm.startPreparedRun()
            runCurrent()

            assertEquals(TempoRung.P70, vm.state.value.rung)
            assertEquals(RunPhase.READY, vm.state.value.phase)
        }

    @Test
    fun `timed attempt begins after guided Wait and alone finishes the step`() =
        runClimbs {
            val vm = practice(guidedStep = true)
            waitRun()
            runCurrent()
            vm.startPreparedRun()
            advance(Tunables.TEMPO_AUTO_START_DELAY_MS)
            assertEquals(RunPhase.COUNT_IN, vm.state.value.phase)

            val beatMs = 1_250L
            timedRun(vm, beatMs)
            runCurrent()

            assertEquals("attempt-2", vm.state.value.finishedAttemptId)
            assertNull(attempts.get("attempt-1")?.tempoBpm)
            assertEquals(48, attempts.get("attempt-2")?.tempoBpm)
        }

    /** Moves on until the run's count-in begins (the run arms itself behind its banner, if any). */
    private fun TestScope.awaitCountIn(vm: PracticeViewModel) {
        repeat(maxWaitSteps) { if (vm.state.value.phase != RunPhase.COUNT_IN) advance(50) }
        assertEquals(RunPhase.COUNT_IN, vm.state.value.phase)
    }

    /**
     * A timed run from the moment the count-in begins; [beatMs] is the rung's beat. [plays] is what is played at each
     * step (null: not played): quarter notes are held most of a beat and E (a half note) two beats, so all of C, D, E
     * make a clean run. Returns at the run's end.
     */
    private fun TestScope.timedRun(
        vm: PracticeViewModel,
        beatMs: Long,
        plays: List<MidiNote?> = listOf(c4, d4, e4),
    ) {
        advance(countInMs(beatMs))
        var elapsed = 0L
        plays.forEachIndexed { step, note ->
            if (note == null) return@forEachIndexed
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
        repeat(maxWaitSteps) { if (vm.state.value.phase == RunPhase.PLAYING) advance(50) }
    }

    private fun PracticeViewModel.banner() = state.value.climb?.step

    @Test
    fun `a first clean wait run banners one of three and arms the same rung`() =
        runClimbs {
            val vm = practice()
            waitRun()

            assertEquals(ClimbStep.Again(TempoRung.WAIT, 1), vm.banner())
            assertEquals(
                null,
                vm.state.value.climb
                    ?.bpm,
            )
            assertEquals(TempoRung.WAIT, vm.state.value.rung)
            assertNull(vm.state.value.finishedAttemptId)
            assertNotNull(attempts.get("attempt-1"))
            assertEquals(0, vm.state.value.currentStep)
        }

    @Test
    fun `a key on a wait rung ends the banner and counts as the first note`() =
        runClimbs {
            val vm = practice()
            waitRun()
            advance(300)
            press(c4)

            assertNull(vm.banner())
            assertEquals(1, vm.state.value.currentStep)
        }

    @Test
    fun `the wait message stays through the timeout and a wrong key until the first accepted note`() =
        runClimbs {
            val vm = practice()
            waitRun()
            advance(bannerMs + 500)
            assertNotNull(vm.banner())
            press(f4)
            assertNotNull(vm.banner())
            press(c4)
            assertNull(vm.banner())
        }

    @Test
    fun `three clean wait runs climb to the slowest timed rung with no Results`() =
        runClimbs {
            val vm = practice()
            repeat(3) { waitRun() }

            assertEquals(ClimbStep.Up(TempoRung.P60), vm.banner())
            assertEquals(
                48,
                vm.state.value.climb
                    ?.bpm,
            )
            assertEquals(TempoRung.P60, vm.state.value.rung)
            assertEquals(setOf(TempoRung.WAIT), vm.state.value.climbedFrom)
            assertTrue(vm.state.value.stripEligible)
            assertNull(vm.state.value.finishedAttemptId)
            assertEquals(3, (1..ids).count { attempts.get("attempt-$it") != null })

            // The arming delay is over and the count-in runs, yet the message stays until the first written onset.
            advance(bannerMs + autoStartMs)
            assertNotNull(vm.banner())
            assertEquals(RunPhase.COUNT_IN, vm.state.value.phase)
        }

    @Test
    fun `a key during a timed banner shortens the wait and the message stays`() =
        runClimbs {
            val vm = practice()
            repeat(3) { waitRun() }
            advance(500)
            press(c4)

            assertNotNull(vm.banner())
            advance(autoStartMs)
            assertEquals(RunPhase.COUNT_IN, vm.state.value.phase)
        }

    @Test
    fun `a rung change starts the clean streak again`() =
        runClimbs {
            val vm = practice()
            repeat(2) { waitRun() }
            vm.selectRung(TempoRung.WAIT)
            runCurrent()
            waitRun()

            assertEquals(ClimbStep.Again(TempoRung.WAIT, 1), vm.banner())
        }

    @Test
    fun `three clean runs at the top rung end on Results as ladder done`() =
        runClimbs {
            val vm = practice(TempoRung.P100)
            awaitCountIn(vm)
            timedRun(vm, 750)
            assertEquals(ClimbStep.Again(TempoRung.P100, 1), vm.banner())
            assertNull(vm.state.value.finishedAttemptId)
            awaitCountIn(vm)
            timedRun(vm, 750)
            awaitCountIn(vm)
            timedRun(vm, 750)

            assertEquals("attempt-3", vm.state.value.finishedAttemptId)
            assertEquals(true, vm.state.value.finishedLadderDone)
        }

    @Test
    fun `a practice run with slips loops the worst bars one rung slower, in place`() =
        runClimbs {
            val vm = practice(TempoRung.P60)
            awaitCountIn(vm)
            timedRun(vm, 1_250, listOf(c4, d4, f4)) // E replaced by a wrong F

            val fix = assertNotNull(vm.banner() as? ClimbStep.FixSpot)
            assertEquals(ClimbStep.FixSpot(BarRange(1, 1), TempoRung.WAIT), fix)
            assertNull(vm.state.value.finishedAttemptId)
            assertNotNull(attempts.get("attempt-1"))

            // The loop is already in place, armed behind the banner.
            assertEquals(SpotLoopState(BarRange(1, 1), TempoRung.P60, auto = true), vm.state.value.spotLoop)
            assertEquals(TempoRung.WAIT, vm.state.value.rung)
            assertEquals("${Passages.CDE.id}#bars1-1", vm.state.value.passage.id)
            assertNull(vm.state.value.finishedAttemptId)

            // A key ends the banner and counts as the loop's first note.
            advance(300)
            press(c4)
            assertNull(vm.banner())
            assertEquals(1, vm.state.value.currentStep)
            advance(300)
            press(d4)
            advance(300)
            press(e4)

            // One more clean loop: the whole piece comes back at the rung it left, behind its banner.
            waitRun()
            assertNull(vm.state.value.spotLoop)
            assertEquals(
                BarRange(1, 1),
                vm.state.value.climb
                    ?.wholeAgain,
            )
            assertEquals(Passages.CDE.id, vm.state.value.passage.id)
            assertEquals(TempoRung.P60, vm.state.value.rung)
            assertNull(vm.state.value.finishedAttemptId)
            // Loops are saved under the piece with their spot; the whole run after them climbs again.
            assertEquals(BarRange(1, 1), assertNotNull(attempts.get("attempt-2")).spot)
        }

    @Test
    fun `keep looping during the whole-piece banner goes back to the loop`() =
        runClimbs {
            val vm = practice()
            waitRun(wrong = f4)
            repeat(Tunables.SPOT_LOOP_CLEAN_TARGET) { waitRun() }
            assertEquals(
                BarRange(1, 1),
                vm.state.value.climb
                    ?.wholeAgain,
            )

            vm.keepLooping()
            runCurrent()

            assertNull(vm.banner())
            assertEquals(
                0,
                vm.state.value.spotLoop
                    ?.cleanLoops,
            )
            assertEquals("${Passages.CDE.id}#bars1-1", vm.state.value.passage.id)
        }

    @Test
    fun `a perform run with slips ends on Results`() =
        runClimbs {
            val vm = practice(TempoRung.P60, RunMode.PERFORM)
            awaitCountIn(vm)
            timedRun(vm, 1_250, listOf(c4))

            assertEquals("attempt-1", vm.state.value.finishedAttemptId)
            assertEquals(false, vm.state.value.finishedLadderDone)
            assertNull(vm.banner())
        }
}
