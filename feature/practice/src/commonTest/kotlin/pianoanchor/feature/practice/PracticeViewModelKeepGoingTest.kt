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
import pianoanchor.core.model.MidiNote
import pianoanchor.core.model.RunMode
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
import kotlin.time.Instant

/** Timed runs count in by themselves and keep going through a wrong or missed note. CDE at 60 %: a beat is 1250 ms. */
@OptIn(ExperimentalCoroutinesApi::class)
class PracticeViewModelKeepGoingTest {
    private val dispatcher = StandardTestDispatcher()
    private val clock = FakeClock(5_000_000_000)
    private val piano = FakePiano(clock).apply { inputOnly = true }
    private val attempts = FakeAttemptRepository()
    private val metronome = FakeMetronome(clock)
    private val learner = LearnerModel(Curriculum.graph, FakeLearnerRepository())
    private val c4 = MidiNote(60)
    private val d4 = MidiNote(62)
    private val e4 = MidiNote(64)
    private val f4 = MidiNote(65)
    private val ms = 1_000_000L
    private val beatMs = 1_250L
    private val countInMs = Tunables.TEMPO_COUNT_IN_LEAD_MS + COUNT_IN_BEATS * beatMs
    private val autoStartMs = Tunables.TEMPO_AUTO_START_DELAY_MS
    private var ids = 0
    private val opened = mutableListOf<PracticeViewModel>()

    @BeforeTest
    fun setUp() = Dispatchers.setMain(dispatcher)

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.practice(): PracticeViewModel =
        PracticeViewModel(
            piano.device,
            Passages.CDE,
            piano,
            piano,
            attempts,
            FakeCalibrationRepository(),
            metronome,
            clock,
            FakeWallClock(Instant.parse("2026-11-13T09:00:00Z")),
            learner,
            TimeZone.UTC,
            FakeSettingsRepository(),
            NoteLabelsUseCase(FakeSettingsRepository(), attempts, learner, TimeZone.UTC),
            analysisDispatcher = dispatcher,
        ) {
            "attempt-${++ids}"
        }.also {
            opened += it
            runCurrent()
        }

    private fun runPractice(body: suspend TestScope.() -> Unit) =
        runTest(dispatcher) {
            try {
                body()
            } finally {
                opened.forEach { it.close() }
            }
        }

    private fun TestScope.advance(ms: Long) {
        repeat((ms / 50).toInt()) {
            clock.advanceNanos(50 * this@PracticeViewModelKeepGoingTest.ms)
            advanceTimeBy(50)
            runCurrent()
        }
    }

    private fun TestScope.press(note: MidiNote) {
        piano.press(note)
        piano.release(note)
        runCurrent()
    }

    /** Selects the 60 % rung and lets it arm: the count-in begins now. */
    private fun TestScope.startRun(vm: PracticeViewModel) {
        vm.selectRung(TempoRung.P60)
        runCurrent()
        advance(autoStartMs)
    }

    @Test
    fun `timed rung counts in by itself after the demo`() =
        runPractice {
            val vm = practice()
            vm.selectRung(TempoRung.P60)
            runCurrent()
            assertEquals(RunPhase.READY, vm.state.value.phase)
            advance(autoStartMs)
            assertEquals(RunPhase.COUNT_IN, vm.state.value.phase)
            advance(Tunables.TEMPO_COUNT_IN_LEAD_MS + beatMs)
            assertEquals(2, vm.state.value.beat)
            advance(3 * beatMs) // 48 pulses a minute is below 60: a second bar of count-in
            assertEquals(RunPhase.COUNT_IN, vm.state.value.phase)
            advance(4 * beatMs)
            assertEquals(RunPhase.PLAYING, vm.state.value.phase)
        }

    @Test
    fun `a key during arming is not judged`() =
        runPractice {
            val vm = practice()
            vm.selectRung(TempoRung.P60)
            runCurrent()
            press(f4)

            assertEquals(emptyMap(), vm.state.value.liveMarks)
            assertEquals(RunPhase.READY, vm.state.value.phase)
        }

    @Test
    fun `a wrong note does not stop the run`() =
        runPractice {
            val vm = practice()
            startRun(vm)
            advance(countInMs)
            press(c4)
            advance(beatMs)
            press(f4)

            assertEquals(RunPhase.PLAYING, vm.state.value.phase)
            assertEquals(KeyFlash(f4, correct = false), vm.state.value.lastKey)
            assertNotNull(metronome.running.value)
            advance(beatMs)
            press(e4)
            advance(3_750)
            assertNotNull(attempts.get("attempt-1"))
        }

