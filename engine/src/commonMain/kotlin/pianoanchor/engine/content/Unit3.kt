package pianoanchor.engine.content

import pianoanchor.core.model.CurriculumUnit
import pianoanchor.core.model.KeySignature
import pianoanchor.core.model.Passage
import pianoanchor.core.model.PedalSpan
import pianoanchor.core.model.Rights
import pianoanchor.core.model.Step
import pianoanchor.core.model.TimeSignature

/**
 * Unit 3, "Chords and songs", the course's goal: left-hand triads in C position under a right-hand melody that stays
 * in C4-G4. Each left-hand chord shares a step with the right-hand note it starts with, so wait mode asks for them
 * together.
 */
internal val UNIT_3: CurriculumUnit =
    CurriculumUnit(
        id = "unit-3",
        title = "Chords and songs",
        skills =
            listOf(
                Skills.C_CHORD.id,
                Skills.G_AND_F_CHORDS.id,
                Skills.MELODY_AND_CHORDS.id,
                Skills.SHARPS_AND_FLATS.id,
            ),
        passages =
            listOf(
                chordPassage(
                    id = "c-chord-hold",
                    title = "C chord, held then on the beat",
                    left = "$C_W_LH | $C_Q_LH $C_Q_LH $C_Q_LH $C_Q_LH",
                    tempoBpm = 60,
                    skills = setOf(Skills.C_CHORD.id),
                    rights = exerciseRights("a left-hand C triad held for a bar, then played on each beat"),
                ),
                chordPassage(
                    id = "three-chords",
                    title = "Three chords",
                    left = "$C_W_LH | $F_W_LH | $G_W_LH | $C_W_LH",
                    tempoBpm = 60,
                    skills = setOf(Skills.G_AND_F_CHORDS.id),
                    rights = exerciseRights("the C, F and G triads in the left hand, one whole note each"),
                ),
                chordPassage(
                    id = "change-on-the-beat",
                    title = "Change on the beat",
                    left = "$C_H_LH $G_H_LH | $C_H_LH $F_H_LH | $C_H_LH $G_H_LH | $C_W_LH",
                    tempoBpm = 66,
                    skills = setOf(Skills.G_AND_F_CHORDS.id),
                    rights = exerciseRights("changing between C, G and F in half notes"),
                ),
                chordPassage(
                    id = "change-and-sing",
                    title = "Change and Sing",
                    right =
                        "C4/1q E4/3q G4/5h | F4/4q E4/3q C4/1h | D4/2q G4/5q E4/3h | C4/1q E4/3q F4/4h | " +
                            "G4/5h E4/3h | D4/2h C4/1h | E4/3q G4/5q F4/4q D4/2q | C4/1w",
                    left =
                        "$C_W_LH | $F_H_LH $C_H_LH | $G_H_LH $C_H_LH | $C_H_LH $F_H_LH | " +
                            "$C_H_LH $G_H_LH | $G_H_LH $C_H_LH | $C_H_LH $G_H_LH | $C_W_LH",
                    tempoBpm = 66,
                    skills = setOf(Skills.G_AND_F_CHORDS.id),
                    rights = exerciseRights("a C-position melody over changes on beats one and three"),
                    chords = "C | F C | G C | C F | C G | G C | C G | C",
                ),
                chordPassage(
                    id = "hold-and-sing",
                    title = "Hold and sing",
                    right = "C4/1q D4/2q E4/3q D4/2q | E4/3q F4/4q G4/5h | G4/5q F4/4q E4/3q D4/2q | C4/1w",
                    left = "$C_W_LH | $F_W_LH | $G_W_LH | $C_W_LH",
                    tempoBpm = 60,
                    skills = setOf(Skills.MELODY_AND_CHORDS.id),
                    rights = exerciseRights("a five-note tune over whole-note chords"),
                ),
                chordPassage(
                    id = "lightly-row-with-chords",
                    title = "Lightly Row with chords",
                    right =
                        "G4/5q E4/3q E4/3h | F4/4q D4/2q D4/2h | C4/1q D4/2q E4/3q F4/4q | G4/5q G4/5q G4/5h | " +
                            "G4/5q E4/3q E4/3h | F4/4q D4/2q D4/2h | C4/1q E4/3q G4/5q G4/5q | C4/1w",
                    left = "$C_W_LH | $G_W_LH | $C_W_LH | $C_W_LH | $C_W_LH | $G_W_LH | $C_H_LH $G_H_LH | $C_W_LH",
                    tempoBpm = 72,
                    skills = setOf(Skills.MELODY_AND_CHORDS.id, Skills.G_AND_F_CHORDS.id),
                    rights =
                        publicDomainRights(
                            origin = "Lightly Row, from the traditional German song \"Hänschen klein\", 19th century",
                            basis =
                                "A traditional German children's song with no known composer, 19th century, so any " +
                                    "copyright has long expired. The melody and the left-hand chords are our own " +
                                    "arrangement.",
                        ),
                    piece = true,
                    chords = "C | G | C | C | C | G | C G | C",
                ),
                chordPassage(
                    id = "ode-to-joy-with-chords",
                    title = "Ode to Joy with chords",
                    right =
                        ODE_TO_JOY_TUNE + " | C4/1w",
                    left =
                        "$C_W_LH | $G1_W_LH | $C_W_LH | $C_H_LH $G1_H_LH | $C_W_LH | " +
                            "$G1_W_LH | $C_W_LH | $G1_H_LH $C_H_LH | $C_W_LH",
                    tempoBpm = 66,
                    skills = setOf(Skills.MELODY_AND_CHORDS.id, Skills.G_AND_F_CHORDS.id),
                    rights = odeToJoyRights(),
                    piece = true,
                    chords = "C | G | C | C G | C | G | C | G C | C",
                ),
                chordPassage(
                    id = "sharp-phrase",
                    title = "Sharp phrase",
                    right = "C4/1q C#4/2q D4/1q E4/2q | F#4/3q G4/4q F#4/3q E4/2q | D4/1q C#4/2q C4/1h",
                    left = "$C_W_LH | $C_W_LH | $C_W_LH",
                    tempoBpm = 66,
                    skills = setOf(Skills.SHARPS_AND_FLATS.id),
                    rights = exerciseRights("a five-finger phrase with C sharp and F sharp"),
                ),
            ),
    )

