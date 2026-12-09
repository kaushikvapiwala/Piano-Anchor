package pianoanchor.engine.content

import pianoanchor.core.model.CurriculumUnit

private const val PICKUP_TEMPO_BPM = 72
private const val SIX_EIGHT_TEMPO_BPM = 72

/** One 6/8 bar of the C chord held (a dotted half). */
private const val C_DH = "[$C_TRIAD]h."

/** One 6/8 bar of the F chord (A C F, first inversion) held. */
private const val F1_DH = "[$F_FIRST_INVERSION]h."

/** One 6/8 bar of the G chord (B D G, first inversion) held. */
private const val G1_DH = "[$G_FIRST_INVERSION]h."

/**
 * Unit 10, "Pickups and 6/8": a tune that starts before beat 1, 6/8's two big beats, the long-short lilt in 6/8,
 * ending with Silent Night in 6/8.
 */
internal val UNIT_10: CurriculumUnit =
    CurriculumUnit(
        id = "unit-10",
        title = "Pickups and 6/8",
        skills =
            listOf(
                Skills.PICKUP.id,
                Skills.SIX_EIGHT.id,
                Skills.SIX_EIGHT_SWING.id,
                Skills.SIX_EIGHT_SONG.id,
            ),
        passages =
            listOf(
                builtinPassage(
                    id = "up-beat-start",
                    title = "Up-beat start",
                    notes = "G4/3q | C5/5h G4/3h | E4/1h. G4/3q | C5/5w",
                    tempoBpm = PICKUP_TEMPO_BPM,
                    skills = setOf(Skills.PICKUP.id),
                    rights = exerciseRights("starting on the beat before beat 1"),
                ),
                builtinPassage(
                    id = "two-big-beats",
                    title = "Two big beats",
                    notes = "C4/1q. E4/3q. | G4/5q. E4/3q. | D4/2q. F4/4q. | E4/3h.",
                    tempoBpm = SIX_EIGHT_TEMPO_BPM,
                    skills = setOf(Skills.SIX_EIGHT.id),
                    rights = exerciseRights("6/8's two dotted-quarter beats"),
                    timeSignature = SIX_EIGHT,
                ),
                builtinPassage(
                    id = "long-short-in-six",
                    title = "Long, short in six",
                    notes = "C4/1q D4/2e E4/3q F4/4e | G4/5q. G4/5q. | F4/4q E4/3e D4/2q E4/3e | C4/1h.",
                    tempoBpm = SIX_EIGHT_TEMPO_BPM,
                    skills = setOf(Skills.SIX_EIGHT_SWING.id),
                    rights = exerciseRights("the quarter-eighth swing of 6/8"),
                    timeSignature = SIX_EIGHT,
                ),
                chordPassage(
                    id = "silent-night",
                    title = "Silent Night",
                    right =
                        "G4/3q. A4/4e G4/3q | E4/1h. | G4/3q. A4/4e G4/3q | E4/1h. | " +
                            "D5/5h D5/5q | B4/3h. | C5/4h C5/4q | G4/1h. | " +
                            "A4/3h A4/3q | C5/5q. B4/4e A4/3q | G4/2q. A4/3e G4/2q | E4/1h. | A4/3h A4/3q | " +
                            "C5/5q. B4/4e A4/3q | G4/2q. A4/3e G4/2q | E4/1h. | D5/3h D5/3q | F5/5q. D5/3e B4/1q | " +
                            "C5/2h. | E5/4h. | C5/5q. G4/3e E4/2q | G4/5q. F4/4e D4/2q | C4/1h. | C4/1h.",
                    left =
                        "$C_DH | $C_DH | $C_DH | $C_DH | $G1_DH | $G1_DH | $C_DH | $C_DH | $F1_DH | $F1_DH | " +
                            "$C_DH | $C_DH | $F1_DH | $F1_DH | $C_DH | $C_DH | $G1_DH | $G1_DH | $C_DH | $C_DH | " +
                            "$C_DH | $G1_DH | $C_DH | $C_DH",
                    tempoBpm = SIX_EIGHT_TEMPO_BPM,
                    skills = setOf(Skills.SIX_EIGHT_SONG.id, Skills.SIX_EIGHT.id),
                    rights =
                        publicDomainRights(
                            origin =
                                "Silent Night (Stille Nacht), music by Franz Xaver Gruber, 1818; " +
                                    "words by Joseph Mohr, 1816",
                            basis =
                                "Composed in 1818; Gruber died in 1863, so it is in the public domain. This " +
                                    "simplified melody and the left-hand chords are our own arrangement.",
                        ),
                    piece = true,
                    timeSignature = SIX_EIGHT,
                ),
            ),
    )
