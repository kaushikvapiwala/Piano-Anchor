package pianoanchor.engine.content

import pianoanchor.core.model.RhythmPrep
import pianoanchor.core.model.Skill
import pianoanchor.core.model.TICKS_PER_QUARTER
import pianoanchor.core.model.TryCheck

private const val MIDDLE_C = 60
private const val C_BELOW_MIDDLE_C = 48
private const val G_ABOVE_MIDDLE_C = 67
private const val C_SHARP_ABOVE_MIDDLE_C = 61
private const val LOWEST_KEY = 21
private const val HIGHEST_KEY = 108
private const val PITCH_CLASS_C = 0
private const val PITCH_CLASS_F = 5
private const val BEATS_PER_MINUTE = 60
private const val EIGHTH_NOTES_TAPS = 8
private const val PITCH_CLASS_F_SHARP = 6
private val G_POSITION_RUN = listOf(67, 69, 71, 72, 74, 72, 71, 69, 67)
private val LEFT_HAND_G_RUN = listOf(50, 48, 47, 45, 43)
private val D7_SHORTCUT = setOf(42, 48, 50)
private val C_POSITION_RUN = listOf(60, 62, 64, 65, 67, 65, 64, 62, 60)
private val THUMB_UNDER_RUN = listOf(60, 62, 64, 65, 67, 69, 67, 65, 64, 62, 60)
private val C_SCALE = listOf(60, 62, 64, 65, 67, 69, 71, 72, 71, 69, 67, 65, 64, 62, 60)
private val G_SCALE = listOf(67, 69, 71, 72, 74, 76, 78, 79, 78, 76, 74, 72, 71, 69, 67)
private val LEFT_C_SCALE = listOf(48, 50, 52, 53, 55, 57, 59, 60, 59, 57, 55, 53, 52, 50, 48)

/** F3 up to G4 by step: the left hand from F to middle C, then the right hand from middle C. */
private val MIDDLE_C_POSITION_RUN = listOf(53, 55, 57, 59, 60, 62, 64, 65, 67)

/** C E G in C position, then the hand moves up: G B D in G position. */
private val SHIFT_RUN = listOf(60, 64, 67, 67, 71, 74)
private const val C6 = 84 // two ledger lines above the treble staff
private const val C2 = 36 // two ledger lines below the bass staff

/** The C chord in first inversion below middle C: E3 G3 C4. */
private val C_FIRST_INVERSION = setOf(52, 55, 60)

/** C3 G3 E3 G3: the C chord broken low, high, middle, high. */
private val BROKEN_C = listOf(48, 55, 52, 55)
private val C_CHORD_KEYS = setOf(48, 52, 55)
private val F_CHORD_KEYS = setOf(45, 48, 53)
private val G_CHORD_KEYS = setOf(47, 50, 55)
private const val QUARTER = TICKS_PER_QUARTER
private const val EIGHTH = QUARTER / 2
private const val DOTTED_QUARTER = QUARTER + EIGHTH
private const val HALF = 2 * QUARTER

/** Quarter-note BPM of the 6/8 checks: 90 quarters a minute is a dotted-quarter pulse of 60, the click. */
private const val SIX_EIGHT_BPM = 90

/** The G chord in root position below middle C: G2 B2 D3. */
private val G_CHORD_LOW_KEYS = setOf(43, 47, 50)

/** The C scale from C4 up to C6 and back (Unit 13). */
private val TWO_OCTAVE_C =
    listOf(
        60,
        62,
        64,
        65,
        67,
        69,
        71,
        72,
        74,
        76,
        77,
        79,
        81,
        83,
        84,
        83,
        81,
        79,
        77,
        76,
        74,
        72,
        71,
        69,
        67,
        65,
        64,
        62,
        60,
    )

/** The C arpeggio from C4 up to C6 and back. */
private val C_ARPEGGIO_RUN = listOf(60, 64, 67, 72, 76, 79, 84, 79, 76, 72, 67, 64, 60)

/** The G arpeggio from G4 up to G6 and back. */
private val G_ARPEGGIO_RUN = listOf(67, 71, 74, 79, 83, 86, 91, 86, 83, 79, 74, 71, 67)

/** C3 G3 C3 G3: the alternating bass on root and fifth. */
private val ALTERNATING_C = listOf(48, 55, 48, 55)

/** Pitch class of B flat (10 semitones above C). */
private const val PITCH_CLASS_B_FLAT = 10

