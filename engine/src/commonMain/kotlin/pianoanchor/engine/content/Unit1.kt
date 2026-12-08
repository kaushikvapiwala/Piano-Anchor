package pianoanchor.engine.content

import pianoanchor.core.model.CurriculumUnit

/** Unit 1, "Five-finger tunes": right-hand C-position tunes, counting in 4/4, then the first staff and dynamics. */
internal val UNIT_1: CurriculumUnit =
    CurriculumUnit(
        id = "unit-1",
        title = "Five-finger tunes",
        skills =
            listOf(
                Skills.RH_C_POSITION.id,
                Skills.STEPS_AND_SKIPS.id,
                Skills.FINGER_NUMBER_TUNES.id,
                Skills.BARS_AND_COUNTING.id,
                Skills.STAFF_STEPS.id,
                Skills.TREBLE_CLEF.id,
                Skills.SOFT_AND_LOUD.id,
            ),
        passages =
            listOf(
                Passages.CDE,
                builtinPassage(
                    id = "five-finger-walk",
                    title = "Five-finger walk",
                    notes = "C4/1q D4/2q E4/3q F4/4q | G4/5q F4/4q E4/3q D4/2q | C4/1w",
                    tempoBpm = 66,
                    skills = setOf(Skills.RH_C_POSITION.id),
                    rights = exerciseRights("walking C to G and back with the right hand"),
                ),
                builtinPassage(
                    id = "step-up-step-down",
                    title = "Step up, step down",
                    notes = "C4/1q D4/2q E4/3q D4/2q | C4/1q D4/2q E4/3q F4/4q | G4/5q F4/4q E4/3q D4/2q | C4/1w",
                    tempoBpm = 66,
                    skills = setOf(Skills.STEPS_AND_SKIPS.id),
                    rights = exerciseRights("moving by step up and down the five fingers"),
                ),
                builtinPassage(
                    id = "skipping-stones",
                    title = "Skipping stones",
                    notes = "C4/1q E4/3q G4/5q E4/3q | C4/1q E4/3q G4/5h | G4/5q E4/3q C4/1q E4/3q | G4/5q E4/3q C4/1h",
                    tempoBpm = 66,
                    skills = setOf(Skills.STEPS_AND_SKIPS.id),
                    rights = exerciseRights("skipping from C to E to G"),
                ),
                builtinPassage(
                    id = "hot-cross-buns",
                    title = "Hot Cross Buns",
                    notes =
                        "E4/3q D4/2q C4/1h | E4/3q D4/2q C4/1h | C4/1q C4/1q C4/1q C4/1q | " +
                            "D4/2q D4/2q D4/2q D4/2q | E4/3q D4/2q C4/1h",
                    tempoBpm = 72,
                    skills =
                        setOf(
                            Skills.FINGER_NUMBER_TUNES.id,
                            Skills.STEPS_AND_SKIPS.id,
                            Skills.QUARTER_AND_HALF.id,
                        ),
                    rights =
                        publicDomainRights(
                            origin = "Hot Cross Buns, traditional English street cry, 18th century or earlier",
                            basis =
                                "Traditional with no known author, in print by the 18th century, so any copyright " +
                                    "has long expired. The notes are our own arrangement in right-hand C position.",
                        ),
                    piece = true,
                    chords = "C | C | C | G | C",
                ),
                builtinPassage(
                    id = "mary-had-a-little-lamb",
                    title = "Mary Had a Little Lamb",
                    notes =
                        "E4/3q D4/2q C4/1q D4/2q | E4/3q E4/3q E4/3h | D4/2q D4/2q D4/2h | E4/3q G4/5q G4/5h | " +
                            "E4/3q D4/2q C4/1q D4/2q | E4/3q E4/3q E4/3q E4/3q | D4/2q D4/2q E4/3q D4/2q | C4/1w",
                    tempoBpm = 80,
                    skills =
                        setOf(
                            Skills.FINGER_NUMBER_TUNES.id,
                            Skills.STEPS_AND_SKIPS.id,
                            Skills.QUARTER_AND_HALF.id,
                        ),
                    rights =
                        publicDomainRights(
                            origin =
                                "Mary Had a Little Lamb: words by Sarah Josepha Hale (1830), tune traditional " +
                                    "American, 19th century",
                            basis =
                                "Hale died in 1879 and the tune is traditional with no known author, so both are " +
                                    "public domain. The notes are our own arrangement in right-hand C position.",
                        ),
                    piece = true,
                    chords = "C | C | G | C | C | C | G C | C",
                ),
                builtinPassage(
                    id = "au-clair-de-la-lune",
                    title = "Au clair de la lune",
                    notes = "C4/1q C4/1q C4/1q D4/2q | E4/3h D4/2h | C4/1q E4/3q D4/2q D4/2q | C4/1w",
                    tempoBpm = 72,
                    skills =
                        setOf(
                            Skills.FINGER_NUMBER_TUNES.id,
                            Skills.STEPS_AND_SKIPS.id,
                            Skills.QUARTER_AND_HALF.id,
                        ),
                    rights =
                        publicDomainRights(
                            origin = "Au clair de la lune, traditional French song, 18th century",
                            basis =
                                "Traditional with no known author, 18th century, so any copyright has long " +
                                    "expired. The notes are our own arrangement in right-hand C position.",
                        ),
                    piece = true,
                    chords = "C | C G | C G | C",
                ),
                builtinPassage(
                    id = "steady-skipping",
                    title = "Steady skipping",
                    notes = "C4/1q E4/3q G4/5q E4/3q | D4/2q F4/4q E4/3q C4/1q | G4/5q E4/3q F4/4q D4/2q | C4/1w",
                    tempoBpm = 88,
                    skills = setOf(Skills.BARS_AND_COUNTING.id),
                    rights = exerciseRights("skips and steps at a brisker, steady pace"),
                ),
                builtinPassage(
                    id = "lightly-row",
                    title = "Lightly Row",
                    notes =
                        "G4/5q E4/3q E4/3h | F4/4q D4/2q D4/2h | C4/1q D4/2q E4/3q F4/4q | G4/5q G4/5q G4/5h | " +
                            "G4/5q E4/3q E4/3h | F4/4q D4/2q D4/2h | C4/1q E4/3q G4/5q G4/5q | C4/1w",
                    tempoBpm = 76,
                    skills =
                        setOf(
                            Skills.BARS_AND_COUNTING.id,
                            Skills.FINGER_NUMBER_TUNES.id,
                            Skills.STEPS_AND_SKIPS.id,
                            Skills.QUARTER_AND_HALF.id,
                        ),
                    rights =
                        publicDomainRights(
                            origin = "Lightly Row, from the traditional German song \"Hänschen klein\", 19th century",
                            basis =
                                "A traditional German children's song with no known composer, 19th century, so any " +
                                    "copyright has long expired. The notes are our own arrangement in right-hand " +
                                    "C position.",
                        ),
                    piece = true,
                    chords = "C | F G | C | G | C | F G | C | C",
                ),
                builtinPassage(
                    id = "staff-steps",
                    title = "Steps on the staff",
                    notes = "C4/1q D4/2q E4/3h | E4/3q D4/2q C4/1h",
                    tempoBpm = 60,
                    skills = setOf(Skills.STAFF_STEPS.id),
                    rights = exerciseRights("reading three-note steps up and down from middle C on the staff"),
                ),
                builtinPassage(
                    id = "ode-to-joy",
                    title = "Ode to Joy",
                    notes =
                    ODE_TO_JOY_TUNE,
                    tempoBpm = 72,
                    skills =
                        setOf(
                            Skills.TREBLE_CLEF.id,
                            Skills.BARS_AND_COUNTING.id,
                            Skills.STEPS_AND_SKIPS.id,
                            Skills.QUARTER_AND_HALF.id,
                        ),
                    rights = odeToJoyRights(),
                    piece = true,
                    chords = "C F | C | C G | C G | C F | C | C G | G C",
                ),
                builtinPassage(
                    id = "soft-then-loud",
                    title = "Soft, then loud",
                    notes = "C4/1q D4/2q E4/3q D4/2q | C4/1h E4/3h | C4/1q D4/2q E4/3q D4/2q | C4/1h E4/3h",
                    tempoBpm = 66,
                    skills = setOf(Skills.SOFT_AND_LOUD.id),
                    rights = exerciseRights("one short phrase played twice, first softly and then loudly"),
                ),
            ),
    )

/** The rights record of the Ode to Joy theme; the arrangement in each passage is ours. */
internal fun odeToJoyRights() =
    publicDomainRights(
        origin = "Ode to Joy theme, Ludwig van Beethoven, Symphony No. 9 (1824)",
        basis =
            "Beethoven died in 1827, nearly 200 years ago, so the work is public domain. The notes are our own " +
                "arrangement in right-hand C position.",
    )

/** The Ode to Joy tune in right-hand C position, the finger on every note. */
internal const val ODE_TO_JOY_TUNE =
    "E4/3q E4/3q F4/4q G4/5q | G4/5q F4/4q E4/3q D4/2q | C4/1q C4/1q D4/2q E4/3q | E4/3q. D4/2e D4/2h | " +
        "E4/3q E4/3q F4/4q G4/5q | G4/5q F4/4q E4/3q D4/2q | C4/1q C4/1q D4/2q E4/3q | D4/2q. C4/1e C4/1h"
