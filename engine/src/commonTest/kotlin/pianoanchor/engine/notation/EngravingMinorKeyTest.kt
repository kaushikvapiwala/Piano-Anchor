package pianoanchor.engine.notation

import pianoanchor.core.model.KeyMode
import pianoanchor.core.model.KeySignature
import pianoanchor.core.model.MidiNote
import pianoanchor.core.model.Passage
import pianoanchor.core.model.ScoreNote
import pianoanchor.core.model.Step
import pianoanchor.core.model.TICKS_PER_QUARTER
import pianoanchor.engine.content.FOUR_FOUR
import pianoanchor.engine.content.exerciseRights
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

private const val QUARTER = TICKS_PER_QUARTER

class EngravingMinorKeyTest {
    private val f = KeySignature.F

    private fun engravePitches(
        pitches: List<Int>,
        key: KeySignature,
    ) = Engraving.engrave(
        Passage(
            "p",
            "P",
            pitches.mapIndexed { i, p -> Step(i * QUARTER, setOf(ScoreNote(MidiNote(p), QUARTER))) },
            FOUR_FOUR,
            80,
            exerciseRights("test"),
            keySignature = key,
        ),
    )

    private fun spellAt(
        pitch: Int,
        key: KeySignature,
    ) = Engraving.spelledStep(MidiNote(pitch), key) % 7 to
        engravePitches(listOf(pitch), key)
            .chords
            .map { it.notes.single().accidental }
            .single()

    @Test
    fun dMinorSpellsTheLeadingToneAsCSharp() {
        assertEquals(0 to Accidental.SHARP, spellAt(61, KeySignature(-1, KeyMode.MINOR)))
    }

    @Test
    fun dMinorSpellsTheRaisedSixthAsBNatural() {
        assertEquals(6 to Accidental.NATURAL, spellAt(71, KeySignature(-1, KeyMode.MINOR)))
    }

    @Test
    fun dMinorSpellsOtherBlackKeysBySignature() {
        assertEquals(2 to Accidental.FLAT, spellAt(63, KeySignature(-1, KeyMode.MINOR)))
    }

    @Test
    fun fMajorStillSpells61AsDFlat() {
        assertEquals(1 to Accidental.FLAT, spellAt(61, KeySignature(-1)))
    }

    @Test
    fun aMinorSpellsGSharp() {
        assertEquals(4 to Accidental.SHARP, spellAt(68, KeySignature(0, KeyMode.MINOR)))
    }

    @Test
    fun gMinorSpellsFSharpAndENatural() {
        val g = KeySignature(-2, KeyMode.MINOR)
        assertEquals(3 to Accidental.SHARP, spellAt(66, g))
        assertEquals(2 to Accidental.NATURAL, spellAt(64, g))
    }

    @Test
    fun gSharpMinorRaisedSeventhFallsBackToTheSignatureRule() {
        assertEquals(4 to Accidental.NATURAL, spellAt(67, KeySignature(5, KeyMode.MINOR)))
    }

    @Test
    fun dSharpMinorSpellsTheRaisedSixthAsBSharpOnTheOctaveBelow() {
        val key = KeySignature(6, KeyMode.MINOR)
        assertEquals(6 to Accidental.SHARP, spellAt(72, key))
        assertEquals(Engraving.spelledStep(MidiNote(71), key) + 7, Engraving.spelledStep(MidiNote(83), key))
        assertEquals(5 * 7 + 6, Engraving.spelledStep(MidiNote(72), key))
    }

    @Test
    fun keyModeDefaultsToMajor() {
        assertEquals(KeyMode.MAJOR, KeySignature(-1).mode)
        assertNotEquals(KeySignature(-1), KeySignature(-1, KeyMode.MINOR))
    }

    @Test
    fun dMinorBarMemory() {
        val key = KeySignature(-1, KeyMode.MINOR)
        val accidentals = engravePitches(listOf(61, 60), key).chords.map { it.notes.single().accidental }
        assertEquals(listOf(Accidental.SHARP, Accidental.NATURAL), accidentals)
    }

    @Test
    fun theSpelledStepFollowsTheKey() {
        assertEquals(Engraving.spelledStep(MidiNote(62), f), Engraving.spelledStep(MidiNote(61), f))
        assertEquals(Engraving.spelledStep(MidiNote(60), f), Engraving.spelledStep(MidiNote(61), KeySignature.C))
    }
}
