package pianoanchor.engine.content

import pianoanchor.core.model.CurriculumUnit
import pianoanchor.core.model.KeySignature

private const val CHORD_TEMPO_BPM = 60
private const val WALTZ_TEMPO_BPM = 72
private const val DAISY_TEMPO_BPM = 88

/** One 3/4 bar of waltz bass on G: the root, then the rest of the chord twice. */
private const val G_WALTZ = "G2q [B2 D3]q [B2 D3]q"

/** One 3/4 bar of waltz bass on C. */
private const val C_WALTZ = "C3q [E3 G3]q [E3 G3]q"

/** One 3/4 bar of waltz bass on D7 (D, then F sharp and C). */
private const val D7_WALTZ = "D3q [C3 F#3]q [C3 F#3]q"

/** One 3/4 bar of waltz bass on F (F, then A and C). */
private const val F_WALTZ = "F2q [A2 C3]q [A2 C3]q"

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
                    left = "[C3 E3 G3]h [E3 G3 C4]h | [G3 C4 E4]h [E3 G3 C4]h | [C3 E3 G3]w",
                    tempoBpm = CHORD_TEMPO_BPM,
                    skills = setOf(Skills.INVERSIONS.id),
                    rights = exerciseRights("the C chord in root position, first and second inversion"),
                ),
                chordPassage(
                    id = "broken-c-f-and-g",
                    title = "Broken C, F and G",
                    left = "C3q G3q E3q G3q | A2q F3q C3q F3q | B2q G3q D3q G3q | C3q G3q E3q G3q | C3w",
                    tempoBpm = CHORD_TEMPO_BPM,
                    skills = setOf(Skills.BROKEN_CHORDS.id),
                    rights = exerciseRights("broken chords: low, high, middle, high"),
                ),
                chordPassage(
                    id = "waltz-in-the-bass",
                    title = "Waltz in the bass",
                    right = "E4h. | F4h. | D4h. | C4h.",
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
                        "D5h. | B4h. | G4h. | D4h. | E4q F#4q G4q | E4h G4q | D4h. | D4h. | A4h. | D5h. | B4h. | " +
                            "G4h. | E4q F#4q G4q | A4h B4q | A4h. | A4h. | D5q B4q G4q | A4h D4q | G4h. | G4h.",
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
