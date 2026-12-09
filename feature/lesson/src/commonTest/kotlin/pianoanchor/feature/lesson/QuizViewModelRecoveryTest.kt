package pianoanchor.feature.lesson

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
import pianoanchor.core.model.TryCheck
import pianoanchor.engine.Tunables
import pianoanchor.engine.content.Curriculum
import pianoanchor.engine.content.Skills
import pianoanchor.engine.learner.LearnerModel
import pianoanchor.engine.lesson.NoteLabelsUseCase
import pianoanchor.engine.lesson.Quiz
import pianoanchor.engine.lesson.QuizPrompt
import pianoanchor.engine.midi.PianoAutoConnect
import pianoanchor.testing.FakeAttemptRepository
import pianoanchor.testing.FakeLearnerRepository
import pianoanchor.testing.FakeMetronome
import pianoanchor.testing.FakePiano
import pianoanchor.testing.FakeSettingsRepository
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Instant

private const val PROBE_MS = 100L
private val SEQUENCE = listOf(60, 62, 64)

/** A dropped piano restarts the current quiz, unrated, once the same piano is back. */
@OptIn(ExperimentalCoroutinesApi::class)
class QuizViewModelRecoveryTest {
    private val dispatcher = StandardTestDispatcher()
    private val piano = FakePiano().apply { inputOnly = true }
    private val repository = FakeLearnerRepository()
    private val learner = LearnerModel(Curriculum.graph, repository)
    private val settings = FakeSettingsRepository()
    private val autoConnect = PianoAutoConnect(piano, piano, settings)
    private val noon =
        object : Clock {
            override fun now(): Instant = Instant.parse("2026-11-16T12:00:00Z")
        }
    private val opened = mutableListOf<QuizViewModel>()
    private var ids = 0

    @BeforeTest
    fun setUp() = Dispatchers.setMain(dispatcher)

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private val quizzes =
        listOf(
            Quiz(Skills.MIDDLE_C.id, TryCheck.Sequence(SEQUENCE), QuizPrompt.PlayKey(60)),
            Quiz(Skills.TREBLE_CLEF.id, TryCheck.PlayKey(67, lit = false), QuizPrompt.PlayKey(67)),
        )

    private val metronome = FakeMetronome(piano.clock)

    private fun TestScope.quiz(
        recovers: Boolean = true,
        list: List<Quiz> = quizzes,
    ): QuizViewModel {
        autoConnect.start(backgroundScope)
        runCurrent()
        return QuizViewModel(
            piano.device,
            list,
            piano,
            metronome,
            piano.clock,
            learner,
            NoteLabelsUseCase(settings, FakeAttemptRepository(), learner, TimeZone.UTC),
            settings,
            noon,
            TimeZone.UTC,
            autoConnect = autoConnect.takeIf { recovers },
        ) { "${ids++}" }.also {
            opened += it
            runCurrent()
        }
    }

    private fun runQuiz(body: suspend TestScope.() -> Unit) =
        runTest(dispatcher) {
            try {
                body()
            } finally {
                opened.forEach { it.close() }
            }
        }

    private fun TestScope.drop() {
        piano.unplug()
        runCurrent()
    }

    private fun TestScope.comeBack() {
        piano.plugIn()
        runCurrent()
        advanceTimeBy(Tunables.RESUME_RETRY_MS + PROBE_MS)
        runCurrent()
    }

    @Test
    fun `a drop restarts the current question unrated`() =
        runQuiz {
            val vm = quiz()
            piano.press(MidiNote(60))
            piano.release(MidiNote(60))
            runCurrent()
            assertEquals(
                1,
                vm.state.value.progress
                    ?.done,
            )

            drop()
            assertEquals(LessonConnection.RECOVERING, vm.state.value.connection)
            assertNotNull(vm.state.value.recovery)

            comeBack()
            assertEquals(LessonConnection.CONNECTED, vm.state.value.connection)
            assertNull(vm.state.value.recovery)
            assertEquals(1, vm.state.value.number)
            assertEquals(
                0,
                vm.state.value.progress
                    ?.done,
            )
            assertNull(repository.reviews(Skills.MIDDLE_C.id).singleOrNull())
        }

