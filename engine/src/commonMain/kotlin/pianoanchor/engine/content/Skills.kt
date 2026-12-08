package pianoanchor.engine.content

import pianoanchor.core.model.Skill
import pianoanchor.core.model.Track

/**
 * Skills built into the app, one per concept of the beginner course (`docs/course/beginner-course.md`), in map order.
 * Titles live here, like passage titles, and are localised with them later. Each course skill needs the one before
 * it; that only suggests the next lesson and never locks anything. Then the optional "More songs" skills, which
 * also wait for the last concept.
 */
public object Skills {
    /** Sitting at the piano, curving the hand and numbering the fingers 1 to 5. */
    public val HAND_SHAPE: Skill = Skill("hand-shape", "Sit, hand shape, fingers 1–5", emptySet())

    /** Finding middle C, the C nearest the middle of the keyboard, home base for everything else. */
    public val MIDDLE_C: Skill = Skill("middle-c", "Middle C", setOf(HAND_SHAPE.id))

    /** Telling the groups of two and three black keys apart, to find a place without a light. */
    public val BLACK_KEY_GROUPS: Skill = Skill("black-key-groups", "Black keys, groups of 2 and 3", setOf(MIDDLE_C.id))

    /** Telling high from low and finding every C by the group of two black keys above it. */
    public val HIGH_AND_LOW: Skill = Skill("high-and-low", "High and low, all the Cs", setOf(BLACK_KEY_GROUPS.id))

    /** Playing one note to each click of a steady beat. */
    public val STEADY_BEAT: Skill = Skill("steady-beat", "Steady beat", setOf(HIGH_AND_LOW.id))

    /** Holding a note for one click (quarter) or two (half). */
    public val QUARTER_AND_HALF: Skill = Skill("quarter-and-half", "Quarter and half notes", setOf(STEADY_BEAT.id))

    /** Naming the white keys from the black-key groups. */
    public val WHITE_KEY_NAMES: Skill = Skill("white-key-names", "C D E, then F G A B", setOf(QUARTER_AND_HALF.id))

    /** Playing C to G with the right hand, thumb on middle C, one finger per key. */
    public val RH_C_POSITION: Skill = Skill("rh-c-position", "Right-hand C position", setOf(WHITE_KEY_NAMES.id))

    /** Moving to the next key (a step) or jumping one key (a skip). */
    public val STEPS_AND_SKIPS: Skill = Skill("steps-and-skips", "Steps and skips", setOf(RH_C_POSITION.id))

    /** Playing whole tunes inside the five-finger position from finger numbers. */
    public val FINGER_NUMBER_TUNES: Skill =
        Skill("finger-number-tunes", "First tunes by finger number", setOf(STEPS_AND_SKIPS.id))

    /** Counting four beats to the bar and feeling beat 1 after each bar line. */
    public val BARS_AND_COUNTING: Skill =
        Skill("bars-and-counting", "Bar lines, counting to 4", setOf(FINGER_NUMBER_TUNES.id))

    /** Reading steps on the staff upward from middle C. */
    public val STAFF_STEPS: Skill = Skill("staff-steps", "The staff, middle C, steps", setOf(BARS_AND_COUNTING.id))

    /** Reading the treble clef from its G landmark, including skips. */
    public val TREBLE_CLEF: Skill = Skill("treble-clef", "Treble clef = G, skips", setOf(STAFF_STEPS.id))

    /** Playing a phrase softly (p) and loudly (f). */
    public val SOFT_AND_LOUD: Skill = Skill("soft-and-loud", "Soft and loud (p, f)", setOf(TREBLE_CLEF.id))

    /** Playing C to G with the left hand, little finger on the C below middle C. */
    public val LH_C_POSITION: Skill = Skill("lh-c-position", "Left-hand C position", setOf(SOFT_AND_LOUD.id))

    /** Reading the bass clef from its F landmark and holding a whole note for four beats. */
    public val BASS_CLEF_WHOLE_NOTE: Skill =
        Skill("bass-clef-whole-note", "Bass clef = F, whole note", setOf(LH_C_POSITION.id))

