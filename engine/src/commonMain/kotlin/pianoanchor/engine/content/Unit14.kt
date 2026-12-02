package pianoanchor.engine.content

import pianoanchor.core.model.CurriculumUnit
import pianoanchor.core.model.KeySignature

private const val READING_TEMPO_BPM = 66
private const val SCALE_TEMPO_BPM = 60
private const val SONG_TEMPO_BPM = 72

private const val D_SHARPS = 2
private const val B_FLAT_FLATS = -2

/** A held D chord (D F# A) below middle C. */
private const val D_W = "[D3 F#3 A3]w"

/** A held A7 chord (C# G A) below middle C, without its root. */
private const val A7_W = "[C#3 G3 A3]w"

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
                    notes = "A4q F#4q D4q F#4q | A4h D5h | C#5q B4q A4q G4q | F#4q E4q D4h",
                    tempoBpm = READING_TEMPO_BPM,
                    skills = setOf(Skills.KEY_OF_D.id),
                    rights = exerciseRights("reading F sharp and C sharp in the key of D"),
                    keySignature = KeySignature(D_SHARPS),
                ),
                chordPassage(
                    id = "d-scale-chords",
                    title = "D scale with chords",
                    right = "D4q E4q F#4q G4q | A4q B4q C#5q D5q | C#5q B4q A4q G4q | F#4q E4q D4h",
                    left = "$D_W | [B2 D3 G3]w | $A7_W | $D_W",
                    tempoBpm = SCALE_TEMPO_BPM,
                    skills = setOf(Skills.D_SCALE_AND_CHORDS.id),
                    rights = exerciseRights("the D scale over D, G and A7"),
                    keySignature = KeySignature(D_SHARPS),
                ),
                builtinPassage(
                    id = "two-flats",
                    title = "Two flats",
                    notes = "Bb4q F4q D4q F4q | Bb4h D5h | Eb5q D5q C5q Bb4q | A4q C5q Bb4h",
                    tempoBpm = READING_TEMPO_BPM,
                    skills = setOf(Skills.KEY_OF_B_FLAT.id),
                    rights = exerciseRights("reading B flat and E flat in the key of B-flat"),
                    keySignature = KeySignature(B_FLAT_FLATS),
                ),
                chordPassage(
                    id = "b-flat-scale-chords",
                    title = "B-flat scale with chords",
                    right = "Bb4q C5q D5q Eb5q | F5q G5q A5q Bb5q | A5q G5q F5q Eb5q | D5q C5q Bb4h",
                    left = "[Bb2 D3 F3]w | [Bb2 Eb3 G3]w | [A2 C3 F3]w | [Bb2 D3 F3]w",
                    tempoBpm = SCALE_TEMPO_BPM,
                    skills = setOf(Skills.B_FLAT_SCALE_AND_CHORDS.id),
                    rights = exerciseRights("the B-flat scale over B-flat, E-flat and F"),
                    keySignature = KeySignature(B_FLAT_FLATS),
                ),
                chordPassage(
                    id = "oh-susanna",
                    title = "Oh! Susanna",
                    right =
                        "D4e E4e | F#4q A4q A4q. B4e | A4q F#4q D4q. E4e | F#4q F#4q E4q D4q | " +
                            "E4h. D4e E4e | F#4q A4q A4q. B4e | A4q F#4q D4q. E4e | F#4q F#4q E4q E4q | D4w",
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
