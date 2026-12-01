package pianoanchor.engine.content

import pianoanchor.core.model.CurriculumUnit

private const val PICKUP_TEMPO_BPM = 72
private const val SIX_EIGHT_TEMPO_BPM = 72

/** One 6/8 bar of the C chord held (a dotted half). */
private const val C_DH = "[C3 E3 G3]h."

/** One 6/8 bar of the F chord (A C F, first inversion) held. */
private const val F1_DH = "[A2 C3 F3]h."

/** One 6/8 bar of the G chord (B D G, first inversion) held. */
private const val G1_DH = "[B2 D3 G3]h."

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
                    notes = "G4q | C5h G4h | E4h. G4q | C5w",
                    tempoBpm = PICKUP_TEMPO_BPM,
                    skills = setOf(Skills.PICKUP.id),
                    rights = exerciseRights("starting on the beat before beat 1"),
                ),
                builtinPassage(
                    id = "two-big-beats",
                    title = "Two big beats",
                    notes = "C4q. E4q. | G4q. E4q. | D4q. F4q. | E4h.",
                    tempoBpm = SIX_EIGHT_TEMPO_BPM,
                    skills = setOf(Skills.SIX_EIGHT.id),
                    rights = exerciseRights("6/8's two dotted-quarter beats"),
                    timeSignature = SIX_EIGHT,
                ),
                builtinPassage(
                    id = "long-short-in-six",
                    title = "Long, short in six",
                    notes = "C4q D4e E4q F4e | G4q. G4q. | F4q E4e D4q E4e | C4h.",
                    tempoBpm = SIX_EIGHT_TEMPO_BPM,
                    skills = setOf(Skills.SIX_EIGHT_SWING.id),
                    rights = exerciseRights("the quarter-eighth swing of 6/8"),
                    timeSignature = SIX_EIGHT,
                ),
                chordPassage(
                    id = "silent-night",
                    title = "Silent Night",
                    right =
                        "G4q. A4e G4q | E4h. | G4q. A4e G4q | E4h. | D5h D5q | B4h. | C5h C5q | G4h. | " +
                            "A4h A4q | C5q. B4e A4q | G4q. A4e G4q | E4h. | A4h A4q | C5q. B4e A4q | " +
                            "G4q. A4e G4q | E4h. | D5h D5q | F5q. D5e B4q | C5h. | E5h. | C5q. G4e E4q | " +
                            "G4q. F4e D4q | C4h. | C4h.",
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
