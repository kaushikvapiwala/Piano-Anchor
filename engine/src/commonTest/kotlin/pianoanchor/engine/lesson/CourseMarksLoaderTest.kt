package pianoanchor.engine.lesson

import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import pianoanchor.core.model.Attempt
import pianoanchor.core.model.Band
import pianoanchor.core.model.StorageUnavailableException
import pianoanchor.core.ports.AttemptRepositoryPort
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

    private suspend fun load(checks: List<Attempt> = emptyList()) =
        CourseMarksLoader.load(
            attempts.passageHistories(Curriculum.passages),
            learner.placedSkills(),
            learner,
            TimeZone.UTC,
            checks,
        )

    private suspend fun playCleanWait(passageId: String) = attempts.save(attempt(passageId))

    private fun attempt(passageId: String) =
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
        )

    @Test
    fun aNewLearnerHasNothingPassedAndTheFirstConceptNext() =
        runTest {
            val marks =
                CourseMarksLoader.load(
                    attempts.passageHistories(Curriculum.passages),
                    emptySet(),
                    learner,
                    TimeZone.UTC,
                )

            assertEquals(emptySet(), marks.passed)
            assertEquals(emptySet(), marks.learned)
            assertEquals(emptySet(), marks.transferred)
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
    fun withoutAPedalTheNextConceptSkipsThePedalOnes() =
        runTest {
            CourseProgress
                .skills(Curriculum)
                .takeWhile { it != Skills.SUSTAIN_PEDAL }
                .forEach {
                    attempts.save(
                        attempt(Curriculum.passages.first { p -> it.id in p.skills }.id).copy(hintShown = false),
                    )
                }
            val histories = attempts.passageHistories(Curriculum.passages)
            val placed = learner.placedSkills()
            assertEquals(
                Skills.SUSTAIN_PEDAL,
                CourseMarksLoader.load(histories, placed, learner, TimeZone.UTC).next,
            )
            assertEquals(
                Skills.LEGATO_SONG,
                CourseMarksLoader.load(histories, placed, learner, TimeZone.UTC, pedal = false).next,
            )
        }

    @Test
    fun aQualifyingCheckAddsOnlyTheTransferredMark() =
        runTest {
            val skill = Skills.MIDDLE_C.id
            attempts.save(attempt(Curriculum.passages.first { skill in it.skills }.id).copy(hintShown = false))
            val before = load()
            val check =
                attempt(SkillChecks.idOf(skill, "new-phrase")).copy(
                    startedAt = Instant.parse("2026-11-16T09:00:00Z"),
                    tempoBpm = 60,
                    hintShown = false,
                )

            assertEquals(before.copy(transferred = setOf(skill)), load(listOf(check)))
        }

    @Test
    fun checkAttemptsAreReadOldestFirstAndSkipAnAttemptThatDisappears() =
        runTest {
            val skill = Skills.MIDDLE_C.id
            val first = attempt(SkillChecks.idOf(skill, "first"))
            val later =
                attempt(
                    SkillChecks.idOf(skill, "later"),
                ).copy(startedAt = Instant.parse("2026-11-16T09:00:00Z"))
            val missing = attempt(SkillChecks.idOf(skill, "missing"))
            listOf(later, missing, attempt("sight:3:42"), first).forEach { attempts.save(it) }
            val changingStore =
                object : AttemptRepositoryPort by attempts {
                    override suspend fun get(id: String): Attempt? = if (id == missing.id) null else attempts.get(id)
                }

            assertEquals(listOf(first, later), changingStore.skillCheckAttempts())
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
