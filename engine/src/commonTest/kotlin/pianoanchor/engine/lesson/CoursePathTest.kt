package pianoanchor.engine.lesson

import pianoanchor.engine.content.Curriculum
import pianoanchor.engine.content.Skills
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CoursePathTest {
    private fun build(
        marks: CourseMarks,
        due: Set<String> = emptySet(),
        inProgress: Set<String> = emptySet(),
    ) = CoursePath.build(Curriculum, marks, due, inProgress)

    private fun List<PathUnit>.node(id: String) = flatMap { it.nodes }.first { it.skill.id == id }

    private val course = CourseProgress.skills(Curriculum)

    @Test
    fun aNewLearnerIsHereAtTheFirstConceptAndEverythingElseIsUpcoming() {
        val nodes = build(CourseMarks(emptySet(), emptySet(), course.first())).flatMap { it.nodes }

        assertEquals(NodeState.HERE, nodes.first().state)
        assertTrue(nodes.drop(1).all { it.state == NodeState.UPCOMING })
    }

    @Test
    fun learnedBeatsPassedAndHereIsTheNextConcept() {
        val first = course[0].id
        val second = course[1].id
        val marks = CourseMarks(setOf(first, second), setOf(first), course[2])
        val path = build(marks)

        assertEquals(NodeState.LEARNED, path.node(first).state)
        assertEquals(NodeState.PASSED, path.node(second).state)
        assertEquals(NodeState.HERE, path.node(course[2].id).state)
        assertEquals(NodeState.UPCOMING, path.node(course[3].id).state)
    }

    @Test
    fun whenEveryConceptIsPassedNoNodeIsHere() {
        val all = course.map { it.id }.toSet()
        val nodes = build(CourseMarks(all, emptySet(), null)).flatMap { it.nodes }

        assertTrue(nodes.none { it.state == NodeState.HERE })
        assertTrue(nodes.all { it.state == NodeState.PASSED })
    }

    @Test
    fun withNoNextConceptNothingUnpassedIsHere() {
        val nodes = build(CourseMarks(emptySet(), emptySet(), null)).flatMap { it.nodes }

        assertTrue(nodes.all { it.state == NodeState.UPCOMING })
    }

    @Test
    fun reviewAndInProgressFlagsFollowTheirSets() {
        val path =
            build(
                CourseMarks(emptySet(), emptySet(), course.first()),
                due = setOf(Skills.MIDDLE_C.id),
                inProgress = setOf(Skills.HAND_SHAPE.id),
            )

        assertTrue(path.node(Skills.MIDDLE_C.id).review)
        assertFalse(path.node(Skills.MIDDLE_C.id).inProgress)
        assertTrue(path.node(Skills.HAND_SHAPE.id).inProgress)
        assertFalse(path.node(Skills.HAND_SHAPE.id).review)
    }

    @Test
    fun theMoreSongsUnitIsLeftOutAndTheRestKeepTeachingOrder() {
        val path = build(CourseMarks(emptySet(), emptySet(), course.first()))

        assertEquals(Curriculum.units.dropLast(1).map { it.id }, path.map { it.id })
        assertEquals(course.map { it.id }, path.flatMap { it.nodes }.map { it.skill.id })
        assertEquals(Curriculum.units.first().title, path.first().title)
    }

    @Test
    fun theStripAtTheFirstConceptStartsThereAndRunsOneAhead() {
        val path = build(CourseMarks(emptySet(), emptySet(), course.first()))

        val strip = checkNotNull(CoursePath.strip(path))

        assertEquals(course.take(2).map { it.id }, strip.spots.map { it.node.skill.id })
        assertEquals(course.first().id, strip.current.node.skill.id)
        assertEquals(0, strip.current.unitNumber)
        assertFalse(strip.complete)
    }

    @Test
    fun theStripInTheMiddleHoldsOneBackAndOneAheadAcrossAUnitBorder() {
        val next = course[course.indexOfFirst { it.id == Skills.RH_C_POSITION.id }]
        val before = course.takeWhile { it.id != next.id }.map { it.id }.toSet()
        val path = build(CourseMarks(before, emptySet(), next))

        val strip = checkNotNull(CoursePath.strip(path))

        val at = course.indexOf(next)
        assertEquals(course.subList(at - 1, at + 2).map { it.id }, strip.spots.map { it.node.skill.id })
        assertEquals(setOf(0, 1), strip.spots.map { it.unitNumber }.toSet())
        assertEquals(next.id, strip.current.node.skill.id)
    }

    @Test
    fun aFinishedCourseEndsTheStripAtTheLastConcept() {
        val all = course.map { it.id }.toSet()
        val path = build(CourseMarks(all, all, null))

        val strip = checkNotNull(CoursePath.strip(path))

        assertTrue(strip.complete)
        assertEquals(course.last().id, strip.current.node.skill.id)
        assertEquals(course.takeLast(2).map { it.id }, strip.spots.map { it.node.skill.id })
    }

    @Test
    fun anEmptyPathHasNoStrip() {
        assertEquals(null, CoursePath.strip(emptyList()))
        assertEquals(null, CoursePath.strip(listOf(PathUnit(0, "empty", "Empty", emptyList()))))
    }

    @Test
    fun eachUnitCarriesItsNumberFromTheCurriculum() {
        val path = build(CourseMarks(emptySet(), emptySet(), course.first()))

        assertEquals(path.map { unit -> Curriculum.units.indexOfFirst { it.id == unit.id } }, path.map { it.number })
        assertEquals(0, path.first().number)
    }
}
