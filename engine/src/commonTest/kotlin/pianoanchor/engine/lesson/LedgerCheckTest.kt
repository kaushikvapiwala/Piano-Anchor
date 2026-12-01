package pianoanchor.engine.lesson

import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import pianoanchor.core.model.TICKS_PER_QUARTER
import pianoanchor.core.model.TimeSignature
import pianoanchor.engine.content.Skills
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LedgerCheckTest {
    private val skill = Skills.HIGH_LEDGER_NOTES.id
    private val day = LocalDate(2026, 12, 3)
    private val next = LocalDate(2026, 12, 4)
    private val keys = listOf(76, 77, 79, 81, 83, 84)

    @Test
    fun thePhraseUsesLedgerNotesAndFinishesOnC() {
        for (date in (1..31).map { LocalDate(2026, 12, it) }) {
            val music = assertNotNull(SkillCheckGenerator.passage(skill, date))
            val pitches =
                music.steps.map {
                    it.notes
                        .single()
                        .pitch.number
                }
            assertTrue(pitches.all { it in keys })
            assertTrue(pitches.first() in setOf(76, 79))
            assertTrue(pitches.count { it >= 81 } >= 2)
            assertEquals(84, pitches.last())
            assertTrue(pitches.map { keys.indexOf(it) }.zipWithNext().all { (a, b) -> abs(a - b) in 1..2 })
            assertEquals(TimeSignature(4, 4), music.timeSignature)
            val lengths = music.steps.map { it.notes.single().lengthTicks }
            assertTrue(lengths.all { it in setOf(TICKS_PER_QUARTER, 2 * TICKS_PER_QUARTER) })
            assertEquals(4 * music.timeSignature.barTicks, lengths.sum())
            assertEquals(
                lengths.last(),
                music.steps
                    .filter {
                        it.onsetTicks >= 3 * music.timeSignature.barTicks
                    }.maxOf { it.notes.single().lengthTicks },
            )
        }
    }

    @Test
    fun thePhraseIsStableForTheDay() {
        assertTrue(skill in SkillCheckGenerator.checkable)
        val passage = assertNotNull(SkillCheckGenerator.passage(skill, day))
        assertEquals(SkillChecks.idOf(skill, day.toString()), passage.id)
        assertEquals(setOf(skill), passage.skills)
        assertEquals(passage, SkillCheckGenerator.passageOf(passage.id))
        assertNotEquals(passage.steps, SkillCheckGenerator.passage(skill, next)?.steps)
    }

    @Test
    fun theCheckIsDueOnALaterDay() {
        val passed = mapOf(skill to day)
        assertNull(SkillCheckGenerator.due(passed, emptySet(), emptyList(), day, TimeZone.UTC))
        assertEquals(skill, SkillCheckGenerator.due(passed, emptySet(), emptyList(), next, TimeZone.UTC))
    }
}
