package pianoanchor.engine.content

import pianoanchor.core.model.CardScene
import pianoanchor.core.model.SceneAction
import pianoanchor.core.model.SceneAction.Caption
import pianoanchor.core.model.SceneAction.LightKey
import pianoanchor.core.model.SceneAction.Pulse
import pianoanchor.core.model.SceneCue
import pianoanchor.core.model.SceneHand
import pianoanchor.core.model.SceneStage

private const val START_MS = 200
private const val EVEN_SPAN_MS = 3400
private const val CAPTION_END_MS = 3800
private const val NINE = 9
private const val TEN = 10

private const val BLACK_GLOW_MS = 1200
private const val AFTER_GLOW_AT_MS = 1450
private const val AFTER_GLOW_SPAN_MS = 2150

private const val SCALE_CHORD_STEP_MS = 200
private const val SCALE_CHORD_LIGHT_MS = 180
private const val CHORD_START_MS = 1850
private const val CHORD_STEP_MS = 650
private const val CHORD_LENGTH_MS = 600

private const val LANTERN_LEAD_STEP_MS = 280
private const val LANTERN_LEAD_LIGHT_MS = 250
private const val LANTERN_TAIL_AT_MS = 1950
private const val LANTERN_TAIL_STEP_MS = 300
private const val LANTERN_TAIL_LIGHT_MS = 270
private const val C_SHARP_4 = 61

private const val PHRASE_STEP_MS = 550
private const val PHRASE_GAP_MS = 500
private const val PHRASE_LIFT_LEN_MS = 700
private const val STACCATO_STEP_MS = 700
private const val STACCATO_LIGHT_MS = 150

/** Note pairs (right, left) for the C major contrary-motion scene. */
private val CONTRARY_PAIRS =
    listOf(60 to 48, 62 to 47, 64 to 45, 65 to 43, 67 to 41, 69 to 40, 71 to 38, 72 to 36)

/** Note pairs (right, left) for the C major parallel-motion scene, two octaves apart. */
private val PARALLEL_PAIRS =
    listOf(60 to 36, 62 to 38, 64 to 40, 65 to 41, 67 to 43, 69 to 45, 71 to 47, 72 to 48)

/** Note pairs (right, left) for the G major hands-together scene. */
private val G_TOGETHER_PAIRS =
    listOf(67 to 43, 69 to 45, 71 to 47, 72 to 48, 74 to 50, 76 to 52, 78 to 54, 79 to 55)

/** Note pairs (right, left) for the falling Joy to the World hands-together scene. */
private val BOTH_HANDS_SONG_PAIRS =
    listOf(72 to 48, 71 to 47, 69 to 45, 67 to 43, 65 to 41, 64 to 40, 62 to 38, 60 to 36)

/** Ascending two-octave C major scale notes. */
private val TWO_OCTAVE_C_NOTES = listOf(60, 62, 64, 65, 67, 69, 71, 72, 74, 76, 77, 79, 81, 83, 84)

/** Ascending two-octave C major arpeggio notes. */
private val C_ARPEGGIO_NOTES = listOf(60, 64, 67, 72, 76, 79, 84)

/** Ascending one-octave G and F arpeggios for the two-shape scene. */
private val G_AND_F_ARPEGGIO_NOTES = listOf(67, 71, 74, 79, 65, 69, 72, 77)

/** Right-hand rolled C arpeggio notes for Rising Chords. */
private val ARPEGGIO_PIECE_NOTES = listOf(60, 64, 67, 72, 76, 72, 67, 64)
private const val ARPEGGIO_HELD_C3 = 48

/** D major scale notes and its D, G and A7 left-hand chords. */
private val D_SCALE_NOTES = listOf(62, 64, 66, 67, 69, 71, 73, 74)
private val D_KEY_SHARPS = listOf(66, 73)
private val D_CHORDS =
    listOf(
        "D" to listOf(50, 54, 57),
        "G" to listOf(47, 50, 55),
        "A7" to listOf(49, 55, 57),
    )

/** B-flat major scale notes and its B-flat, E-flat and F left-hand chords. */
private val B_FLAT_SCALE_NOTES = listOf(70, 72, 74, 75, 77, 79, 81, 82)
private val B_FLAT_KEY_FLATS = listOf(70, 75)
private val B_FLAT_CHORDS =
    listOf(
        "B\u266D" to listOf(46, 50, 53),
        "E\u266D" to listOf(46, 51, 55),
        "F" to listOf(45, 48, 53),
    )

