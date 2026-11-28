package pianoanchor.engine.learner

import kotlinx.coroutines.test.runTest
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus
import pianoanchor.core.model.Rating
import pianoanchor.core.model.Review
import pianoanchor.engine.Tunables
import pianoanchor.engine.scheduler.Fsrs
import pianoanchor.testing.FakeLearnerRepository
import pianoanchor.testing.skillGraphOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RetentionReportTest {
    private val repository = FakeLearnerRepository()
    private val fsrs = Fsrs()
    private val model = LearnerModel(skillGraphOf("a" to emptySet(), "b" to emptySet()), repository, fsrs)
    private val day0 = LocalDate(2026, 11, 1)

    private fun day(offset: Int) = day0.plus(offset, DateTimeUnit.DAY)

    private suspend fun quiz(
        skill: String,
        rating: Rating,
        offset: Int,
    ) {
        model.recordQuiz(skill, rating, day(offset), "$skill-$offset")
    }

    @Test
    fun `no reviews gives zero qualifying and not enough`() =
        runTest {
            val summary = model.retentionSummary()
            assertEquals(0, summary.qualifyingReviews)
            assertFalse(summary.enough)
            assertEquals(5, summary.bins.size)
            assertTrue(summary.bins.all { it.reviews == 0 && it.meanPredicted == 0.0 && it.observed == 0.0 })
            assertEquals(0.0, summary.meanPredicted)
            assertEquals(0.0, summary.observed)
        }

    @Test
    fun `a skill's first review never qualifies`() =
        runTest {
            quiz("a", Rating.GOOD, 0)
            quiz("b", Rating.AGAIN, 0)
            assertEquals(0, model.retentionSummary().qualifyingReviews)
        }

    @Test
    fun `placement reviews and reviews after a placement-only state do not qualify`() =
        runTest {
            model.place(setOf("a"), day(0))
            // The state before this review was made by the placement alone.
            quiz("a", Rating.GOOD, 5)
            assertEquals(0, model.retentionSummary().qualifyingReviews)
            // Now a recalled cold check exists, so the next review qualifies.
            quiz("a", Rating.GOOD, 10)
            assertEquals(1, model.retentionSummary().qualifyingReviews)
        }

    @Test
    fun `a placement review after a played review does not qualify`() =
        runTest {
            quiz("b", Rating.GOOD, 0)
            val placement = Review("b", day(2), Rating.GOOD, PLACEMENT_ATTEMPT_ID, unaided = true)
            repository.record(placement, repository.states().getValue("b").copy(lastReviewDay = day(2)))
            assertEquals(0, model.retentionSummary().qualifyingReviews)
        }

    @Test
    fun `predicted recall is the retrievability before the review`() =
        runTest {
            quiz("a", Rating.GOOD, 0)
            quiz("a", Rating.GOOD, 3)
            val summary = model.retentionSummary()
            assertEquals(1, summary.qualifyingReviews)
            assertEquals(fsrs.retrievability(fsrs.initial(Rating.GOOD), 3), summary.meanPredicted)
            assertEquals(1.0, summary.observed)
        }

    @Test
    fun `again counts as not recalled, hard good easy as recalled`() =
        runTest {
            quiz("a", Rating.GOOD, 0)
            quiz("a", Rating.AGAIN, 1)
            quiz("a", Rating.HARD, 2)
            quiz("a", Rating.GOOD, 3)
            quiz("a", Rating.EASY, 4)
            val summary = model.retentionSummary()
            assertEquals(4, summary.qualifyingReviews)
            assertEquals(0.75, summary.observed)
        }

    @Test
    fun `bins split at the tunable edges`() {
        val predictions = listOf(0.69, 0.70, 0.899, 0.95, 1.0)
        val summary = summarizeRetention(predictions.map { RetentionSample(it, recalled = true) })
        assertEquals(listOf(1, 1, 1, 0, 2), summary.bins.map { it.reviews })
        assertEquals(Tunables.RETENTION_BIN_EDGES_PERCENT.dropLast(1), summary.bins.map { it.fromPercent })
        assertEquals(Tunables.RETENTION_BIN_EDGES_PERCENT.drop(1), summary.bins.map { it.toPercent })
    }

    @Test
    fun `sparse below five and enough at thirty`() {
        fun summary(count: Int) = summarizeRetention(List(count) { RetentionSample(0.9, recalled = true) })
        assertFalse(summary(29).enough)
        assertTrue(summary(30).enough)
        assertTrue(summary(4).bins[3].sparse)
        assertFalse(summary(5).bins[3].sparse)
    }

    @Test
    fun `means are over all qualifying reviews`() {
        val summary =
            summarizeRetention(
                listOf(
                    RetentionSample(0.5, recalled = false),
                    RetentionSample(0.9, recalled = true),
                    RetentionSample(0.95, recalled = true),
                    RetentionSample(0.85, recalled = false),
                ),
            )
        assertEquals(0.8, summary.meanPredicted, 1e-9)
        assertEquals(0.5, summary.observed)
        assertEquals(0.95, summary.bins[4].meanPredicted, 1e-9)
        assertEquals(1.0, summary.bins[4].observed)
    }
}
