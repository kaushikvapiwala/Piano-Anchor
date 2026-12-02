package pianoanchor.engine.content

import pianoanchor.core.model.CARD_SCENE_LOOP_MS
import pianoanchor.core.model.CardScene
import pianoanchor.core.model.SceneAction
import pianoanchor.core.model.SceneAction.Caption
import pianoanchor.core.model.SceneAction.Highlight
import pianoanchor.core.model.SceneAction.LightKey
import pianoanchor.core.model.SceneAction.Pulse
import pianoanchor.core.model.SceneCue
import pianoanchor.core.model.SceneHand
import pianoanchor.core.model.SceneStaff
import pianoanchor.core.model.SceneStage

private const val MIDDLE_C = 60
private const val BEAT_MS = 800
private const val FIRST_BEAT_MS = 300
private const val BEATS = 4
private const val BEAT_CUE_MS = 600
private const val FINGER_MS = 500
private const val FIRST_FINGER_MS = 850
private const val POSE_OVERLAP_MS = 150
private const val POSE_FLAT_MS = 750
private const val POSE_CURVED_AT_MS = POSE_FLAT_MS - POSE_OVERLAP_MS
private const val CAPTION_END_MS = 3800
private const val GROUP_MS = 800
private const val C_MS = 400
private const val C_END_MS = CARD_SCENE_LOOP_MS - 100
private const val NAME_MS = 500
private const val FIRST_NAME_MS = 250
private const val LONG_BEATS = 2
private const val RUN_MS = 400
private const val RUN_START_MS = 300
private const val STEP_MS = 800
private const val SKIP_AT_MS = 1900
private const val COUNT_START_MS = 250
private const val COUNT_BEAT_MS = 450
private const val COUNT_DOT_MS = 440
private const val COUNT_BEATS = 8
private const val SOFT_END_MS = 2100
private const val LOUD_AT_MS = 2200
private const val STAFF_AT_MS = 300
private const val STAFF_GAP_MS = 1000
private const val STAFF_END_MS = 3700
private const val G_ABOVE_MIDDLE_C = 67
private const val LOW_C = 48
private const val E_ABOVE_LOW_C = 52
private const val F_ABOVE_LOW_C = 53
private const val G_ABOVE_LOW_C = 55
private const val E_ABOVE_MIDDLE_C = 64
private const val THREE_BEATS = 3
private const val WALTZ_FIRST_MS = 250
private const val WALTZ_BEAT_MS = 600
private const val WALTZ_DOT_MS = 560
private const val WALTZ_BAR_MS = THREE_BEATS * WALTZ_BEAT_MS
private const val WALTZ_HOLD_MS = WALTZ_BAR_MS - 40
private const val REST_BEATS = 2 * BEATS
private const val REST_BEAT_MS = 490
private const val WHOLE_NOTE_AT_MS = 2100
private const val WHOLE_NOTE_PULSE_MS = 450
private const val WHOLE_NOTE_DOT_MS = 400
private const val FIRST_FINGER_MS_LEFT = 300
private const val CHORD_FINGER_AT_MS = 300
private const val CHORD_FINGER_GAP_MS = 500
private const val CHORD_AT_MS = 1800
private const val SYMBOL_AT_MS = 250
private const val SYMBOL_MS = 1200
private const val TUNE_AT_MS = 50
private const val TUNE_NOTE_MS = 900
private const val ACCIDENTAL_AT_MS = 900
private const val ACCIDENTAL_MS = 1200
private const val FLAT_AT_MS = 2800
private const val D_ABOVE_MIDDLE_C = 62
private const val F_ABOVE_MIDDLE_C = 65
private const val B_BELOW_MIDDLE_C = 59
private const val C_SHARP = 61
private val ODE_NOTES = listOf(E_ABOVE_MIDDLE_C, E_ABOVE_MIDDLE_C, F_ABOVE_MIDDLE_C, G_ABOVE_MIDDLE_C)
private val C_CHORD_NOTES = listOf(MIDDLE_C, E_ABOVE_MIDDLE_C, G_ABOVE_MIDDLE_C)
private val LOW_C_CHORD_NOTES = listOf(LOW_C, E_ABOVE_LOW_C, G_ABOVE_LOW_C)
private val FIVE_FINGER_NOTES = listOf(60, 62, 64, 65, 67)
private val RUN_NOTES = FIVE_FINGER_NOTES + FIVE_FINGER_NOTES.dropLast(1).reversed()

private const val EIGHTH_MS = BEAT_MS / 2
private const val EIGHTH_LIGHT_MS = EIGHTH_MS - 100
private const val QUARTER_LIGHT_MS = BEAT_MS - 100
private const val DOTTED_QUARTER_LIGHT_MS = BEAT_MS * 3 / 2 - 100
private const val EIGHTHS_PER_BEAT = 2
private const val SONG_START_MS = 150
private const val SONG_EIGHTH_MS = 225
private const val SONG_GAP_MS = 40
private const val C_FINGER = 1
private const val D_FINGER = 2
private const val E_FINGER = 3
private const val G_FINGER = 5

/** The eighth-pairs scene: where each light starts, in eighth notes from the first beat, and how long it lasts. */
private val PAIRS_LIGHTS =
    listOf(0 to QUARTER_LIGHT_MS, 2 to QUARTER_LIGHT_MS, 4 to EIGHTH_LIGHT_MS, 5 to EIGHTH_LIGHT_MS) +
        listOf(6 to QUARTER_LIGHT_MS)

/** The dotted-quarter scene, twice: a long light on the beat and a short one on the half beat after the dot. */
private val DOTTED_LIGHTS = listOf(0 to DOTTED_QUARTER_LIGHT_MS, 3 to EIGHTH_LIGHT_MS)

/** The Jingle Bells chorus start as (key, finger, length in eighth notes): E E E, then E G C. D. */
private val JINGLE_BELLS =
    listOf(
        Triple(E_ABOVE_MIDDLE_C, E_FINGER, 2),
        Triple(E_ABOVE_MIDDLE_C, E_FINGER, 2),
        Triple(E_ABOVE_MIDDLE_C, E_FINGER, 4),
        Triple(E_ABOVE_MIDDLE_C, E_FINGER, 2),
        Triple(G_ABOVE_MIDDLE_C, G_FINGER, 2),
        Triple(MIDDLE_C, C_FINGER, 3),
        Triple(D_ABOVE_MIDDLE_C, D_FINGER, 1),
    )

/** The lights of [JINGLE_BELLS], each starting where the one before ends and lasting its length less a gap. */
private val JINGLE_BELLS_CUES =
    JINGLE_BELLS.runningFold(0) { at, (_, _, eighths) -> at + eighths }.zip(JINGLE_BELLS).map { (at, note) ->
        val (key, finger, eighths) = note
        cue(SONG_START_MS + at * SONG_EIGHTH_MS, eighths * SONG_EIGHTH_MS - SONG_GAP_MS, LightKey(key, finger))
    }

private const val G4 = 67
private const val F_SHARP_4 = 66
private const val G_POSITION_TOP = 74
private const val LOW_G = 43
private const val LEFT_G_POSITION_TOP = 50
private const val F_SHARP_2 = 42
private const val C3 = 48
private const val D3 = 50
private const val B2 = 47
private const val G_KEY_START_MS = 300
private const val G_KEY_NOTE_MS = 800
private const val F_SHARP_AT_MS = G_KEY_START_MS + G_KEY_NOTE_MS
private const val KEY_NOTES_AT_MS = 2100
private const val KEY_NOTE_MS = 300
private const val RHODY_START_MS = 200
private const val RHODY_NOTE_MS = 700
private const val RHODY_GAP_MS = 40
private val G_POSITION_NOTES = listOf(67, 69, 71, 72, 74)
private val LEFT_G_POSITION_NOTES = listOf(43, 45, 47, 48, 50)

