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
import pianoanchor.core.model.Attempt
import pianoanchor.core.model.Band
import pianoanchor.core.model.BarRange
import pianoanchor.core.model.MidiNote
import pianoanchor.core.model.Passage
import pianoanchor.core.model.PassageComplete
import pianoanchor.core.model.RunMode
import pianoanchor.core.model.ScoreNoteRef
import pianoanchor.core.model.StepCorrect
import pianoanchor.core.model.unaided
import pianoanchor.engine.Tunables
import pianoanchor.engine.content.Curriculum
import pianoanchor.engine.content.Passages
import pianoanchor.engine.guidance.slice
import pianoanchor.engine.learner.LearnerModel
import pianoanchor.engine.lesson.NoteLabelsUseCase
import pianoanchor.engine.matcher.TempoRung
import pianoanchor.engine.sight.SightReadingGenerator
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

/** Memory mode (`docs/algorithms/guidance.md`): the staff hides its notes and every aid is off. */
@OptIn(ExperimentalCoroutinesApi::class)
class PracticeViewModelMemoryTest {
    private val dispatcher = StandardTestDispatcher()
    private val clock = FakeClock(5_000_000_000)
    private val piano = FakePiano(clock).apply { inputOnly = true }
    private val attempts = FakeAttemptRepository()
    private val c4 = MidiNote(60)
    private val d4 = MidiNote(62)
    private val e4 = MidiNote(64)
    private val f4 = MidiNote(65)
    private val ms = 1_000_000L
    private val beatMs = 1_250L
    private var ids = 0
    private val opened = mutableListOf<PracticeViewModel>()

    @BeforeTest
    fun setUp() = Dispatchers.setMain(dispatcher)

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private fun memory(body: suspend TestScope.() -> Unit) =
        runTest(dispatcher) {
            try {
                body()
            } finally {
                opened.forEach { it.close() }
            }
        }

    /** A clean wait-mode run of [passage] stored earlier: the piece has been played clean. */
    private suspend fun storeCleanRun(
        passage: Passage = Passages.CDE,
        tempoBpm: Int? = null,
    ) = attempts.save(
        Attempt(
            id = "old-${passage.id}",
            passageId = passage.id,
            deviceId = piano.device.id,
            startedAt = Instant.fromEpochSeconds(1_000),
            durationNanos = 600 * ms,
            stepCount = passage.steps.size,
            wrongNotes = 0,
            incompleteChords = 0,
            accuracy = 1.0,
            band = Band.CLEAN,
            events = listOf(StepCorrect(0, 0), PassageComplete(600 * ms, passage.steps.size - 1)),
            tempoBpm = tempoBpm,
            playedNotes = emptyList(),
        ),
    )

    private fun TestScope.practice(
        initialRung: TempoRung = TempoRung.WAIT,
        initialMode: RunMode = RunMode.MEMORY,
        passage: Passage = Passages.CDE,
        unaided: Boolean = false,
        spot: BarRange? = null,
        climbs: Boolean = false,
    ): PracticeViewModel =
        PracticeViewModel(
            piano.device,
            spot?.let { passage.slice(it) } ?: passage,
            piano,
            piano,
            attempts,
            FakeCalibrationRepository(),
            FakeMetronome(clock),
            clock,
            FakeWallClock(Instant.parse("2026-11-13T09:00:00Z")),
            LearnerModel(Curriculum.graph, FakeLearnerRepository()),
            TimeZone.UTC,
            FakeSettingsRepository(),
            NoteLabelsUseCase(
                FakeSettingsRepository(),
                attempts,
                LearnerModel(Curriculum.graph, FakeLearnerRepository()),
                TimeZone.UTC,
            ),
            initialRung,
            initialMode,
            spot,
            pieceId = passage.id,
            unaided = unaided,
            climbs = climbs,
            analysisDispatcher = dispatcher,
        ) {
            "attempt-${++ids}"
        }.also {
            opened += it
            runCurrent()
        }

    private fun TestScope.tap(note: MidiNote) {
        clock.advanceNanos(300 * ms)
        piano.press(note)
        piano.release(note)
        runCurrent()
    }

    private fun TestScope.advance(millis: Long) {
        repeat((millis / 50).toInt()) {
            clock.advanceNanos(50 * ms)
            advanceTimeBy(50)
            runCurrent()
        }
    }

