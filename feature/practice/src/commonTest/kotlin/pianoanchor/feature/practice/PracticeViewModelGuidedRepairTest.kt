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
import pianoanchor.core.model.Passage
import pianoanchor.core.model.RunMode
import pianoanchor.core.model.TICKS_PER_QUARTER
import pianoanchor.engine.Tunables
import pianoanchor.engine.content.Curriculum
import pianoanchor.engine.content.Passages
import pianoanchor.engine.guidance.slice
import pianoanchor.engine.learner.LearnerModel
import pianoanchor.engine.lesson.ChordChangeKind
import pianoanchor.engine.lesson.EntrySlip
import pianoanchor.engine.lesson.LeftHandSlip
import pianoanchor.engine.lesson.NoteLabelsUseCase
import pianoanchor.engine.lesson.RestEntry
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
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

/**
 * A Today guided step repairs its slips in place (`docs/algorithms/guidance.md`, "Guided repair"). CDE is written at
 * 80 BPM: at 60 % a beat is 1250 ms, at 70 % 1071 ms, at 85 % 882 ms.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class PracticeViewModelGuidedRepairTest {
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
        guidedStep: Boolean = true,
        pieceId: String = Passages.CDE.id,
        music: Passage = Passages.CDE,
        lessonTry: Boolean = false,
    ): PracticeViewModel =
        PracticeViewModel(
            piano.device,
            music,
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
            pieceId = pieceId,
            climbs = !guidedStep,
            guidedStep = guidedStep,
            lessonTry = lessonTry,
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
            clock.advanceNanos(50 * this@PracticeViewModelGuidedRepairTest.ms)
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

    private val slips = listOf(c4, f4, e4)

    private fun TestScope.awaitCountIn(vm: PracticeViewModel) {
        repeat(maxWaitSteps) { if (vm.state.value.phase != RunPhase.COUNT_IN) advance(50) }
        assertEquals(RunPhase.COUNT_IN, vm.state.value.phase)
    }

    private fun TestScope.timedRun(
        vm: PracticeViewModel,
        beatMs: Long,
        plays: List<MidiNote?> = listOf(c4, d4, e4),
        lateMs: Long = 0,
    ) {
        advance(countInMs(beatMs))
        var elapsed = 0L
        plays.forEachIndexed { step, note ->
            if (note == null) return@forEachIndexed
            advance(step * beatMs + lateMs - elapsed)
            val held = if (note == e4) 2 * beatMs else beatMs * 72 / 100 / 50 * 50
            piano.press(note)
            runCurrent()
            advance(held)
            piano.release(note)
            runCurrent()
            elapsed = step * beatMs + lateMs + held
        }
        advance(maxOf(0, 4 * beatMs - elapsed))
        repeat(maxWaitSteps) { if (vm.state.value.phase == RunPhase.PLAYING) advance(50) }
    }

    /** One take of the prepared or first run: starts it (when prepared), counts in and plays [plays]. */
    private fun TestScope.take(
        vm: PracticeViewModel,
        beatMs: Long,
        plays: List<MidiNote?> = listOf(c4, d4, e4),
        lateMs: Long = 0,
    ) {
        if (vm.state.value.phase == RunPhase.PREPARED) vm.startPreparedRun()
        runCurrent()
        awaitCountIn(vm)
        timedRun(vm, beatMs, plays, lateMs)
        runCurrent()
    }

    private fun TestScope.playRestPhrase(
        vm: PracticeViewModel,
        earlyEntry: Boolean = false,
    ) {
        if (vm.state.value.phase == RunPhase.PREPARED) vm.startPreparedRun()
        runCurrent()
        awaitCountIn(vm)
        val state = vm.state.value
        val anchor = assertNotNull(state.anchorNanos)
        val bpm = assertNotNull(state.rung.bpm(state.passage))
        val beat = 60_000_000_000L / bpm

        fun waitUntil(whenNanos: Long) {
            val wait = ((whenNanos - clock.nowNanos() + 50 * ms - 1) / (50 * ms)).coerceAtLeast(0)
            advance(wait * 50)
        }
        state.passage.steps.forEachIndexed { index, step ->
            val note = step.notes.single()
            val timingSlip = if (earlyEntry && index == 2) 200 * ms else 0
            val onset = anchor + beat * step.onsetTicks / TICKS_PER_QUARTER - timingSlip
            waitUntil(onset)
            piano.press(note.pitch)
            runCurrent()
            waitUntil(onset + beat * note.lengthTicks / TICKS_PER_QUARTER)
            piano.release(note.pitch)
            runCurrent()
        }
        repeat(maxWaitSteps) { if (vm.state.value.phase == RunPhase.PLAYING) advance(50) }
    }

    @Test
    fun anEarlyRestEntryLoopsOneBarThenReturnsToTheWholePhrase() =
        runClimbs {
            val rest = assertNotNull(Curriculum.passage("builtin:rest-steps"))
            val vm = practice(TempoRung.P70, pieceId = rest.id, music = rest, lessonTry = true)
            playRestPhrase(vm, earlyEntry = true)
            val bars = BarRange(1, 1)
            assertEquals(RepairBanner.Slips(bars, 60, RestEntry(1, EntrySlip.EARLY)), vm.state.value.repair)
            assertEquals(
                bars,
                vm.state.value.spotLoop
                    ?.bars,
            )

            repeat(Tunables.SPOT_LOOP_CLEAN_TARGET) { playRestPhrase(vm) }

            assertEquals(RepairBanner.WholePiece(bars, 70), vm.state.value.repair)
            assertEquals(rest, vm.state.value.passage)
        }

    private data class KeyEvent(
        val at: Long,
        val pitch: MidiNote,
        val down: Boolean,
    )

    private fun TestScope.playPolyphonicPhrase(
        vm: PracticeViewModel,
        late: MidiNote? = null,
        lateChord: Int? = null,
    ) {
        if (vm.state.value.phase == RunPhase.PREPARED) vm.startPreparedRun()
        runCurrent()
        awaitCountIn(vm)
        val state = vm.state.value
        val anchor = assertNotNull(state.anchorNanos)
        val beat = 60_000_000_000L / assertNotNull(state.rung.bpm(state.passage))
        val events =
            state.passage.steps
                .flatMap { step ->
                    step.notes.flatMap { note ->
                        val shifted =
                            step.onsetTicks == lateChord ||
                                (step.onsetTicks == state.passage.timeSignature.barTicks && late == note.pitch)
                        val slip = if (shifted) 450 * ms else 0
                        val down = anchor + beat * step.onsetTicks / TICKS_PER_QUARTER + slip
                        val up = down - slip + beat * note.lengthTicks / TICKS_PER_QUARTER - 50 * ms
                        listOf(KeyEvent(down, note.pitch, true), KeyEvent(up, note.pitch, false))
                    }
                }.sortedBy(KeyEvent::at)
        for (event in events) {
            val delay = ((event.at - clock.nowNanos() + 50 * ms - 1) / (50 * ms)).coerceAtLeast(0)
            advance(delay * 50)
            if (event.down) piano.press(event.pitch) else piano.release(event.pitch)
            runCurrent()
        }
        repeat(maxWaitSteps) { if (vm.state.value.phase == RunPhase.PLAYING) advance(50) }
    }

    @Test
    fun aLeftHandSlipLoopsLeftThenBothHandsThenTheWholePhrase() =
        runClimbs {
            val music = assertNotNull(Curriculum.passage("builtin:steady-left"))
            val vm = practice(TempoRung.P70, music = music, pieceId = music.id, lessonTry = true)
            val bars = BarRange(2, 2)

            playPolyphonicPhrase(vm, late = MidiNote(48))
            assertEquals(RepairBanner.Slips(bars, 60, left = LeftHandSlip(2, EntrySlip.LATE)), vm.state.value.repair)
            assertTrue(
                vm.state.value.passage.steps
                    .all { step -> step.pitches.all { it.number < 60 } },
            )

            repeat(Tunables.SPOT_LOOP_CLEAN_TARGET) { playPolyphonicPhrase(vm) }
            assertEquals(RepairBanner.BothHands(60), vm.state.value.repair)
            assertTrue(
                vm.state.value.passage.steps
                    .any { step -> step.pitches.any { it.number >= 60 } },
            )

            repeat(Tunables.SPOT_LOOP_CLEAN_TARGET) { playPolyphonicPhrase(vm) }
            assertEquals(RepairBanner.WholePiece(bars, 70), vm.state.value.repair)
            assertEquals(music, vm.state.value.passage)
        }

    @Test
    fun aRightHandSlipLoopsBothHandsTogether() =
        runClimbs {
            val music = assertNotNull(Curriculum.passage("builtin:steady-left")).slice(BarRange(1, 2))
            val vm = practice(TempoRung.P70, music = music, pieceId = music.id, lessonTry = true)

            playPolyphonicPhrase(vm, late = MidiNote(67))
            val repair =
                assertIs<RepairBanner.Slips>(
                    vm.state.value.repair,
                    "phase=${vm.state.value.phase}, band=${vm.state.value.finishedBand}",
                )
            assertNull(repair.left)
            assertTrue(
                vm.state.value.passage.steps
                    .any { step -> step.pitches.any { it.number >= 60 } },
            )
        }

    @Test
    fun aChordTryGoesFromWaitToATwoBeatRepairAndBack() =
        runClimbs {
            val music = assertNotNull(Curriculum.passage("builtin:change-on-the-beat"))
            val vm = practice(music = music, pieceId = music.id, lessonTry = true)
            assertEquals(TempoRung.WAIT, vm.state.value.rung)
            for (step in music.steps) {
                advance(400)
                step.pitches.forEach { piano.press(it) }
                runCurrent()
                step.pitches.forEach { piano.release(it) }
                runCurrent()
            }
            assertEquals(RunPhase.PREPARED, vm.state.value.phase)
            assertEquals(TempoRung.P70, vm.state.value.rung)
            playPolyphonicPhrase(vm, lateChord = music.steps[1].onsetTicks)
            val repair = assertIs<RepairBanner.Slips>(vm.state.value.repair)
            assertEquals("G", repair.chord?.chord)
            assertEquals(ChordChangeKind.LATE, repair.chord?.kind)
            assertEquals(TempoRung.P60, vm.state.value.rung)
            assertEquals(2 * TICKS_PER_QUARTER, vm.state.value.passage.timeSignature.barTicks)
            repeat(Tunables.SPOT_LOOP_CLEAN_TARGET) { playPolyphonicPhrase(vm) }
            assertEquals(TempoRung.P70, vm.state.value.rung)
            assertEquals(music, vm.state.value.passage)
        }

    private val p85 = 882L
    private val p70 = 1_071L
    private val p60 = 1_250L

    @Test
    fun `a clean guided timed take sets finishedAttemptId`() =
        runClimbs {
            val vm = practice(TempoRung.P85)
            take(vm, p85)

            assertEquals("attempt-1", vm.state.value.finishedAttemptId)
            assertNull(vm.state.value.repair)
        }

    @Test
    fun `a take with slips prepares the weak-bar loop one rung slower and does not start it`() =
        runClimbs {
            val vm = practice(TempoRung.P85)
            take(vm, p85, slips)
            advance(autoStartMs + 2_000)

            val state = vm.state.value
            assertNull(state.finishedAttemptId)
            assertEquals(RunPhase.PREPARED, state.phase)
            assertEquals(TempoRung.P70, state.rung)
            assertEquals(RepairBanner.Slips(BarRange(1, 1), 70), state.repair)
            assertEquals(BarRange(1, 1), state.spotLoop?.bars)
            assertNull(metronome.running.value)
            assertNotNull(attempts.get("attempt-1"))
        }

    @Test
    fun `start after the banner plays the loop`() =
        runClimbs {
            val vm = practice(TempoRung.P85)
            take(vm, p85, slips)
            vm.startPreparedRun()
            advance(autoStartMs)

            assertEquals(RunPhase.COUNT_IN, vm.state.value.phase)
            assertNull(vm.state.value.repair)
            assertNotNull(metronome.running.value)
        }

    @Test
    fun `a silent loop take is prepared again and waits for Start`() =
        runClimbs {
            val vm = slippedToLoop()
            take(vm, p70, listOf(null, null, null))
            advance(autoStartMs + 2_000)

            val state = vm.state.value
            assertEquals(RunPhase.PREPARED, state.phase)
            assertEquals(RepairBanner.Slips(BarRange(1, 1), 70), state.repair)
            assertNull(metronome.running.value)
            assertNull(attempts.get("attempt-2"))
        }

    private fun TestScope.slippedToLoop(): PracticeViewModel {
        val vm = practice(TempoRung.P85)
        take(vm, p85, slips)
        assertEquals(RunPhase.PREPARED, vm.state.value.phase)
        return vm
    }

    @Test
    fun `two clean loop takes prepare the full phrase at the original rung`() =
        runClimbs {
            val vm = slippedToLoop()
            take(vm, p70)
            assertEquals(RunPhase.PREPARED, vm.state.value.phase)
            assertEquals(TempoRung.P70, vm.state.value.rung)
            assertEquals(RepairBanner.OneMore(70), vm.state.value.repair)
            assertEquals(
                1,
                vm.state.value.spotLoop
                    ?.cleanLoops,
            )
            take(vm, p70)

            val state = vm.state.value
            assertEquals(RunPhase.PREPARED, state.phase)
            assertEquals(TempoRung.P85, state.rung)
            assertEquals(RepairBanner.WholePiece(BarRange(1, 1), 85), state.repair)
            assertNull(state.spotLoop)
            assertFalse(state.spotLoop?.offerFull == true)
            assertNull(state.finishedAttemptId)

            take(vm, p85)
            assertEquals("attempt-4", vm.state.value.finishedAttemptId)
        }

    @Test
    fun `slips on the whole phrase again loop the weak bars again`() =
        runClimbs {
            val vm = slippedToLoop()
            take(vm, p70)
            take(vm, p70)
            take(vm, p85, slips)

            assertEquals(TempoRung.P70, vm.state.value.rung)
            assertEquals(
                0,
                vm.state.value.spotLoop
                    ?.cleanLoops,
            )
            assertEquals(RunPhase.PREPARED, vm.state.value.phase)
        }

    @Test
    fun `a take with slips and no weak spot prepares the same rung again`() =
        runClimbs {
            // An id that names a sight-reading exercise has no spot to loop, however the take went.
            val vm = practice(TempoRung.P85, pieceId = "sight:1:1")
            take(vm, p85, slips)

            assertNull(vm.state.value.finishedAttemptId)
            assertEquals(RunPhase.PREPARED, vm.state.value.phase)
            assertEquals(TempoRung.P85, vm.state.value.rung)
            assertEquals(RepairBanner.OneMore(85), vm.state.value.repair)
            assertNull(vm.state.value.spotLoop)
        }

    private fun TestScope.stuck(): PracticeViewModel {
        val vm = slippedToLoop()
        repeat(Tunables.GUIDED_REPAIR_TRIES) { take(vm, p70, slips) }
        return vm
    }

    @Test
    fun `three failed loop takes show the stuck card`() =
        runClimbs {
            val vm = slippedToLoop()
            repeat(Tunables.GUIDED_REPAIR_TRIES - 1) {
                take(vm, p70, slips)
                assertEquals(RunPhase.PREPARED, vm.state.value.phase)
                assertNull(vm.state.value.stuck)
            }
            take(vm, p70, slips)

            assertEquals(
                TempoRung.P60,
                vm.state.value.stuck
                    ?.slower,
            )
            assertEquals(
                "attempt-$ids",
                vm.state.value.stuck
                    ?.attemptId,
            )
            assertNull(vm.state.value.finishedAttemptId)
            assertNull(metronome.running.value)
        }

    @Test
    fun `a clean loop take starts the failed count again`() =
        runClimbs {
            val vm = slippedToLoop()
            take(vm, p70, slips)
            take(vm, p70)
            repeat(Tunables.GUIDED_REPAIR_TRIES - 1) { take(vm, p70, slips) }

            assertNull(vm.state.value.stuck)
        }

    @Test
    fun `Slower restarts the loop one rung down with the tries reset`() =
        runClimbs {
            val vm = stuck()
            vm.slowerLoop()
            runCurrent()

            assertNull(vm.state.value.stuck)
            assertEquals(TempoRung.P60, vm.state.value.rung)
            assertEquals(RunPhase.PREPARED, vm.state.value.phase)
            assertEquals(RepairBanner.Slips(BarRange(1, 1), 60), vm.state.value.repair)
            assertEquals(
                0,
                vm.state.value.spotLoop
                    ?.cleanLoops,
            )
            take(vm, p60, slips)
            assertNull(vm.state.value.stuck)
            assertEquals(RunPhase.PREPARED, vm.state.value.phase)
        }

    @Test
    fun `stuck at Wait offers Finish for now only`() =
        runClimbs {
            val vm = practice(TempoRung.P60)
            take(vm, p60, slips)
            assertEquals(TempoRung.WAIT, vm.state.value.rung)
            repeat(Tunables.GUIDED_REPAIR_TRIES) {
                advance(300)
                press(c4)
                advance(300)
                press(f4)
                advance(300)
                press(d4)
                advance(300)
                press(e4)
            }

            assertNotNull(vm.state.value.stuck)
            assertNull(
                vm.state.value.stuck
                    ?.slower,
            )
            vm.slowerLoop()
            assertNotNull(vm.state.value.stuck)
        }

    @Test
    fun `Finish for now ends the step without a new attempt`() =
        runClimbs {
            val vm = stuck()
            val saved = (1..ids).count { attempts.get("attempt-$it") != null }
            vm.finishForNow()
            vm.finishForNow()

            assertEquals("attempt-$ids", vm.state.value.finishedAttemptId)
            assertNull(vm.state.value.stuck)
            assertEquals(saved, (1..ids).count { attempts.get("attempt-$it") != null })
        }

    @Test
    fun `Finish for now without the card does nothing`() =
        runClimbs {
            val vm = practice(TempoRung.P85)
            vm.finishForNow()

            assertNull(vm.state.value.finishedAttemptId)
        }

    @Test
    fun `leaving while prepared cancels it`() =
        runClimbs {
            val vm = slippedToLoop()
            vm.close()
            vm.startPreparedRun()
            advance(autoStartMs + 1_000)

            assertEquals(RunPhase.PREPARED, vm.state.value.phase)
            assertNull(metronome.running.value)
        }

    @Test
    fun `changing the rung while prepared cancels it and resets the tries`() =
        runClimbs {
            val vm = slippedToLoop()
            take(vm, p70, slips)
            vm.selectRung(TempoRung.P70)
            runCurrent()
            vm.selectMode(RunMode.PERFORM)
            runCurrent()

            assertEquals(RunPhase.READY, vm.state.value.phase)
            assertNull(vm.state.value.repair)
        }

    @Test
    fun `Songs practice still uses LadderClimb (3 clean runs)`() =
        runClimbs {
            val vm = practice(TempoRung.P85, guidedStep = false)
            awaitCountIn(vm)
            timedRun(vm, p85)
            runCurrent()

            assertEquals(
                ClimbStep.Again(TempoRung.P85, 1),
                vm.state.value.climb
                    ?.step,
            )
            assertNull(vm.state.value.finishedAttemptId)
            assertNull(vm.state.value.repair)
        }

    @Test
    fun `Perform ends after one take`() =
        runClimbs {
            val vm = practice(TempoRung.P85, mode = RunMode.PERFORM)
            take(vm, p85, slips)

            assertEquals("attempt-1", vm.state.value.finishedAttemptId)
            assertNull(vm.state.value.repair)
        }
}
