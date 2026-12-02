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
                        "C4q D4q E4q F4q | G4q A4q B4q C5q | D5q E5q F5q G5q | A5q B5q C6q B5q | " +
                            "A5q G5q F5q E5q | D5q C5q B4q A4q | G4q F4q E4q D4q | C4w",
                    tempoBpm = EXERCISE_TEMPO_BPM,
                    skills = setOf(Skills.TWO_OCTAVE_SCALE.id),
                    rights = exerciseRights("the C scale over two octaves"),
                ),
                chordPassage(
                    id = "arpeggio-steps",
                    title = "Arpeggio steps",
                    right = "C4q E4q G4q C5q | E5q G5q C6q G5q | E5q C5q G4q E4q | C4w",
                    left = "[C3 G3]w | [C3 G3]w | [C3 G3]w | [C3 G3]w",
                    tempoBpm = EXERCISE_TEMPO_BPM,
                    skills = setOf(Skills.C_ARPEGGIO.id),
                    rights = exerciseRights("the C arpeggio over two octaves"),
                ),
                chordPassage(
                    id = "g-and-f-shapes",
                    title = "G and F shapes",
                    right = "G4q B4q D5q G5q | D5q B4q G4h | F4q A4q C5q F5q | C5q A4q F4h",
                    left = "[G2 D3]w | [G2 D3]w | [F2 C3]w | [F2 C3]w",
                    tempoBpm = EXERCISE_TEMPO_BPM,
                    skills = setOf(Skills.G_AND_F_ARPEGGIOS.id),
                    rights = exerciseRights("the G and F arpeggio shapes"),
                ),
                chordPassage(
                    id = "rising-chords",
                    title = "Rising Chords",
                    right =
                        "C4e E4e G4e C5e E5e C5e G4e E4e | C4e E4e A4e C5e E5e C5e A4e E4e | " +
                            "C4e F4e A4e C5e F5e C5e A4e F4e | D4e G4e B4e D5e G5e D5e B4e G4e | " +
                            "C4e E4e G4e C5e E5e C5e G4e E4e | C4e F4e A4e C5e F5e C5e A4e F4e | " +
                            "D4e F4e G4e B4e D5e B4e G4e F4e | C4e E4e G4e C5e E5h",
                    left = "C3w | A2w | F2w | G2w | C3w | F2w | G2w | C3w",
                    tempoBpm = PIECE_TEMPO_BPM,
                    skills = setOf(Skills.ARPEGGIO_PIECE.id, Skills.C_ARPEGGIO.id),
                    rights = originalPieceRights("Rising Chords"),
                    piece = true,
                ),
            ),
    )
