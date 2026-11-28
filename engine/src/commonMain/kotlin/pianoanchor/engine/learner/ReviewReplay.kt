package pianoanchor.engine.learner

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.daysUntil
import kotlinx.datetime.plus
import pianoanchor.core.model.MemoryState
import pianoanchor.core.model.Rating
import pianoanchor.core.model.Review
import pianoanchor.core.model.SkillState
import pianoanchor.core.model.unaided
import pianoanchor.engine.Tunables
import pianoanchor.engine.scheduler.Fsrs

/**
 * The pure rule that turns reviews into skill states: each review moves the skill's [SkillState] on by one FSRS step.
 * [LearnerModel] applies it as it records a review and in `replay`; the sync use case applies it to a merged
 * snapshot's reviews of each learner, so the states of every learner come from one rule
 * (`docs/algorithms/learner-model.md`).
 */
public class ReviewReplay(
    private val fsrs: Fsrs = Fsrs(),
) {
    /** The state after [review]: the first review starts the skill, later ones update [before]. */
    public fun apply(
        review: Review,
        before: SkillState?,
    ): SkillState {
        val memory =
            if (before == null) {
                fsrs.initial(review.rating)
            } else {
                fsrs.next(before.memory, before.lastReviewDay.daysUntil(review.day), review.rating)
            }
        // A placement is a claim, not a check: it sets learned but is neither a clean nor a recalled cold check.
        val placement = review.attemptId == PLACEMENT_ATTEMPT_ID
        val recalledNow = review.rating != Rating.AGAIN && !placement
        val clean = (before?.cleanColdChecks ?: 0) + (review.rating == Rating.GOOD && !placement).toInt()
        val recalled = (before?.recalledColdChecks ?: 0) + recalledNow.toInt()
        val unaided = (before?.unaidedRecalledChecks ?: 0) + (review.unaided && recalledNow).toInt()
        val earned = earnsLearned(memory, clean, recalled, unaided)
        val learned = before?.learned == true || placement || earned
        return SkillState(
            skillId = review.skillId,
            memory = memory,
            introducedDay = if (before == null) review.day else before.introducedDay,
            lastReviewDay = review.day,
            dueDay = review.day.plus(fsrs.intervalDays(memory), DateTimeUnit.DAY),
            cleanColdChecks = clean,
            recalledColdChecks = recalled,
            unaidedRecalledChecks = unaided,
            learned = learned,
        )
    }

    /**
     * The state of every skill that has a review in [reviews] (any order, any skills): each skill's reviews applied
     * in day order, the states in skill-id order.
     */
    public fun statesOf(reviews: Collection<Review>): List<SkillState> =
        reviews
            .groupBy { it.skillId }
            .toSortedMap()
            .values
            .map { skillReviews ->
                val ordered = skillReviews.sortedBy { it.day }
                ordered.drop(1).fold(apply(ordered.first(), null)) { state, review -> apply(review, state) }
            }

    /** Whether these counts and [memory] earn learned (`docs/algorithms/learner-model.md`). */
    private fun earnsLearned(
        memory: MemoryState,
        clean: Int,
        recalled: Int,
        unaided: Int,
    ): Boolean {
        val stableAndClean =
            clean >= Tunables.LEARNED_MIN_CLEAN_COLD_CHECKS && memory.stability >= Tunables.LEARNED_MIN_STABILITY_DAYS
        val mature = memory.stability >= Tunables.LEARNED_MATURE_STABILITY_DAYS
        return recalled >= Tunables.LEARNED_MIN_RECALLED_COLD_CHECKS &&
            unaided >= Tunables.LEARNED_MIN_UNAIDED_CHECKS &&
            (stableAndClean || mature)
    }
}

private fun Boolean.toInt(): Int = if (this) 1 else 0