    /** Reading both staves, playing a phrase with one hand and then the other, and counting rests. */
    public val GRAND_STAFF_TURNS_RESTS: Skill =
        Skill("grand-staff-turns-rests", "Grand staff, hands taking turns, rests", setOf(BASS_CLEF_WHOLE_NOTE.id))

    /** Counting three beats to the bar and holding a dotted half note. */
    public val THREE_FOUR_TIME: Skill =
        Skill("three-four-time", "3/4 time, dotted half note", setOf(GRAND_STAFF_TURNS_RESTS.id))

    /** Keeping a left-hand note down while the right hand plays the tune. */
    public val HANDS_TOGETHER_HELD: Skill =
        Skill("hands-together-held", "Hands together, left hand holding", setOf(THREE_FOUR_TIME.id))

    /** Playing C, E and G together with fingers 1, 3 and 5. */
    public val C_CHORD: Skill = Skill("c-chord", "C chord, fingers 1-3-5", setOf(HANDS_TOGETHER_HELD.id))

    /** Playing G and F chords and changing chord on beat 1. */
    public val G_AND_F_CHORDS: Skill = Skill("g-and-f-chords", "G and F chords, chord symbols", setOf(C_CHORD.id))

    /** Playing a right-hand melody over left-hand chords. */
    public val MELODY_AND_CHORDS: Skill = Skill("melody-and-chords", "Melody plus chords", setOf(G_AND_F_CHORDS.id))

    /** Playing the black key just above (sharp) or below (flat) a white key. */
    public val SHARPS_AND_FLATS: Skill = Skill("sharps-and-flats", "Sharps and flats", setOf(MELODY_AND_CHORDS.id))

    /** Playing two even notes in one click, counted "1 and". */
    public val EIGHTH_NOTES: Skill =
        Skill("eighth-notes", "Eighth notes", setOf(BARS_AND_COUNTING.id, MELODY_AND_CHORDS.id))

    /** Reading beamed eighth pairs mixed with quarters in tunes. */
    public val EIGHTH_PAIRS: Skill = Skill("eighth-pairs", "Eighth pairs in tunes", setOf(EIGHTH_NOTES.id))

    /** Counting a dotted quarter (one and a half clicks) followed by an eighth. */
    public val DOTTED_QUARTER: Skill =
        Skill("dotted-quarter", "Dotted quarter and eighth", setOf(EIGHTH_PAIRS.id))

    /** Playing the Jingle Bells chorus, which puts eighths and the dotted quarter together over left-hand chords. */
    public val RHYTHM_SONG: Skill =
        Skill("rhythm-song", "A song with eighths", setOf(DOTTED_QUARTER.id, MELODY_AND_CHORDS.id))

    /** Playing G A B C D with the right hand, thumb on the G above middle C. */
    public val RH_G_POSITION: Skill =
        Skill("rh-g-position", "Right-hand G position", setOf(RH_C_POSITION.id, RHYTHM_SONG.id))

    /** Playing G A B C D with the left hand, little finger on the low G. */
    public val LH_G_POSITION: Skill =
        Skill("lh-g-position", "Left-hand G position", setOf(LH_C_POSITION.id, RH_G_POSITION.id))

    /** Reading the one sharp (F sharp) of the key signature of G. */
    public val KEY_OF_G: Skill =
        Skill("key-of-g", "The key of G", setOf(SHARPS_AND_FLATS.id, RH_G_POSITION.id))

    /** Playing the G chord and the D7 shortcut (F sharp, C, D) with the left hand. */
    public val G_AND_D7_CHORDS: Skill =
        Skill("g-and-d7-chords", "G and D7 chords", setOf(LH_G_POSITION.id, KEY_OF_G.id))

    /** Playing Go Tell Aunt Rhody with G and D7 chords under the melody. */
    public val MELODY_CHORDS_IN_G: Skill =
        Skill("melody-chords-in-g", "Melody plus chords in G", setOf(G_AND_D7_CHORDS.id))

    /** Playing notes joined: each key goes down as the one before comes up. */
    public val LEGATO_TOUCH: Skill =
        Skill("legato-touch", "Legato touch", setOf(RH_C_POSITION.id, MELODY_CHORDS_IN_G.id))

    /** Pressing the sustain pedal before playing and lifting it to stop the sound. */
    public val SUSTAIN_PEDAL: Skill =
        Skill("sustain-pedal", "The sustain pedal", setOf(LEGATO_TOUCH.id, C_CHORD.id))

