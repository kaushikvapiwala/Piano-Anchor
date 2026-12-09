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
                    notes = "E4/2h G4/4h | F4/3h A4/5h | D4/1h G4/4h | E4/2w",
                    tempoBpm = LEAD_SHEET_TEMPO_BPM,
                    skills = setOf(Skills.CHORD_SYMBOLS.id),
                    rights = exerciseRights("playing the chord a symbol names"),
                    chords = "C | F | G | C",
                    freeLeftHand = true,
                ),
                chordPassage(
                    id = "root-and-fifth",
                    title = "Root and fifth",
                    right = "E4/3w | F4/4w | D4/2w | C4/1w",
                    left = "C3/5q G3/1q C3/5q G3/1q | F2/5q C3/1q F2/5q C3/1q | G2/5q D3/1q G2/5q D3/1q | C3/5w",
                    tempoBpm = BASS_TEMPO_BPM,
                    skills = setOf(Skills.ALTERNATING_BASS.id),
                    rights = exerciseRights("the alternating bass: root, fifth, root, fifth"),
                ),
                builtinPassage(
                    id = "f-and-its-b-flat",
                    title = "F and its B flat",
                    notes = "F4/1q G4/2q A4/3q Bb4/4q | C5/5h A4/3h | Bb4/4q A4/3q G4/2q F4/1q | F4/1w",
                    tempoBpm = KEY_OF_F_TEMPO_BPM,
                    skills = setOf(Skills.KEY_OF_F.id),
                    rights = exerciseRights("the key of F and its B flat"),
                    keySignature = KeySignature.F,
                ),
                chordPassage(
                    id = "a-minor-walk",
                    title = "A minor walk",
                    right = "A4/1q B4/2q C5/3q D5/4q | E5/5h C5/4h | B4/3q A4/2q G#4/1q B4/3q | A4/2w",
                    left = "[A2/5 C3/3 E3/1]w | [A2/5 C3/3 E3/1]w | [E2/5 G#2/3 B2/1]w | [A2/5 C3/3 E3/1]w",
                    tempoBpm = A_MINOR_TEMPO_BPM,
                    skills = setOf(Skills.A_MINOR.id),
                    rights = exerciseRights("A minor and the E chord's G sharp"),
                ),
                builtinPassage(
                    id = "greensleeves",
                    title = "Greensleeves",
                    notes =
                        "A4/1q | C5/2h D5/3q | E5/4q. F5/5e E5/4q | D5/3h B4/2q | G4/1q. A4/2e B4/3q | C5/4h A4/2q | " +
                            "A4/2q. G#4/1e A4/2q | B4/3h G#4/2q | E4/1h A4/1q | C5/2h D5/3q | E5/4q. F5/5e E5/4q | " +
                            "D5/3h B4/2q | G4/1q. A4/2e B4/3q | C5/5q. B4/4e A4/3q | G#4/2q. F#4/1e G#4/2q | " +
                            "A4/3h. | A4/3h.",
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
