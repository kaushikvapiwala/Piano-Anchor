package pianoanchor.engine.content

import pianoanchor.core.model.CurriculumUnit

private const val EXERCISE_TEMPO_BPM = 60
private const val PIECE_TEMPO_BPM = 66

/**
 * Unit 13, "Two octaves and arpeggios": the C scale over two octaves, the C arpeggio, the G and F arpeggios, ending
 * with Rising Chords, an original piece of broken chords over a held left hand.
 */
internal val UNIT_13: CurriculumUnit =
    CurriculumUnit(
        id = "unit-13",
        title = "Two octaves and arpeggios",
        skills =
            listOf(
                Skills.TWO_OCTAVE_SCALE.id,
                Skills.C_ARPEGGIO.id,
                Skills.G_AND_F_ARPEGGIOS.id,
                Skills.ARPEGGIO_PIECE.id,
            ),
        passages =
            listOf(
                builtinPassage(
                    id = "two-octaves-up",
                    title = "Two octaves up",
                    notes =
                        "C4/1q D4/2q E4/3q F4/1q | G4/2q A4/3q B4/4q C5/1q | " +
                            "D5/2q E5/3q F5/1q G5/2q | A5/3q B5/4q C6/5q B5/4q | " +
                            "A5/3q G5/2q F5/1q E5/3q | D5/2q C5/1q B4/4q A4/3q | G4/2q F4/1q E4/3q D4/2q | C4/1w",
                    tempoBpm = EXERCISE_TEMPO_BPM,
                    skills = setOf(Skills.TWO_OCTAVE_SCALE.id),
                    rights = exerciseRights("the C scale over two octaves"),
                ),
                chordPassage(
                    id = "arpeggio-steps",
                    title = "Arpeggio steps",
                    right = "C4/1q E4/2q G4/3q C5/1q | E5/2q G5/3q C6/5q G5/3q | E5/2q C5/1q G4/3q E4/2q | C4/1w",
                    left = "[C3/5 G3/1]w | [C3/5 G3/1]w | [C3/5 G3/1]w | [C3/5 G3/1]w",
                    tempoBpm = EXERCISE_TEMPO_BPM,
                    skills = setOf(Skills.C_ARPEGGIO.id),
                    rights = exerciseRights("the C arpeggio over two octaves"),
                ),
                chordPassage(
                    id = "g-and-f-shapes",
                    title = "G and F shapes",
                    right = "G4/1q B4/2q D5/3q G5/5q | D5/3q B4/2q G4/1h | F4/2q A4/3q C5/4q F5/5q | C5/4q A4/3q F4/2h",
                    left = "[G2/5 D3/1]w | [G2/5 D3/1]w | [F2/5 C3/1]w | [F2/5 C3/1]w",
                    tempoBpm = EXERCISE_TEMPO_BPM,
                    skills = setOf(Skills.G_AND_F_ARPEGGIOS.id),
                    rights = exerciseRights("the G and F arpeggio shapes"),
                ),
                chordPassage(
                    id = "rising-chords",
                    title = "Rising Chords",
                    right =
                        "C4/1e E4/2e G4/3e C5/1e E5/2e C5/1e G4/3e E4/2e | " +
                            "C4/1e E4/2e A4/3e C5/1e E5/2e C5/1e A4/3e E4/2e | " +
                            "C4/1e F4/2e A4/3e C5/1e F5/2e C5/1e A4/3e F4/2e | " +
                            "D4/1e G4/2e B4/3e D5/1e G5/2e D5/1e B4/3e G4/2e | " +
                            "C4/1e E4/2e G4/3e C5/1e E5/2e C5/1e G4/3e E4/2e | " +
                            "C4/1e F4/2e A4/3e C5/1e F5/2e C5/1e A4/3e F4/2e | " +
                            "D4/1e F4/2e G4/3e B4/4e D5/5e B4/4e G4/3e F4/2e | " +
                            "C4/1e E4/2e G4/3e C5/1e E5/2h",
                    left = "C3/5w | A2/5w | F2/5w | G2/4w | C3/5w | F2/5w | G2/4w | C3/5w",
                    tempoBpm = PIECE_TEMPO_BPM,
                    skills = setOf(Skills.ARPEGGIO_PIECE.id, Skills.C_ARPEGGIO.id),
                    rights = originalPieceRights("Rising Chords"),
                    piece = true,
                ),
            ),
    )
