package pianoanchor.engine.sight

import pianoanchor.engine.content.Skills

/** One staircase level: [number] 1..23, the [skill] that opens it, the hands and material it uses. */
public data class SightLevel(
    val number: Int,
    val skill: String,
    val description: String,
)

/** The twenty-three sight-reading levels (`docs/algorithms/sight-reading.md`). */
public object SightLevels {
    /** The 23 levels, in order. */
    public val all: List<SightLevel> =
        listOf(
            SightLevel(1, Skills.STAFF_STEPS.id, "Right hand, C to G, steps, quarters and halves"),
            SightLevel(2, Skills.TREBLE_CLEF.id, "Right hand, adds skips"),
            SightLevel(3, Skills.GRAND_STAFF_TURNS_RESTS.id, "Adds whole notes and quarter rests"),
            SightLevel(4, Skills.BASS_CLEF_WHOLE_NOTE.id, "Left hand alone, C to G below middle C"),
            SightLevel(5, Skills.GRAND_STAFF_TURNS_RESTS.id, "Hands taking turns, one bar each"),
            SightLevel(6, Skills.THREE_FOUR_TIME.id, "Hands taking turns in 3/4, with dotted halves"),
            SightLevel(7, Skills.HANDS_TOGETHER_HELD.id, "Right-hand tune over a held left-hand note"),
            SightLevel(8, Skills.MELODY_AND_CHORDS.id, "Right-hand tune over left-hand C, F and G chords"),
            SightLevel(9, Skills.EIGHTH_NOTES.id, "Level 3 material plus beamed eighth pairs"),
            SightLevel(10, Skills.DOTTED_QUARTER.id, "Level 9 plus a dotted quarter and an eighth"),
            SightLevel(11, Skills.RH_G_POSITION.id, "Level 10 material in right-hand G position, key of G"),
            SightLevel(12, Skills.G_AND_D7_CHORDS.id, "Right-hand tune in G over left-hand G and D7 chords"),
            SightLevel(13, Skills.PEDAL_CHANGES.id, "Level 8 or level 12 material with a pedal span per bar"),
            SightLevel(14, Skills.C_MAJOR_SCALE.id, "Right hand across the whole octave C4 to C5, steps and thirds"),
            SightLevel(15, Skills.HAND_SHIFT.id, "Right hand in C position, then a shift up to G position"),
            SightLevel(16, Skills.WALTZ_BASS.id, "Right-hand tune in G in 3/4 over a left-hand waltz bass"),
            SightLevel(17, Skills.SIX_EIGHT.id, "Right hand, C to G, in 6/8: dotted quarters and long-short"),
            SightLevel(
                18,
                Skills.CHORD_SYMBOLS.id,
                "A tune with chord symbols: the left hand plays the chords it reads",
            ),
            SightLevel(
                19,
                Skills.PARALLEL_MOTION.id,
                "Both hands in C, the left doubling the right two octaves below",
            ),
            SightLevel(20, Skills.C_ARPEGGIO.id, "Right-hand broken chords over a held left hand"),
            SightLevel(21, Skills.KEY_OF_B_FLAT.id, "Right hand in D or B-flat position"),
            SightLevel(22, Skills.D_MINOR.id, "Right hand in E minor or D minor, with the raised seventh"),
            SightLevel(23, Skills.STACCATO.id, "Right-hand tune in G in 3/4 with slurs and staccato"),
        )

    /** The highest level n such that levels 1..n all have their skill in [learned]; 0 when level 1 is closed. */
    public fun open(learned: Set<String>): Int = all.takeWhile { it.skill in learned }.size
}