/** The white keys of the left-hand C position, C3 up to G3. */
private val LEFT_C_POSITION_NOTES = listOf(LOW_C, 50, E_ABOVE_LOW_C, F_ABOVE_LOW_C, G_ABOVE_LOW_C)

/** The notes of the key of G the scene lights after the F sharp, from F sharp up to D. */
private val G_KEY_NOTES = listOf(F_SHARP_4) + G_POSITION_NOTES

private const val LEGATO_AT_MS = 300
private const val LEGATO_NOTE_MS = 900
private const val LEGATO_OVERLAP_MS = 100
private const val PEDAL_AT_MS = 300
private const val PEDAL_STRONG_MS = 1400
private const val PEDAL_SOFT_MS = 1800
private const val A_BELOW_LOW_C = 45
private const val GRACE_NOTE_MS = 600
private val F_INVERSION_NOTES = listOf(A_BELOW_LOW_C, LOW_C, F_ABOVE_LOW_C)

/** The start of Amazing Grace in the scene's key range: G C E C E D. */
private val GRACE_START = listOf(55, 60, 64, 60, 64, 62)

/** The start of Evening song: E F G F E. */
private val EVENING_START = listOf(64, 65, 67, 65, 64)

private const val SCALE_AT_MS = 250
private const val SCALE_NOTE_MS = 430
private const val SCALE_LIGHT_MS = SCALE_NOTE_MS - 30
private const val THUMB_NOTE_MS = 800
private const val SCALE_NOTE_GAP_MS = 40
private val C_SCALE_NOTES = listOf(60, 62, 64, 65, 67, 69, 71, 72)
private val G_SCALE_NOTES = listOf(67, 69, 71, 72, 74, 76, 78, 79)
private val LEFT_SCALE_NOTES = listOf(48, 50, 52, 53, 55, 57, 59, 60)
private const val F_SHARP_5 = 78

/** Lights [notes] one after another from [SCALE_AT_MS], each [SCALE_NOTE_MS] apart; [strongIndex] is strong. */
private fun scaleLights(
    notes: List<Int>,
    strongIndex: Int = -1,
): List<SceneCue> =
    notes.mapIndexed { i, note ->
        cue(SCALE_AT_MS + i * SCALE_NOTE_MS, SCALE_LIGHT_MS, LightKey(note, strong = i == strongIndex))
    }

/** The start of Go Tell Aunt Rhody as (key, finger): B B A G G. */
private val RHODY_START = listOf(71 to 3, 71 to 3, 69 to 2, 67 to 1, 67 to 1)

private val CS = intArrayOf(36, 48, 60, 72, 84)
private val WHITE_NAMES = listOf("C" to 48, "D" to 50, "E" to 52, "F" to 53, "G" to 55, "A" to 57, "B" to 59)

/** A chord symbol and its keys lit together for one [SYMBOL_MS] slot. */
private fun chord(
    at: Int,
    symbol: String,
    notes: List<Int>,
): List<SceneCue> = notes.map { cue(at, SYMBOL_MS, LightKey(it)) } + cue(at, SYMBOL_MS, Caption(symbol))

private fun cue(
    at: Int,
    length: Int,
    action: SceneAction,
) = SceneCue(at, length, action)

/** The beat dots at 4 even beats, each with [key] lit for its [lengths] (in beats, one per lit beat) from the first. */
private fun beats(vararg keyLengths: Pair<Int, Int>): List<SceneCue> =
    List(BEATS) { cue(FIRST_BEAT_MS + it * BEAT_MS, BEAT_CUE_MS, Pulse(accent = it == 0)) } +
        keyLengths.map { (beat, lengthInBeats) ->
            cue(FIRST_BEAT_MS + beat * BEAT_MS, lengthInBeats * BEAT_MS - (BEAT_MS - BEAT_CUE_MS), LightKey(MIDDLE_C))
        }

/**
 * The looping animations of the concept cards, one per skill, written in the shared scene vocabulary so every card
 * animates in the same style (`docs/ui/living-studio.md`, "Card animations"). Units 0 to 7 now;
 * later units add theirs.
 */
internal object CardScenes {
    private val handShape =
        CardScene(
            SceneStage(60..67, hand = SceneHand.RIGHT),
            listOf(
                cue(0, POSE_FLAT_MS, SceneAction.HandPose(curved = false, overNote = MIDDLE_C)),
                cue(
                    POSE_CURVED_AT_MS,
                    CARD_SCENE_LOOP_MS - POSE_CURVED_AT_MS,
                    SceneAction.HandPose(curved = true, overNote = MIDDLE_C),
                ),
                cue(800, CAPTION_END_MS - 800, Caption("Curved, like a ball")),
            ) + (1..5).map { cue(FIRST_FINGER_MS + (it - 1) * FINGER_MS, FINGER_MS, SceneAction.ShowFinger(it)) },
            "A hand curves over the keys and fingers 1 to 5 light up in turn.",
        )

    private val middleC =
        CardScene(
            SceneStage(48..72),
            listOf(
                cue(200, 3600, Highlight(setOf(61, 63))),
                cue(800, 700, LightKey(MIDDLE_C, strong = true)),
                cue(1800, 800, LightKey(MIDDLE_C, strong = true)),
                cue(400, 3400, Caption("Middle C")),
            ),
            "Middle C lights up twice, just left of the group of two black keys.",
        )

    private val blackKeyGroups =
        CardScene(
            SceneStage(48..72),
            listOf(
                listOf(49, 51),
                listOf(54, 56, 58),
                listOf(61, 63),
                listOf(66, 68, 70),
            ).mapIndexed { i, keys -> cue(100 + i * GROUP_MS, GROUP_MS, Highlight(keys.toSet())) } +
                cue(300, 3600, Caption("2s and 3s")),
            "The black keys come in groups of two and groups of three, repeating up the keyboard.",
        )

    private val highAndLow =
        CardScene(
            SceneStage(36..84),
            CS.mapIndexed { i, c -> cue(300 + i * C_MS, C_END_MS - (300 + i * C_MS), LightKey(c)) } +
                cue(300, 3600, Caption("Every C")),
            "Every C lights up from the lowest to the highest and stays lit.",
        )

    private val steadyBeat =
        CardScene(
            SceneStage(55..67),
            beats(0 to 1, 1 to 1, 2 to 1, 3 to 1),
            "A dot pulses four times, evenly, and middle C lights with each beat.",
        )

    private val quarterAndHalf =
        CardScene(
            SceneStage(55..67),
            beats(0 to 1, 1 to 1, 2 to LONG_BEATS) + cue(300, 3500, Caption("1 click, 2 clicks")),
            "Middle C lights for one beat, one beat again, then glows for two beats.",
        )

    private val whiteKeyNames =
        CardScene(
            SceneStage(48..72),
            listOf(
                cue(FIRST_NAME_MS, 1500, Highlight(setOf(49, 51))),
                cue(FIRST_NAME_MS + 1500, 2000, Highlight(setOf(54, 56, 58))),
            ) +
                WHITE_NAMES
                    .mapIndexed { i, pair ->
                        val at = FIRST_NAME_MS + i * NAME_MS
                        listOf(cue(at, NAME_MS, LightKey(pair.second)), cue(at, NAME_MS, Caption(pair.first)))
                    }.flatten(),
            "White keys light up in turn: C, D, E by the group of two, then F, G, A, B by the group of three.",
        )

    private val rightHandPosition =
        CardScene(
            SceneStage(60..67, hand = SceneHand.RIGHT),
            listOf(cue(0, CARD_SCENE_LOOP_MS, SceneAction.HandPose(curved = true, overNote = MIDDLE_C))) +
                RUN_NOTES.mapIndexed { i, note ->
                    val finger = FIVE_FINGER_NOTES.indexOf(note) + 1
                    cue(RUN_START_MS + i * RUN_MS, RUN_MS, LightKey(note, finger))
                },
            "The right hand sits curved on C to G and its fingers 1 to 5 light up the keys, up and then back down.",
        )

