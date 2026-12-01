package pianoanchor.engine.lesson

import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import pianoanchor.core.model.Attempt
import pianoanchor.core.model.Band
import pianoanchor.core.model.RunMode
import pianoanchor.core.model.summary
import pianoanchor.engine.content.Curriculum
import pianoanchor.engine.content.Skills
import pianoanchor.engine.learner.LearnerModel
import pianoanchor.engine.session.passageHistories
import pianoanchor.testing.FakeAttemptRepository
import pianoanchor.testing.FakeLearnerRepository
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

/** The learner's path through the rest check over two days, from stored attempts alone. */
class SkillCheckFlowTest {
    private val zone = TimeZone.UTC
    private val rest = Skills.GRAND_STAFF_TURNS_RESTS.id
    private val attempts = FakeAttemptRepository()
    private val learner = LearnerModel(Curriculum.graph, FakeLearnerRepository())
    private val day1 = LocalDate(2026, 12, 1)
    private val day2 = LocalDate(2026, 12, 2)

    private fun take(
        id: String,
        passageId: String,
        at: String,
        timed: Boolean,
    ) = Attempt(
        id = id,
        passageId = passageId,
        deviceId = "usb-1",
        startedAt = Instant.parse(at),
        durationNanos = 1,
        stepCount = 1,
        wrongNotes = 0,
        incompleteChords = 0,
        accuracy = 1.0,
        band = Band.CLEAN,
        events = emptyList(),
        tempoBpm = if (timed) 70 else null,
        playedNotes = emptyList(),
        mode = if (timed) RunMode.PERFORM else RunMode.PRACTICE,
        hintShown = false,
    )

    private suspend fun marksAndDue(day: LocalDate): Pair<CourseMarks, String?> {
        val history = attempts.passageHistories(Curriculum.passages)
        val checks = attempts.skillCheckAttempts()
        val marks = CourseMarksLoader.load(history, emptySet(), learner, zone, checks)
        val due =
            SkillCheckGenerator.due(
                CourseProgress.passedOn(Curriculum, history, zone),
                marks.transferred,
                checks.map { it.summary },
                day,
                zone,
            )
        return marks to due
    }

    @Test
    fun `passed on day one, checked cleanly on day two, transferred and not offered again`() =
        runTest {
            val passage = Curriculum.passages.first { rest in it.skills }
            attempts.save(take("pass", passage.id, "2026-12-01T10:00:00Z", timed = false))
            assertNull(marksAndDue(day1).second)

            assertEquals(rest, marksAndDue(day2).second)
            val phrase = checkNotNull(SkillCheckGenerator.passage(rest, day2))
            attempts.save(take("check", phrase.id, "2026-12-02T10:00:00Z", timed = true))

            val (marks, due) = marksAndDue(day2)
            assertTrue(rest in marks.transferred)
            assertNull(due)
        }

    @Test
    fun `a replayed check on the same day adds nothing once the skill is transferred`() =
        runTest {
            val passage = Curriculum.passages.first { rest in it.skills }
            attempts.save(take("pass", passage.id, "2026-12-01T10:00:00Z", timed = false))
            val phrase = checkNotNull(SkillCheckGenerator.passage(rest, day2))
            attempts.save(take("first", phrase.id, "2026-12-02T10:00:00Z", timed = true))
            val before = marksAndDue(day2).first

            attempts.save(take("replay", phrase.id, "2026-12-02T11:00:00Z", timed = true))
            val (after, due) = marksAndDue(day2)

            assertEquals(before, after)
            assertNull(due)
        }
}