    @Test
    fun `input is ignored while recovering`() =
        runQuiz {
            val vm = quiz()
            drop()
            piano.press(MidiNote(60))
            runCurrent()

            assertEquals(
                0,
                vm.state.value.progress
                    ?.done,
            )
            assertTrue(
                vm.state.value.litKeys
                    .isEmpty(),
            )
        }

    @Test
    fun `a quiz passed at the drop moves on without restarting`() =
        runQuiz {
            val vm = quiz()
            SEQUENCE.forEach {
                piano.press(MidiNote(it))
                piano.release(MidiNote(it))
                runCurrent()
            }
            drop() // the tick shows: the quiz is rated already
            comeBack()
            advanceTimeBy(Tunables.LESSON_TRY_DONE_PAUSE_MS)
            runCurrent()

            assertEquals(2, vm.state.value.number)
            assertEquals(LessonConnection.CONNECTED, vm.state.value.connection)
        }

    @Test
    fun `the summary stays after a drop`() =
        runQuiz {
            val vm = quiz()
            vm.skip()
            runCurrent()
            vm.skip()
            runCurrent()
            assertNotNull(vm.state.value.summary)

            drop()
            comeBack()

            assertNotNull(vm.state.value.summary)
            assertEquals(LessonConnection.CONNECTED, vm.state.value.connection)
        }

    @Test
    fun `the dialog follows after 2 s and Pianos at 15 s`() =
        runQuiz {
            val vm = quiz()
            drop()
            assertEquals(
                false,
                vm.state.value.recovery
                    ?.dialog,
            )
            advanceTimeBy(Tunables.RECONNECT_DIALOG_DELAY_MS)
            runCurrent()
            assertEquals(
                true,
                vm.state.value.recovery
                    ?.dialog,
            )
            assertEquals(
                false,
                vm.state.value.recovery
                    ?.offerPianos,
            )

            advanceTimeBy(Tunables.RESUME_HELP_AFTER_MS - Tunables.RECONNECT_DIALOG_DELAY_MS)
            runCurrent()
            assertEquals(
                true,
                vm.state.value.recovery
                    ?.offerPianos,
            )
        }

    @Test
    fun `without auto-connect a drop ends disconnected`() =
        runQuiz {
            val vm = quiz(recovers = false)
            drop()

            assertEquals(LessonConnection.DISCONNECTED, vm.state.value.connection)
        }

    @Test
    fun `reconnectNow outside recovery does nothing and Pianos wait then resume`() =
        runQuiz {
            val vm = quiz()
            vm.reconnectNow()
            assertFalse(vm.openPianos())
            drop()
            vm.reconnectNow()
            runCurrent()
            assertTrue(vm.openPianos())
            piano.plugIn()
            runCurrent()
            advanceTimeBy(Tunables.RESUME_RETRY_MS + PROBE_MS)
            runCurrent()
            assertEquals(LessonConnection.RECOVERING, vm.state.value.connection)

            vm.pianosClosed()
            advanceTimeBy(Tunables.RESUME_RETRY_MS + PROBE_MS)
            runCurrent()
            assertEquals(LessonConnection.CONNECTED, vm.state.value.connection)
        }

    @Test
    fun `a drop stops the click and the question starts over with a count-in`() =
        runQuiz {
            quiz(list = listOf(Quiz(Skills.MIDDLE_C.id, TryCheck.Repeat(60, 4, 60), QuizPrompt.PlayKey(60))))
            assertNotNull(metronome.running.value)

            drop()
            assertNull(metronome.running.value)

            comeBack()
            assertNotNull(metronome.running.value)
        }
}
