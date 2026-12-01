package pianoanchor.engine.lesson

import kotlinx.datetime.TimeZone
import pianoanchor.core.model.Attempt
import pianoanchor.core.model.Skill
import pianoanchor.engine.content.Curriculum
import pianoanchor.engine.learner.LearnerModel
import pianoanchor.engine.session.PassageHistory

/**
 * Where the learner stands in the beginner course: the course skills [passed] (a clean unaided wait-mode run, or
 * placed), the ones [learned] (recalled on a later day) and the [next] concept to learn, or null when all are passed.
 */
public data class CourseMarks(
    val passed: Set<String>,
    val learned: Set<String>,
    val next: Skill?,
    /** Passed skills demonstrated in unfamiliar music on a later learner day. */
    val transferred: Set<String> = emptySet(),
)

/** Reads the [CourseMarks] from the stored history: one recipe for the Songs tab and the Today path. */
public object CourseMarksLoader {
    /**
     * The marks of [learner] from the passage [history] (of every passage: a concept passes on a clean unaided
     * wait-mode run of any of its passages, pieces or not) and the [placed] skills, with learner days in [zone]. The
     * caller reads both once and shares them. [checks] supplies later-day transfer evidence. On a piano
     * without a pedal ([pedal] false) the next concept skips the pedal ones (`CourseProgress.next`).
     * @throws StorageUnavailableException when the reviews can't be read.
     */
    public suspend fun load(
        history: Map<String, PassageHistory>,
        placed: Set<String>,
        learner: LearnerModel,
        zone: TimeZone,
        checks: List<Attempt> = emptyList(),
        pedal: Boolean = true,
    ): CourseMarks {
        val passed = CourseProgress.passed(Curriculum, history, placed)
        val passedOn = CourseProgress.passedOn(Curriculum, history, zone)
        val learned = CourseProgress.learned(Curriculum, passedOn, learner.reviewsOf(passedOn.keys), placed)
        return CourseMarks(
            passed,
            learned,
            CourseProgress.next(Curriculum, passed, pedal),
            SkillChecks.transferred(passedOn, checks, zone),
        )
    }
}
