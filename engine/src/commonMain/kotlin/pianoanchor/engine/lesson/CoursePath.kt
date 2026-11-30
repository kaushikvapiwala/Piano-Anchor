package pianoanchor.engine.lesson

import pianoanchor.core.model.Skill
import pianoanchor.engine.Tunables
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
 * mid-way (a saved lesson step: the lesson can be resumed). In the words shown, in progress wins over [state] (a
 * practised or learned concept with a saved step reads "In progress"); [review] is shown beside, never instead.
 */
public data class PathNode(
    val skill: Skill,
    val state: NodeState,
    val review: Boolean,
    val inProgress: Boolean,
)

/**
 * One unit of the course path: its [number] in the curriculum (Unit 0 to 7), [title] and its concepts in teaching
 * order.
 */
public data class PathUnit(
    val number: Int,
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
            .mapIndexed { number, unit ->
                PathUnit(
                    number,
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

/** One concept of the path with its place: its [unit] (numbered as the course names units) and the [node]. */
public data class PathSpot(
    val unit: PathUnit,
    val node: PathNode,
) {
    val unitNumber: Int get() = unit.number
}

/**
 * The compact view of the path around the current concept: the [spots] near it in teaching order, the [current] one
 * ("you are here", or the last concept once the course is [complete]).
 */
public data class PathStrip(
    val spots: List<PathSpot>,
    val current: PathSpot,
    val complete: Boolean,
)

/**
 * The strip of [path] around its current concept: [Tunables.PATH_STRIP_BEFORE] concepts before and
 * [Tunables.PATH_STRIP_AFTER] after, across unit borders. Null when the path has no concept. When no concept is HERE
 * the course is complete and the strip ends at its last concept.
 */
public fun CoursePath.strip(path: List<PathUnit>): PathStrip? {
    val spots = ArrayList<PathSpot>()
    for (unit in path) unit.nodes.mapTo(spots) { PathSpot(unit, it) }
    if (spots.isEmpty()) return null
    val here = spots.indexOfFirst { it.node.state == NodeState.HERE }
    val at = if (here >= 0) here else spots.lastIndex
    val from = maxOf(0, at - Tunables.PATH_STRIP_BEFORE)
    val to = minOf(spots.lastIndex, at + Tunables.PATH_STRIP_AFTER)
    return PathStrip(spots.subList(from, to + 1), spots[at], complete = here < 0)
}
