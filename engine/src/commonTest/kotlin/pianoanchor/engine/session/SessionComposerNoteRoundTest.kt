package pianoanchor.engine.session

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import pianoanchor.core.model.DailyBudget
import pianoanchor.engine.content.Curriculum
import pianoanchor.engine.content.Skills
import pianoanchor.engine.learner.DailyPlan
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SessionComposerNoteRoundTest : SessionComposerFixture() {
    private fun compose(
        days: List<LocalDate>,
        due: Boolean = false,
        placed: Set<String> = setOf(Skills.TREBLE_CLEF.id),
    ) = SessionComposer.compose(
        DailyPlan(if (due) listOf(state(Skills.TREBLE_CLEF)) else emptyList(), emptyList()),
        Curriculum,
        DailyBudget.MIN_20,
        emptyMap(),
        placed,
        day,
        placed = placed,
        noteRoundDays = days,
    )

    private fun roundCards(session: Session) =
        session.cards
            .filterIsInstance<Card.Quizzes>()
            .flatMap { it.quizzes }
            .filter { it.round }

    @Test
    fun `a first round is offered once the treble clef is passed`() {
        val session = compose(emptyList())
        assertEquals(3, roundCards(session).size)
        assertEquals(
            1,
            session.cards
                .filterIsInstance<Card.Quizzes>()
                .single()
                .minutes,
        )
    }

    @Test
    fun `no round before the treble clef is passed`() {
        assertTrue(roundCards(compose(emptyList(), placed = emptySet())).isEmpty())
    }

    @Test
    fun `no second round on the same day`() {
        assertTrue(roundCards(compose(listOf(day))).isEmpty())
    }

    @Test
    fun `a recent round waits for the gap unless the clef is due`() {
        val yesterday = day.minus(1, DateTimeUnit.DAY)
        assertTrue(roundCards(compose(listOf(yesterday))).isEmpty())
        assertEquals(3, roundCards(compose(listOf(yesterday), due = true)).size)
        assertEquals(3, roundCards(compose(listOf(day.minus(2, DateTimeUnit.DAY)))).size)
    }

    @Test
    fun `the first rounds carry landmarks and the round replaces the clef concept quiz`() {
        assertTrue(roundCards(compose(emptyList())).all { it.landmarks })
        val later = compose(List(3) { day.minus(10 + it, DateTimeUnit.DAY) }, due = true)
        assertFalse(roundCards(later).any { it.landmarks })
        val quizzes =
            later.cards
                .filterIsInstance<Card.Quizzes>()
                .single()
                .quizzes
        assertEquals(3, quizzes.count { it.skillId == Skills.TREBLE_CLEF.id })
    }

    @Test
    fun `a round's clef is not reviewed again in the cold open`() {
        val session = compose(emptyList(), due = true)
        assertEquals(3, roundCards(session).size)
        assertTrue(session.moreDue.none { it.skillId == Skills.TREBLE_CLEF.id })
        assertTrue(session.cards.filterIsInstance<Card.ColdOpen>().none { it.skill.id == Skills.TREBLE_CLEF.id })
    }

    @Test
    fun `a day's round is stable`() {
        assertEquals(roundCards(compose(emptyList())), roundCards(compose(emptyList())))
    }
}