/**
 * Left-hand triads of Unit 3 with fingers, 5-3-1 from the lowest note up. Units 4+ still use the unfingered `C_W` and
 * the rest until their fingering lands.
 */
private const val C_TRIAD_LH = "C3/5 E3/3 G3/1"
private const val F_TRIAD_LH = "F2/5 A2/3 C3/1"
private const val G_TRIAD_LH = "G2/5 B2/3 D3/1"
private const val G1_TRIAD_LH = "B2/5 D3/3 G3/1"
private const val C_W_LH = "[$C_TRIAD_LH]w"
private const val F_W_LH = "[$F_TRIAD_LH]w"
private const val G_W_LH = "[$G_TRIAD_LH]w"
private const val G1_W_LH = "[$G1_TRIAD_LH]w"
private const val C_Q_LH = "[$C_TRIAD_LH]q"
private const val C_H_LH = "[$C_TRIAD_LH]h"
private const val F_H_LH = "[$F_TRIAD_LH]h"
private const val G_H_LH = "[$G_TRIAD_LH]h"
private const val G1_H_LH = "[$G1_TRIAD_LH]h"

internal const val C_TRIAD = "C3 E3 G3"
internal const val F_TRIAD = "F2 A2 C3"
internal const val F_FIRST_INVERSION = "A2 C3 F3"
internal const val G_TRIAD = "G2 B2 D3"
internal const val G_FIRST_INVERSION = "B2 D3 G3"
internal const val A_MINOR_TRIAD = "A2 C3 E3"

internal const val C_W = "[$C_TRIAD]w"
internal const val F_W = "[$F_TRIAD]w"
internal const val G_W = "[$G_TRIAD]w"
internal const val G1_W = "[$G_FIRST_INVERSION]w"
internal const val AM_W = "[$A_MINOR_TRIAD]w"
internal const val C_H = "[$C_TRIAD]h"
internal const val F_H = "[$F_TRIAD]h"
internal const val F1_H = "[$F_FIRST_INVERSION]h"
internal const val G1_H = "[$G_FIRST_INVERSION]h"
internal const val AM_H = "[$A_MINOR_TRIAD]h"

/**
 * A passage (4/4 unless [timeSignature] says otherwise) with left-hand chords ([left], note text) and, when given, a
 * right-hand melody ([right], note text of the same length). Steps that start together merge, so a chord and the
 * melody note it starts with are one step; each note keeps its own length, so a chord can be held while the melody
 * moves.
 */
internal fun chordPassage(
    id: String,
    title: String,
    left: String,
    tempoBpm: Int,
    skills: Set<String>,
    rights: Rights,
    right: String? = null,
    piece: Boolean = false,
    keySignature: KeySignature = KeySignature.C,
    chords: String = "",
    timeSignature: TimeSignature = FOUR_FOUR,
    pedal: List<PedalSpan> = emptyList(),
): Passage {
    val handChords =
        builtinPassage(
            id,
            title,
            left,
            tempoBpm,
            skills,
            rights,
            piece = piece,
            timeSignature = timeSignature,
            keySignature = keySignature,
            chords = chords,
            pedal = pedal,
        )
    require(handChords.slurs.isEmpty()) { "passage $id: the left-hand text must not contain slurs" }
    val melody = right?.let { NoteText.parseWithPickup(it, timeSignature) }
    if (melody != null) {
        require(melody.pickupTicks == handChords.pickupTicks) {
            "passage $id has different pickup lengths: " +
                "left ${handChords.pickupTicks}, right ${melody.pickupTicks} ticks"
        }
    }
    val steps =
        (handChords.steps + melody?.steps.orEmpty())
            .groupBy { it.onsetTicks }
            .entries
            .sortedBy { it.key }
            .map { (onset, same) -> Step(onset, same.flatMapTo(LinkedHashSet()) { it.notes }) }
    return handChords.copy(steps = steps, slurs = melody?.slurs.orEmpty())
}