/** Pitch class of C sharp (1 semitone above C). */
private const val PITCH_CLASS_C_SHARP = 1

/** Pitch class of E flat (3 semitones above C). */
private const val PITCH_CLASS_E_FLAT = 3

/** The D major scale from D4 up to D5 and back. */
private val D_SCALE = listOf(62, 64, 66, 67, 69, 71, 73, 74, 73, 71, 69, 67, 66, 64, 62)

/** E natural minor from E4 up to E5 and back. */
private val E_NATURAL_MINOR = listOf(64, 66, 67, 69, 71, 72, 74, 76, 74, 72, 71, 69, 67, 66, 64)

/** E harmonic minor (D sharp) from E4 up to E5 and back. */
private val E_HARMONIC_MINOR = listOf(64, 66, 67, 69, 71, 72, 75, 76, 75, 72, 71, 69, 67, 66, 64)

/** D harmonic minor (B flat, C sharp) from D4 up to D5 and back. */
private val D_HARMONIC_MINOR = listOf(62, 64, 65, 67, 69, 70, 73, 74, 73, 70, 69, 67, 65, 64, 62)

/** The B-flat major scale from B-flat4 up to B-flat5 and back. */
private val B_FLAT_SCALE = listOf(70, 72, 74, 75, 77, 79, 81, 82, 81, 79, 77, 75, 74, 72, 70)

/** The slurred phrase G4 A4 B4 C5 D5. */
private val PHRASING_RUN = listOf(67, 69, 71, 72, 74)

/** G4 G4 A4 A4 B4, played short. */
private val STACCATO_RUN = listOf(67, 67, 69, 69, 71)

private const val STACCATO_BPM = 72

/** The E major chord below middle C: E2 G#2 B2. */
private val E_CHORD_KEYS = setOf(40, 44, 47)

/**
 * The Try check of each of the 81 course skills (`docs/algorithms/try-checks.md`), keyed by skill id. Keyboard-wide
 * checks assume 88 keys (A0 to C8). Piece concepts check their first passage, the same one the Use step plays.
 */