/** Opening notes of Oh! Susanna in D. */
private val D_SONG_NOTES = listOf(62, 64, 66, 69, 69, 71, 69, 66)

/** E natural minor scale notes, E4 to E5. */
private val NATURAL_MINOR_NOTES = listOf(64, 66, 67, 69, 71, 72, 74, 76)

/** E harmonic minor scale notes, E4 to E5 with D#5. */
private val HARMONIC_MINOR_NOTES = listOf(64, 66, 67, 69, 71, 72, 75, 76)
private const val D_SHARP_5 = 75

/** D harmonic minor scale notes, D4 to D5 with Bb4 and C#5. */
private val D_MINOR_NOTES = listOf(62, 64, 65, 67, 69, 70, 73, 74)
private const val C_SHARP_5 = 73

/** Opening and closing cadence notes of Lantern Song in D minor. */
private val MINOR_SONG_LEAD = listOf(62, 64, 65, 67, 69, 65)
private val MINOR_SONG_TAIL = listOf(65, 64, 62, 61, 62)

/** Joined four-note run and lifted fifth note for the phrasing scene. */
private val PHRASING_JOINED = listOf(67, 69, 71, 72)
private const val PHRASING_LIFT_NOTE = 74

/** Repeated notes for the staccato scene. */
private val STACCATO_NOTES = listOf(67, 67, 69, 69, 71)

/** Opening notes of Minuet in G. */
private val MINUET_NOTES = listOf(74, 67, 69, 71, 72, 74, 67, 67)

/** Opening notes of Fur Elise. */
private val FUR_ELISE_NOTES = listOf(76, 75, 76, 75, 76, 71, 74, 72, 69)

private fun c4Cue(
    at: Int,
    length: Int,
    action: SceneAction,
) = SceneCue(at, length, action)

private fun fullCaption(text: String) = c4Cue(START_MS, CAPTION_END_MS - START_MS, Caption(text))

private fun evenPairs(pairs: List<Pair<Int, Int>>): List<SceneCue> {
    val slot = EVEN_SPAN_MS / pairs.size
    val length = slot * NINE / TEN
    return pairs.withIndex().flatMap { (index, pair) ->
        val (right, left) = pair
        val at = START_MS + index * slot
        listOf(c4Cue(at, length, LightKey(right)), c4Cue(at, length, LightKey(left)))
    }
}

private fun evenNotes(
    notes: List<Int>,
    strongNote: Int,
): List<SceneCue> {
    val slot = EVEN_SPAN_MS / notes.size
    val length = slot * NINE / TEN
    return notes.mapIndexed { index, note ->
        c4Cue(START_MS + index * slot, length, LightKey(note, strong = note == strongNote))
    }
}

private fun keyWithAccidentalsScene(
    stage: SceneStage,
    accidentals: List<Int>,
    scale: List<Int>,
    caption: String,
    description: String,
): CardScene {
    val slot = AFTER_GLOW_SPAN_MS / scale.size
    val length = slot * NINE / TEN
    val glowCues = accidentals.map { c4Cue(START_MS, BLACK_GLOW_MS, LightKey(it, strong = true)) }
    val scaleCues = scale.mapIndexed { index, note -> c4Cue(AFTER_GLOW_AT_MS + index * slot, length, LightKey(note)) }
    return CardScene(stage, glowCues + scaleCues + fullCaption(caption), description)
}

private fun scaleAndChordsScene(
    stage: SceneStage,
    scale: List<Int>,
    chords: List<Pair<String, List<Int>>>,
    scaleCaption: String,
    description: String,
): CardScene {
    val scaleCues =
        scale.mapIndexed { index, note ->
            c4Cue(START_MS + index * SCALE_CHORD_STEP_MS, SCALE_CHORD_LIGHT_MS, LightKey(note))
        } + c4Cue(START_MS, CHORD_START_MS - START_MS - (CHORD_STEP_MS - CHORD_LENGTH_MS), Caption(scaleCaption))
    val chordCues =
        chords.withIndex().flatMap { (index, pair) ->
            val (symbol, notes) = pair
            val at = CHORD_START_MS + index * CHORD_STEP_MS
            notes.map { c4Cue(at, CHORD_LENGTH_MS, LightKey(it)) } + c4Cue(at, CHORD_LENGTH_MS, Caption(symbol))
        }
    return CardScene(stage, scaleCues + chordCues, description)
}

private val contraryMotion =
    CardScene(
        SceneStage(36..72),
        evenPairs(CONTRARY_PAIRS) + fullCaption("Hands mirror outward"),
        "Both hands play the C scale at once, the right going up and the left going down.",
    )

