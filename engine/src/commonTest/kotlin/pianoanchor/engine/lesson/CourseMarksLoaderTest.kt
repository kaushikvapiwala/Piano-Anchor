package pianoanchor.engine.lesson

import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import pianoanchor.core.model.Attempt
import pianoanchor.core.model.Band
import pianoanchor.core.model.StorageUnavailableException
import pianoanchor.engine.content.Curriculum
import pianoanchor.engine.content.Skills
import pianoanchor.engine.learner.LearnerModel
import pianoanchor.engine.session.passageHistories
import pianoanchor.testing.FakeAttemptRepository
import pianoanchor.testing.FakeLearnerRepository
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.time.Instant

class CourseMarksLoaderTest {
    private val attempts = FakeAttemptRepository()
    private val repository = FakeLearnerRepository()
    private val learner = LearnerModel(Curriculum.graph, repository)

    private suspend fun load() =
        CourseMarksLoader.load(
            attempts.passageHistories(Curriculum.passages),
            learner.placedSkills(),
            learner,
            TimeZone.UTC,
        )

    private suspend fun playCleanWait(passageId: String) =
        attempts.save(
            Attempt(
                id = "a-$passageId",
                passageId = passageId,
                deviceId = "usb-1",
                startedAt = Instant.parse("2026-11-15T09:00:00Z"),
                durationNanos = 1,
                stepCount = 1,
                wrongNotes = 0,
                incompleteChords = 0,
                accuracy = 1.0,
                band = Band.CLEAN,
                events = emptyList(),
                tempoBpm = null,
                playedNotes = emptyList(),
            ),
        )

    @Test
    fun aNewLearnerHasNothingPassedAndTheFirstConceptNext() =
        runTest {
            val marks = load()

            assertEquals(emptySet(), marks.passed)
            assertEquals(emptySet(), marks.learned)
            assertEquals(Skills.HAND_SHAPE, marks.next)
        }

    @Test
    fun marksMatchTheCourseProgressRecipeOnTheSameHistory() =
        runTest {
            val passage = Curriculum.passages.first { Skills.MIDDLE_C.id in it.skills }
            playCleanWait(passage.id)
            learner.place(setOf(Skills.HAND_SHAPE.id), LocalDate(2026, 11, 15))

            val history = attempts.passageHistories(Curriculum.passages)
            val placed = learner.placedSkills()
            val passed = CourseProgress.passed(Curriculum, history, placed)
            val marks = load()

            assertEquals(passed, marks.passed)
            assertEquals(CourseProgress.next(Curriculum, passed), marks.next)
            assertEquals(setOf(Skills.HAND_SHAPE.id), marks.learned)
        }

    @Test
    fun anUnreadableStoreThrows() =
        runTest {
            // A passed skill makes the loader read its reviews.
            learner.place(setOf(Skills.HAND_SHAPE.id), LocalDate(2026, 11, 15))
            repository.failing = true

            assertFailsWith<StorageUnavailableException> { load() }
        }
}
