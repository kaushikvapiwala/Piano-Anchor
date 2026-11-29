package pianoanchor.engine.lesson

import pianoanchor.core.model.Skill
import pianoanchor.engine.content.Curriculum

/** How far the learner is with one concept of the course path. Nothing is ever locked. */
public enum class NodeState {
    /** Passed and recalled on a later day. */
    LEARNED,

    /** Passed, not yet recalled. */
    PASSED,

    /** The next concept to learn: "you are here". */
    HERE,

    /** Not reached yet. */
    UPCOMING,
}

/**
 * One concept on the path. [review] is true when it is due for recall today; [inProgress] when a lesson of it was left
 * mid-way.
 */
public data class PathNode(
    val skill: Skill,
    val state: NodeState,
    val review: Boolean,
    val inProgress: Boolean,
)

/** One unit of the course path: its [title] and its concepts in teaching order. */
public data class PathUnit(
    val id: String,
    val title: String,
    val nodes: List<PathNode>,
)

/** The course as a path of units and concept nodes (`docs/ui/living-studio.md`, Today). Pure. */
public object CoursePath {
    /**
     * The units of [curriculum] in teaching order, each with its course skills in order; a unit with no course skill
     * (the optional "More songs") is left out. A node is LEARNED when in `marks.learned` (that beats passed), else
     * PASSED when in `marks.passed`, else HERE when it is `marks.next`, else UPCOMING. [due] holds the skill ids due
     * for review today and [inProgress] the ids of lessons left mid-way.
     */
    public fun build(
        curriculum: Curriculum,
        marks: CourseMarks,
        due: Set<String>,
        inProgress: Set<String>,
    ): List<PathUnit> {
        val course = CourseProgress.skills(curriculum).associateBy { it.id }
        return curriculum.units
            .map { unit ->
                PathUnit(
                    unit.id,
                    unit.title,
                    unit.skills.mapNotNull { course[it] }.map { skill ->
                        PathNode(skill, stateOf(skill, marks), skill.id in due, skill.id in inProgress)
                    },
                )
            }.filter { it.nodes.isNotEmpty() }
    }

    private fun stateOf(
        skill: Skill,
        marks: CourseMarks,
    ): NodeState =
        when {
            skill.id in marks.learned -> NodeState.LEARNED
            skill.id in marks.passed -> NodeState.PASSED
            skill.id == marks.next?.id -> NodeState.HERE
            else -> NodeState.UPCOMING
        }
}
