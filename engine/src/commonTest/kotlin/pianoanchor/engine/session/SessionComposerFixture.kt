package pianoanchor.engine.session

import kotlinx.datetime.LocalDate
import pianoanchor.core.model.DailyBudget
import pianoanchor.core.model.MemoryState
import pianoanchor.core.model.Skill
import pianoanchor.core.model.SkillGraph
import pianoanchor.core.model.SkillState
import pianoanchor.core.model.Track
import pianoanchor.engine.content.Curriculum
import pianoanchor.engine.content.Skills
import pianoanchor.engine.learner.DailyPlan
import pianoanchor.engine.lesson.CourseProgress
import pianoanchor.engine.matcher.TempoRung
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/** Shared fixtures of the session composer tests. */
abstract class SessionComposerFixture {
    protected val day = LocalDate(2026, 11, 15)

    protected fun state(
        skill: Skill,
        learned: Boolean = false,
    ) = SkillState(
        skillId = skill.id,
        memory = MemoryState(stability = 2.0, difficulty = 5.0),
        introducedDay = day,
        lastReviewDay = day,
        dueDay = day,
        cleanColdChecks = 0,
        recalledColdChecks = 0,
        unaidedRecalledChecks = 0,
        learned = learned,
    )

    protected fun passage(id: String) = checkNotNull(Curriculum.passage("builtin:$id")) { id }

    /** The course skills moved off the core track, so the composer offers no quizzes: the cold-open tests need none. */
    protected val noQuizzes = SkillGraph(Curriculum.graph.skills.map { it.copy(track = Track.SONGS) })

    protected fun compose(
        plan: DailyPlan,
        history: Map<String, PassageHistory> = emptyMap(),
        budget: DailyBudget = DailyBudget.MIN_20,
        learned: Set<String> = learnedWithPrerequisites(plan),
    ) = SessionComposer.compose(plan, Curriculum, budget, history, learned, day, noQuizzes)

    protected fun composeWithQuizzes(
        plan: DailyPlan,
        history: Map<String, PassageHistory> = emptyMap(),
        budget: DailyBudget = DailyBudget.MIN_20,
        quizzesDone: Int = 0,
    ) = SessionComposer.compose(
        plan,
        Curriculum,
        budget,
        history,
        learnedWithPrerequisites(plan),
        day,
        quizzesDone = quizzesDone,
    )

    /** The learned skills of [plan]'s due list and everything they build on. */
    protected fun learnedWithPrerequisites(plan: DailyPlan): Set<String> {
        val result = HashSet<String>()

        fun add(id: String) {
            if (result.add(id)) {
                Curriculum.graph
                    .byId(id)
                    ?.prerequisites
                    ?.forEach(::add)
            }
        }
        plan.due.filter { it.learned }.forEach { add(it.skillId) }
        return result
    }

    /** One learned skill, enough for a song: pieces are open whatever is learned. */
    protected val oneLearnedSkill = setOf(Skills.RH_C_POSITION.id)

    protected fun songOf(session: Session) = session.cards.filterIsInstance<Card.Song>().singleOrNull()

    protected fun played(
        epochSecond: Long?,
        vararg tempos: Int,
    ) = PassageHistory(epochSecond?.let { Instant.parse("2026-11-15T08:00:00Z") + it.seconds }, tempos.toSet())

    protected val unaidedClean =
        PassageHistory(null, emptySet(), cleanWait = true, firstCleanUnaidedWait = Instant.fromEpochSeconds(1))

    /** Every passage played clean at every rung, wait mode included: the whole course is passed. */
    protected val everyUnitClean: Map<String, PassageHistory> =
        Curriculum.units
            .flatMap { it.passages }
            .associate { it.id to unaidedClean.copy(cleanTempos = setOf(TempoRung.P100.bpm(it)!!)) }

    /** A clean wait-mode run of the first passage of every course skill before [skill]: the lesson is [skill]. */
    protected fun coursePassedBefore(skill: Skill): Map<String, PassageHistory> =
        CourseProgress
            .skills(Curriculum)
            .takeWhile { it != skill }
            .associate { done ->
                Curriculum.passages.first { done.id in it.skills }.id to
                    unaidedClean
            }

    /** Finger-number tunes taught, so the Unit 1 pieces can be Today's song. */
    protected val songTaught get() = coursePassedBefore(Skills.BARS_AND_COUNTING)
}
