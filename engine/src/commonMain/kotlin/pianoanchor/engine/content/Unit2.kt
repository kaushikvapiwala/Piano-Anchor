package pianoanchor.engine.content

import pianoanchor.core.model.CurriculumUnit
import pianoanchor.core.model.MidiNote
import pianoanchor.core.model.Passage
import pianoanchor.core.model.Rights
import pianoanchor.core.model.ScoreNote
import pianoanchor.core.model.Step

/** Unit 2, "Left hand, then both hands": left-hand C position, whole notes, turns, 3/4, a held bass. */
internal val UNIT_2: CurriculumUnit =
    CurriculumUnit(
        id = "unit-2",
        title = "Left hand, then both hands",
        skills =
            listOf(
                Skills.LH_C_POSITION.id,
                Skills.BASS_CLEF_WHOLE_NOTE.id,
                Skills.GRAND_STAFF_TURNS_RESTS.id,
                Skills.THREE_FOUR_TIME.id,
                Skills.HANDS_TOGETHER_HELD.id,
            ),
        passages =
            listOf(
                builtinPassage(
                    id = "left-hand-walk",
                    title = "Left hand walk",
                    notes = "C3/5q D3/4q E3/3q F3/2q | G3/1q F3/2q E3/3q D3/4q | C3/5w",
                    tempoBpm = 66,
                    skills = setOf(Skills.LH_C_POSITION.id),
                    rights = exerciseRights("walking C to G and back with the left hand"),
                ),
                builtinPassage(
                    id = "left-hand-steps",
                    title = "Left hand steps",
                    notes = "C3/5q D3/4q E3/3q D3/4q | E3/3q F3/2q G3/1q F3/2q | E3/3q D3/4q C3/5h",
                    tempoBpm = 66,
                    skills = setOf(Skills.LH_C_POSITION.id),
                    rights = exerciseRights("left-hand steps up and down"),
                ),
                builtinPassage(
                    id = "long-notes",
                    title = "Long notes",
                    notes = "C4/1w | E4/3h D4/2h | C4/1w | G4/5h F4/4h | E4/3w",
                    tempoBpm = 60,
                    skills = setOf(Skills.BASS_CLEF_WHOLE_NOTE.id),
                    rights = exerciseRights("whole notes and half notes in the right hand"),
                ),
                builtinPassage(
                    id = "low-whole-notes",
                    title = "Low whole notes",
                    notes = "C3/5w | G3/1w | E3/3w | C3/5w",
                    tempoBpm = 60,
                    skills = setOf(Skills.BASS_CLEF_WHOLE_NOTE.id),
                    rights = exerciseRights("whole notes in the left hand"),
                ),
                builtinPassage(
                    id = "turn-taking",
                    title = "Turn-taking",
                    notes =
                        "C4/1q D4/2q E4/3q F4/4q | G3/1q F3/2q E3/3q D3/4q | " +
                            "E4/3q F4/4q G4/5q F4/4q | E3/3q D3/4q C3/5h",
                    tempoBpm = 66,
                    skills = setOf(Skills.GRAND_STAFF_TURNS_RESTS.id),
                    rights = exerciseRights("the right hand and the left hand taking turns"),
                ),
                builtinPassage(
                    id = "echo",
                    title = "Echo",
                    notes = "C4/1h E4/3h | C3/5h E3/3h | G4/5h E4/3h | G3/1h C3/5h",
                    tempoBpm = 60,
                    skills = setOf(Skills.GRAND_STAFF_TURNS_RESTS.id),
                    rights = exerciseRights("the left hand answering the right, an octave lower"),
                ),
                builtinPassage(
                    id = "rest-steps",
                    title = "Rest steps",
                    notes = "C4/1q E4/3q rq G4/5q | E4/3q rq C4/1h",
                    tempoBpm = 66,
                    skills = setOf(Skills.GRAND_STAFF_TURNS_RESTS.id),
                    rights = exerciseRights("counting the beat through a rest"),
                ),
                chordPassage(
                    id = "quiet-turns",
                    title = "Quiet turns",
                    right = "C4/1q D4/2q E4/3q rq | rw | E4/3q rq G4/5q rq | rw",
                    left = "rw | G3/1q rq E3/3q rq | rw | C3/5q D3/4q C3/5h",
                    tempoBpm = 72,
                    skills = setOf(Skills.GRAND_STAFF_TURNS_RESTS.id),
                    rights = exerciseRights("taking turns between the two hands with rests"),
                ),
                builtinPassage(
                    id = "waltz-in-c",
                    title = "Waltz in C",
                    notes =
                        "C4/1q E4/3q G4/5q | G4/5q E4/3q C4/1q | D4/2q F4/4q E4/3q | D4/2h. | " +
                            "C4/1q E4/3q G4/5q | E4/3q C4/1q E4/3q | D4/2q E4/3q D4/2q | C4/1h.",
                    tempoBpm = 72,
                    skills = setOf(Skills.THREE_FOUR_TIME.id),
                    rights = exerciseRights("counting three beats to the bar"),
                    timeSignature = THREE_FOUR,
                ),
                builtinPassage(
                    id = "three-beat-steps",
                    title = "Three-beat steps",
                    notes = "C4/1q D4/2q E4/3q | E4/3h. | F4/4q E4/3q D4/2q | C4/1h.",
                    tempoBpm = 66,
                    skills = setOf(Skills.THREE_FOUR_TIME.id),
                    rights = exerciseRights("steps and a dotted half note in 3/4"),
                    timeSignature = THREE_FOUR,
                ),
                chordPassage(
                    id = "steady-left",
                    title = "Steady left",
                    left =
                        "C3/2q C3/2q C3/2q C3/2q | C3/2q C3/2q C3/2q C3/2q | " +
                            "G2/5q G2/5q G2/5q G2/5q | C3/2q C3/2q C3/2h",
                    right = "rh E4/3q E4/3q | G4/5h. rq | rq D4/2q D4/2q rq | E4/3w",
                    tempoBpm = 60,
                    skills = setOf(Skills.HANDS_TOGETHER_HELD.id),
                    rights = exerciseRights("an even left-hand pulse under a changing right-hand rhythm"),
                ),
                chordPassage(
                    id = "steady-left-song",
                    title = "Steady Left",
                    left =
                        ("C3/2q C3/2q C3/2q C3/2q | G2/5q G2/5q G2/5q G2/5q | ").repeat(3) +
                            "C3/2q C3/2q C3/2q C3/2q | G2/5q G2/5q G2/5q G2/5q",
                    right =
                        "C4/1q E4/3q G4/5h | rq F4/4q D4/2h | E4/3h G4/5q E4/3q | D4/2q rq G4/5h | " +
                            "E4/3q G4/5q E4/3h | D4/2h rq F4/4q | E4/3q D4/2q C4/1h | G4/5h D4/2q C4/1q",
                    tempoBpm = 66,
                    skills = setOf(Skills.HANDS_TOGETHER_HELD.id),
                    rights = exerciseRights("a tune over an alternating low-C and low-G pulse"),
                ),
                heldBassPassage(
                    id = "held-bass",
                    title = "Hold and play",
                    tune = "C4/1q E4/3q G4/5q E4/3q | D4/2q F4/4q G4/5q F4/4q | E4/3q D4/2q C4/1q D4/2q | C4/1w",
                    bass = listOf(C3, G3, G3, C3),
                    tempoBpm = 60,
                    rights = exerciseRights("a left-hand whole note held under a right-hand line"),
                ),
                heldBassPassage(
                    id = "ode-to-joy-held-bass",
                    title = "Ode to Joy with a held bass",
                    tune =
                    ODE_TO_JOY_TUNE,
                    bass = listOf(C3, G3, C3, G3, C3, G3, C3, C3),
                    tempoBpm = 66,
                    rights = odeToJoyRights(),
                    piece = true,
                ),
            ),
    )

