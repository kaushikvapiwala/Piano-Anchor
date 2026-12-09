package pianoanchor.engine.content

import pianoanchor.core.model.CurriculumUnit

private const val TWINKLE_TEMPO_BPM = 84
private const val WALK_TEMPO_BPM = 72
private const val LEDGER_TEMPO_BPM = 66

/**
 * Unit 8, "Moving the hand": both thumbs on middle C, a shift to a new position on a rest, the notes above the treble
 * staff and below the bass staff, ending with Twinkle, Twinkle, which stretches past the C position. Opens course 3.
 */
internal val UNIT_8: CurriculumUnit =
    CurriculumUnit(
        id = "unit-8",
        title = "Moving the hand",
        skills =
            listOf(
                Skills.MIDDLE_C_POSITION.id,
                Skills.HAND_SHIFT.id,
                Skills.HIGH_LEDGER_NOTES.id,
                Skills.LOW_LEDGER_NOTES.id,
                Skills.SHIFT_SONG.id,
            ),
        passages =
            listOf(
                chordPassage(
                    id = "thumbs-on-middle-c",
                    title = "Thumbs on middle C",
                    right = "rw | rw | C4/1q D4/2q E4/3q F4/4q | G4/5w",
                    left = "F3/5q G3/4q A3/3q B3/2q | C4/1w | rw | rw",
                    tempoBpm = WALK_TEMPO_BPM,
                    skills = setOf(Skills.MIDDLE_C_POSITION.id),
                    rights = exerciseRights("middle C position: both thumbs on middle C, the left hand from F"),
                ),
                builtinPassage(
                    id = "step-up-a-position",
                    title = "Step up a position",
                    notes =
                        "C4/1q D4/2q E4/3q F4/4q | G4/5h rh | G4/1q A4/2q B4/3q C5/4q | D5/5h rh | " +
                            "D5/5q C5/4q B4/3q A4/2q | G4/1w",
                    tempoBpm = WALK_TEMPO_BPM,
                    skills = setOf(Skills.HAND_SHIFT.id),
                    rights = exerciseRights("moving the right hand from C position to G position on a rest"),
                ),
                builtinPassage(
                    id = "above-the-staff",
                    title = "Above the staff",
                    notes = "E5/1q F5/2q G5/1q A5/2q | B5/3q C6/4q B5/3h | A5/2q G5/1q A5/2q B5/3q | C6/4w",
                    tempoBpm = LEDGER_TEMPO_BPM,
                    skills = setOf(Skills.HIGH_LEDGER_NOTES.id),
                    rights = exerciseRights("reading A5, B5 and C6 on ledger lines above the treble staff"),
                ),
                chordPassage(
                    id = "below-the-staff",
                    left = "A2/1q G2/2q F2/3q E2/4q | D2/5q E2/4q F2/3q G2/2q | E2/3q D2/4q C2/5h | C2/5w",
                    title = "Below the staff",
                    tempoBpm = LEDGER_TEMPO_BPM,
                    skills = setOf(Skills.LOW_LEDGER_NOTES.id),
                    rights = exerciseRights("reading E2, D2 and C2 on ledger lines below the bass staff"),
                ),
                chordPassage(
                    id = "twinkle-twinkle",
                    title = "Twinkle, Twinkle, Little Star",
                    right =
                        "C4/1q C4/1q G4/5q G4/5q | A4/2q A4/2q G4/1h | F4/4q F4/4q E4/3q E4/3q | D4/2q D4/2q C4/1h | " +
                            "G5/5q G5/5q F5/4q F5/4q | E5/3q E5/3q D5/2h | G5/5q G5/5q F5/4q F5/4q | " +
                            "E5/3q E5/3q D5/2h | " +
                            "C4/1q C4/1q G4/5q G4/5q | A4/2q A4/2q G4/1h | F4/4q F4/4q E4/3q E4/3q | D4/2q D4/2q C4/1h",
                    left =
                        "$C_W | $F1_H $C_H | $F1_H $C_H | $G1_H $C_H | $C_H $F1_H | $C_H $G1_H | $C_H $F1_H | " +
                            "$C_H $G1_H | $C_W | $F1_H $C_H | $F1_H $C_H | $G1_H $C_H",
                    tempoBpm = TWINKLE_TEMPO_BPM,
                    skills = setOf(Skills.SHIFT_SONG.id, Skills.HAND_SHIFT.id),
                    rights =
                        publicDomainRights(
                            origin =
                                "Twinkle, Twinkle, Little Star, sung to the French melody \"Ah ! vous dirai-je, " +
                                    "maman\", printed in 1761; the words are Jane Taylor's poem of 1806",
                            basis =
                                "A melody printed in 1761 with words from 1806, so it is in the public domain. This " +
                                    "simplified melody and the left-hand chords are our own arrangement.",
                        ),
                    piece = true,
                ),
            ),
    )