    /** Lifting and pressing the pedal again right after each new chord. */
    public val PEDAL_CHANGES: Skill =
        Skill("pedal-changes", "Changing the pedal", setOf(SUSTAIN_PEDAL.id, G_AND_F_CHORDS.id))

    /** Playing Amazing Grace in 3/4 with a pedal change every bar. */
    public val PEDAL_SONG: Skill =
        Skill("pedal-song", "A song with pedal", setOf(PEDAL_CHANGES.id, THREE_FOUR_TIME.id))

    /**
     * Playing a slow 3/4 song legato over held chords, with no pedal: the pedal-free way into Unit 7. Amazing Grace
     * carries it too, so passing the pedal song passes this.
     */
    public val LEGATO_SONG: Skill =
        Skill("legato-song", "A legato song", setOf(LEGATO_TOUCH.id, G_AND_F_CHORDS.id, THREE_FOUR_TIME.id))

    /** Passing the thumb under the hand so a line can climb past finger 5. */
    public val THUMB_UNDER: Skill =
        Skill("thumb-under", "Thumb under", setOf(RH_C_POSITION.id, LEGATO_SONG.id))

    /** Playing the C major scale, one octave up and down, with the right hand. */
    public val C_MAJOR_SCALE: Skill = Skill("c-major-scale", "The C major scale", setOf(THUMB_UNDER.id))

    /** Playing the G major scale, one octave up and down, with the right hand. */
    public val G_MAJOR_SCALE: Skill =
        Skill("g-major-scale", "The G major scale", setOf(C_MAJOR_SCALE.id, KEY_OF_G.id))

    /** Playing the C major scale, one octave up and down, with the left hand. */
    public val LH_C_SCALE: Skill =
        Skill("lh-c-scale", "Left-hand C scale", setOf(C_MAJOR_SCALE.id, LH_C_POSITION.id))

    /** Playing the opening of Joy to the World, which runs down the C major scale. */
    public val SCALE_SONG: Skill =
        Skill("scale-song", "A song with a scale", setOf(C_MAJOR_SCALE.id, DOTTED_QUARTER.id))

    /** Both thumbs on middle C: the left hand covers F3 to C4, the right hand C4 to G4. Opens course 3. */
    public val MIDDLE_C_POSITION: Skill =
        Skill("middle-c-position", "Middle C position", setOf(LH_C_POSITION.id, SCALE_SONG.id))

    /** Moving the hand to a new five-finger position on a rest or a long note. */
    public val HAND_SHIFT: Skill =
        Skill("hand-shift", "Shifting the hand", setOf(RH_G_POSITION.id, MIDDLE_C_POSITION.id))

    /** Reading A5, B5 and C6 on ledger lines above the treble staff. */
    public val HIGH_LEDGER_NOTES: Skill =
        Skill("high-ledger-notes", "Notes above the treble staff", setOf(TREBLE_CLEF.id, HAND_SHIFT.id))

    /** Reading E2, D2 and C2 on ledger lines below the bass staff. */
    public val LOW_LEDGER_NOTES: Skill =
        Skill("low-ledger-notes", "Notes below the bass staff", setOf(BASS_CLEF_WHOLE_NOTE.id, HIGH_LEDGER_NOTES.id))

    /** Playing Twinkle, Twinkle, whose middle phrases move the hand up an octave, over left-hand chords. */
    public val SHIFT_SONG: Skill =
        Skill("shift-song", "A song with a shift", setOf(HAND_SHIFT.id, MELODY_AND_CHORDS.id))

    /** The same three chord notes stacked three ways: root position, first and second inversion. */
    public val INVERSIONS: Skill = Skill("inversions", "Inversions", setOf(G_AND_F_CHORDS.id, SHIFT_SONG.id))

    /** A chord played one note at a time: low, high, middle, high. */
    public val BROKEN_CHORDS: Skill = Skill("broken-chords", "Broken chords", setOf(INVERSIONS.id))

    /** In 3/4, the chord's root on beat 1 and the rest of the chord on beats 2 and 3. */
    public val WALTZ_BASS: Skill = Skill("waltz-bass", "Waltz bass", setOf(BROKEN_CHORDS.id, THREE_FOUR_TIME.id))

