package pianoanchor.engine.sight

import pianoanchor.engine.content.Skills
import kotlin.test.Test
import kotlin.test.assertEquals

class SightLevelsTest {
    @Test
    fun noStaffSkillOpensNoLevel() {
        assertEquals(0, SightLevels.open(emptySet()))
        assertEquals(0, SightLevels.open(setOf(Skills.TREBLE_CLEF.id)))
    }

    @Test
    fun staffStepsOpensLevel1() {
        assertEquals(1, SightLevels.open(setOf(Skills.STAFF_STEPS.id)))
    }

    @Test
    fun levelsOpenInOrder() {
        val learned = setOf(Skills.STAFF_STEPS.id, Skills.TREBLE_CLEF.id, Skills.BASS_CLEF_WHOLE_NOTE.id)
        assertEquals(2, SightLevels.open(learned))
    }

    @Test
    fun everySkillOpensAll23() {
        assertEquals(23, SightLevels.all.size)
        assertEquals((1..23).toList(), SightLevels.all.map { it.number })
        assertEquals(23, SightLevels.open(SightLevels.all.map { it.skill }.toSet()))
        assertEquals(Skills.PARALLEL_MOTION.id, SightLevels.all[18].skill)
        assertEquals(Skills.C_ARPEGGIO.id, SightLevels.all[19].skill)
        assertEquals(Skills.KEY_OF_B_FLAT.id, SightLevels.all[20].skill)
        assertEquals(Skills.D_MINOR.id, SightLevels.all[21].skill)
        assertEquals(Skills.STACCATO.id, SightLevels.all.last().skill)
        assertEquals(Skills.CHORD_SYMBOLS.id, SightLevels.all[17].skill)
        assertEquals(Skills.SIX_EIGHT.id, SightLevels.all[16].skill)
    }

    @Test
    fun courseFourLevelsOpenInOrder() {
        val upTo18 =
            SightLevels.all
                .take(18)
                .map { it.skill }
                .toSet()
        assertEquals(18, SightLevels.open(upTo18))
        assertEquals(18, SightLevels.open(upTo18 + Skills.C_ARPEGGIO.id))
        assertEquals(19, SightLevels.open(upTo18 + Skills.PARALLEL_MOTION.id))
        assertEquals(20, SightLevels.open(upTo18 + Skills.PARALLEL_MOTION.id + Skills.C_ARPEGGIO.id))
        assertEquals(
            21,
            SightLevels.open(upTo18 + Skills.PARALLEL_MOTION.id + Skills.C_ARPEGGIO.id + Skills.KEY_OF_B_FLAT.id),
        )
        assertEquals(
            22,
            SightLevels.open(
                upTo18 +
                    Skills.PARALLEL_MOTION.id +
                    Skills.C_ARPEGGIO.id +
                    Skills.KEY_OF_B_FLAT.id +
                    Skills.D_MINOR.id,
            ),
        )
    }

    @Test
    fun pedalChangesWithoutGAndD7StopsAtLevel11() {
        val upToTen =
            SightLevels.all
                .take(10)
                .map { it.skill }
                .toSet()
        val learned = upToTen + Skills.RH_G_POSITION.id + Skills.PEDAL_CHANGES.id
        assertEquals(11, SightLevels.open(learned))
        assertEquals(13, SightLevels.open(learned + Skills.G_AND_D7_CHORDS.id))
    }

    @Test
    fun gPositionOpensLevel11OnlyAfterLevel10() {
        val upToTen =
            SightLevels.all
                .take(10)
                .map { it.skill }
                .toSet()
        assertEquals(11, SightLevels.open(upToTen + Skills.RH_G_POSITION.id))
        assertEquals(12, SightLevels.open(upToTen + Skills.RH_G_POSITION.id + Skills.G_AND_D7_CHORDS.id))
        assertEquals(11, SightLevels.open(upToTen + Skills.RH_G_POSITION.id + Skills.KEY_OF_G.id))
        val withoutDotted = upToTen - Skills.DOTTED_QUARTER.id + Skills.RH_G_POSITION.id
        assertEquals(9, SightLevels.open(withoutDotted))
    }

    @Test
    fun eighthNotesWithoutMelodyAndChordsStaysAtLevel8() {
        val learned =
            SightLevels.all
                .take(8)
                .map { it.skill }
                .toSet() - Skills.MELODY_AND_CHORDS.id
        assertEquals(7, SightLevels.open(learned + Skills.EIGHTH_NOTES.id))
        val upToChords =
            SightLevels.all
                .take(8)
                .map { it.skill }
                .toSet()
        assertEquals(8, SightLevels.open(upToChords + Skills.DOTTED_QUARTER.id))
        assertEquals(9, SightLevels.open(upToChords + Skills.EIGHTH_NOTES.id))
        assertEquals(10, SightLevels.open(upToChords + Skills.EIGHTH_NOTES.id + Skills.DOTTED_QUARTER.id))
    }

    @Test
    fun cMajorScaleWithoutPedalChangesStopsAtLevel12() {
        val upTo12 =
            SightLevels.all
                .take(12)
                .map { it.skill }
                .toSet()
        assertEquals(12, SightLevels.open(upTo12 + Skills.C_MAJOR_SCALE.id))
        assertEquals(14, SightLevels.open(upTo12 + Skills.C_MAJOR_SCALE.id + Skills.PEDAL_CHANGES.id))
        assertEquals(
            15,
            SightLevels.open(upTo12 + Skills.C_MAJOR_SCALE.id + Skills.PEDAL_CHANGES.id + Skills.HAND_SHIFT.id),
        )
    }
}