private const val C3 = 48
private const val G3 = 55

private const val LH_PINKY = 5
private const val LH_THUMB = 1

/**
 * The left-hand finger of a held bass note: the pinky on C3, the thumb on G3, the ends of the C position.
 * Throws for any other note, so a new held-bass passage can't fall back to a wrong finger. The map is local
 * because a top-level one would still be null while `UNIT_2`, above it in this file, is built.
 */
private fun bassFinger(pitch: Int): Int = mapOf(C3 to LH_PINKY, G3 to LH_THUMB).getValue(pitch)

/**
 * A 4/4 right-hand [tune] over a left-hand whole note per bar ([bass], MIDI pitches). Each whole note joins the step
 * at the start of its bar as a chord with the right-hand note; later steps stay right hand only.
 */
private fun heldBassPassage(
    id: String,
    title: String,
    tune: String,
    bass: List<Int>,
    tempoBpm: Int,
    rights: Rights,
    piece: Boolean = false,
): Passage {
    val skills = setOf(Skills.HANDS_TOGETHER_HELD.id, Skills.BASS_CLEF_WHOLE_NOTE.id)
    val tuneOnly = builtinPassage(id, title, tune, tempoBpm, skills, rights, piece = piece)
    val barTicks = tuneOnly.timeSignature.barTicks
    val steps =
        tuneOnly.steps.map { step ->
            val bar = step.onsetTicks / barTicks
            if (step.onsetTicks % barTicks == 0) {
                Step(
                    step.onsetTicks,
                    step.notes + ScoreNote(MidiNote(bass[bar]), barTicks, finger = bassFinger(bass[bar])),
                )
            } else {
                step
            }
        }
    return tuneOnly.copy(steps = steps)
}