internal object TryChecks {
    val all: Map<String, TryCheck> =
        mapOf(
            Skills.HAND_SHAPE.id to TryCheck.AnyKey,
            Skills.MIDDLE_C.id to TryCheck.PlayKey(MIDDLE_C, lit = true),
            Skills.BLACK_KEY_GROUPS.id to TryCheck.PlayKey(MIDDLE_C, lit = false),
            Skills.HIGH_AND_LOW.id to TryCheck.FindAll(PITCH_CLASS_C, LOWEST_KEY..HIGHEST_KEY),
            Skills.STEADY_BEAT.id to TryCheck.Repeat(MIDDLE_C, times = 8, bpm = BEATS_PER_MINUTE),
            Skills.QUARTER_AND_HALF.id to
                TryCheck.Hold(MIDDLE_C, clicks = 2, bpm = BEATS_PER_MINUTE, rhythmPrep = RhythmPrep.HOLD),
            Skills.WHITE_KEY_NAMES.id to TryCheck.FindAll(PITCH_CLASS_F, LOWEST_KEY..HIGHEST_KEY),
            Skills.RH_C_POSITION.id to TryCheck.Sequence(listOf(60, 62, 64, 65, 67, 65, 64, 62, 60)),
            Skills.STEPS_AND_SKIPS.id to TryCheck.Sequence(listOf(64, 67)),
            Skills.FINGER_NUMBER_TUNES.id to passage(Skills.FINGER_NUMBER_TUNES),
            Skills.BARS_AND_COUNTING.id to TryCheck.StressBeatOne(MIDDLE_C, bars = 2, bpm = BEATS_PER_MINUTE),
            Skills.STAFF_STEPS.id to TryCheck.Sequence(listOf(60, 62, 64)),
            Skills.TREBLE_CLEF.id to TryCheck.PlayKey(G_ABOVE_MIDDLE_C, lit = false),
            Skills.SOFT_AND_LOUD.id to TryCheck.SoftThenLoud(MIDDLE_C),
            Skills.LH_C_POSITION.id to TryCheck.PlayKey(C_BELOW_MIDDLE_C, lit = true),
            Skills.BASS_CLEF_WHOLE_NOTE.id to
                TryCheck.Hold(C_BELOW_MIDDLE_C, clicks = 4, bpm = BEATS_PER_MINUTE, rhythmPrep = RhythmPrep.HOLD),
            Skills.GRAND_STAFF_TURNS_RESTS.id to
                TryCheck.Passage(
                    "builtin:rest-steps",
                    usePassageId = "builtin:quiet-turns",
                    rhythmPrep = RhythmPrep.TAP,
                ),
            Skills.THREE_FOUR_TIME.id to passage(Skills.THREE_FOUR_TIME),
            Skills.HANDS_TOGETHER_HELD.id to
                TryCheck.Passage("builtin:steady-left", usePassageId = "builtin:steady-left-song"),
            Skills.C_CHORD.id to TryCheck.Chord(setOf(60, 64, 67)),
            Skills.G_AND_F_CHORDS.id to
                TryCheck.Passage("builtin:change-on-the-beat", usePassageId = "builtin:change-and-sing"),
            Skills.MELODY_AND_CHORDS.id to passage(Skills.MELODY_AND_CHORDS),
            Skills.SHARPS_AND_FLATS.id to TryCheck.PlayKey(C_SHARP_ABOVE_MIDDLE_C, lit = false),
            Skills.EIGHTH_NOTES.id to TryCheck.Rhythm(MIDDLE_C, List(EIGHTH_NOTES_TAPS) { EIGHTH }, BEATS_PER_MINUTE),
            Skills.EIGHTH_PAIRS.id to
                TryCheck.Rhythm(
                    MIDDLE_C,
                    listOf(QUARTER, QUARTER, EIGHTH, EIGHTH, QUARTER),
                    BEATS_PER_MINUTE,
                ),
            Skills.DOTTED_QUARTER.id to
                TryCheck.Rhythm(MIDDLE_C, listOf(DOTTED_QUARTER, EIGHTH, HALF), BEATS_PER_MINUTE, RhythmPrep.HOLD),
            Skills.RHYTHM_SONG.id to passage(Skills.RHYTHM_SONG),
            Skills.RH_G_POSITION.id to TryCheck.Sequence(G_POSITION_RUN),
            Skills.LH_G_POSITION.id to TryCheck.Sequence(LEFT_HAND_G_RUN),
            Skills.KEY_OF_G.id to TryCheck.FindAll(PITCH_CLASS_F_SHARP, LOWEST_KEY..HIGHEST_KEY),
            Skills.G_AND_D7_CHORDS.id to TryCheck.Chord(D7_SHORTCUT),
            Skills.MELODY_CHORDS_IN_G.id to passage(Skills.MELODY_CHORDS_IN_G),
            Skills.LEGATO_TOUCH.id to TryCheck.Legato(C_POSITION_RUN),
            Skills.SUSTAIN_PEDAL.id to TryCheck.PedalHold(C_CHORD_KEYS),
            Skills.PEDAL_CHANGES.id to
                TryCheck.PedalChange(listOf(C_CHORD_KEYS, F_CHORD_KEYS, G_CHORD_KEYS, C_CHORD_KEYS)),
            Skills.PEDAL_SONG.id to passage(Skills.PEDAL_SONG),
            Skills.LEGATO_SONG.id to passage(Skills.LEGATO_SONG),
            Skills.THUMB_UNDER.id to TryCheck.EvenSequence(THUMB_UNDER_RUN, BEATS_PER_MINUTE),
            Skills.C_MAJOR_SCALE.id to TryCheck.EvenSequence(C_SCALE, BEATS_PER_MINUTE),
            Skills.G_MAJOR_SCALE.id to TryCheck.EvenSequence(G_SCALE, BEATS_PER_MINUTE),
            Skills.LH_C_SCALE.id to TryCheck.EvenSequence(LEFT_C_SCALE, BEATS_PER_MINUTE),
            Skills.SCALE_SONG.id to passage(Skills.SCALE_SONG),
            Skills.MIDDLE_C_POSITION.id to TryCheck.Sequence(MIDDLE_C_POSITION_RUN),
            Skills.HAND_SHIFT.id to TryCheck.Sequence(SHIFT_RUN),
            Skills.HIGH_LEDGER_NOTES.id to TryCheck.PlayKey(C6, lit = false),
            Skills.LOW_LEDGER_NOTES.id to TryCheck.PlayKey(C2, lit = false),
            Skills.SHIFT_SONG.id to passage(Skills.SHIFT_SONG),
            Skills.INVERSIONS.id to TryCheck.Chord(C_FIRST_INVERSION),
            Skills.BROKEN_CHORDS.id to TryCheck.EvenSequence(BROKEN_C, BEATS_PER_MINUTE),
            Skills.WALTZ_BASS.id to passage(Skills.WALTZ_BASS),
            Skills.WALTZ_SONG.id to passage(Skills.WALTZ_SONG),
            Skills.PICKUP.id to passage(Skills.PICKUP),
            Skills.SIX_EIGHT.id to
                TryCheck.Rhythm(MIDDLE_C, List(4) { DOTTED_QUARTER }, SIX_EIGHT_BPM, timeSignature = SIX_EIGHT),
            Skills.SIX_EIGHT_SWING.id to
                TryCheck.Rhythm(
                    MIDDLE_C,
                    listOf(QUARTER, EIGHTH, QUARTER, EIGHTH, DOTTED_QUARTER),
                    SIX_EIGHT_BPM,
                    timeSignature = SIX_EIGHT,
                ),
            Skills.SIX_EIGHT_SONG.id to passage(Skills.SIX_EIGHT_SONG),
            Skills.CHORD_SYMBOLS.id to TryCheck.Chord(G_CHORD_LOW_KEYS),
            Skills.ALTERNATING_BASS.id to TryCheck.EvenSequence(ALTERNATING_C, BEATS_PER_MINUTE),
            Skills.KEY_OF_F.id to TryCheck.FindAll(PITCH_CLASS_B_FLAT, LOWEST_KEY..HIGHEST_KEY),
            Skills.A_MINOR.id to TryCheck.Chord(E_CHORD_KEYS),
            Skills.LEAD_SHEET_SONG.id to passage(Skills.LEAD_SHEET_SONG),
            Skills.CONTRARY_MOTION.id to passage(Skills.CONTRARY_MOTION),
            Skills.PARALLEL_MOTION.id to passage(Skills.PARALLEL_MOTION),
            Skills.G_SCALE_HANDS_TOGETHER.id to passage(Skills.G_SCALE_HANDS_TOGETHER),
            Skills.BOTH_HANDS_SONG.id to passage(Skills.BOTH_HANDS_SONG),
            Skills.TWO_OCTAVE_SCALE.id to TryCheck.EvenSequence(TWO_OCTAVE_C, BEATS_PER_MINUTE),
            Skills.C_ARPEGGIO.id to TryCheck.EvenSequence(C_ARPEGGIO_RUN, BEATS_PER_MINUTE),
            Skills.G_AND_F_ARPEGGIOS.id to TryCheck.EvenSequence(G_ARPEGGIO_RUN, BEATS_PER_MINUTE),
            Skills.ARPEGGIO_PIECE.id to passage(Skills.ARPEGGIO_PIECE),
            Skills.KEY_OF_D.id to TryCheck.FindAll(PITCH_CLASS_C_SHARP, LOWEST_KEY..HIGHEST_KEY),
            Skills.D_SCALE_AND_CHORDS.id to TryCheck.EvenSequence(D_SCALE, BEATS_PER_MINUTE),
            Skills.KEY_OF_B_FLAT.id to TryCheck.FindAll(PITCH_CLASS_E_FLAT, LOWEST_KEY..HIGHEST_KEY),
            Skills.B_FLAT_SCALE_AND_CHORDS.id to TryCheck.EvenSequence(B_FLAT_SCALE, BEATS_PER_MINUTE),
            Skills.D_SONG.id to passage(Skills.D_SONG),
            Skills.NATURAL_MINOR.id to TryCheck.EvenSequence(E_NATURAL_MINOR, BEATS_PER_MINUTE),
            Skills.HARMONIC_MINOR.id to TryCheck.EvenSequence(E_HARMONIC_MINOR, BEATS_PER_MINUTE),
            Skills.D_MINOR.id to TryCheck.EvenSequence(D_HARMONIC_MINOR, BEATS_PER_MINUTE),
            Skills.MINOR_SONG.id to passage(Skills.MINOR_SONG),
            Skills.PHRASING.id to TryCheck.Legato(PHRASING_RUN),
            Skills.STACCATO.id to TryCheck.Staccato(STACCATO_RUN, STACCATO_BPM),
            Skills.MINUET.id to passage(Skills.MINUET),
            Skills.FUR_ELISE.id to passage(Skills.FUR_ELISE),
        )

    private fun passage(skill: Skill): TryCheck =
        TryCheck.Passage(Curriculum.passages.first { skill.id in it.skills }.id)
}
