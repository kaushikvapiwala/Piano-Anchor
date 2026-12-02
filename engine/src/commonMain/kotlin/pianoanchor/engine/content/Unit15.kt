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

private const val DM_W = "[D3 F3 A3]w"
private const val GM_W = "[G2 Bb2 D3]w"
private const val A_W = "[C#3 E3 A3]w"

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
                    right = "E4q F#4q G4q A4q | B4h G4h | A4q G4q F#4q E4q | D4q F#4q E4h",
                    left = "[E3 G3 B3]w | [E3 G3 B3]w | [A2 C3 E3]w | [E3 G3 B3]w",
                    tempoBpm = READING_TEMPO_BPM,
                    skills = setOf(Skills.NATURAL_MINOR.id),
                    rights = exerciseRights("the notes of E natural minor"),
                    keySignature = E_MINOR,
                ),
                chordPassage(
                    id = "raised-seventh",
                    title = "Raised seventh",
                    right = "E4q G4q B4q D#5q | E5h B4h | C5q B4q A4q D#4q | E4w",
                    left = "[E3 G3 B3]w | [E3 G3 B3]w | [A2 C3 E3]h [B2 D#3 F#3]h | [E3 G3 B3]w",
                    tempoBpm = READING_TEMPO_BPM,
                    skills = setOf(Skills.HARMONIC_MINOR.id),
                    rights = exerciseRights("the raised seventh of E harmonic minor"),
                    keySignature = E_MINOR,
                ),
                chordPassage(
                    id = "d-minor-steps",
                    title = "D minor steps",
                    right = "D4q E4q F4q G4q | A4q Bb4q C#5q D5q | C#5q Bb4q A4q G4q | F4q E4q D4h",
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
                        "D4q E4q F4q G4q | A4h F4h | Bb4q A4q G4q F4q | E4h A4h | " +
                            "D5q C5q Bb4q A4q | G4q Bb4q A4q G4q | F4q E4q D4q C#4q | D4w",
                    left = "$DM_W | $DM_W | $GM_W | $A_W | $DM_W | $GM_W | $A_W | $DM_W",
                    tempoBpm = SONG_TEMPO_BPM,
                    skills = setOf(Skills.MINOR_SONG.id, Skills.D_MINOR.id),
                    rights = originalPieceRights("Lantern Song"),
                    piece = true,
                    keySignature = D_MINOR_KEY,
                ),
            ),
    )
