package pianoanchor.engine.content

import pianoanchor.core.model.CurriculumUnit
import pianoanchor.core.model.KeyMode
import pianoanchor.core.model.KeySignature

private const val READING_TEMPO_BPM = 66
private const val SCALE_TEMPO_BPM = 60
private const val SONG_TEMPO_BPM = 72

/** E minor: one sharp (F). */
private val E_MINOR = KeySignature(1, KeyMode.MINOR)

/** D minor: one flat (B). */
private val D_MINOR_KEY = KeySignature(-1, KeyMode.MINOR)

private const val DM_W = "[D3/5 F3/3 A3/1]w"
private const val GM_W = "[G2/5 Bb2/3 D3/1]w"
private const val A_W = "[C#3/5 E3/3 A3/1]w"

/**
 * Unit 15, "Minor keys": natural minor in E minor, the raised seventh of harmonic minor, D minor, ending with
 * Lantern Song, an original piece in D minor. The left hand stays below middle C.
 */
internal val UNIT_15: CurriculumUnit =
    CurriculumUnit(
        id = "unit-15",
        title = "Minor keys",
        skills =
            listOf(
                Skills.NATURAL_MINOR.id,
                Skills.HARMONIC_MINOR.id,
                Skills.D_MINOR.id,
                Skills.MINOR_SONG.id,
            ),
        passages =
            listOf(
                chordPassage(
                    id = "e-minor-walk",
                    title = "E minor walk",
                    right = "E4/1q F#4/2q G4/3q A4/4q | B4/5h G4/3h | A4/5q G4/4q F#4/3q E4/2q | D4/1q F#4/3q E4/2h",
                    left = "[E3/5 G3/3 B3/1]w | [E3/5 G3/3 B3/1]w | [A2/5 C3/3 E3/1]w | [E3/5 G3/3 B3/1]w",
                    tempoBpm = READING_TEMPO_BPM,
                    skills = setOf(Skills.NATURAL_MINOR.id),
                    rights = exerciseRights("the notes of E natural minor"),
                    keySignature = E_MINOR,
                ),
                chordPassage(
                    id = "raised-seventh",
                    title = "Raised seventh",
                    right = "E4/1q G4/2q B4/3q D#5/4q | E5/5h B4/2h | C5/3q B4/2q A4/1q D#4/1q | E4/2w",
                    left =
                        "[E3/5 G3/3 B3/1]w | [E3/5 G3/3 B3/1]w | " +
                            "[A2/5 C3/3 E3/1]h [B2/5 D#3/3 F#3/1]h | [E3/5 G3/3 B3/1]w",
                    tempoBpm = READING_TEMPO_BPM,
                    skills = setOf(Skills.HARMONIC_MINOR.id),
                    rights = exerciseRights("the raised seventh of E harmonic minor"),
                    keySignature = E_MINOR,
                ),
                chordPassage(
                    id = "d-minor-steps",
                    title = "D minor steps",
                    right =
                        "D4/1q E4/2q F4/3q G4/1q | A4/2q Bb4/3q C#5/4q D5/5q | " +
                            "C#5/4q Bb4/3q A4/2q G4/1q | F4/3q E4/2q D4/1h",
                    left = "$DM_W | $GM_W | $A_W | $DM_W",
                    tempoBpm = SCALE_TEMPO_BPM,
                    skills = setOf(Skills.D_MINOR.id),
                    rights = exerciseRights("the D harmonic minor scale over its chords"),
                    keySignature = D_MINOR_KEY,
                ),
                chordPassage(
                    id = "lantern-song",
                    title = "Lantern Song",
                    right =
                        "D4/1q E4/2q F4/3q G4/4q | A4/5h F4/2h | Bb4/5q A4/4q G4/3q F4/2q | E4/1h A4/5h | " +
                            "D5/5q C5/4q Bb4/3q A4/2q | G4/1q Bb4/3q A4/2q G4/1q | E4/2q F4/3q E4/2q C#4/1q | D4/2w",
                    left = "$DM_W | $DM_W | $GM_W | $A_W | $DM_W | $GM_W | $A_W | $DM_W",
                    tempoBpm = SONG_TEMPO_BPM,
                    skills = setOf(Skills.MINOR_SONG.id, Skills.D_MINOR.id),
                    rights = originalPieceRights("Lantern Song"),
                    piece = true,
                    keySignature = D_MINOR_KEY,
                ),
            ),
    )