    private val stepsAndSkips =
        CardScene(
            SceneStage(60..72),
            listOf(
                cue(RUN_START_MS, STEP_MS, LightKey(60)),
                cue(RUN_START_MS + STEP_MS, STEP_MS, LightKey(D_ABOVE_MIDDLE_C)),
                cue(RUN_START_MS, 2 * STEP_MS, Caption("Step")),
                cue(SKIP_AT_MS, STEP_MS, LightKey(64)),
                cue(SKIP_AT_MS, STEP_MS, Highlight(setOf(65))),
                cue(SKIP_AT_MS + STEP_MS, STEP_MS, LightKey(67)),
                cue(SKIP_AT_MS, CAPTION_END_MS - SKIP_AT_MS, Caption("Skip")),
            ),
            "Two neighbouring keys light up for a step, then a key and the one two white keys up for a skip.",
        )

    private val fingerNumberTunes =
        CardScene(
            SceneStage(60..67, hand = SceneHand.RIGHT),
            listOf(
                cue(0, CARD_SCENE_LOOP_MS, SceneAction.HandPose(curved = true, overNote = MIDDLE_C)),
                cue(RUN_START_MS, STEP_MS, LightKey(64, finger = 3)),
                cue(RUN_START_MS + STEP_MS, STEP_MS, LightKey(62, finger = 2)),
                cue(RUN_START_MS + 2 * STEP_MS, LONG_BEATS * STEP_MS, LightKey(MIDDLE_C, finger = 1)),
                cue(RUN_START_MS, CAPTION_END_MS - RUN_START_MS, Caption("Play by finger")),
            ),
            "The first bar of Hot Cross Buns lights up under fingers 3, 2 and 1.",
        )

    private val barsAndCounting =
        CardScene(
            SceneStage(55..67),
            List(COUNT_BEATS) {
                cue(COUNT_START_MS + it * COUNT_BEAT_MS, COUNT_DOT_MS, Pulse(accent = it % BEATS == 0))
            } +
                List(COUNT_BEATS) {
                    cue(COUNT_START_MS + it * COUNT_BEAT_MS, COUNT_BEAT_MS, Caption("${it % BEATS + 1}"))
                },
            "A dot pulses eight times and counts 1 2 3 4 twice, with a bigger pulse on each 1.",
        )

    private val staffSteps =
        CardScene(
            SceneStage(60..67, staff = SceneStaff.TREBLE),
            listOf(60, 62, 64)
                .mapIndexed { i, note ->
                    val at = STAFF_AT_MS + i * STAFF_GAP_MS
                    listOf(
                        cue(at, STAFF_END_MS - at, SceneAction.StaffNote(note)),
                        cue(at, STAFF_GAP_MS - POSE_OVERLAP_MS, LightKey(note)),
                    )
                }.flatten(),
            "Notes climb the staff from middle C one step at a time, each lighting its key.",
        )

    private val trebleClef =
        CardScene(
            SceneStage(60..72, staff = SceneStaff.TREBLE),
            listOf(
                cue(STAFF_AT_MS, STAFF_END_MS - STAFF_AT_MS, SceneAction.StaffNote(G_ABOVE_MIDDLE_C)),
                cue(STAFF_AT_MS, STAFF_END_MS - STAFF_AT_MS, LightKey(G_ABOVE_MIDDLE_C, strong = true)),
                cue(STAFF_AT_MS, STAFF_END_MS - STAFF_AT_MS, Caption("G")),
            ),
            "The note G appears on the second line of the treble staff, and that G lights up on the keys.",
        )

    private val leftHandPosition =
        CardScene(
            SceneStage(LOW_C..G_ABOVE_LOW_C, hand = SceneHand.LEFT),
            listOf(cue(0, CARD_SCENE_LOOP_MS, SceneAction.HandPose(curved = true, overNote = G_ABOVE_LOW_C))) +
                LEFT_C_POSITION_NOTES.mapIndexed { i, note ->
                    cue(FIRST_FINGER_MS_LEFT + i * RUN_MS, RUN_MS, LightKey(note, finger = 5 - i))
                },
            "The left hand sits curved on the low C and its fingers 5 down to 1 light up the keys in turn.",
        )

    private val bassClefWholeNote =
        CardScene(
            SceneStage(43..55, staff = SceneStaff.BASS),
            listOf(
                cue(
                    STAFF_AT_MS,
                    WHOLE_NOTE_AT_MS - STAFF_AT_MS,
                    SceneAction.StaffNote(F_ABOVE_LOW_C),
                ),
                cue(
                    STAFF_AT_MS,
                    WHOLE_NOTE_AT_MS - STAFF_AT_MS,
                    LightKey(F_ABOVE_LOW_C, strong = true),
                ),
                cue(STAFF_AT_MS, WHOLE_NOTE_AT_MS - STAFF_AT_MS, Caption("F line")),
                cue(WHOLE_NOTE_AT_MS, CAPTION_END_MS - WHOLE_NOTE_AT_MS, SceneAction.StaffNote(LOW_C, beats = BEATS)),
                cue(WHOLE_NOTE_AT_MS, CAPTION_END_MS - WHOLE_NOTE_AT_MS, LightKey(LOW_C)),
                cue(WHOLE_NOTE_AT_MS, CAPTION_END_MS - WHOLE_NOTE_AT_MS, Caption("Whole note: 4 beats")),
            ) +
                List(BEATS) {
                    cue(WHOLE_NOTE_AT_MS + it * WHOLE_NOTE_PULSE_MS, WHOLE_NOTE_DOT_MS, Pulse(accent = it == 0))
                },
            "A note sits on the F line of the bass staff and lights its key, then a whole note glows for four beats.",
        )

    private val grandStaffTurnsRests =
        CardScene(
            SceneStage(LOW_C..72, staff = SceneStaff.GRAND),
            List(REST_BEATS) { beat ->
                cue(beat * REST_BEAT_MS, REST_BEAT_MS - 50, Pulse(accent = beat % BEATS == 0))
            } + restPhraseNotes(),
            "Notes light on beats 1, 2 and 4; on beat 3 nothing sounds but the beat dot keeps pulsing.",
        )

    private fun restPhraseNotes(): List<SceneCue> =
        listOf(MIDDLE_C, E_ABOVE_MIDDLE_C, null, G_ABOVE_MIDDLE_C, E_ABOVE_MIDDLE_C, null, MIDDLE_C)
            .withIndex()
            .flatMap { (beat, note) ->
                val at = beat * REST_BEAT_MS
                val beats = if (beat == REST_BEATS - LONG_BEATS) LONG_BEATS else 1
                if (note == null) {
                    listOf(cue(at, REST_BEAT_MS, Caption("Rest: keep counting")))
                } else {
                    listOf(
                        cue(at, beats * REST_BEAT_MS, SceneAction.StaffNote(note, beats = beats)),
                        cue(at, beats * REST_BEAT_MS, LightKey(note)),
                    )
                }
            }

    private val threeFourTime =
        CardScene(
            SceneStage(55..67),
            List(2 * THREE_BEATS) {
                cue(WALTZ_FIRST_MS + it * WALTZ_BEAT_MS, WALTZ_DOT_MS, Pulse(accent = it % THREE_BEATS == 0))
            } +
                (0 until 2).flatMap {
                    listOf(
                        cue(WALTZ_FIRST_MS + it * WALTZ_BAR_MS, WALTZ_HOLD_MS, LightKey(MIDDLE_C)),
                        cue(WALTZ_FIRST_MS + it * WALTZ_BAR_MS, WALTZ_HOLD_MS, Caption("1 2 3")),
                    )
                },
            "A dot pulses six times in two groups of three, and middle C glows for the three beats of each group.",
        )

