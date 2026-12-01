package pianoanchor.feature.lesson

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.TimeZone
import pianoanchor.core.model.LessonStep
import pianoanchor.engine.content.Curriculum
import pianoanchor.engine.content.Skills
import pianoanchor.engine.learner.LearnerModel
import pianoanchor.engine.lesson.NoteLabelsUseCase
import pianoanchor.testing.FakeAttemptRepository
import pianoanchor.testing.FakeInstrumentRepository
import pianoanchor.testing.FakeLearnerRepository
import pianoanchor.testing.FakeMetronome
import pianoanchor.testing.FakePiano
import pianoanchor.testing.FakeSettingsRepository
import pianoanchor.testing.FakeTone
import pianoanchor.testing.FakeWallClock
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.time.Instant

/** The 6/8 Try clicks in dotted quarters. */
@OptIn(ExperimentalCoroutinesApi::class)
class LessonViewModelSixEightTest {
    private val dispatcher = StandardTestDispatcher()
    private val piano = FakePiano()
    private val settings = FakeSettingsRepository()
    private val attempts = FakeAttemptRepository()
    private val metronome = FakeMetronome(piano.clock)

    @BeforeTest
    fun setUp() = Dispatchers.setMain(dispatcher)

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.viewModel(): LessonViewModel =
        LessonViewModel(
            piano.device,
            Skills.SIX_EIGHT.id,
            piano,
            piano,
            FakeTone(),
            metronome,
            settings,
            attempts,
            FakeInstrumentRepository(),
            FakeWallClock(Instant.parse("2026-11-15T09:00:00Z")),
            LearnerModel(Curriculum.graph, FakeLearnerRepository()),
            NoteLabelsUseCase(
                settings,
                attempts,
                LearnerModel(Curriculum.graph, FakeLearnerRepository()),
                TimeZone.UTC,
            ),
            piano.clock,
            null,
            usePassage = usePassageOf(Skills.SIX_EIGHT.id),
        ).also { runCurrent() }

    @Test
    fun aSixEightTryCountsInAtTheDottedQuarterPulse() =
        runTest(dispatcher) {
            val vm = viewModel()
            vm.goTo(LessonStep.TRY)
            runCurrent()
            val pattern = assertNotNull(metronome.running.value)
            assertEquals(1_000_000_000L, pattern.beatIntervalNanos)
            assertEquals(2, pattern.beatsPerBar)
            vm.close()
        }
}
