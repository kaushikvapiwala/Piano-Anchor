package pianoanchor.engine.content

import pianoanchor.core.model.CurriculumUnit

/** Unit 0, "Meet the piano": hand shape, the keyboard's landmarks, a steady beat and note lengths; no staff. */
internal val UNIT_0: CurriculumUnit =
    CurriculumUnit(
        id = "unit-0",
        title = "Meet the piano",
        skills =
            listOf(
                Skills.HAND_SHAPE.id,
                Skills.MIDDLE_C.id,
                Skills.BLACK_KEY_GROUPS.id,
                Skills.HIGH_AND_LOW.id,
                Skills.STEADY_BEAT.id,
                Skills.QUARTER_AND_HALF.id,
                Skills.WHITE_KEY_NAMES.id,
            ),
        passages =
            listOf(
                builtinPassage(
                    id = "five-fingers",
                    title = "Five fingers",
                    notes = "C4/1h D4/2h | E4/3h F4/4h | G4/5w",
                    tempoBpm = 50,
                    skills = setOf(Skills.HAND_SHAPE.id),
                    rights = exerciseRights("fingers 1 to 5 on C to G, one key each, played slowly"),
                ),
                builtinPassage(
                    id = "middle-c-march",
                    title = "Middle C march",
                    notes = "C4/1q C4/1q C4/1q C4/1q | C4/1q C4/1q C4/1h",
                    tempoBpm = 60,
                    skills = setOf(Skills.MIDDLE_C.id),
                    rights = exerciseRights("playing middle C again and again"),
                ),
                builtinPassage(
                    id = "twos-and-threes",
                    title = "Twos and threes",
                    notes = "C#4/2q D#4/3q F#4/2q G#4/3q | A#4/4q C#5/2q D#5/3q F#5/2q | G#5/3q A#5/4q rh",
                    tempoBpm = 50,
                    skills = setOf(Skills.BLACK_KEY_GROUPS.id),
                    rights = exerciseRights("every black key in the groups of two and three over two octaves"),
                ),
                builtinPassage(
                    id = "twos-and-threes-down",
                    title = "Twos and threes, coming down",
                    notes = "A#5/4q G#5/3q F#5/2q D#5/3q | C#5/2q A#4/4q G#4/3q F#4/2q | D#4/3q C#4/2q rh",
                    tempoBpm = 56,
                    skills = setOf(Skills.BLACK_KEY_GROUPS.id),
                    rights = exerciseRights("the black key groups, played from the top down"),
                ),
                builtinPassage(
                    id = "which-c-is-middle",
                    title = "Which C is middle?",
                    notes = "C5/1q C4/1q C3/5q C4/1q | C4/1h C4/1h",
                    tempoBpm = 60,
                    skills = setOf(Skills.BLACK_KEY_GROUPS.id),
                    rights = exerciseRights("picking middle C out from the other Cs"),
                ),
                builtinPassage(
                    id = "all-the-cs",
                    title = "All the Cs",
                    notes = "C3/5w | C4/1w | C5/1w",
                    tempoBpm = 50,
                    skills = setOf(Skills.HIGH_AND_LOW.id),
                    rights = exerciseRights("finding C3, C4 and C5, one whole note each"),
                ),
                builtinPassage(
                    id = "cs-up-and-down",
                    title = "Cs up and down",
                    notes = "C3/5q C4/1q C5/1q C4/1q | C3/5h rh",
                    tempoBpm = 56,
                    skills = setOf(Skills.HIGH_AND_LOW.id),
                    rights = exerciseRights("jumping between the three Cs"),
                ),
                builtinPassage(
                    id = "steady-quarters",
                    title = "Steady quarters",
                    notes = "C4/1q C4/1q G4/5q G4/5q | E4/3q E4/3q C4/1h",
                    tempoBpm = 72,
                    skills = setOf(Skills.STEADY_BEAT.id),
                    rights = exerciseRights("a steady quarter-note beat"),
                ),
                builtinPassage(
                    id = "half-and-quarter",
                    title = "Half and quarter",
                    notes = "C4/1h E4/3h | G4/5q E4/3q C4/1h | D4/2h F4/4h | E4/3q D4/2q C4/1h",
                    tempoBpm = 66,
                    skills = setOf(Skills.QUARTER_AND_HALF.id),
                    rights = exerciseRights("mixing half notes and quarter notes"),
                ),
                builtinPassage(
                    id = "every-f-every-b",
                    title = "Every F, every B",
                    notes = "F3/2q F4/4q F5/4q F4/4q | B3/1q B4/2q B5/2q B4/2q",
                    tempoBpm = 56,
                    skills = setOf(Skills.WHITE_KEY_NAMES.id),
                    rights = exerciseRights("finding every F and then every B across the keyboard"),
                ),
            ),
    )
