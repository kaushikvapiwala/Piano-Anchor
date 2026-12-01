package pianoanchor.engine.content

import pianoanchor.core.model.SceneAction
import pianoanchor.core.model.Skill
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

class CourseThreeScenesTest {
    @Test
    fun everyUnitEightAndNineConceptHasAScene() {
        Curriculum.units.filter { it.id in setOf("unit-8", "unit-9") }.flatMap { it.skills }.forEach {
            assertNotNull(Curriculum.scene(it), it)
        }
    }

    @Test
    fun everyUnitTenAndElevenConceptHasAScene() {
        Curriculum.units.filter { it.id in setOf("unit-10", "unit-11") }.flatMap { it.skills }.forEach {
            assertNotNull(Curriculum.scene(it), it)
        }
    }

    @Test fun middleCPosition() = scene(Skills.MIDDLE_C_POSITION, 53, "Thumbs share middle C")

    @Test fun handShift() = scene(Skills.HAND_SHIFT, 60, "Lift on the rest")

    @Test fun highLedger() = scene(Skills.HIGH_LEDGER_NOTES, 77, "Ledger lines go up")

    @Test fun lowLedger() = scene(Skills.LOW_LEDGER_NOTES, 43, "Ledger lines go down")

    @Test fun shiftSong() = scene(Skills.SHIFT_SONG, 60, "Twinkle, Twinkle")

    @Test fun inversions() = scene(Skills.INVERSIONS, 48, "C E G", "E G C", "G C E")

    @Test fun brokenChords() = scene(Skills.BROKEN_CHORDS, 48, "Low, high, middle, high")

    @Test fun waltzBass() = scene(Skills.WALTZ_BASS, 48, "ONE two three")

    @Test fun waltzSong() = scene(Skills.WALTZ_SONG, 74, "Daisy Bell")

    @Test fun pickup() = scene(Skills.PICKUP, 67, "Up-beat into ONE")

    @Test fun sixEight() = scene(Skills.SIX_EIGHT, 60, "1 2 3 4 5 6")

    @Test fun sixEightSwing() = scene(Skills.SIX_EIGHT_SWING, 60, "Long-short, long-short")

    @Test fun sixEightSong() = scene(Skills.SIX_EIGHT_SONG, 67, "Silent Night")

    @Test fun chordSymbols() = scene(Skills.CHORD_SYMBOLS, 43, "G", "C", "F")

    @Test fun alternatingBass() = scene(Skills.ALTERNATING_BASS, 48, "Root, fifth")

    @Test fun keyOfF() = scene(Skills.KEY_OF_F, 65, "Every B is B flat")

    @Test fun aMinor() = scene(Skills.A_MINOR, 45, "Am", "E", "Am")

    @Test fun leadSheetSong() = scene(Skills.LEAD_SHEET_SONG, 69, "Greensleeves")

    private fun scene(
        skill: Skill,
        firstKey: Int,
        vararg captions: String,
    ) {
        val cues = assertNotNull(Curriculum.scene(skill.id)).cues.sortedBy { it.atMs }
        assertEquals(firstKey, cues.mapNotNull { it.action as? SceneAction.LightKey }.first().note)
        assertEquals(captions.toList(), cues.mapNotNull { (it.action as? SceneAction.Caption)?.text })
    }
}
