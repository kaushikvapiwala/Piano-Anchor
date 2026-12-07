package pianoanchor.feature.practice

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.TimeZone
import pianoanchor.core.model.MidiNote
import pianoanchor.core.ports.AttemptRepositoryPort
import pianoanchor.engine.Tunables
import pianoanchor.engine.content.Curriculum
import pianoanchor.engine.content.Passages
import pianoanchor.engine.learner.LearnerModel
import pianoanchor.engine.lesson.NoteLabelsUseCase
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
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class PracticeViewModelStopTest {
    private val dispatcher = StandardTestDispatcher()
    private val clock = FakeClock(5_000_000_000)

    // No MIDI output: a timed run takes the transport default at once instead of measuring the link.
    private val piano = FakePiano(clock).apply { inputOnly = true }
    private val attempts = FakeAttemptRepository()
    private val calibration = FakeCalibrationRepository()
    private val learnerRepository = FakeLearnerRepository()
    private val learner = LearnerModel(Curriculum.graph, learnerRepository)
    private val metronome = FakeMetronome(clock)
    private val settings = FakeSettingsRepository()
    private val openedAt = Instant.parse("2026-11-13T09:00:00Z")
    private val wallClock = FakeWallClock(openedAt)
    private val c4 = MidiNote(60)
    private val d4 = MidiNote(62)
    private val e4 = MidiNote(64)
    private val f4 = MidiNote(65)
    private val ms = 1_000_000L
    private var ids = 0
    private val opened = mutableListOf<PracticeViewModel>()

    @BeforeTest
    fun setUp() = Dispatchers.setMain(dispatcher)

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.practice(repository: AttemptRepositoryPort = attempts): PracticeViewModel =
        PracticeViewModel(
            piano.device,
            Passages.CDE,
            piano,
            piano,
            repository,
            calibration,
            metronome,
            clock,
            wallClock,
            learner,
            TimeZone.UTC,
            settings,
            NoteLabelsUseCase(settings, attempts, learner, TimeZone.UTC),
            analysisDispatcher = dispatcher,
        ) {
            "attempt-${++ids}"
        }.also {
            opened += it
            runCurrent()
        }

    private fun TestScope.playCde() {
        listOf(c4, d4, e4).forEach {
            clock.advanceNanos(300 * ms)
            piano.press(it)
            piano.release(it)
            runCurrent()
        }
    }

    private fun PracticeViewModel.statuses() = state.value.steps.map { it.status }

    // Tempo mode. CDE is written at 80 BPM, so the 60 % rung runs at 48 BPM: a beat lasts 1250 ms, the count-in is four
    // beats after the lead, and the three notes sound at 0, 1250 and 2500 ms after tick 0.

    /** Like runTest, but closes every ViewModel afterwards (a run's ticker never ends on a standing fake clock). */
    private fun runPractice(body: suspend TestScope.() -> Unit) =
        runTest(dispatcher) {
            try {
                body()
            } finally {
                opened.forEach { it.close() }
            }
        }

    private val beatMs = 1_250L
    private val leadMs = Tunables.TEMPO_COUNT_IN_LEAD_MS
    private val countInMs = leadMs + COUNT_IN_BEATS * beatMs
    private val runMs = 6_250L

    /** Moves the clock and virtual time together, 50 ms at a time, so the ViewModel's ticker sees every step. */
    private fun TestScope.advance(ms: Long) {
        repeat((ms / 50).toInt()) {
            clock.advanceNanos(50 * this@PracticeViewModelStopTest.ms)
            advanceTimeBy(50)
            runCurrent()
        }
    }

    private val autoStartMs = Tunables.TEMPO_AUTO_START_DELAY_MS

    /** Selects the 60 % rung and lets it arm: the count-in begins now. Returns the time the count-in began. */
    private fun TestScope.startRun(vm: PracticeViewModel): Long {
        vm.selectRung(TempoRung.P60)
        runCurrent()
        advance(autoStartMs)
        return clock.nowNanos()
    }

    /** Presses [note], holds it [heldMs] (a quarter note's worth) and releases it. */
    private fun TestScope.hold(
        note: MidiNote,
        heldMs: Long = 900,
    ) {
        piano.press(note)
        runCurrent()
        advance(heldMs)
        piano.release(note)
        runCurrent()
    }

    /** Plays C, D and E on time, from the first beat on: the take is clean once the clock runs out. */
    private fun TestScope.playCdeOnTime() {
        press(c4)
        advance(beatMs)
        press(d4)
        advance(beatMs)
        press(e4)
    }

    private fun TestScope.press(note: MidiNote) {
        piano.press(note)
        piano.release(note)
        runCurrent()
    }

    @Test
    fun stopMidTimedTakeDiscardsItAndShowsTheSheet() =
        runPractice {
            val vm = practice()
            startRun(vm)
            advance(countInMs)
            press(c4)
            advance(beatMs)

            vm.stop(StopExit.LESSON, canSkip = true)
            runCurrent()

            assertEquals(StopSheet(StopExit.LESSON, canSkip = true), vm.state.value.stopSheet)
            assertNull(metronome.running.value)
            advance(runMs)
            assertNull(attempts.get("attempt-1"))
        }

    @Test
    fun stopDuringTheCountInCancelsIt() =
        runPractice {
            val vm = practice()
            startRun(vm)
            advance(beatMs)

            vm.stop(StopExit.SONGS, canSkip = false)
            runCurrent()
            advance(countInMs + runMs)

            assertEquals(StopSheet(StopExit.SONGS, canSkip = false), vm.state.value.stopSheet)
            assertNull(metronome.running.value)
            assertEquals(RunPhase.READY, vm.state.value.phase)
            assertNull(attempts.get("attempt-1"))
        }

    @Test
    fun tryAgainAfterStopRestartsTheSameRungWithAFreshCountIn() =
        runPractice {
            val vm = practice()
            startRun(vm)
            advance(countInMs)
            vm.stop(StopExit.TODAY, canSkip = true)
            runCurrent()

            vm.tryAgainAfterStop()
            runCurrent()

            assertNull(vm.state.value.stopSheet)
            assertEquals(TempoRung.P60, vm.state.value.rung)
            advance(autoStartMs)
            assertNotNull(metronome.running.value)
        }

    @Test
    fun aPedalTapIsIgnoredWhileTheSheetIsUp() =
        runPractice {
            val vm = practice()
            startRun(vm)
            vm.stop(StopExit.BACK, canSkip = false)
            runCurrent()

            piano.play(byteArrayOf(0xB0.toByte(), 64, 127))
            runCurrent()
            advance(autoStartMs + countInMs)

            assertEquals(StopSheet(StopExit.BACK, canSkip = false), vm.state.value.stopSheet)
            assertNull(metronome.running.value)
        }
}