    @Test
    fun `a missed note does not stop the run`() =
        runPractice {
            val vm = practice()
            startRun(vm)
            advance(countInMs)
            press(c4)
            advance(beatMs + beatMs / 2 + 100) // D's window closed unplayed

            assertEquals(RunPhase.PLAYING, vm.state.value.phase)
            advance(beatMs)
            press(e4)
            advance(3_750)
            val attempt = assertNotNull(attempts.get("attempt-1"))
            assertEquals(listOf(c4, e4), attempt.playedNotes.map { it.pitch })
        }

    @Test
    fun `late note does not stop the run`() =
        runPractice {
            val vm = practice()
            startRun(vm)
            advance(countInMs)
            press(c4)
            advance(beatMs + 150)
            press(d4)

            assertEquals(RunPhase.PLAYING, vm.state.value.phase)
            assertNotNull(vm.state.value.liveMarks[pianoanchor.core.model.ScoreNoteRef(1, d4)])
        }

    @Test
    fun `perform mode keeps going too`() =
        runPractice {
            val vm = practice()
            vm.selectRung(TempoRung.P60)
            vm.selectMode(RunMode.PERFORM)
            runCurrent()
            advance(autoStartMs)
            advance(countInMs)
            press(f4)

            assertEquals(RunPhase.PLAYING, vm.state.value.phase)
            advance(6_250)
            assertEquals(RunMode.PERFORM, assertNotNull(attempts.get("attempt-1")).mode)
        }

    @Test
    fun `link resume re-arms without a key`() =
        runPractice {
            val vm = practice()
            startRun(vm)
            advance(countInMs)
            piano.dropLink()
            runCurrent()

            assertEquals(RunPhase.READY, vm.state.value.phase)
            advance(autoStartMs)
            assertEquals(RunPhase.COUNT_IN, vm.state.value.phase)
        }

    /** One take with nobody playing: from the count-in's start to the run's end. */
    private fun TestScope.idleTake() = advance(countInMs + 6_250)

    @Test
    fun `an idle timed run is not saved and arms again`() =
        runPractice {
            val vm = practice()
            startRun(vm)
            idleTake()

            assertNull(attempts.get("attempt-1"))
            assertNull(vm.state.value.finishedAttemptId)
            assertEquals(RunPhase.READY, vm.state.value.phase)
            assertFalse(vm.state.value.paused)
            advance(autoStartMs)
            assertEquals(RunPhase.COUNT_IN, vm.state.value.phase)
        }

    @Test
    fun `two idle takes in a row pause the screen until a key is played`() =
        runPractice {
            val vm = practice()
            startRun(vm)
            repeat(Tunables.TEMPO_IDLE_TAKES_BEFORE_PAUSE) {
                idleTake()
                advance(autoStartMs)
            }

            assertTrue(vm.state.value.paused)
            assertEquals(RunPhase.READY, vm.state.value.phase)
            assertNull(metronome.running.value)
            advance(10_000)
            assertEquals(RunPhase.READY, vm.state.value.phase) // nothing arms by itself

            press(c4) // the key starts the run and is not judged
            advance(autoStartMs)
            assertFalse(vm.state.value.paused)
            assertEquals(RunPhase.COUNT_IN, vm.state.value.phase)
            assertEquals(emptyMap(), vm.state.value.liveMarks)
            assertNotNull(metronome.running.value)
        }

    @Test
    fun `a key in a take or a rung change starts the idle count again`() =
        runPractice {
            val vm = practice()
            startRun(vm)
            idleTake()
            advance(autoStartMs)
            press(c4) // a key during the count-in: sounds, is not judged, but somebody is there
            idleTake()
            advance(autoStartMs)
            assertFalse(vm.state.value.paused)

            vm.selectRung(TempoRung.P60)
            runCurrent()
            advance(autoStartMs)
            idleTake()
            advance(autoStartMs)
            assertFalse(vm.state.value.paused)
            vm.selectMode(RunMode.PERFORM)
            runCurrent()
            advance(autoStartMs)
            idleTake()
            advance(autoStartMs)
            assertFalse(vm.state.value.paused)
        }

    @Test
    fun `a piano that drops while paused shows disconnected`() =
        runPractice {
            val vm = practice()
            startRun(vm)
            repeat(Tunables.TEMPO_IDLE_TAKES_BEFORE_PAUSE) {
                idleTake()
                advance(autoStartMs)
            }
            assertTrue(vm.state.value.paused)

            piano.unplug()
            runCurrent()

            assertEquals(PracticeConnection.DISCONNECTED, vm.state.value.connection)
            assertFalse(vm.state.value.paused)
        }
}
