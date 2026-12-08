package pianoanchor.feature.today

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import pianoanchor.core.model.Rating
import pianoanchor.core.model.Skill
import pianoanchor.engine.content.Curriculum
import pianoanchor.engine.content.EarSkills
import pianoanchor.engine.content.Skills
import pianoanchor.engine.learner.LearnerModel
import pianoanchor.engine.lesson.QuizMaker
import pianoanchor.engine.matcher.TempoRung
import pianoanchor.engine.session.Card
import pianoanchor.engine.session.Session
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** What the card between steps (and the recap) says each finished step achieved. */
@OptIn(ExperimentalCoroutinesApi::class)
class SessionFlowResultTest : SessionFlowFixture() {
    private fun quiz(skill: Skill) = checkNotNull(QuizMaker.make(skill.id, emptySet(), Random(1)))

    private fun TestScope.finishFirstStep(
        card: Card,
        vararg followers: Card,
    ): SessionFlowViewModel {
        val vm = flow()
        vm.start(Session(listOf(card) + followers, 0, 5, 6, 2, emptyList()), emptySet())
        runCurrent()
        vm.stepFinished()
        runCurrent()
        return vm
    }

    private suspend fun review(
        skill: Skill,
        rating: Rating,
        day: LocalDate = today,
    ) = LearnerModel(Curriculum.graph, learnerRepository).recordQuiz(skill.id, rating, day, "q-${skill.id}-$day")

    @Test
    fun `a finished quiz warm-up counts today's reviews and the recalled ones`() =
        runTest(dispatcher) {
            val skills = listOf(Skills.MIDDLE_C, Skills.TREBLE_CLEF, Skills.WHITE_KEY_NAMES, Skills.STEADY_BEAT)
            review(skills[0], Rating.GOOD)
            review(skills[1], Rating.AGAIN)
            review(skills[2], Rating.EASY)
            review(skills[3], Rating.GOOD, LocalDate(2026, 11, 17))
            val vm = finishFirstStep(Card.Quizzes(skills.map(::quiz), 2), song)

            assertEquals(StepResult.WarmUp(3, 2), vm.state.value.lastResult)
        }

    @Test
    fun `a finished Learn step whose skill passed reads Learned`() =
        runTest(dispatcher) {
            LearnerModel(Curriculum.graph, learnerRepository).place(setOf(Skills.HAND_SHAPE.id), today)
            val vm = finishFirstStep(lesson, song)

            assertEquals(StepResult.Learn(Skills.HAND_SHAPE.title, true), vm.state.value.lastResult)
        }

    @Test
    fun `a finished Learn step not yet passed reads Practised`() =
        runTest(dispatcher) {
            val vm = finishFirstStep(lesson, song)

            assertEquals(StepResult.Learn(Skills.HAND_SHAPE.title, false), vm.state.value.lastResult)
        }

    @Test
    fun `a finished play-along names the piece`() =
        runTest(dispatcher) {
            val along = Card.Song(Curriculum.passages.first { it.chords.isNotEmpty() }, TempoRung.WAIT, 8)
            val vm = flow()
            vm.start(Session(listOf(along, ear), 0, 0, 8, 2, emptyList()), emptySet())
            runCurrent()
            vm.stepFinished()
            runCurrent()
            assertNull(vm.state.value.lastResult)
            vm.goNow()
            runCurrent()
            vm.stepFinished()
            runCurrent()

            assertEquals(StepResult.PlayAlong(along.passage.title), vm.state.value.lastResult)
        }

    @Test
    fun `a finished ear step counts skills reviewed today`() =
        runTest(dispatcher) {
            LearnerModel(Curriculum.graph, learnerRepository)
                .recordQuiz(EarSkills.ECHO_NOTE.id, Rating.GOOD, today, "q")
            val vm =
                finishFirstStep(
                    Card.Ear(listOf(EarSkills.ECHO_NOTE, EarSkills.all[1]), 2),
                    Card.SightReading(1, passage),
                )

            assertEquals(StepResult.Ear(1), vm.state.value.lastResult)
        }

    @Test
    fun `a step left with nothing recorded falls back to the done card`() =
        runTest(dispatcher) {
            val vm = finishFirstStep(Card.Quizzes(listOf(quiz(Skills.MIDDLE_C)), 2), song)
            assertNull(vm.state.value.lastResult)

            learnerRepository.failing = true
            val failed = finishFirstStep(lesson, song)
            assertNull(failed.state.value.lastResult)
            assertNotNull(failed.state.value.between)
        }

    @Test
    fun `the recap lists each step's result in step order`() =
        runTest(dispatcher) {
            review(Skills.MIDDLE_C, Rating.GOOD)
            val vm = flow()
            vm.start(
                Session(listOf(Card.Quizzes(listOf(quiz(Skills.MIDDLE_C)), 2), lesson), 0, 5, 6, 2, emptyList()),
                emptySet(),
            )
            runCurrent()
            vm.stepFinished()
            runCurrent()
            vm.goNow()
            runCurrent()
            vm.stepFinished()
            runCurrent()

            assertEquals(
                listOf(StepResult.WarmUp(1, 1), StepResult.Learn(Skills.HAND_SHAPE.title, false)),
                assertNotNull(vm.state.value.recap).results,
            )
        }
}