    @Test
    fun aMemoryRunOnWaitShowsNoAidAndWaitsForTheRightNote() =
        memory {
            val vm = practice()
            val state = vm.state.value

            assertEquals(RunMode.MEMORY, state.mode)
            assertTrue(state.memory)
            assertFalse(state.hintVisible)
            assertFalse(state.showsHintButton)
            assertFalse(state.showsListen)
            assertEquals(emptySet(), state.glowKeys)

            piano.press(f4) // a wrong key: flagged, but no landmark line and no glow towards the right key
            runCurrent()
            val wrong = vm.state.value
            assertEquals(setOf(f4), wrong.wrongKeys)
            assertEquals(false, wrong.lastKey?.correct)
            assertNull(wrong.hint)
            assertEquals(emptySet(), wrong.glowKeys)
            piano.release(f4)
            runCurrent()

            vm.showHint() // there is no Hint button, and a stray call shows nothing
            assertFalse(vm.state.value.hintVisible)
            assertEquals(0, vm.state.value.currentStep)
        }

    @Test
    fun aCleanMemoryRunIsSavedAsMemoryWithoutAHint() =
        memory {
            val vm = practice()

            tap(c4)
            tap(d4)
            tap(e4)

            val saved = assertNotNull(attempts.get(assertNotNull(vm.state.value.finishedAttemptId)))
            assertEquals(RunMode.MEMORY, saved.mode)
            assertFalse(saved.hintShown)
            assertEquals(Band.CLEAN, saved.band)
            assertFalse(saved.unaided)
        }

    @Test
    fun aLongPauseBeforeTheFirstKeyDoesNotOfferPractice() =
        memory {
            val vm = practice()

            advance(Tunables.MEMORY_STUCK_MS + 1_000)
            assertFalse(vm.state.value.memoryStuck)
            tap(c4)
            tap(d4)
            tap(e4)

            val saved = assertNotNull(attempts.get(assertNotNull(vm.state.value.finishedAttemptId)))
            assertEquals(Band.CLEAN, saved.band)
            assertFalse(saved.hintShown)
        }

    @Test
    fun stuckForTheStuckTimeOffersPracticeAndTheRunIsNotClean() =
        memory {
            val vm = practice()
            tap(c4)
            advance(Tunables.MEMORY_STUCK_MS - 100)
            assertFalse(vm.state.value.memoryStuck)

            advance(200)
            assertTrue(vm.state.value.memoryStuck)

            tap(d4) // a correct key clears the line, but the run stays not clean
            assertFalse(vm.state.value.memoryStuck)
            tap(e4)

            val saved = assertNotNull(attempts.get(assertNotNull(vm.state.value.finishedAttemptId)))
            assertEquals(Band.GOOD, saved.band)
            assertTrue(saved.hintShown)
            assertFalse(saved.unaided)
        }

    @Test
    fun aWrongKeyDoesNotRestartTheStuckTimer() =
        memory {
            val vm = practice()
            tap(c4)
            advance(Tunables.MEMORY_STUCK_MS - 1_000)
            tap(f4)
            advance(1_200)

            assertTrue(vm.state.value.memoryStuck)
        }

    @Test
    fun theStuckLineGoesWhenPracticeIsSelected() =
        memory {
            storeCleanRun()
            val vm = practice()
            tap(c4)
            advance(Tunables.MEMORY_STUCK_MS + 100)
            assertTrue(vm.state.value.memoryStuck)

            vm.selectMode(RunMode.PRACTICE)
            runCurrent()

            assertEquals(RunMode.PRACTICE, vm.state.value.mode)
            assertFalse(vm.state.value.memoryStuck)
            assertTrue(vm.state.value.hintVisible) // practice is back, with its band
        }

    @Test
    fun aDisconnectCancelsTheStuckTimer() =
        memory {
            val vm = practice()
            tap(c4)
            advance(Tunables.MEMORY_STUCK_MS / 2)

            piano.unplug()
            runCurrent()
            advance(Tunables.MEMORY_STUCK_MS)

            assertEquals(PracticeConnection.DISCONNECTED, vm.state.value.connection)
            assertFalse(vm.state.value.memoryStuck)
        }

    @Test
    fun eachCorrectChordNoteIsRevealedAsSoonAsItIsPressed() =
        memory {
            val first = Passages.CDE.steps.first()
            val chord = first.copy(notes = first.notes + first.notes.single().copy(pitch = e4))
            val passage = Passages.CDE.copy(steps = listOf(chord) + Passages.CDE.steps.drop(1))
            val vm = practice(passage = passage)

            piano.press(c4)
            runCurrent()
            assertEquals(setOf(ScoreNoteRef(0, c4)), vm.state.value.liveMarks.keys)
            assertEquals(0, vm.state.value.currentStep)

            piano.press(e4)
            runCurrent()
            assertEquals(setOf(ScoreNoteRef(0, c4), ScoreNoteRef(0, e4)), vm.state.value.liveMarks.keys)
            assertEquals(1, vm.state.value.currentStep)
        }

