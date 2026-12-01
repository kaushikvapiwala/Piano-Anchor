package pianoanchor.engine.lesson

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import pianoanchor.engine.content.Skills
import pianoanchor.engine.sight.SightReadingGenerator
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val PITCH_CLASS_F = 5
private const val PITCH_CLASS_G = 7

class ChordSymbolsCheckTest {
    private val skill = Skills.CHORD_SYMBOLS.id
    private val day = LocalDate(2026, 12, 3)
    private val next = day.plus(1, DateTimeUnit.DAY)

    @Test
    fun `the chord check is a free-left-hand lead sheet`() {
        assertTrue(skill in SkillCheckGenerator.checkable)
        val passage = assertNotNull(SkillCheckGenerator.passage(skill, day))
        assertEquals(SkillChecks.idOf(skill, day.toString()), passage.id)
        assertEquals(setOf(skill), passage.skills)
        assertTrue(passage.freeLeftHand)
        assertTrue(passage.chords.isNotEmpty())
        assertTrue(passage.steps.all { step -> step.notes.all { it.pitch.number >= 60 } })
        assertEquals(passage, SkillCheckGenerator.passageOf(passage.id))
    }

    @Test
    fun `its progression has F and G`() {
        for (offset in 0 until 31) {
            val date = LocalDate(2026, 12, 1).plus(offset, DateTimeUnit.DAY)
            val passage = assertNotNull(SkillCheckGenerator.passage(skill, date))
            val roots = passage.chords.map { it.root }.toSet()
            assertTrue(PITCH_CLASS_F in roots, "day $date missing F: $roots")
            assertTrue(PITCH_CLASS_G in roots, "day $date missing G: $roots")
        }
        val onlyC = SightReadingGenerator.passage(18, 0).let { p -> p.copy(chords = p.chords.take(1)) }
        assertNull(firstLeadSheetPhrase(1L) { onlyC })
        val cAndFOnly =
            SightReadingGenerator.passage(18, 0).let { p ->
                p.copy(chords = p.chords.take(1).map { it.copy(root = PITCH_CLASS_F) })
            }
        assertNull(firstLeadSheetPhrase(1L) { cAndFOnly })
    }

    @Test
    fun `stable per learner day`() {
        assertEquals(SkillCheckGenerator.passage(skill, day), SkillCheckGenerator.passage(skill, day))
    }

    @Test
    fun `a different day gives a different phrase`() {
        val first = assertNotNull(SkillCheckGenerator.passage(skill, day))
        val second = assertNotNull(SkillCheckGenerator.passage(skill, next))
        assertNotEquals(first.steps, second.steps)
    }

    @Test
    fun `due only after the skill was passed on an earlier day`() {
        val passed = mapOf(skill to day)
        assertNull(SkillCheckGenerator.due(passed, emptySet(), emptyList(), day, TimeZone.UTC))
        assertEquals(skill, SkillCheckGenerator.due(passed, emptySet(), emptyList(), next, TimeZone.UTC))
    }
}