    /** Playing Daisy Bell over a waltz bass in G. */
    public val WALTZ_SONG: Skill =
        Skill("waltz-song", "A song with a waltz bass", setOf(WALTZ_BASS.id, G_AND_D7_CHORDS.id))

    /** A tune that starts before beat 1: the short bar at the start is the pickup. */
    public val PICKUP: Skill =
        Skill("pickup", "The pickup", setOf(BARS_AND_COUNTING.id, EIGHTH_NOTES.id, WALTZ_SONG.id))

    /** 6/8 has six eighths a bar, felt as two big beats of three. */
    public val SIX_EIGHT: Skill = Skill("six-eight", "6/8: two big beats", setOf(DOTTED_QUARTER.id, PICKUP.id))

    /** In 6/8, a quarter then an eighth fills one big beat: long, short. */
    public val SIX_EIGHT_SWING: Skill = Skill("six-eight-swing", "Long-short in 6/8", setOf(SIX_EIGHT.id))

    /** Playing Silent Night in 6/8 over held chords. */
    public val SIX_EIGHT_SONG: Skill =
        Skill("six-eight-song", "A song in 6/8", setOf(SIX_EIGHT_SWING.id, HAND_SHIFT.id))

    /** Reading chord symbols above a melody and playing their chords in the left hand. */
    public val CHORD_SYMBOLS: Skill =
        Skill("chord-symbols", "Chord symbols", setOf(G_AND_F_CHORDS.id, SIX_EIGHT_SONG.id))

    /** Playing a chord's root, then its fifth, on the beat. */
    public val ALTERNATING_BASS: Skill =
        Skill("alternating-bass", "Alternating bass", setOf(CHORD_SYMBOLS.id, MIDDLE_C_POSITION.id))

    /** Playing in the key of F, where every B is B flat. */
    public val KEY_OF_F: Skill =
        Skill("key-of-f", "The key of F", setOf(SHARPS_AND_FLATS.id, KEY_OF_G.id, ALTERNATING_BASS.id))

    /** Playing in A minor and using the E chord's G sharp. */
    public val A_MINOR: Skill = Skill("a-minor", "A minor", setOf(KEY_OF_F.id, CHORD_SYMBOLS.id))

    /** Playing Greensleeves from a lead sheet with a free left hand. */
    public val LEAD_SHEET_SONG: Skill =
        Skill("lead-sheet-song", "A lead-sheet song", setOf(A_MINOR.id, ALTERNATING_BASS.id, PICKUP.id))

    /** The C scale with the hands mirrored: out from an octave apart and back. */
    public val CONTRARY_MOTION: Skill =
        Skill(
            "contrary-motion",
            "Contrary motion",
            setOf(C_MAJOR_SCALE.id, LH_C_SCALE.id, MIDDLE_C_POSITION.id, LEAD_SHEET_SONG.id),
        )

    /** The C scale with both hands moving the same way, two octaves apart. */
    public val PARALLEL_MOTION: Skill = Skill("parallel-motion", "Parallel motion", setOf(CONTRARY_MOTION.id))

    /** The G scale with both hands, two octaves apart. */
    public val G_SCALE_HANDS_TOGETHER: Skill =
        Skill("g-scale-hands-together", "The G scale hands together", setOf(PARALLEL_MOTION.id, G_MAJOR_SCALE.id))

    /** Joy to the World with the left hand doubling the tune's scale. */
    public val BOTH_HANDS_SONG: Skill =
        Skill("both-hands-song", "A song in both hands", setOf(PARALLEL_MOTION.id, G_SCALE_HANDS_TOGETHER.id))

    /** The C scale over two octaves: the thumb passes under three times going up, finger 5 on the top C. */
    public val TWO_OCTAVE_SCALE: Skill = Skill("two-octave-scale", "The two-octave C scale", setOf(BOTH_HANDS_SONG.id))

    /** C E G C over two octaves, the thumb passing under at each octave. */
    public val C_ARPEGGIO: Skill = Skill("c-arpeggio", "The C arpeggio", setOf(TWO_OCTAVE_SCALE.id, BROKEN_CHORDS.id))

