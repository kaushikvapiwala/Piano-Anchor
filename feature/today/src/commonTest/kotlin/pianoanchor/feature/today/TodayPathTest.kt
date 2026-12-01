package pianoanchor.feature.today

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import pianoanchor.core.model.Band
import pianoanchor.core.model.LessonStep
import pianoanchor.engine.content.Curriculum
import pianoanchor.engine.content.Skills
import pianoanchor.engine.learner.LearnerModel
import pianoanchor.engine.lesson.CourseProgress
import pianoanchor.engine.lesson.NodeState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The course path Today shows under the hero: its marks come from the stored history, placement and due reviews. */
@OptIn(ExperimentalCoroutinesApi::class)
class TodayPathTest : TodayViewModelFixture() {
    private fun TodayState.nodes() = path.orEmpty().flatMap { it.nodes }

    private val course = CourseProgress.skills(Curriculum)

    @Test
    fun aNewLearnerIsHereAtTheFirstConcept() =
        runTest(dispatcher) {
            val vm = viewModel()

            val nodes = vm.state.value.nodes()
            assertEquals(course.map { it.id }, nodes.map { it.skill.id })
            assertEquals(NodeState.HERE, nodes.first().state)
            assertTrue(nodes.drop(1).all { it.state == NodeState.UPCOMING })
        }

    @Test
    fun aPlacedLearnerIsLearnedUpToTheirPlacementAndHereAfterIt() =
        runTest(dispatcher) {
            LearnerModel(Curriculum.graph, learnerRepository).place(setOf(Skills.HAND_SHAPE.id), today)
            val vm = viewModel()

            val nodes = vm.state.value.nodes()
            assertEquals(NodeState.LEARNED, nodes.first { it.skill.id == Skills.HAND_SHAPE.id }.state)
            assertEquals(NodeState.HERE, nodes[1].state)
        }

    @Test
    fun aMidCourseLearnerShowsADueReviewAndALessonLeftMidWayApartFromTheirPlace() =
        runTest(dispatcher) {
            playedOn(
                "2026-11-10",
                passageId =
                    Curriculum.passages
                        .first {
                            Skills.HAND_SHAPE.id in it.skills
                        }.id,
                band = Band.CLEAN,
            )
            givenStates(skillState(Skills.HAND_SHAPE.id))
            settings.update { it.copy(lessonSteps = mapOf(course[1].id to LessonStep.SEE)) }
            val vm = viewModel()

            val nodes = vm.state.value.nodes()
            val first = nodes.first()
            assertEquals(NodeState.PASSED, first.state)
            assertTrue(first.review)
            assertEquals(NodeState.HERE, nodes[1].state)
            assertTrue(nodes[1].inProgress)
            assertTrue(!nodes[1].review)
        }

    @Test
    fun aFinishedCourseHasNoConceptHere() =
        runTest(dispatcher) {
            Curriculum.passages.forEachIndexed { i, passage ->
                playedOn("2026-11-10", "tick-$i", Band.CLEAN, null, passage.id, pedalPresses = passage.pedal.size)
            }
            val vm = viewModel()

            assertTrue(
                vm.state.value
                    .nodes()
                    .none { it.state == NodeState.HERE },
            )
        }

    @Test
    fun aStoreThatCantBeReadLeavesNoPathUntilRefreshed() =
        runTest(dispatcher) {
            attempts.failing = true
            val vm = viewModel()
            assertNull(vm.state.value.path)

            attempts.failing = false
            vm.refresh()
            runCurrent()

            assertNotNull(vm.state.value.path)
        }
}
