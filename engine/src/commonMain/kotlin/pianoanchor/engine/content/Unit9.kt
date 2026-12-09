package pianoanchor.engine.content

import pianoanchor.core.model.CurriculumUnit
import pianoanchor.core.model.KeySignature

private const val CHORD_TEMPO_BPM = 60
private const val WALTZ_TEMPO_BPM = 72
private const val DAISY_TEMPO_BPM = 88

/** One 3/4 bar of waltz bass on G: the root, then the rest of the chord twice. */
private const val G_WALTZ = "G2/5q [B2/3 D3/1]q [B2/3 D3/1]q"

/** One 3/4 bar of waltz bass on C. */
private const val C_WALTZ = "C3/5q [E3/3 G3/1]q [E3/3 G3/1]q"

/** One 3/4 bar of waltz bass on D7 (D, then F sharp and C). */
private const val D7_WALTZ = "D3/4q [C3/5 F#3/1]q [C3/5 F#3/1]q"

/** One 3/4 bar of waltz bass on F (F, then A and C). */
private const val F_WALTZ = "F2/5q [A2/3 C3/1]q [A2/3 C3/1]q"

/**
 * Unit 9, "Broken chords and inversions": the same chord stacked three ways, a chord played one note at a time, the
 * waltz bass in 3/4, ending with Daisy Bell over a waltz bass in G.
 */
internal val UNIT_9: CurriculumUnit =
    CurriculumUnit(
        id = "unit-9",
        title = "Broken chords and inversions",
        skills =
            listOf(
                Skills.INVERSIONS.id,
                Skills.BROKEN_CHORDS.id,
                Skills.WALTZ_BASS.id,
                Skills.WALTZ_SONG.id,
            ),
        passages =
            listOf(
                chordPassage(
                    id = "three-ways-to-stack-c",
                    title = "Three ways to stack C",
                    left =
                        "[C3/5 E3/3 G3/1]h [E3/5 G3/3 C4/1]h | [G3/5 C4/2 E4/1]h [E3/5 G3/3 C4/1]h | " +
                            "[C3/5 E3/3 G3/1]w",
                    tempoBpm = CHORD_TEMPO_BPM,
                    skills = setOf(Skills.INVERSIONS.id),
                    rights = exerciseRights("the C chord in root position, first and second inversion"),
                ),
                chordPassage(
                    id = "broken-c-f-and-g",
                    title = "Broken C, F and G",
                    left =
                        "C3/5q G3/1q E3/3q G3/1q | A2/5q F3/1q C3/3q F3/1q | B2/5q G3/1q D3/3q G3/1q | " +
                            "C3/5q G3/1q E3/3q G3/1q | C3/5w",
                    tempoBpm = CHORD_TEMPO_BPM,
                    skills = setOf(Skills.BROKEN_CHORDS.id),
                    rights = exerciseRights("broken chords: low, high, middle, high"),
                ),
                chordPassage(
                    id = "waltz-in-the-bass",
                    title = "Waltz in the bass",
                    right = "E4/3h. | F4/4h. | D4/2h. | C4/1h.",
                    left = "$C_WALTZ | $F_WALTZ | $G_WALTZ | $C_WALTZ",
                    tempoBpm = WALTZ_TEMPO_BPM,
                    skills = setOf(Skills.WALTZ_BASS.id),
                    rights = exerciseRights("the waltz bass: the root on beat 1, the chord on beats 2 and 3"),
                    timeSignature = THREE_FOUR,
                ),
                chordPassage(
                    id = "daisy-bell",
                    title = "Daisy Bell",
                    right =
                        "D5/5h. | B4/3h. | G4/1h. | D4/1h. | E4/2q F#4/3q G4/4q | E4/2h G4/4q | D4/1h. | D4/1h. | " +
                            "A4/2h. | D5/5h. | B4/3h. | G4/1h. | E4/1q F#4/2q G4/3q | A4/4h B4/5q | A4/4h. | " +
                            "A4/4h. | D5/5q B4/3q G4/1q | A4/2h D4/1q | G4/4h. | G4/4h.",
                    left =
                        "$G_WALTZ | $G_WALTZ | $G_WALTZ | $G_WALTZ | $C_WALTZ | $C_WALTZ | $G_WALTZ | $G_WALTZ | " +
                            "$D7_WALTZ | $D7_WALTZ | $G_WALTZ | $G_WALTZ | $C_WALTZ | $D7_WALTZ | $D7_WALTZ | " +
                            "$D7_WALTZ | $G_WALTZ | $D7_WALTZ | $G_WALTZ | $G_WALTZ",
                    tempoBpm = DAISY_TEMPO_BPM,
                    skills = setOf(Skills.WALTZ_SONG.id, Skills.WALTZ_BASS.id),
                    rights =
                        publicDomainRights(
                            origin = "Daisy Bell (Bicycle Built for Two), words and music by Harry Dacre, 1892",
                            basis =
                                "Published in 1892; Harry Dacre died in 1922, so it is in the public domain. This " +
                                    "simplified melody (the first two phrases and a closing phrase of our own) and " +
                                    "the waltz bass are our own arrangement.",
                        ),
                    piece = true,
                    timeSignature = THREE_FOUR,
                    keySignature = KeySignature.G,
                ),
            ),
    )
