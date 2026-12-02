package pianoanchor.engine.lesson

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import pianoanchor.core.model.KeySignature
import pianoanchor.core.model.TICKS_PER_QUARTER
import pianoanchor.core.model.TimeSignature
import pianoanchor.engine.Tunables
import pianoanchor.engine.content.Skills
import pianoanchor.engine.notation.Engraving
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private val C_ARP = listOf(60, 64, 67, 72, 76, 79, 84, 79, 76, 72, 67, 64, 60)
private val F_ARP = listOf(65, 69, 72, 77, 81, 84, 89, 84, 81, 77, 72, 69, 65)
private val G_ARP = listOf(67, 71, 74, 79, 83, 86, 91, 86, 83, 79, 74, 71, 67)
private val KEY_OF_D_KEYS = listOf(61, 62, 64, 66, 67, 69, 71)
private const val C_SHARP_4 = 61
private const val D_4 = 62
private const val F_SHARP_4 = 66
private const val DOTTED_HALF = 3 * TICKS_PER_QUARTER

class CourseFourChecksTest {
    private val arpeggio = Skills.C_ARPEGGIO.id
    private val keyOfD = Skills.KEY_OF_D.id
    private val day = LocalDate(2026, 12, 3)
    private val next = day.plus(1, DateTimeUnit.DAY)

    @Test
    fun `arpeggio uses one of the three shapes over two octaves`() {
        assertTrue(arpeggio in SkillCheckGenerator.checkable)
        val shapesSeen = mutableSetOf<List<Int>>()
        for (offset in 0 until 20) {
            val date = LocalDate(2026, 12, 1).plus(offset, DateTimeUnit.DAY)
            val passage = assertNotNull(SkillCheckGenerator.passage(arpeggio, date))
            assertEquals(SkillChecks.idOf(arpeggio, date.toString()), passage.id)
            assertEquals(setOf(arpeggio), passage.skills)
            assertEquals(KeySignature.C, passage.keySignature)
            assertEquals(Tunables.SIGHT_TEMPO_BPM, passage.tempoBpm)
            assertEquals(TimeSignature(4, 4), passage.timeSignature)

            val pitches =
                passage.steps.map {
                    it.notes
                        .single()
                        .pitch.number
                }
            assertTrue(pitches in setOf(C_ARP, F_ARP, G_ARP), "unexpected shape $pitches")
            shapesSeen += pitches

            val lengths = passage.steps.map { it.notes.single().lengthTicks }
            assertEquals(List(12) { TICKS_PER_QUARTER } + listOf(DOTTED_HALF), lengths)
            val engraved = Engraving.engrave(passage)
            assertEquals(4, engraved.bars.size)
            assertEquals(1, engraved.rests.size)
            assertEquals(
                TICKS_PER_QUARTER,
                engraved.rests
                    .single()
                    .value.ticks,
            )
        }
        assertEquals(3, shapesSeen.size)
    }

    @Test
    fun `arpeggio is stable per learner day`() {
        assertEquals(SkillCheckGenerator.passage(arpeggio, day), SkillCheckGenerator.passage(arpeggio, day))
    }

    @Test
    fun `a different day can give a different shape`() {
        val first = assertNotNull(SkillCheckGenerator.passage(arpeggio, LocalDate(2026, 12, 1)))
        val second = assertNotNull(SkillCheckGenerator.passage(arpeggio, LocalDate(2026, 12, 2)))
        assertNotEquals(first.steps, second.steps)
    }

    @Test
    fun `key of D stays in C#4-B4`() {
        assertTrue(keyOfD in SkillCheckGenerator.checkable)
        for (offset in 0 until 31) {
            val date = LocalDate(2026, 12, 1).plus(offset, DateTimeUnit.DAY)
            val passage = assertNotNull(SkillCheckGenerator.passage(keyOfD, date))
            assertEquals(SkillChecks.idOf(keyOfD, date.toString()), passage.id)
            assertEquals(setOf(keyOfD), passage.skills)
            assertEquals(KeySignature(2), passage.keySignature)
            assertEquals(Tunables.SIGHT_TEMPO_BPM, passage.tempoBpm)
            assertEquals(TimeSignature(4, 4), passage.timeSignature)
            val pitches =
                passage.steps.map {
                    it.notes
                        .single()
                        .pitch.number
                }
            assertTrue(pitches.all { it in KEY_OF_D_KEYS }, "out of range: $pitches")
            assertTrue(pitches.map { KEY_OF_D_KEYS.indexOf(it) }.zipWithNext().all { (a, b) -> abs(a - b) <= 2 })
            val lengths = passage.steps.map { it.notes.single().lengthTicks }
            assertTrue(lengths.all { it in setOf(TICKS_PER_QUARTER, 2 * TICKS_PER_QUARTER) })
            assertEquals(4 * passage.timeSignature.barTicks, lengths.sum())
        }
    }

    @Test
    fun `key of D has C sharp and F sharp`() {
        repeat(365) { offset ->
            val date = day.plus(offset, DateTimeUnit.DAY)
            val passage = assertNotNull(SkillCheckGenerator.passage(keyOfD, date), "day +$offset")
            val pitches =
                passage.steps.map {
                    it.notes
                        .single()
                        .pitch.number
                }
            assertTrue(C_SHARP_4 in pitches, "day +$offset missing C#4: $pitches")
            assertTrue(F_SHARP_4 in pitches, "day +$offset missing F#4: $pitches")
        }
        val onlyD =
            keyOfDCheck(0L).let { p ->
                p.copy(
                    steps =
                        p.steps.map { s ->
                            s.copy(notes = setOf(s.notes.single().copy(pitch = pianoanchor.core.model.MidiNote(D_4))))
                        },
                )
            }
        assertNull(firstKeyOfDPhrase(1L) { onlyD })
        val missingFSharp =
            keyOfDCheck(0L).let { p ->
                p.copy(
                    steps =
                        p.steps.mapIndexed { i, s ->
                            val midi = if (i == 1) C_SHARP_4 else D_4
                            s.copy(notes = setOf(s.notes.single().copy(pitch = pianoanchor.core.model.MidiNote(midi))))
                        },
                )
            }
        assertNull(firstKeyOfDPhrase(1L) { missingFSharp })
    }

    @Test
    fun `key of D starts and ends on D4`() {
        for (offset in 0 until 31) {
            val date = LocalDate(2026, 12, 1).plus(offset, DateTimeUnit.DAY)
            val passage = assertNotNull(SkillCheckGenerator.passage(keyOfD, date))
            val pitches =
                passage.steps.map {
                    it.notes
                        .single()
                        .pitch.number
                }
            assertEquals(D_4, pitches.first())
            assertEquals(D_4, pitches.last())
        }
    }

    @Test
    fun `key of D is stable per day`() {
        val passage = assertNotNull(SkillCheckGenerator.passage(keyOfD, day))
        assertEquals(passage, SkillCheckGenerator.passage(keyOfD, day))
        assertEquals(passage, SkillCheckGenerator.passageOf(passage.id))
    }

    @Test
    fun `both are due only after the skill was passed on an earlier day`() {
        for (skill in listOf(arpeggio, keyOfD)) {
            val passed = mapOf(skill to day)
            assertNull(SkillCheckGenerator.due(passed, emptySet(), emptyList(), day, TimeZone.UTC))
            assertEquals(skill, SkillCheckGenerator.due(passed, emptySet(), emptyList(), next, TimeZone.UTC))
        }
    }
}
