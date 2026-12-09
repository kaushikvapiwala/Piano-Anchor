package pianoanchor.engine.content

import pianoanchor.core.model.CurriculumUnit
import pianoanchor.core.model.KeySignature

private const val READING_TEMPO_BPM = 66
private const val SCALE_TEMPO_BPM = 60
private const val SONG_TEMPO_BPM = 72

private const val D_SHARPS = 2
private const val B_FLAT_FLATS = -2

/** A held D chord (D F# A) below middle C. */
private const val D_W = "[D3/5 F#3/3 A3/1]w"

/** A held A7 chord (C# G A) below middle C, without its root. */
private const val A7_W = "[C#3/5 G3/2 A3/1]w"

/**
 * Unit 14, "Keys of D and B-flat": the key of D, its scale and chords, the key of B-flat, its scale and chords,
 * ending with Oh! Susanna in D. The left hand stays below middle C.
 */
internal val UNIT_14: CurriculumUnit =
    CurriculumUnit(
        id = "unit-14",
        title = "Keys of D and B-flat",
        skills =
            listOf(
                Skills.KEY_OF_D.id,
                Skills.D_SCALE_AND_CHORDS.id,
                Skills.KEY_OF_B_FLAT.id,
                Skills.B_FLAT_SCALE_AND_CHORDS.id,
                Skills.D_SONG.id,
            ),
        passages =
            listOf(
                builtinPassage(
                    id = "two-sharps",
                    title = "Two sharps",
                    notes = "A4/5q F#4/3q D4/1q F#4/3q | A4/2h D5/5h | C#5/4q B4/3q A4/2q G4/1q | F#4/3q E4/2q D4/1h",
                    tempoBpm = READING_TEMPO_BPM,
                    skills = setOf(Skills.KEY_OF_D.id),
                    rights = exerciseRights("reading F sharp and C sharp in the key of D"),
                    keySignature = KeySignature(D_SHARPS),
                ),
                chordPassage(
                    id = "d-scale-chords",
                    title = "D scale with chords",
                    right =
                        "D4/1q E4/2q F#4/3q G4/1q | A4/2q B4/3q C#5/4q D5/5q | " +
                            "C#5/4q B4/3q A4/2q G4/1q | F#4/3q E4/2q D4/1h",
                    left = "$D_W | [B2/5 D3/3 G3/1]w | $A7_W | $D_W",
                    tempoBpm = SCALE_TEMPO_BPM,
                    skills = setOf(Skills.D_SCALE_AND_CHORDS.id),
                    rights = exerciseRights("the D scale over D, G and A7"),
                    keySignature = KeySignature(D_SHARPS),
                ),
                builtinPassage(
                    id = "two-flats",
                    title = "Two flats",
                    notes = "Bb4/5q F4/2q D4/1q F4/2q | Bb4/2h D5/4h | Eb5/5q D5/4q C5/3q Bb4/2q | A4/1q C5/3q Bb4/2h",
                    tempoBpm = READING_TEMPO_BPM,
                    skills = setOf(Skills.KEY_OF_B_FLAT.id),
                    rights = exerciseRights("reading B flat and E flat in the key of B-flat"),
                    keySignature = KeySignature(B_FLAT_FLATS),
                ),
                chordPassage(
                    id = "b-flat-scale-chords",
                    title = "B-flat scale with chords",
                    right =
                        "Bb4/4q C5/1q D5/2q Eb5/3q | F5/1q G5/2q A5/3q Bb5/4q | " +
                            "A5/3q G5/2q F5/1q Eb5/4q | D5/3q C5/2q Bb4/1h",
                    left = "[Bb2/5 D3/3 F3/1]w | [Bb2/5 Eb3/2 G3/1]w | [A2/5 C3/3 F3/1]w | [Bb2/5 D3/3 F3/1]w",
                    tempoBpm = SCALE_TEMPO_BPM,
                    skills = setOf(Skills.B_FLAT_SCALE_AND_CHORDS.id),
                    rights = exerciseRights("the B-flat scale over B-flat, E-flat and F"),
                    keySignature = KeySignature(B_FLAT_FLATS),
                ),
                chordPassage(
                    id = "oh-susanna",
                    title = "Oh! Susanna",
                    right =
                        "D4/1e E4/2e | F#4/3q A4/4q A4/4q. B4/5e | A4/4q F#4/3q D4/1q. E4/2e | " +
                            "F#4/3q F#4/3q E4/2q D4/1q | E4/2h. D4/1e E4/2e | F#4/3q A4/4q A4/4q. B4/5e | " +
                            "A4/4q F#4/3q D4/1q. E4/2e | F#4/3q F#4/3q E4/2q E4/2q | D4/1w",
                    left = "rq | $D_W | $D_W | $D_W | $A7_W | $D_W | $D_W | $A7_W | $D_W",
                    tempoBpm = SONG_TEMPO_BPM,
                    skills = setOf(Skills.D_SONG.id, Skills.D_SCALE_AND_CHORDS.id),
                    rights =
                        publicDomainRights(
                            origin = "Oh! Susanna, words and music by Stephen Foster, 1848",
                            basis =
                                "Published in 1848; Foster died in 1864, so it is in the public domain. This " +
                                    "simplified verse melody and the left-hand chords are our own arrangement.",
                        ),
                    piece = true,
                    keySignature = KeySignature(D_SHARPS),
                ),
            ),
    )
