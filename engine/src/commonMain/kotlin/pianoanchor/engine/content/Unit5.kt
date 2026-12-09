package pianoanchor.engine.content

import pianoanchor.core.model.CurriculumUnit
import pianoanchor.core.model.KeySignature

/** The G triad (G B D) in the left-hand G position, one whole note. */
internal const val G_POS_G_W = "[G2/5 B2/3 D3/1]w"

/** The D7 shortcut (F sharp, C, D) in the left hand, one whole note. */
internal const val D7_W = "[F#2/5 C3/3 D3/1]w"

/**
 * Unit 5, "G position and the key of G": both hands on G A B C D, the key signature with one sharp, the G and D7
 * chords, ending with Go Tell Aunt Rhody. Every passage of the unit is in the key of G.
 */
internal val UNIT_5: CurriculumUnit =
    CurriculumUnit(
        id = "unit-5",
        title = "G position and the key of G",
        skills =
            listOf(
                Skills.RH_G_POSITION.id,
                Skills.LH_G_POSITION.id,
                Skills.KEY_OF_G.id,
                Skills.G_AND_D7_CHORDS.id,
                Skills.MELODY_CHORDS_IN_G.id,
            ),
        passages =
            listOf(
                builtinPassage(
                    id = "g-position-walk",
                    title = "G position walk",
                    notes = "G4/1q A4/2q B4/3q C5/4q | D5/5h C5/4q B4/3q | A4/2q B4/3q C5/4q A4/2q | G4/1w",
                    tempoBpm = 72,
                    skills = setOf(Skills.RH_G_POSITION.id),
                    rights = exerciseRights("the right-hand G position, up and down the five keys"),
                    keySignature = KeySignature.G,
                ),
                builtinPassage(
                    id = "left-hand-in-g",
                    title = "Left hand in G",
                    notes = "G2/5q A2/4q B2/3q C3/2q | D3/1h C3/2q B2/3q | A2/4q B2/3q A2/4q B2/3q | G2/5w",
                    tempoBpm = 72,
                    skills = setOf(Skills.LH_G_POSITION.id),
                    rights = exerciseRights("the left-hand G position, up and down the five keys"),
                    keySignature = KeySignature.G,
                ),
                builtinPassage(
                    id = "f-sharp-in-g",
                    title = "F sharp in G",
                    notes = "G4/2q A4/3q B4/4q G4/2q | A4/3q G4/2q F#4/1h | G4/2q B4/4q A4/3q F#4/1q | G4/2w",
                    tempoBpm = 72,
                    skills = setOf(Skills.KEY_OF_G.id),
                    rights =
                        exerciseRights(
                            "the F sharp of the key of G, with the hand one key lower (F sharp on finger 1)",
                        ),
                    keySignature = KeySignature.G,
                ),
                chordPassage(
                    id = "g-and-d7",
                    title = "G and D7",
                    right = "B4/3h D5/5h | B4/3w | A4/2h C5/4h | B4/3w",
                    left = "$G_POS_G_W | $G_POS_G_W | $D7_W | $G_POS_G_W",
                    tempoBpm = 66,
                    skills = setOf(Skills.G_AND_D7_CHORDS.id),
                    rights = exerciseRights("the G chord and the D7 shortcut in the left hand under a simple tune"),
                    keySignature = KeySignature.G,
                ),
                chordPassage(
                    id = "go-tell-aunt-rhody",
                    title = "Go Tell Aunt Rhody",
                    right =
                        "B4/3q B4/3q A4/2q G4/1q | G4/1w | A4/2q A4/2q C5/4q B4/3q | A4/2h G4/1h | " +
                            "D5/5q D5/5q C5/4q B4/3q | B4/3w | A4/2q G4/1q A4/2q B4/3q | G4/1w",
                    left =
                        "$G_POS_G_W | $G_POS_G_W | $D7_W | $G_POS_G_W | " +
                            "$G_POS_G_W | $G_POS_G_W | $D7_W | $G_POS_G_W",
                    tempoBpm = 88,
                    skills =
                        setOf(
                            Skills.MELODY_CHORDS_IN_G.id,
                            Skills.G_AND_D7_CHORDS.id,
                            Skills.RH_G_POSITION.id,
                        ),
                    rights =
                        publicDomainRights(
                            origin =
                                "Go Tell Aunt Rhody, an American folk song of the 19th century; the tune goes back " +
                                    "to a melody in Rousseau's opera Le Devin du village, 1752",
                            basis =
                                "A folk song of the 19th century whose tune is older still (Rousseau, 1752), so it " +
                                    "is in the public domain. This simplified melody and the left-hand chords are " +
                                    "our own arrangement.",
                        ),
                    piece = true,
                    chords = "G | G | D7 | G | G | G | D7 | G",
                    keySignature = KeySignature.G,
                ),
            ),
    )
