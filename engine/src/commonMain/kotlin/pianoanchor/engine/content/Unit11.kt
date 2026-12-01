package pianoanchor.engine.content

import pianoanchor.core.model.CurriculumUnit
import pianoanchor.core.model.KeySignature

private const val LEAD_SHEET_TEMPO_BPM = 66
private const val BASS_TEMPO_BPM = 72
private const val KEY_OF_F_TEMPO_BPM = 72
private const val A_MINOR_TEMPO_BPM = 66
private const val GREENSLEEVES_TEMPO_BPM = 76

/**
 * Unit 11, "Lead sheets": reading chord symbols, the alternating bass, the key of F, A minor, ending with
 * Greensleeves played from a lead sheet with a free left hand.
 */
internal val UNIT_11: CurriculumUnit =
    CurriculumUnit(
        id = "unit-11",
        title = "Lead sheets",
        skills =
            listOf(
                Skills.CHORD_SYMBOLS.id,
                Skills.ALTERNATING_BASS.id,
                Skills.KEY_OF_F.id,
                Skills.A_MINOR.id,
                Skills.LEAD_SHEET_SONG.id,
            ),
        passages =
            listOf(
                builtinPassage(
                    id = "chords-by-name",
                    title = "Chords by name",
                    notes = "E4h G4h | F4h A4h | D4h G4h | E4w",
                    tempoBpm = LEAD_SHEET_TEMPO_BPM,
                    skills = setOf(Skills.CHORD_SYMBOLS.id),
                    rights = exerciseRights("playing the chord a symbol names"),
                    chords = "C | F | G | C",
                    freeLeftHand = true,
                ),
                chordPassage(
                    id = "root-and-fifth",
                    title = "Root and fifth",
                    right = "E4w | F4w | D4w | C4w",
                    left = "C3q G3q C3q G3q | F2q C3q F2q C3q | G2q D3q G2q D3q | C3w",
                    tempoBpm = BASS_TEMPO_BPM,
                    skills = setOf(Skills.ALTERNATING_BASS.id),
                    rights = exerciseRights("the alternating bass: root, fifth, root, fifth"),
                ),
                builtinPassage(
                    id = "f-and-its-b-flat",
                    title = "F and its B flat",
                    notes = "F4q G4q A4q Bb4q | C5h A4h | Bb4q A4q G4q F4q | F4w",
                    tempoBpm = KEY_OF_F_TEMPO_BPM,
                    skills = setOf(Skills.KEY_OF_F.id),
                    rights = exerciseRights("the key of F and its B flat"),
                    keySignature = KeySignature.F,
                ),
                chordPassage(
                    id = "a-minor-walk",
                    title = "A minor walk",
                    right = "A4q B4q C5q D5q | E5h C5h | B4q A4q G#4q B4q | A4w",
                    left = "[A2 C3 E3]w | [A2 C3 E3]w | [E2 G#2 B2]w | [A2 C3 E3]w",
                    tempoBpm = A_MINOR_TEMPO_BPM,
                    skills = setOf(Skills.A_MINOR.id),
                    rights = exerciseRights("A minor and the E chord's G sharp"),
                ),
                builtinPassage(
                    id = "greensleeves",
                    title = "Greensleeves",
                    notes =
                        "A4q | C5h D5q | E5q. F5e E5q | D5h B4q | G4q. A4e B4q | C5h A4q | " +
                            "A4q. G#4e A4q | B4h G#4q | E4h A4q | C5h D5q | E5q. F5e E5q | D5h B4q | " +
                            "G4q. A4e B4q | C5q. B4e A4q | G#4q. F#4e G#4q | A4h. | A4h.",
                    tempoBpm = GREENSLEEVES_TEMPO_BPM,
                    skills = setOf(Skills.LEAD_SHEET_SONG.id, Skills.CHORD_SYMBOLS.id),
                    rights =
                        publicDomainRights(
                            origin = "Greensleeves, an English ballad tune of the late 16th century",
                            basis =
                                "A tune from the 16th century, so it is in the public domain. This simplified " +
                                    "melody and the chord line are our own arrangement.",
                        ),
                    timeSignature = THREE_FOUR,
                    piece = true,
                    chords = "Am | Am | G | G | F | E | E | Am | Am | Am | G | G | F | E | Am | Am",
                    freeLeftHand = true,
                ),
            ),
    )