    private val handsTogetherHeld =
        CardScene(
            SceneStage(LOW_C..G_ABOVE_MIDDLE_C, hand = SceneHand.LEFT, staff = SceneStaff.GRAND),
            listOf(
                cue(0, CARD_SCENE_LOOP_MS, Caption("Left hand: keep the beat")),
                cue(0, CARD_SCENE_LOOP_MS, SceneAction.ShowFinger(5)),
            ) +
                (0 until REST_BEATS).flatMap { beat ->
                    val at = beat * REST_BEAT_MS
                    val left =
                        listOf(
                            cue(at, REST_BEAT_MS, LightKey(LOW_C)),
                            cue(at, REST_BEAT_MS, SceneAction.StaffNote(LOW_C)),
                        )
                    if (beat % 2 == 0) {
                        left
                    } else {
                        val note = if (beat % BEATS == 1) E_ABOVE_MIDDLE_C else G_ABOVE_MIDDLE_C
                        left +
                            listOf(
                                cue(at, REST_BEAT_MS, LightKey(note)),
                                cue(at, REST_BEAT_MS, SceneAction.StaffNote(note)),
                            )
                    }
                },
            "Low C pulses on each beat, with the right hand answering on beats two and four.",
        )

    private val softAndLoud =
        CardScene(
            SceneStage(55..67),
            listOf(
                cue(FIRST_NAME_MS, SOFT_END_MS - FIRST_NAME_MS, LightKey(MIDDLE_C)),
                cue(FIRST_NAME_MS, SOFT_END_MS - FIRST_NAME_MS, Caption("p soft")),
                cue(LOUD_AT_MS, CAPTION_END_MS - LOUD_AT_MS, LightKey(MIDDLE_C, strong = true)),
                cue(LOUD_AT_MS, CAPTION_END_MS - LOUD_AT_MS, Caption("f loud")),
            ),
            "Middle C glows faintly for soft, then bright and ringed for loud.",
        )

    private val cChord =
        CardScene(
            SceneStage(60..67, hand = SceneHand.RIGHT),
            listOf(cue(0, CARD_SCENE_LOOP_MS, SceneAction.HandPose(curved = true, overNote = MIDDLE_C))) +
                listOf(1, 3, 5).mapIndexed { i, finger ->
                    cue(
                        CHORD_FINGER_AT_MS + i * CHORD_FINGER_GAP_MS,
                        CHORD_FINGER_GAP_MS,
                        SceneAction.ShowFinger(finger),
                    )
                } +
                C_CHORD_NOTES.zip(listOf(1, 3, 5)).map { (note, finger) ->
                    cue(CHORD_AT_MS, CAPTION_END_MS - CHORD_AT_MS, LightKey(note, finger, strong = true))
                } +
                cue(CHORD_AT_MS, CAPTION_END_MS - CHORD_AT_MS, Caption("C chord")),
            "Fingers 1, 3 and 5 show in turn, then middle C, E and G light up together as the C chord.",
        )

    private val gAndFChords =
        CardScene(
            SceneStage(55..72),
            listOf(
                chord(SYMBOL_AT_MS, "C", C_CHORD_NOTES - G_ABOVE_MIDDLE_C),
                chord(SYMBOL_AT_MS + SYMBOL_MS, "G", listOf(B_BELOW_MIDDLE_C, D_ABOVE_MIDDLE_C)),
                chord(SYMBOL_AT_MS + 2 * SYMBOL_MS, "C", C_CHORD_NOTES - G_ABOVE_MIDDLE_C),
                listOf(
                    cue(SYMBOL_AT_MS + SYMBOL_MS / 2, SYMBOL_MS / 2, LightKey(B_BELOW_MIDDLE_C, strong = false)),
                    cue(SYMBOL_AT_MS + SYMBOL_MS / 2, SYMBOL_MS / 2, LightKey(D_ABOVE_MIDDLE_C, strong = false)),
                    cue(SYMBOL_AT_MS + SYMBOL_MS + SYMBOL_MS / 2, SYMBOL_MS / 2, LightKey(MIDDLE_C, strong = false)),
                    cue(
                        SYMBOL_AT_MS + SYMBOL_MS + SYMBOL_MS / 2,
                        SYMBOL_MS / 2,
                        LightKey(E_ABOVE_MIDDLE_C, strong = false),
                    ),
                ),
                // The G both the C and the G chord share stays lit across the change.
                listOf(cue(SYMBOL_AT_MS, 3 * SYMBOL_MS, LightKey(G_ABOVE_MIDDLE_C))),
            ).flatten(),
            "C changes to G and back on the beat. The next keys glow before each change.",
        )

    private val melodyAndChords =
        CardScene(
            SceneStage(LOW_C..72, staff = SceneStaff.GRAND),
            LOW_C_CHORD_NOTES.flatMap {
                listOf(cue(0, CARD_SCENE_LOOP_MS, LightKey(it)), cue(0, CARD_SCENE_LOOP_MS, SceneAction.StaffNote(it)))
            } +
                ODE_NOTES.withIndex().flatMap { (i, note) ->
                    val at = TUNE_AT_MS + i * TUNE_NOTE_MS
                    listOf(
                        cue(at, TUNE_NOTE_MS - POSE_OVERLAP_MS, LightKey(note, strong = true)),
                        cue(at, TUNE_NOTE_MS - POSE_OVERLAP_MS, SceneAction.StaffNote(note)),
                    )
                } +
                cue(STAFF_AT_MS, CAPTION_END_MS - STAFF_AT_MS, Caption("Left holds, right plays")),
            "The left hand holds a low C chord while the right hand plays E, E, F, G, the opening of Ode to Joy.",
        )

    private val sharpsAndFlats =
        CardScene(
            SceneStage(60..64),
            listOf(
                cue(STAFF_AT_MS, ACCIDENTAL_AT_MS - STAFF_AT_MS, LightKey(MIDDLE_C)),
                cue(ACCIDENTAL_AT_MS, ACCIDENTAL_MS, LightKey(C_SHARP, strong = true)),
                cue(ACCIDENTAL_AT_MS, ACCIDENTAL_MS, Caption("C\u266F")),
                cue(
                    ACCIDENTAL_AT_MS + ACCIDENTAL_MS,
                    FLAT_AT_MS - ACCIDENTAL_AT_MS - ACCIDENTAL_MS,
                    LightKey(D_ABOVE_MIDDLE_C),
                ),
                cue(FLAT_AT_MS, CAPTION_END_MS - FLAT_AT_MS - POSE_OVERLAP_MS, LightKey(C_SHARP, strong = true)),
                cue(FLAT_AT_MS, CAPTION_END_MS - FLAT_AT_MS - POSE_OVERLAP_MS, Caption("D\u266D")),
            ),
            "C lights, then the black key just right of it for C sharp; D lights, then the same black key for D flat.",
        )

    private val eighthNotes =
        CardScene(
            SceneStage(60..67),
            beats() +
                List(BEATS * EIGHTHS_PER_BEAT) {
                    cue(FIRST_BEAT_MS + it * EIGHTH_MS, EIGHTH_LIGHT_MS, LightKey(MIDDLE_C))
                } +
                cue(FIRST_BEAT_MS, CAPTION_END_MS - FIRST_BEAT_MS, Caption("1 & 2 &")),
            "A dot pulses on each beat while middle C lights twice per pulse, on the beat and halfway: 1 & 2 &.",
        )

    private val eighthPairs =
        CardScene(
            SceneStage(60..67),
            beats() +
                PAIRS_LIGHTS.map { (eighths, length) ->
                    cue(FIRST_BEAT_MS + eighths * EIGHTH_MS, length, LightKey(MIDDLE_C))
                } +
                cue(FIRST_BEAT_MS, CAPTION_END_MS - FIRST_BEAT_MS, Caption("1 2 3 & 4")),
            "Middle C lights on two clicks, twice within one click, then once more, counted 1 2 3 & 4.",
        )

