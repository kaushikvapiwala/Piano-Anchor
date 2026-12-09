package pianoanchor.engine.content

import pianoanchor.core.model.CurriculumUnit

/**
 * Unit 4, "Eighth notes and the dotted quarter": the first notes shorter than a beat, in the right-hand C position
 * (Unit 3's left-hand chords under the two-handed passages), ending with the Jingle Bells chorus.
 */
internal val UNIT_4: CurriculumUnit =
    CurriculumUnit(
        id = "unit-4",
        title = "Eighth notes and the dotted quarter",
        skills =
            listOf(
                Skills.EIGHTH_NOTES.id,
                Skills.EIGHTH_PAIRS.id,
                Skills.DOTTED_QUARTER.id,
                Skills.RHYTHM_SONG.id,
            ),
        passages =
            listOf(
                builtinPassage(
                    id = "running-steps",
                    title = "Running steps",
                    notes =
                        "C4/1q D4/2q E4/3e F4/4e G4/5q | G4/5e F4/4e E4/3q D4/2h | " +
                            "E4/3q F4/4q G4/5e F4/4e E4/3q | D4/2e E4/3e D4/2q C4/1h",
                    tempoBpm = 72,
                    skills = setOf(Skills.EIGHTH_NOTES.id),
                    rights = exerciseRights("steps in quarters and pairs of eighths"),
                ),
                chordPassage(
                    id = "skipping-eighths",
                    title = "Skipping eighths",
                    right =
                        "E4/3q G4/5q E4/3e D4/2e C4/1q | D4/2e E4/3e F4/4e D4/2e E4/3h | " +
                            "G4/5q E4/3q F4/4e E4/3e D4/2q | E4/3e D4/2e C4/1q C4/1h",
                    left = "$C_W | $G1_W | $C_W | $G1_H $C_H",
                    tempoBpm = 72,
                    skills = setOf(Skills.EIGHTH_PAIRS.id),
                    rights = exerciseRights("beamed eighth pairs mixed with quarters, over left-hand chords"),
                ),
                builtinPassage(
                    id = "long-short",
                    title = "Long, short",
                    notes = "C4/1q. D4/2e E4/3h | E4/3q. F4/4e G4/5h | G4/5q. F4/4e E4/3q D4/2q | E4/3q. D4/2e C4/1h",
                    tempoBpm = 66,
                    skills = setOf(Skills.DOTTED_QUARTER.id),
                    rights = exerciseRights("a dotted quarter followed by an eighth"),
                ),
                chordPassage(
                    id = "jingle-bells",
                    title = "Jingle Bells",
                    right =
                        "E4/3q E4/3q E4/3h | E4/3q E4/3q E4/3h | E4/3q G4/5q C4/1q. D4/2e | E4/3w | " +
                            "F4/4q F4/4q F4/4q. F4/4e | F4/4q E4/3q E4/3e E4/3e E4/3q | " +
                            "E4/3q D4/2q D4/2q E4/3q | D4/2h G4/5h | " +
                            "E4/3q E4/3q E4/3h | E4/3q E4/3q E4/3h | E4/3q G4/5q C4/1q. D4/2e | E4/3w | " +
                            "F4/4q F4/4q F4/4q. F4/4e | F4/4q E4/3q E4/3e E4/3e E4/3q | " +
                            "G4/5q G4/5q F4/4q D4/2q | C4/1w",
                    left =
                        "$C_W | $C_W | $C_W | $C_W | $F_W | $C_W | $G1_W | $G1_W | " +
                            "$C_W | $C_W | $C_W | $C_W | $F_W | $C_W | $G1_W | $C_W",
                    tempoBpm = 80,
                    skills = setOf(Skills.RHYTHM_SONG.id, Skills.EIGHTH_NOTES.id, Skills.DOTTED_QUARTER.id),
                    rights =
                        publicDomainRights(
                            origin = "Jingle Bells, by James Lord Pierpont, published 1857",
                            basis =
                                "Written by James Lord Pierpont and published in 1857, so its copyright has long " +
                                    "expired. Only the chorus is used; the left-hand chords are our own arrangement.",
                        ),
                    piece = true,
                    chords = "C | C | C | C | F | C | G | G | C | C | C | C | F | C | G | C",
                ),
            ),
    )