    @Test
    fun noStuckTimerRunsInPractice() =
        memory {
            val vm = practice(initialMode = RunMode.PRACTICE)
            advance(Tunables.MEMORY_STUCK_MS + 1_000)

            assertFalse(vm.state.value.memoryStuck)
        }

    @Test
    fun aMemoryRunOnATimedRungHidesTheNotesAndMarksTheCorrectOnes() =
        memory {
            val vm = practice(TempoRung.P60)
            assertEquals(RunMode.MEMORY, vm.state.value.mode)
            advance(Tunables.TEMPO_AUTO_START_DELAY_MS)
            advance(Tunables.TEMPO_COUNT_IN_LEAD_MS + 7 * beatMs) // inside the count-in's last beat
            assertEquals(emptySet(), vm.state.value.glowKeys) // no first-key glow

            advance(beatMs)
            assertEquals(RunPhase.PLAYING, vm.state.value.phase)
            assertTrue(
                vm.state.value.steps
                    .none { it.status == StepStatus.WAITING },
            ) // no amber notehead
            assertFalse(vm.state.value.hintVisible)
            tap(c4)
            assertEquals(1, vm.state.value.liveMarks.size) // the note judged correct is drawn
            advance(beatMs)
            tap(d4)
            advance(beatMs)
            tap(e4)
            advance(6 * beatMs)

            val saved = assertNotNull(attempts.get(assertNotNull(vm.state.value.finishedAttemptId)))
            assertEquals(RunMode.MEMORY, saved.mode)
            assertFalse(saved.hintShown)
        }

    @Test
    fun aCleanMemoryRunClimbsOnTheSpot() =
        memory {
            val vm = practice(climbs = true)

            tap(c4)
            tap(d4)
            tap(e4)

            assertNull(vm.state.value.finishedAttemptId)
            assertEquals(RunMode.MEMORY, vm.state.value.mode)
            assertEquals(
                1,
                (
                    vm.state.value.climb
                        ?.step as pianoanchor.engine.matcher.ClimbStep.Again
                ).cleanInARow,
            )
        }

    @Test
    fun memoryIsOpenOnEveryRungOnceThePieceHasACleanRun() =
        memory {
            storeCleanRun()
            val vm = practice(initialMode = RunMode.PRACTICE)
            assertTrue(vm.state.value.memoryOpen)

            vm.selectMode(RunMode.MEMORY)
            runCurrent()
            assertEquals(RunMode.MEMORY, vm.state.value.mode)
            assertEquals(TempoRung.WAIT, vm.state.value.rung)

            vm.selectRung(TempoRung.P70)
            runCurrent()
            assertEquals(RunMode.MEMORY, vm.state.value.mode)
            assertEquals(TempoRung.P70, vm.state.value.rung)
        }

    @Test
    fun aCleanTimedRunAlsoOpensMemory() =
        memory {
            storeCleanRun(tempoBpm = 48)

            assertTrue(practice(initialMode = RunMode.PRACTICE).state.value.memoryOpen)
        }

    @Test
    fun memoryStaysClosedUntilAnyRunWasClean() =
        memory {
            val vm = practice(initialMode = RunMode.PRACTICE)
            assertFalse(vm.state.value.memoryOpen)

            vm.selectMode(RunMode.MEMORY)
            runCurrent()

            assertEquals(RunMode.PRACTICE, vm.state.value.mode)
        }

    @Test
    fun memoryIsClosedForALessonStepUnitZeroAndSightReading() =
        memory {
            val march = checkNotNull(Curriculum.passage("builtin:middle-c-march"))
            val sight = SightReadingGenerator.passage(1, 20_000)
            storeCleanRun(march)
            assertFalse(practice(initialMode = RunMode.PRACTICE, passage = march).state.value.memoryOpen)
            storeCleanRun()
            assertFalse(practice(initialMode = RunMode.PRACTICE, unaided = true).state.value.memoryOpen)
            storeCleanRun(sight)
            val plain = practice(initialMode = RunMode.MEMORY, passage = sight)
            assertFalse(plain.state.value.memoryOpen)
            assertEquals(RunMode.PRACTICE, plain.state.value.mode)
        }

    @Test
    fun aSpotLoopStaysInPractice() =
        memory {
            storeCleanRun()

            assertEquals(RunMode.PRACTICE, practice(spot = BarRange(1, 1)).state.value.mode)
        }
}