    private val dottedQuarter =
        CardScene(
            SceneStage(60..67),
            beats() +
                listOf(0, 2 * EIGHTHS_PER_BEAT).flatMap { pairStartEighths ->
                    DOTTED_LIGHTS.map { (eighths, length) ->
                        cue(FIRST_BEAT_MS + (pairStartEighths + eighths) * EIGHTH_MS, length, LightKey(MIDDLE_C))
                    }
                } +
                cue(FIRST_BEAT_MS, CAPTION_END_MS - FIRST_BEAT_MS, Caption("1 (2) &")),
            "Middle C lights for a beat and a half, then for half a beat, and the long-short pair plays again.",
        )

    private val rhythmSong =
        CardScene(
            SceneStage(60..67, hand = SceneHand.RIGHT),
            listOf(cue(0, CARD_SCENE_LOOP_MS, SceneAction.HandPose(curved = true, overNote = MIDDLE_C))) +
                JINGLE_BELLS_CUES +
                cue(SONG_START_MS, CAPTION_END_MS - SONG_START_MS, Caption("Jingle bells")),
            "The right hand lights E, E, E, then E, G, C and D, the Jingle Bells chorus, with its finger numbers.",
        )

    private val rhGPosition =
        CardScene(
            SceneStage(G4..G_POSITION_TOP, hand = SceneHand.RIGHT),
            listOf(cue(0, CARD_SCENE_LOOP_MS, SceneAction.HandPose(curved = true, overNote = G4))) +
                G_POSITION_NOTES.mapIndexed { i, note ->
                    cue(FIRST_FINGER_MS_LEFT + i * RUN_MS, RUN_MS, LightKey(note, finger = i + 1))
                } +
                cue(RUN_START_MS, CAPTION_END_MS - RUN_START_MS, Caption("G position")),
            "The right hand sits curved on the G above middle C and fingers 1 to 5 light G, A, B, C and D in turn.",
        )

    private val lhGPosition =
        CardScene(
            SceneStage(LOW_G..LEFT_G_POSITION_TOP, hand = SceneHand.LEFT),
            listOf(
                cue(0, CARD_SCENE_LOOP_MS, SceneAction.HandPose(curved = true, overNote = LEFT_G_POSITION_TOP)),
            ) +
                LEFT_G_POSITION_NOTES.mapIndexed { i, note ->
                    cue(FIRST_FINGER_MS_LEFT + i * RUN_MS, RUN_MS, LightKey(note, finger = 5 - i))
                } +
                cue(RUN_START_MS, CAPTION_END_MS - RUN_START_MS, Caption("Left hand on G")),
            "The left hand sits curved on the low G and fingers 5 down to 1 light G, A, B, C and D in turn.",
        )

    private val keyOfG =
        CardScene(
            SceneStage(E_ABOVE_MIDDLE_C..G_POSITION_TOP),
            listOf(
                cue(G_KEY_START_MS, G_KEY_NOTE_MS, LightKey(F_ABOVE_MIDDLE_C)),
                cue(F_SHARP_AT_MS, KEY_NOTES_AT_MS - F_SHARP_AT_MS, LightKey(F_SHARP_4, strong = true)),
                cue(F_SHARP_AT_MS, CAPTION_END_MS - F_SHARP_AT_MS, Caption("F\u266F in G")),
            ) +
                G_KEY_NOTES.mapIndexed { i, note ->
                    cue(KEY_NOTES_AT_MS + i * KEY_NOTE_MS, KEY_NOTE_MS, LightKey(note))
                },
            "F lights, then the black key just right of it for F sharp, then the notes of the key of G, F sharp to D.",
        )

    private val gAndD7Chords =
        CardScene(
            SceneStage(41..52),
            listOf(
                chord(SYMBOL_AT_MS, "G", listOf(LOW_G, B2, D3)),
                chord(SYMBOL_AT_MS + SYMBOL_MS, "D7", listOf(F_SHARP_2, C3, D3)),
            ).flatten(),
            "The G chord lights as G, B and D, then the D7 shortcut lights as F sharp, C and D.",
        )

    private val melodyChordsInG =
        CardScene(
            SceneStage(G4..G_POSITION_TOP, hand = SceneHand.RIGHT),
            listOf(cue(0, CARD_SCENE_LOOP_MS, SceneAction.HandPose(curved = true, overNote = G4))) +
                RHODY_START.mapIndexed { i, (note, finger) ->
                    cue(RHODY_START_MS + i * RHODY_NOTE_MS, RHODY_NOTE_MS - RHODY_GAP_MS, LightKey(note, finger))
                } +
                cue(RHODY_START_MS, CAPTION_END_MS - RHODY_START_MS, Caption("Aunt Rhody")),
            "The right hand lights B, B, A, G and G with its finger numbers, the start of Go Tell Aunt Rhody.",
        )

    private val legatoTouch =
        CardScene(
            SceneStage(60..67, hand = SceneHand.RIGHT),
            listOf(
                cue(LEGATO_AT_MS, LEGATO_NOTE_MS + LEGATO_OVERLAP_MS, LightKey(60, finger = 1)),
                cue(LEGATO_AT_MS + LEGATO_NOTE_MS, LEGATO_NOTE_MS + LEGATO_OVERLAP_MS, LightKey(62, finger = 2)),
                cue(LEGATO_AT_MS + 2 * LEGATO_NOTE_MS, LEGATO_NOTE_MS, LightKey(64, finger = 3)),
                cue(LEGATO_AT_MS, CAPTION_END_MS - LEGATO_AT_MS, Caption("Joined")),
            ),
            "C, D and E light one after another, each fading as the next lights, under fingers 1 to 3.",
        )

    private val sustainPedal =
        CardScene(
            SceneStage(LOW_C..G_ABOVE_LOW_C, hand = SceneHand.LEFT),
            LOW_C_CHORD_NOTES.map { cue(PEDAL_AT_MS, PEDAL_STRONG_MS, LightKey(it, strong = true)) } +
                LOW_C_CHORD_NOTES.map { cue(PEDAL_AT_MS + PEDAL_STRONG_MS, PEDAL_SOFT_MS, LightKey(it)) } +
                cue(PEDAL_AT_MS, CAPTION_END_MS - PEDAL_AT_MS, Caption("Pedal holds the sound")),
            "The C chord lights strongly, then glows softly: it keeps sounding while the pedal is down.",
        )

    private val pedalChanges =
        CardScene(
            SceneStage(A_BELOW_LOW_C..G_ABOVE_LOW_C),
            listOf(
                chord(SYMBOL_AT_MS, "C", LOW_C_CHORD_NOTES),
                chord(SYMBOL_AT_MS + SYMBOL_MS, "Change after the chord", F_INVERSION_NOTES),
            ).flatten(),
            "The C chord lights, then the F chord lights after it: the pedal changes just after each chord.",
        )

    private val pedalSong =
        CardScene(
            SceneStage(G_ABOVE_LOW_C..G_ABOVE_MIDDLE_C, hand = SceneHand.RIGHT),
            GRACE_START.mapIndexed { i, note ->
                cue(RHODY_START_MS + i * GRACE_NOTE_MS, GRACE_NOTE_MS - RHODY_GAP_MS, LightKey(note))
            } + cue(RHODY_START_MS, CAPTION_END_MS - RHODY_START_MS, Caption("Amazing Grace")),
            "The right hand lights G, C, E, C, E and D, the start of Amazing Grace.",
        )

    private val legatoSong =
        CardScene(
            SceneStage(G_ABOVE_LOW_C..G_ABOVE_MIDDLE_C, hand = SceneHand.RIGHT),
            EVENING_START.mapIndexed { i, note ->
                cue(RHODY_START_MS + i * GRACE_NOTE_MS, GRACE_NOTE_MS, LightKey(note))
            } + cue(RHODY_START_MS, CAPTION_END_MS - RHODY_START_MS, Caption("Evening song")),
            "The right hand lights E, F, G, F and E, joined with no gap, the start of Evening song.",
        )

