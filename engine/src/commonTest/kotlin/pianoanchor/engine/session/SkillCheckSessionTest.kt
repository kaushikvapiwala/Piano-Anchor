package pianoanchor.engine.session

import kotlinx.datetime.LocalDate
import pianoanchor.core.model.DailyBudget
import pianoanchor.core.model.RunMode
import pianoanchor.engine.content.Curriculum
import pianoanchor.engine.content.Skills
import pianoanchor.engine.learner.DailyPlan
import pianoanchor.engine.lesson.SkillCheckGenerator
import pianoanchor.engine.matcher.TempoRung
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertTrue

class SkillCheckSessionTest {
    private val day = LocalDate(2026, 11, 15)

    @Test
    fun `the check comes first in the warm-up and its minute counts as review`() {
        val skill = Skills.GRAND_STAFF_TURNS_RESTS.id
        val check = checkNotNull(SkillCheckGenerator.passage(skill, day))
        val plan = DailyPlan(emptyList(), emptyList())
        val session =
            SessionComposer.compose(
                plan,
                Curriculum,
                DailyBudget.MIN_20,
                emptyMap(),
                emptySet(),
                day,
                skillCheck = check,
            )
        val card = assertIs<Card.SkillCheck>(session.cards.first())
        assertEquals(skill, card.skillId)
        assertEquals(TempoRung.P70, card.rung)
        assertEquals(RunMode.PERFORM, card.mode)
        assertEquals(check, card.passage)
        assertEquals(card.minutes, session.reviewMinutes)
        assertEquals(20, session.cards.sumOf { it.minutes })
        assertEquals(card, assertIs<SessionStep.WarmUp>(SessionRunner.steps(session).first()).card)
    }

    @Test
    fun `the composer requires a skill-check passage and the default has no check`() {
        val plan = DailyPlan(emptyList(), emptyList())
        val default = SessionComposer.compose(plan, Curriculum, DailyBudget.MIN_20, emptyMap(), emptySet(), day)
        assertTrue(default.cards.none { it is Card.SkillCheck })
        assertFailsWith<IllegalArgumentException> {
            SessionComposer.compose(
                plan,
                Curriculum,
                DailyBudget.MIN_20,
                emptyMap(),
                emptySet(),
                day,
                skillCheck = Curriculum.passages.first(),
            )
        }
    }
}
