package pianoanchor.engine.lesson

import kotlinx.datetime.TimeZone
import pianoanchor.core.model.Skill
import pianoanchor.core.ports.AttemptRepositoryPort
import pianoanchor.engine.content.Curriculum
import pianoanchor.engine.learner.LearnerModel
import pianoanchor.engine.session.passageHistories

/**
 * Where the learner stands in the beginner course: the course skills [passed] (a clean unaided wait-mode run, or
 * placed), the ones [learned] (recalled on a later day) and the [next] concept to learn, or null when all are passed.
 */
public data class CourseMarks(
    val passed: Set<String>,
    val learned: Set<String>,
    val next: Skill?,
)

/** Reads the [CourseMarks] from the stored history: one recipe for the Songs tab and the Today path. */
public object CourseMarksLoader {
    /**
     * The marks of [learner] from the runs in [attempts], with learner days in [zone]. Every passage counts: a concept
     * passes on a clean unaided wait-mode run of any of its passages, pieces or not.
     * @throws StorageUnavailableException when the history or the reviews can't be read.
     */
    public suspend fun load(
        attempts: AttemptRepositoryPort,
        learner: LearnerModel,
        zone: TimeZone,
    ): CourseMarks {
        val history = attempts.passageHistories(Curriculum.passages)
        val placed = learner.placedSkills()
        val passed = CourseProgress.passed(Curriculum, history, placed)
        val passedOn = CourseProgress.passedOn(Curriculum, history, zone)
        val learned = CourseProgress.learned(Curriculum, passedOn, learner.reviewsOf(passedOn.keys), placed)
        return CourseMarks(passed, learned, CourseProgress.next(Curriculum, passed))
    }
}