    private val thumbUnder =
        CardScene(
            SceneStage(60..69, hand = SceneHand.RIGHT),
            listOf(60 to 1, 62 to 2, 64 to 3, 65 to 1).mapIndexed { i, (note, finger) ->
                cue(SCALE_AT_MS + i * THUMB_NOTE_MS, THUMB_NOTE_MS - SCALE_NOTE_GAP_MS, LightKey(note, finger))
            } + cue(SCALE_AT_MS, CAPTION_END_MS - SCALE_AT_MS, Caption("Thumb under")),
            "C, D and E light with fingers 1, 2 and 3, then F lights with finger 1: the thumb passes under.",
        )

    private val cMajorScale =
        CardScene(
            SceneStage(60..72, hand = null),
            scaleLights(C_SCALE_NOTES) + cue(SCALE_AT_MS, CAPTION_END_MS - SCALE_AT_MS, Caption("C major scale")),
            "The eight white keys from C to C light one after another.",
        )

    private val gMajorScale =
        CardScene(
            SceneStage(67..79, hand = null),
            scaleLights(G_SCALE_NOTES, strongIndex = G_SCALE_NOTES.indexOf(F_SHARP_5)) +
                cue(SCALE_AT_MS, CAPTION_END_MS - SCALE_AT_MS, Caption("F\u266F in G")),
            "G, A, B, C, D, E, F sharp and G light one after another, the F sharp strongly.",
        )

    private val lhCScale =
        CardScene(
            SceneStage(LOW_C..MIDDLE_C, hand = SceneHand.LEFT),
            scaleLights(LEFT_SCALE_NOTES) + cue(SCALE_AT_MS, CAPTION_END_MS - SCALE_AT_MS, Caption("Left hand")),
            "The left hand's C major scale lights from C below middle C up to middle C.",
        )

    private val scaleSong =
        CardScene(
            SceneStage(60..72, hand = SceneHand.RIGHT),
            scaleLights(C_SCALE_NOTES.reversed()) +
                cue(SCALE_AT_MS, CAPTION_END_MS - SCALE_AT_MS, Caption("Joy to the World")),
            "The right hand lights C down to C, the scale that Joy to the World begins with.",
        )

    /** Every card scene by the id of its skill. */
    val all: Map<String, CardScene> =
        mapOf(
            Skills.HAND_SHAPE.id to handShape,
            Skills.MIDDLE_C.id to middleC,
            Skills.BLACK_KEY_GROUPS.id to blackKeyGroups,
            Skills.HIGH_AND_LOW.id to highAndLow,
            Skills.STEADY_BEAT.id to steadyBeat,
            Skills.QUARTER_AND_HALF.id to quarterAndHalf,
            Skills.WHITE_KEY_NAMES.id to whiteKeyNames,
            Skills.RH_C_POSITION.id to rightHandPosition,
            Skills.STEPS_AND_SKIPS.id to stepsAndSkips,
            Skills.FINGER_NUMBER_TUNES.id to fingerNumberTunes,
            Skills.BARS_AND_COUNTING.id to barsAndCounting,
            Skills.STAFF_STEPS.id to staffSteps,
            Skills.TREBLE_CLEF.id to trebleClef,
            Skills.SOFT_AND_LOUD.id to softAndLoud,
            Skills.LH_C_POSITION.id to leftHandPosition,
            Skills.BASS_CLEF_WHOLE_NOTE.id to bassClefWholeNote,
            Skills.GRAND_STAFF_TURNS_RESTS.id to grandStaffTurnsRests,
            Skills.THREE_FOUR_TIME.id to threeFourTime,
            Skills.HANDS_TOGETHER_HELD.id to handsTogetherHeld,
            Skills.C_CHORD.id to cChord,
            Skills.G_AND_F_CHORDS.id to gAndFChords,
            Skills.MELODY_AND_CHORDS.id to melodyAndChords,
            Skills.SHARPS_AND_FLATS.id to sharpsAndFlats,
            Skills.EIGHTH_NOTES.id to eighthNotes,
            Skills.EIGHTH_PAIRS.id to eighthPairs,
            Skills.DOTTED_QUARTER.id to dottedQuarter,
            Skills.RHYTHM_SONG.id to rhythmSong,
            Skills.RH_G_POSITION.id to rhGPosition,
            Skills.LH_G_POSITION.id to lhGPosition,
            Skills.KEY_OF_G.id to keyOfG,
            Skills.G_AND_D7_CHORDS.id to gAndD7Chords,
            Skills.MELODY_CHORDS_IN_G.id to melodyChordsInG,
            Skills.LEGATO_TOUCH.id to legatoTouch,
            Skills.SUSTAIN_PEDAL.id to sustainPedal,
            Skills.PEDAL_CHANGES.id to pedalChanges,
            Skills.PEDAL_SONG.id to pedalSong,
            Skills.LEGATO_SONG.id to legatoSong,
            Skills.THUMB_UNDER.id to thumbUnder,
            Skills.C_MAJOR_SCALE.id to cMajorScale,
            Skills.G_MAJOR_SCALE.id to gMajorScale,
            Skills.LH_C_SCALE.id to lhCScale,
            Skills.SCALE_SONG.id to scaleSong,
            Skills.MIDDLE_C_POSITION.id to middleCPosition,
            Skills.HAND_SHIFT.id to handShift,
            Skills.HIGH_LEDGER_NOTES.id to highLedgerNotes,
            Skills.LOW_LEDGER_NOTES.id to lowLedgerNotes,
            Skills.SHIFT_SONG.id to shiftSong,
            Skills.INVERSIONS.id to inversions,
            Skills.BROKEN_CHORDS.id to brokenChords,
            Skills.WALTZ_BASS.id to waltzBass,
            Skills.WALTZ_SONG.id to waltzSong,
            Skills.PICKUP.id to pickup,
            Skills.SIX_EIGHT.id to sixEight,
            Skills.SIX_EIGHT_SWING.id to sixEightSwing,
            Skills.SIX_EIGHT_SONG.id to sixEightSong,
            Skills.CHORD_SYMBOLS.id to chordSymbols,
            Skills.ALTERNATING_BASS.id to alternatingBass,
            Skills.KEY_OF_F.id to keyOfF,
            Skills.A_MINOR.id to aMinor,
            Skills.LEAD_SHEET_SONG.id to leadSheetSong,
        ) + COURSE_FOUR_SCENES
}

private const val POSITION_NOTE_MS = 300
private const val POSITION_LIGHT_MS = 280
private const val THUMB_AT_MS = 1400
private const val RIGHT_THUMB_AT_MS = 2700
private const val SHIFT_AT_MS = 2000
private const val SHIFT_NOTE_MS = 400
private const val SHIFT_LIGHT_MS = 350
private const val LEDGER_NOTE_MS = 700
private const val BROKEN_NOTE_MS = 450
private const val WALTZ_LIGHT_MS = 500
private const val INVERSION_CHANGE_MS = 1500
private const val INVERSION_SPACING_MS = 1250
private const val DAISY_NOTE_MS = 900
private const val DAISY_LIGHT_MS = 850
private const val G2 = 43

/** The white keys played on either side of the shared middle C. */
private val FLOW_LEFT = listOf(53, 55, 57, 59)
private val FLOW_RIGHT = listOf(62, 64, 65, 67)

/** Notes played after moving to G position. */
private val SHIFT_KEYS = listOf(67, 71, 74)

/** Ledger walks from the outer staff line towards the outer C. */
private val HIGH_LEDGER = listOf(77, 79, 81, 83, 84)
private val LOW_LEDGER = listOf(43, 41, 40, 38, 36)

