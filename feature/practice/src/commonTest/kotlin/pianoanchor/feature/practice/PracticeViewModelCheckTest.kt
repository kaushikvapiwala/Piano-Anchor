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
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import pianoanchor.core.model.Band
import pianoanchor.core.model.HintLevel
import pianoanchor.core.model.RunMode
import pianoanchor.core.model.Settings
import pianoanchor.engine.content.Curriculum
import pianoanchor.engine.content.Skills
import pianoanchor.engine.learner.LearnerModel
import pianoanchor.engine.lesson.NoteLabelsUseCase
import pianoanchor.engine.lesson.SkillCheckGenerator
import pianoanchor.engine.matcher.RunTimebase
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

private const val MAX_NOTE = 127

/** The later-day rest check: a stationary score, no key band or letters, a click in the lead-in only. */
@OptIn(ExperimentalCoroutinesApi::class)
class PracticeViewModelCheckTest {
    private val dispatcher = StandardTestDispatcher()
    private val clock = FakeClock(5_000_000_000)
    private val piano = FakePiano(clock).apply { inputOnly = true }
    private val attempts = FakeAttemptRepository()
    private val metronome = FakeMetronome(clock)
    private val passage =
        checkNotNull(SkillCheckGenerator.passage(Skills.GRAND_STAFF_TURNS_RESTS.id, LocalDate(2026, 12, 2)))
    private val ms = 1_000_000L
    private var ids = 0
    private val opened = mutableListOf<PracticeViewModel>()

    @BeforeTest
    fun setUp() = Dispatchers.setMain(dispatcher)

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.practice(clickOn: Boolean = true): PracticeViewModel {
        val learner = LearnerModel(Curriculum.graph, FakeLearnerRepository())
        val settings = FakeSettingsRepository(Settings(clickOn = clickOn))
        return PracticeViewModel(
            piano.device,
            passage,
            piano,
            piano,
            attempts,
            FakeCalibrationRepository(),
            metronome,
            clock,
            FakeWallClock(Instant.parse("2026-12-02T09:00:00Z")),
            learner,
            TimeZone.UTC,
            settings,
            NoteLabelsUseCase(settings, attempts, learner, TimeZone.UTC),
            TempoRung.P70,
            RunMode.PERFORM,
            check = true,
            guidedStep = true,
            analysisDispatcher = dispatcher,
        ) {
            "attempt-${++ids}"
        }.also {
            opened += it
            runCurrent()
        }
    }

    private fun check(body: suspend TestScope.() -> Unit) =
        runTest(dispatcher) {
            try {
                body()
            } finally {
                opened.forEach { it.close() }
            }
        }

    private fun TestScope.advanceTo(target: Long) {
        while (clock.nowNanos() < target) {
            val step = minOf(50 * ms, target - clock.nowNanos())
            clock.advanceNanos(step)
            advanceTimeBy(step / ms)
            runCurrent()
        }
    }

    /** Lets the run arm and count in; returns the start of bar 1 beat 1. */
    private fun TestScope.countIn(vm: PracticeViewModel): Long {
        repeat(COUNT_IN_POLL_LIMIT) {
            if (vm.state.value.phase != RunPhase.PLAYING) advanceTo(clock.nowNanos() + COUNT_IN_POLL_MS * ms)
        }
        return checkNotNull(vm.state.value.anchorNanos)
    }

    /** Plays every written step on time except those in [skipped], then waits for the take to end. */
    private fun TestScope.playTake(
        vm: PracticeViewModel,
        start: Long,
        skipped: Set<Int> = emptySet(),
        onStep: (Int) -> Unit = {},
    ) {
        val base = RunTimebase(passage.timeSignature, checkNotNull(TempoRung.P70.bpm(passage)), 0, countInBars = 0)
        val presses = passage.steps.withIndex().filter { it.index !in skipped }
        val events =
            presses.flatMap { (i, step) ->
                val down = step.onsetTicks
                val up = down + step.notes.minOf { it.lengthTicks } * 4 / 5
                listOf(Triple(down, true, i), Triple(up, false, i))
            }
        // A step's presses come before the releases of an earlier note that fall at the same time.
        events.sortedWith(compareBy({ it.first }, { it.second })).forEach { (tick, down, i) ->
            advanceTo(start + base.nanosAt(tick))
            if (down) onStep(i)
            passage.steps[i].pitches.forEach { if (down) piano.press(it) else piano.release(it) }
            runCurrent()
        }
        repeat(COUNT_IN_POLL_LIMIT) {
            if (vm.state.value.finishedAttemptId == null) advanceTo(clock.nowNanos() + COUNT_IN_POLL_MS * ms)
        }
    }

    @Test
    fun `no key band or letters in a check`() =
        check {
            val vm = practice()
            countIn(vm)

            val state = vm.state.value
            assertTrue(state.check)
            assertEquals(RunMode.PERFORM, state.mode)
            assertEquals(HintLevel.OFF, state.hintLevel)
            assertFalse(state.hintVisible)
            val labels = assertNotNull(state.noteLabels)
            val everyKey = (0..MAX_NOTE).toSet()
            assertTrue(everyKey.all { labels.label(it, setOf(it), setOf(it)) == null })
        }

    @Test
    fun `the click stops at the first written onset`() =
        check {
            val vm = practice()
            val start = countIn(vm)

            assertNull(metronome.running.value)
            assertTrue(metronome.clicksUntil(start + 100_000 * ms).isNotEmpty())
            assertTrue(metronome.clicksUntil(start + 100_000 * ms).all { it.nanos < start })
            assertNotNull(vm.state.value.anchorNanos)
        }

    @Test
    fun `no climb, repair or loop after a check`() =
        check {
            val vm = practice()
            val start = countIn(vm)
            playTake(vm, start)

            val state = vm.state.value
            val saved = assertNotNull(attempts.get(assertNotNull(state.finishedAttemptId)))
            assertEquals(RunMode.PERFORM, saved.mode)
            assertEquals(Band.CLEAN, saved.band)
            assertFalse(saved.hintShown)
            assertNull(state.climb)
            assertNull(state.repair)
            assertNull(state.spotLoop)
            assertNull(state.stuck)
        }

    @Test
    fun `a hint marks the take aided`() =
        check {
            val vm = practice()
            val start = countIn(vm)
            playTake(vm, start, onStep = { if (it == 1) vm.showHint() })

            val saved = assertNotNull(attempts.get(assertNotNull(vm.state.value.finishedAttemptId)))
            assertTrue(saved.hintShown)
        }

    @Test
    fun `a hint in the count-in is ignored and the take stays unaided`() =
        check {
            val vm = practice()
            repeat(COUNT_IN_POLL_LIMIT) {
                if (vm.state.value.phase != RunPhase.COUNT_IN) advanceTo(clock.nowNanos() + COUNT_IN_POLL_MS * ms)
            }
            assertEquals(RunPhase.COUNT_IN, vm.state.value.phase)
            vm.showHint()
            val start = countIn(vm)
            playTake(vm, start)

            val saved = assertNotNull(attempts.get(assertNotNull(vm.state.value.finishedAttemptId)))
            assertFalse(saved.hintShown)
            assertEquals(Band.CLEAN, saved.band)
        }

    @Test
    fun `the lead-in clicks even with the click setting off, then stops`() =
        check {
            val vm = practice(clickOn = false)
            val start = countIn(vm)

            assertNull(metronome.running.value)
            assertTrue(metronome.clicksUntil(start + 100_000 * ms).any { it.nanos < start })
            vm.toggleClick()
            runCurrent()
            assertNull(metronome.running.value)
        }
}