    /** The arpeggio shape from G and from F. */
    public val G_AND_F_ARPEGGIOS: Skill = Skill("g-and-f-arpeggios", "G and F arpeggios", setOf(C_ARPEGGIO.id))

    /** Rising Chords: broken chords up and down over a held left hand. */
    public val ARPEGGIO_PIECE: Skill = Skill("arpeggio-piece", "A piece of arpeggios", setOf(G_AND_F_ARPEGGIOS.id))

    /** Two sharps, F sharp and C sharp: the key of D. */
    public val KEY_OF_D: Skill = Skill("key-of-d", "The key of D", setOf(KEY_OF_G.id, ARPEGGIO_PIECE.id))

    /** The D major scale, and the D, G and A7 chords. */
    public val D_SCALE_AND_CHORDS: Skill =
        Skill("d-scale-and-chords", "The D scale and its chords", setOf(KEY_OF_D.id, G_MAJOR_SCALE.id))

    /** Two flats, B flat and E flat: the key of B-flat. */
    public val KEY_OF_B_FLAT: Skill =
        Skill("key-of-b-flat", "The key of B-flat", setOf(KEY_OF_F.id, D_SCALE_AND_CHORDS.id))

    /** The B-flat major scale, and the B-flat, E-flat and F chords. */
    public val B_FLAT_SCALE_AND_CHORDS: Skill =
        Skill("b-flat-scale-and-chords", "The B-flat scale and its chords", setOf(KEY_OF_B_FLAT.id))

    /** Oh! Susanna in D, the melody over held chords. */
    public val D_SONG: Skill =
        Skill("d-song", "A song in D", setOf(D_SCALE_AND_CHORDS.id, B_FLAT_SCALE_AND_CHORDS.id, PICKUP.id))

    /** E minor from the notes of G major: the natural minor scale. */
    public val NATURAL_MINOR: Skill =
        Skill("natural-minor", "Natural minor", setOf(A_MINOR.id, KEY_OF_G.id, D_SONG.id))

    /** The minor scale with its seventh raised: D sharp in E minor. */
    public val HARMONIC_MINOR: Skill = Skill("harmonic-minor", "Harmonic minor", setOf(NATURAL_MINOR.id))

    /** D minor, from F major's notes with C sharp raised. */
    public val D_MINOR: Skill = Skill("d-minor", "D minor", setOf(HARMONIC_MINOR.id, KEY_OF_F.id))

    /** Lantern Song, an original piece in D minor. */
    public val MINOR_SONG: Skill = Skill("minor-song", "A minor-key song", setOf(D_MINOR.id))

    /** A slur: join the notes under it, then lift at its end. */
    public val PHRASING: Skill = Skill("phrasing", "Phrasing", setOf(LEGATO_TOUCH.id, MINOR_SONG.id))

    /** Short, detached notes, marked with a dot. */
    public val STACCATO: Skill = Skill("staccato", "Staccato", setOf(PHRASING.id))

    /** Minuet in G, with slurs and staccato. */
    public val MINUET: Skill =
        Skill("minuet", "Minuet in G", setOf(PHRASING.id, STACCATO.id, G_SCALE_HANDS_TOGETHER.id))

    /** The opening of Für Elise. */
    public val FUR_ELISE: Skill = Skill("fur-elise", "Für Elise", setOf(MINUET.id))

    /** Playing F and G in first inversion, so the left hand stays close to C. */
    public val MORE_INVERSIONS: Skill =
        Skill(
            "more-inversions",
            "F and G in first inversion",
            setOf(MELODY_AND_CHORDS.id, SHARPS_AND_FLATS.id),
            Track.SONGS,
        )

    /** Playing the A minor triad. */
    public val MORE_A_MINOR: Skill =
        Skill("more-a-minor", "A minor triad", setOf(C_CHORD.id, SHARPS_AND_FLATS.id), Track.SONGS)

    /** Playing the I–V\u2013vi–IV progression (C, G, Am, F) under a melody. */
    public val MORE_FOUR_CHORDS: Skill =
        Skill(
            "more-four-chords",
            "I–V\u2013vi–IV progression",
            setOf(MORE_INVERSIONS.id, MORE_A_MINOR.id),
            Track.SONGS,
        )
}