private val parallelMotion =
    CardScene(
        SceneStage(36..72),
        evenPairs(PARALLEL_PAIRS) + fullCaption("Hands move together"),
        "Both hands climb the C scale together, two octaves apart.",
    )

private val gScaleHandsTogether =
    CardScene(
        SceneStage(43..79),
        evenPairs(G_TOGETHER_PAIRS) + fullCaption("G scale, both hands"),
        "Both hands climb the G scale together, F sharp in each.",
    )

private val bothHandsSong =
    CardScene(
        SceneStage(36..72),
        evenPairs(BOTH_HANDS_SONG_PAIRS) + fullCaption("Joy to the World"),
        "Both hands fall down the C scale together, the opening of Joy to the World.",
    )

private val twoOctaveScale =
    CardScene(
        SceneStage(60..84, hand = SceneHand.RIGHT),
        evenNotes(TWO_OCTAVE_C_NOTES, strongNote = -1) + fullCaption("Two octaves up"),
        "The right hand climbs the C scale for two octaves, the thumb passing under.",
    )

private val cArpeggio =
    CardScene(
        SceneStage(60..84, hand = SceneHand.RIGHT),
        evenNotes(C_ARPEGGIO_NOTES, strongNote = -1) + fullCaption("C, E, G, C"),
        "The right hand plays C, E and G up two octaves to the top C.",
    )

private val gAndFArpeggios =
    CardScene(
        SceneStage(65..83),
        evenNotes(G_AND_F_ARPEGGIO_NOTES, strongNote = -1) + fullCaption("Same shape, G and F"),
        "The arpeggio shape plays from G, then from F.",
    )

private val arpeggioPiece =
    CardScene(
        SceneStage(48..76),
        listOf(c4Cue(START_MS, EVEN_SPAN_MS, LightKey(ARPEGGIO_HELD_C3, strong = true))) +
            evenNotes(ARPEGGIO_PIECE_NOTES, strongNote = -1) +
            fullCaption("Rising Chords"),
        "A low C holds while the right hand rolls a C chord up and back.",
    )

private val keyOfD =
    keyWithAccidentalsScene(
        SceneStage(60..74),
        D_KEY_SHARPS,
        D_SCALE_NOTES,
        "F sharp and C sharp",
        "F sharp and C sharp glow, then the D scale climbs using both.",
    )

// Widened from 50..74 to 47..74 so the G (B2=47) and A7 (C#3=49) chords fit on the keyboard.
private val dScaleAndChords =
    scaleAndChordsScene(
        SceneStage(47..74),
        D_SCALE_NOTES,
        D_CHORDS,
        "D, G, A7",
        "The D scale climbs, then the D, G and A7 chords light in turn.",
    )

// Widened from 65..82 to 65..83 because 82 (Bb5) is a black key and SceneStage ends on a white key.
private val keyOfBFlat =
    keyWithAccidentalsScene(
        SceneStage(65..83),
        B_FLAT_KEY_FLATS,
        B_FLAT_SCALE_NOTES,
        "B flat and E flat",
        "B flat and E flat glow, then the B-flat scale climbs using both.",
    )

// Widened from 46..82 to 45..83 so both edges are white keys and the F chord (A2=45) fits on the keyboard.
private val bFlatScaleAndChords =
    scaleAndChordsScene(
        SceneStage(45..83),
        B_FLAT_SCALE_NOTES,
        B_FLAT_CHORDS,
        "B\u266D, E\u266D, F",
        "The B-flat scale climbs, then the B-flat, E-flat and F chords light.",
    )

private val dSong =
    CardScene(
        SceneStage(62..71, hand = SceneHand.RIGHT),
        evenNotes(D_SONG_NOTES, strongNote = -1) + fullCaption("Oh! Susanna"),
        "The right hand lights the opening of Oh! Susanna in D.",
    )

private val naturalMinor =
    CardScene(
        SceneStage(64..76, hand = SceneHand.RIGHT),
        evenNotes(NATURAL_MINOR_NOTES, strongNote = -1) + fullCaption("E minor"),
        "The E natural minor scale climbs from E to E, with only F sharp black.",
    )

private val harmonicMinor =
    CardScene(
        SceneStage(64..76, hand = SceneHand.RIGHT),
        evenNotes(HARMONIC_MINOR_NOTES, strongNote = D_SHARP_5) + fullCaption("Raised seventh"),
        "The E minor scale climbs, and its raised seventh, D sharp, glows before the top E.",
    )

