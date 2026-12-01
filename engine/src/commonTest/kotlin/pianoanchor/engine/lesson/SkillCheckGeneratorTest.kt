package pianoanchor.engine.lesson

import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import pianoanchor.core.model.AttemptSummary
import pianoanchor.core.model.Band
import pianoanchor.core.model.TICKS_PER_QUARTER
import pianoanchor.engine.Tunables
import pianoanchor.engine.content.Skills
import pianoanchor.engine.notation.Engraving
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

class SkillCheckGeneratorTest {
    private val rests = Skills.GRAND_STAFF_TURNS_RESTS.id
    private val day = LocalDate(2026, 12, 3)
    private val zone = TimeZone.UTC

    private fun summary(
        id: String,
        passageId: String,
        at: String,
    ) = AttemptSummary(id, passageId, Instant.parse(at), Band.GOOD)

    @Test
    fun `the phrase is a check of the rest skill for that day`() {
        val passage = assertNotNull(SkillCheckGenerator.passage(rests, day))
        assertEquals(SkillChecks.idOf(rests, "2026-12-03"), passage.id)
        assertEquals(setOf(rests), passage.skills)
    }

    @Test
    fun `the same day gives the same phrase`() =
        assertEquals(SkillCheckGenerator.passage(rests, day), SkillCheckGenerator.passage(rests, day))

    @Test
    fun `another day gives other notes`() =
        assertNotEquals(
            SkillCheckGenerator.passage(rests, day)?.steps,
            SkillCheckGenerator.passage(rests, day.plus(1, kotlinx.datetime.DateTimeUnit.DAY))?.steps,
        )

    @Test
    fun `every phrase over a year has a note entering after a rest in the same bar`() {
        repeat(365) { offset ->
            val passage =
                assertNotNull(SkillCheckGenerator.passage(rests, day.plus(offset, kotlinx.datetime.DateTimeUnit.DAY)))
            val bar = passage.timeSignature.barTicks
            val entries =
                Engraving.engrave(passage).rests.map { it.endTicks(bar) }.filter { end ->
                    end % bar != 0 && passage.steps.any { it.onsetTicks == end }
                }
            assertTrue(entries.isNotEmpty(), "day +$offset")
        }
    }

    @Test
    fun `the hands check repeats its left-hand pulse and changes the melody by day`() {
        val hands = Skills.HANDS_TOGETHER_HELD.id
        val passage = assertNotNull(SkillCheckGenerator.passage(hands, day))
        val tomorrow = assertNotNull(SkillCheckGenerator.passage(hands, day.plus(1, kotlinx.datetime.DateTimeUnit.DAY)))
        assertEquals(passage, SkillCheckGenerator.passageOf(passage.id))
        val left = passage.steps.filter { step -> step.notes.any { it.pitch.number < 60 } }
        assertEquals(
            (0..<passage.steps.last().onsetTicks + TICKS_PER_QUARTER step TICKS_PER_QUARTER).toList(),
            left.map { it.onsetTicks },
        )
        assertNotEquals(passage.steps, tomorrow.steps)
    }

    @Test
    fun `a skill without a check has no phrase`() = assertNull(SkillCheckGenerator.passage(Skills.C_CHORD.id, day))

    @Test
    fun `due once the skill was passed on an earlier day`() =
        assertEquals(
            rests,
            SkillCheckGenerator.due(
                mapOf(rests to day.minus(1, kotlinx.datetime.DateTimeUnit.DAY)),
                emptySet(),
                emptyList(),
                day,
                zone,
            ),
        )

    @Test
    fun `not due on the day it was passed`() =
        assertNull(SkillCheckGenerator.due(mapOf(rests to day), emptySet(), emptyList(), day, zone))

    @Test
    fun `not due once transferred`() =
        assertNull(
            SkillCheckGenerator.due(mapOf(rests to LocalDate(2026, 12, 1)), setOf(rests), emptyList(), day, zone),
        )

    @Test
    fun `not due after the day's takes`() {
        val id = SkillChecks.idOf(rests, "2026-12-03")
        val takes = List(Tunables.SKILL_CHECK_TAKES_PER_DAY) { summary("a-$it", id, "2026-12-03T1$it:00:00Z") }
        assertNull(SkillCheckGenerator.due(mapOf(rests to LocalDate(2026, 12, 1)), emptySet(), takes, day, zone))
    }

    @Test
    fun `yesterday's takes don't count today`() {
        val takes =
            List(Tunables.SKILL_CHECK_TAKES_PER_DAY) {
                summary("a-$it", SkillChecks.idOf(rests, "2026-12-02"), "2026-12-02T1$it:00:00Z")
            }
        assertEquals(
            rests,
            SkillCheckGenerator.due(mapOf(rests to LocalDate(2026, 12, 1)), emptySet(), takes, day, zone),
        )
    }

    @Test
    fun `only saved checks of the target skill count`() {
        val other = SkillChecks.idOf(Skills.C_CHORD.id, "other")
        val at = "2026-12-03T12:00:00Z"
        val unrelated = listOf(summary("a", other, at), summary("b", "builtin:test", at))
        assertNull(SkillCheckGenerator.due(emptyMap(), emptySet(), emptyList(), day, zone))
        assertEquals(
            rests,
            SkillCheckGenerator.due(
                mapOf(rests to day.minus(1, kotlinx.datetime.DateTimeUnit.DAY)),
                emptySet(),
                unrelated,
                day,
                zone,
            ),
        )
    }

    @Test
    fun `a stored check id gives its phrase back`() {
        val passage = assertNotNull(SkillCheckGenerator.passage(rests, day))
        assertEquals(passage, SkillCheckGenerator.passageOf(passage.id))
    }

    @Test
    fun `an id that is no check of a known day and skill gives no phrase`() {
        assertNull(SkillCheckGenerator.passageOf("builtin:middle-c-march"))
        assertNull(SkillCheckGenerator.passageOf(SkillChecks.idOf(rests, "not-a-day")))
        assertNull(SkillCheckGenerator.passageOf(SkillChecks.idOf(Skills.C_CHORD.id, "2026-12-03")))
    }

    @Test
    fun `takes are left until the day's takes are used`() {
        val id = SkillChecks.idOf(rests, "2026-12-03")
        val takes = List(Tunables.SKILL_CHECK_TAKES_PER_DAY) { summary("a-$it", id, "2026-12-03T1$it:00:00Z") }
        assertTrue(SkillCheckGenerator.takesLeft(takes.dropLast(1), rests, day, zone))
        assertEquals(false, SkillCheckGenerator.takesLeft(takes, rests, day, zone))
    }
}