/** The opening tune of each unit's piece. */
private val TWINKLE_START = listOf(60, 60, 67, 67, 69, 69, 67)
private val DAISY_START = listOf(74, 71, 67, 62)

/** The upper inversions of C and the bass patterns for the harmony scenes. */
private val INVERSION_FIRST = listOf(52, 55, 60)
private val INVERSION_SECOND = listOf(55, 60, 64)
private val BROKEN_C = listOf(48, 55, 52, 55)
private val G_LOW_TRIAD = listOf(43, 47, 50)

private fun courseCaption(text: String): SceneCue = cue(RHODY_START_MS, CAPTION_END_MS - RHODY_START_MS, Caption(text))

private fun noteLights(
    notes: List<Int>,
    start: Int,
    spacing: Int,
    length: Int,
): List<SceneCue> = notes.mapIndexed { i, note -> cue(start + i * spacing, length, LightKey(note)) }

private fun ledgerScene(
    notes: List<Int>,
    staff: SceneStaff,
    caption: String,
    description: String,
): CardScene =
    CardScene(
        SceneStage(notes.min()..notes.max(), staff = staff),
        notes.withIndex().flatMap { (index, note) ->
            val at = RHODY_START_MS + index * LEDGER_NOTE_MS
            listOf(cue(at, WALTZ_BEAT_MS, SceneAction.StaffNote(note)), cue(at, WALTZ_BEAT_MS, LightKey(note)))
        } + courseCaption(caption),
        description,
    )

private val middleCPosition =
    CardScene(
        SceneStage(FLOW_LEFT.first()..FLOW_RIGHT.last()),
        noteLights(FLOW_LEFT, RHODY_START_MS, POSITION_NOTE_MS, POSITION_LIGHT_MS) +
            cue(THUMB_AT_MS, SYMBOL_MS, LightKey(MIDDLE_C, strong = true)) +
            noteLights(FLOW_RIGHT, RIGHT_THUMB_AT_MS, POSITION_NOTE_MS, POSITION_LIGHT_MS) +
            courseCaption("Thumbs share middle C"),
        "The left hand's keys F to B light, then middle C for both thumbs, then the right hand's D to G.",
    )

private val handShift =
    CardScene(
        SceneStage(MIDDLE_C..SHIFT_KEYS.last(), hand = SceneHand.RIGHT),
        listOf(
            cue(0, WALTZ_BAR_MS, SceneAction.HandPose(curved = true, overNote = MIDDLE_C)),
            cue(SHIFT_AT_MS, SHIFT_AT_MS, SceneAction.HandPose(curved = true, overNote = G_ABOVE_MIDDLE_C)),
        ) + noteLights(C_CHORD_NOTES, RHODY_START_MS, SHIFT_NOTE_MS, SHIFT_LIGHT_MS) +
            noteLights(SHIFT_KEYS, SHIFT_AT_MS + RHODY_START_MS, SHIFT_NOTE_MS, SHIFT_LIGHT_MS) +
            courseCaption("Lift on the rest"),
        "The hand plays C, E and G, lifts and lands one position up, then plays G, B and D.",
    )

private val highLedgerNotes =
    ledgerScene(
        HIGH_LEDGER,
        SceneStaff.TREBLE,
        "Ledger lines go up",
        "Notes climb from the top line F through G to A, B and C on ledger lines above the staff.",
    )

private val lowLedgerNotes =
    ledgerScene(
        LOW_LEDGER,
        SceneStaff.BASS,
        "Ledger lines go down",
        "Notes fall from the bottom line G through F to E, D and C on ledger lines below the bass staff.",
    )

private val shiftSong =
    CardScene(
        SceneStage(TWINKLE_START.min()..TWINKLE_START.max(), hand = SceneHand.RIGHT),
        TWINKLE_START.mapIndexed { index, note ->
            val length = if (index == TWINKLE_START.lastIndex) LEDGER_NOTE_MS else BROKEN_NOTE_MS
            cue(RHODY_START_MS + index * WALTZ_LIGHT_MS, length, LightKey(note))
        } + courseCaption("Twinkle, Twinkle"),
        "The right hand lights C, C, G, G, A, A and G, the start of Twinkle, Twinkle.",
    )

private val inversions =
    CardScene(
        SceneStage(LOW_C..E_ABOVE_MIDDLE_C),
        chord(SYMBOL_AT_MS, "C E G", LOW_C_CHORD_NOTES) +
            chord(INVERSION_CHANGE_MS, "E G C", INVERSION_FIRST) +
            chord(INVERSION_CHANGE_MS + INVERSION_SPACING_MS, "G C E", INVERSION_SECOND),
        "The C chord lights three ways in turn: C E G, then E G C, then G C E.",
    )

private val brokenChords =
    CardScene(
        SceneStage(LOW_C..G_ABOVE_LOW_C),
        noteLights(BROKEN_C + BROKEN_C, RHODY_START_MS, BROKEN_NOTE_MS, SHIFT_NOTE_MS) +
            courseCaption("Low, high, middle, high"),
        "The C chord plays one key at a time, low, high, middle, high, twice.",
    )

private val waltzBass =
    CardScene(
        SceneStage(G2..G_ABOVE_LOW_C),
        listOf(LOW_C_CHORD_NOTES, G_LOW_TRIAD).withIndex().flatMap { (bar, chord) ->
            val start = RHODY_START_MS + bar * WALTZ_BAR_MS
            (0 until THREE_BEATS).flatMap { beat ->
                val at = start + beat * WALTZ_BEAT_MS
                val notes = if (beat == 0) chord.take(1) else chord.drop(1)
                notes.map { cue(at, WALTZ_LIGHT_MS, LightKey(it, strong = beat == 0)) } +
                    cue(at, WALTZ_LIGHT_MS, Pulse(accent = beat == 0))
            }
        } + courseCaption("ONE two three"),
        "A low C, then E and G twice, then a low G, then B and D twice. One, two, three.",
    )

private val waltzSong =
    CardScene(
        SceneStage(DAISY_START.min()..DAISY_START.max(), hand = SceneHand.RIGHT),
        noteLights(DAISY_START, RHODY_START_MS, DAISY_NOTE_MS, DAISY_LIGHT_MS) + courseCaption("Daisy Bell"),
        "The right hand lights D, B, G and D, the long notes that open Daisy Bell.",
    )

private const val C5 = 72
private const val A4 = 69
private const val F5 = 77
private const val E2 = 40
private const val A3 = 57
private const val KEY_OF_F_B_FLAT = 70
private const val PICKUP_PULSE_MS = 750
private const val PICKUP_NOTE_AT_MS = 2250
private const val PICKUP_NOTE_MS = 700
private const val PICKUP_LAND_AT_MS = 3000
private const val PICKUP_LAND_MS = 900
private const val SIX_EIGHT_BEATS = 6
private const val SIX_EIGHT_BEAT_MS = 600
private const val SIX_EIGHT_HOLD_MS = 1700
private const val SIX_EIGHT_HALF_BAR_MS = 1800
private const val SIX_EIGHT_LONG_MS = 1100
private const val SIX_EIGHT_SHORT_MS = 500
private const val SILENT_A_AT_MS = 1100
private const val SILENT_A_MS = 300
private const val SILENT_G_AT_MS = 1400
private const val SILENT_G_MS = 550
private const val SILENT_E_AT_MS = 2000
private const val SILENT_E_MS = 1800
private const val BASS_LIGHT_MS = 600
private const val BASS_SPACING_MS = 700
private const val KEY_OF_F_HIGHLIGHT_AT_MS = 2300
private const val KEY_OF_F_HIGHLIGHT_MS = 1500
private const val GREENSLEEVES_SPACING_MS = 800
private const val GREENSLEEVES_LIGHT_MS = 750