private val dMinor =
    CardScene(
        SceneStage(62..74, hand = SceneHand.RIGHT),
        evenNotes(D_MINOR_NOTES, strongNote = C_SHARP_5) + fullCaption("D minor"),
        "The D minor scale climbs with B flat, and C sharp glows before the top D.",
    )

// Widened from 61..69 to 60..69 because 61 (C#4) is a black key and SceneStage starts on a white key.
private val minorSong =
    CardScene(
        SceneStage(60..69, hand = SceneHand.RIGHT),
        MINOR_SONG_LEAD.mapIndexed { index, note ->
            c4Cue(START_MS + index * LANTERN_LEAD_STEP_MS, LANTERN_LEAD_LIGHT_MS, LightKey(note))
        } +
            MINOR_SONG_TAIL.mapIndexed { index, note ->
                c4Cue(
                    LANTERN_TAIL_AT_MS + index * LANTERN_TAIL_STEP_MS,
                    LANTERN_TAIL_LIGHT_MS,
                    LightKey(note, strong = note == C_SHARP_4),
                )
            } +
            fullCaption("Lantern Song"),
        "The right hand plays the start of Lantern Song, then C sharp leading home to D.",
    )

private val phrasing =
    CardScene(
        SceneStage(67..74, hand = SceneHand.RIGHT),
        PHRASING_JOINED.mapIndexed { index, note ->
            c4Cue(START_MS + index * PHRASE_STEP_MS, PHRASE_STEP_MS, LightKey(note))
        } +
            c4Cue(
                START_MS + PHRASING_JOINED.size * PHRASE_STEP_MS + PHRASE_GAP_MS,
                PHRASE_LIFT_LEN_MS,
                LightKey(PHRASING_LIFT_NOTE),
            ) +
            fullCaption("Join, then lift"),
        "Four notes play joined under a slur, the hand lifts, then the next note.",
    )

private val staccato =
    CardScene(
        SceneStage(67..71, hand = SceneHand.RIGHT),
        STACCATO_NOTES.withIndex().flatMap { (index, note) ->
            val at = START_MS + index * STACCATO_STEP_MS
            listOf(c4Cue(at, STACCATO_LIGHT_MS, LightKey(note)), c4Cue(at, STACCATO_LIGHT_MS, Pulse()))
        } + fullCaption("Short and light"),
        "Five keys spring up quickly, short and detached.",
    )

private val minuet =
    CardScene(
        SceneStage(67..74, hand = SceneHand.RIGHT),
        evenNotes(MINUET_NOTES, strongNote = -1) + fullCaption("Minuet in G"),
        "The right hand plays the opening of Minuet in G.",
    )

private val furElise =
    CardScene(
        SceneStage(69..76, hand = SceneHand.RIGHT),
        evenNotes(FUR_ELISE_NOTES, strongNote = -1) + fullCaption("F\u00FCr Elise"),
        "The right hand rocks between E and D sharp, then falls to A: F\u00FCr Elise.",
    )

/** Card scenes for Course 4 (Units 12 to 16). */
internal val COURSE_FOUR_SCENES: Map<String, CardScene> =
    mapOf(
        Skills.CONTRARY_MOTION.id to contraryMotion,
        Skills.PARALLEL_MOTION.id to parallelMotion,
        Skills.G_SCALE_HANDS_TOGETHER.id to gScaleHandsTogether,
        Skills.BOTH_HANDS_SONG.id to bothHandsSong,
        Skills.TWO_OCTAVE_SCALE.id to twoOctaveScale,
        Skills.C_ARPEGGIO.id to cArpeggio,
        Skills.G_AND_F_ARPEGGIOS.id to gAndFArpeggios,
        Skills.ARPEGGIO_PIECE.id to arpeggioPiece,
        Skills.KEY_OF_D.id to keyOfD,
        Skills.D_SCALE_AND_CHORDS.id to dScaleAndChords,
        Skills.KEY_OF_B_FLAT.id to keyOfBFlat,
        Skills.B_FLAT_SCALE_AND_CHORDS.id to bFlatScaleAndChords,
        Skills.D_SONG.id to dSong,
        Skills.NATURAL_MINOR.id to naturalMinor,
        Skills.HARMONIC_MINOR.id to harmonicMinor,
        Skills.D_MINOR.id to dMinor,
        Skills.MINOR_SONG.id to minorSong,
        Skills.PHRASING.id to phrasing,
        Skills.STACCATO.id to staccato,
        Skills.MINUET.id to minuet,
        Skills.FUR_ELISE.id to furElise,
    )