/** The opening melody cues of Silent Night as (key, atMs, lengthMs): G, A, G, long E. */
private val SILENT_NIGHT_START =
    listOf(
        Triple(G_ABOVE_MIDDLE_C, RHODY_START_MS, DAISY_NOTE_MS),
        Triple(A4, SILENT_A_AT_MS, SILENT_A_MS),
        Triple(G_ABOVE_MIDDLE_C, SILENT_G_AT_MS, SILENT_G_MS),
        Triple(E_ABOVE_MIDDLE_C, SILENT_E_AT_MS, SILENT_E_MS),
    )

/** Alternating bass pattern C3, G3, C3, G3, C3. */
private val ALTERNATING_NOTES = listOf(LOW_C, G_ABOVE_LOW_C, LOW_C, G_ABOVE_LOW_C, LOW_C)

/** First five notes of F major: F4, G4, A4, Bb4, C5. */
private val F_SCALE_NOTES = listOf(F_ABOVE_MIDDLE_C, G_ABOVE_MIDDLE_C, A4, KEY_OF_F_B_FLAT, C5)

/** Root-position triads for the A minor scene: Am (A2 C3 E3) and E (E2 G#2 B2). */
private val A_MINOR_CHORD = listOf(A_BELOW_LOW_C, LOW_C, E_ABOVE_LOW_C)
private val E_MAJOR_CHORD = listOf(E2, 44, B2)

/** Opening melody of Greensleeves: A4, C5, D5, E5. */
private val GREENSLEEVES_START = listOf(A4, C5, 74, 76)

private val pickup =
    CardScene(
        SceneStage(MIDDLE_C..C5, staff = SceneStaff.TREBLE),
        listOf(
            cue(0, BEAT_CUE_MS, Pulse(accent = true)),
            cue(PICKUP_PULSE_MS, BEAT_CUE_MS, Pulse()),
            cue(2 * PICKUP_PULSE_MS, BEAT_CUE_MS, Pulse()),
            cue(PICKUP_NOTE_AT_MS, PICKUP_NOTE_MS, Pulse()),
            cue(PICKUP_NOTE_AT_MS, PICKUP_NOTE_MS, SceneAction.StaffNote(G_ABOVE_MIDDLE_C)),
            cue(PICKUP_NOTE_AT_MS, PICKUP_NOTE_MS, LightKey(G_ABOVE_MIDDLE_C)),
            cue(PICKUP_LAND_AT_MS, PICKUP_LAND_MS, Pulse(accent = true)),
            cue(PICKUP_LAND_AT_MS, PICKUP_LAND_MS, SceneAction.StaffNote(C5)),
            cue(PICKUP_LAND_AT_MS, PICKUP_LAND_MS, LightKey(C5, strong = true)),
            cue(0, CAPTION_END_MS, Caption("Up-beat into ONE")),
        ),
        "The beat counts in; G plays on the last beat and leads to a strong C on beat one.",
    )

private val sixEight =
    CardScene(
        SceneStage(MIDDLE_C..G_ABOVE_MIDDLE_C, staff = SceneStaff.TREBLE),
        listOf(
            cue(0, SIX_EIGHT_HOLD_MS, LightKey(MIDDLE_C)),
            cue(SIX_EIGHT_HALF_BAR_MS, SIX_EIGHT_HOLD_MS, LightKey(E_ABOVE_MIDDLE_C)),
            cue(0, CAPTION_END_MS, Caption("1 2 3 4 5 6")),
        ) +
            List(SIX_EIGHT_BEATS) { i ->
                cue(i * SIX_EIGHT_BEAT_MS, WALTZ_DOT_MS, Pulse(accent = i % THREE_BEATS == 0))
            },
        "Six beat dots, strong on one and four, while C and then E hold for three each: two big beats.",
    )

private val sixEightSwing =
    CardScene(
        SceneStage(MIDDLE_C..G_ABOVE_MIDDLE_C),
        listOf(
            cue(0, SIX_EIGHT_LONG_MS, LightKey(MIDDLE_C)),
            cue(2 * SIX_EIGHT_BEAT_MS, SIX_EIGHT_SHORT_MS, LightKey(MIDDLE_C)),
            cue(SIX_EIGHT_HALF_BAR_MS, SIX_EIGHT_LONG_MS, LightKey(MIDDLE_C)),
            cue(PICKUP_LAND_AT_MS, SIX_EIGHT_SHORT_MS, LightKey(MIDDLE_C)),
            cue(0, WALTZ_DOT_MS, Pulse(accent = true)),
            cue(SIX_EIGHT_HALF_BAR_MS, WALTZ_DOT_MS, Pulse(accent = true)),
            cue(0, CAPTION_END_MS, Caption("Long-short, long-short")),
        ),
        "Middle C plays long then short, twice: the lilt of six-eight.",
    )

private val sixEightSong =
    CardScene(
        SceneStage(MIDDLE_C..C5, hand = SceneHand.RIGHT),
        SILENT_NIGHT_START.map { (note, at, length) -> cue(at, length, LightKey(note)) } +
            courseCaption("Silent Night"),
        "The right hand lights G, A, G and a long E, the start of Silent Night.",
    )

private val chordSymbols =
    CardScene(
        SceneStage(LOW_G..G_ABOVE_LOW_C),
        chord(SYMBOL_AT_MS, "G", G_LOW_TRIAD) +
            chord(INVERSION_CHANGE_MS, "C", LOW_C_CHORD_NOTES) +
            chord(INVERSION_CHANGE_MS + INVERSION_SPACING_MS, "F", F_INVERSION_NOTES),
        "The letters G, C and F appear, and each chord lights under its letter.",
    )

private val alternatingBass =
    CardScene(
        SceneStage(LOW_G..G_ABOVE_LOW_C),
        ALTERNATING_NOTES.withIndex().flatMap { (i, note) ->
            val at = RHODY_START_MS + i * BASS_SPACING_MS
            listOf(cue(at, BASS_LIGHT_MS, LightKey(note)), cue(at, BASS_LIGHT_MS, Pulse()))
        } + courseCaption("Root, fifth"),
        "The left hand rocks between low C and G on the beat: root, fifth, root, fifth.",
    )

private val keyOfF =
    CardScene(
        SceneStage(F_ABOVE_MIDDLE_C..C5, staff = SceneStaff.TREBLE),
        F_SCALE_NOTES.withIndex().flatMap { (i, note) ->
            val at = RHODY_START_MS + i * BASS_SPACING_MS
            listOf(
                cue(at, BASS_LIGHT_MS, SceneAction.StaffNote(note)),
                cue(at, BASS_LIGHT_MS, LightKey(note, strong = note == KEY_OF_F_B_FLAT)),
            )
        } +
            cue(KEY_OF_F_HIGHLIGHT_AT_MS, KEY_OF_F_HIGHLIGHT_MS, Highlight(setOf(KEY_OF_F_B_FLAT))) +
            courseCaption("Every B is B flat"),
        "F, G, A, B flat and C play up the scale; the black key B flat stands out.",
    )

private val aMinor =
    CardScene(
        SceneStage(E2..A3),
        chord(SYMBOL_AT_MS, "Am", A_MINOR_CHORD) +
            chord(INVERSION_CHANGE_MS, "E", E_MAJOR_CHORD) +
            chord(INVERSION_CHANGE_MS + INVERSION_SPACING_MS, "Am", A_MINOR_CHORD),
        "A minor lights, then E with its G sharp, then A minor again: the minor key's home and pull.",
    )

private val leadSheetSong =
    CardScene(
        SceneStage(A4..F5),
        noteLights(GREENSLEEVES_START, RHODY_START_MS, GREENSLEEVES_SPACING_MS, GREENSLEEVES_LIGHT_MS) +
            courseCaption("Greensleeves"),
        "The right hand lights A, C, D and E, the opening of Greensleeves.",
    )
