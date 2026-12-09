package pianoanchor.engine.content

import pianoanchor.core.model.CurriculumUnit
import pianoanchor.core.model.KeySignature

private const val SCALE_TEMPO_BPM = 60
private const val JOY_TEMPO_BPM = 66

/** The right hand of the one-octave C scale up and down, shared by the two C-scale passages. */
private const val C_SCALE_RIGHT =
    "C4/1q D4/2q E4/3q F4/1q | G4/2q A4/3q B4/4q C5/5q | B4/4q A4/3q G4/2q F4/1q | E4/3q D4/2q C4/1h"

/**
 * Unit 12, "Scales hands together": the C scale in contrary then parallel motion, the G scale with both hands, and
 * Joy to the World with the left hand doubling the tune's scale. The left hand stays two octaves below the right in
 * parallel motion, so it never rises above middle C (the staff split).
 */
internal val UNIT_12: CurriculumUnit =
    CurriculumUnit(
        id = "unit-12",
        title = "Scales hands together",
        skills =
            listOf(
                Skills.CONTRARY_MOTION.id,
                Skills.PARALLEL_MOTION.id,
                Skills.G_SCALE_HANDS_TOGETHER.id,
                Skills.BOTH_HANDS_SONG.id,
            ),
        passages =
            listOf(
                chordPassage(
                    id = "mirror-scale",
                    title = "Mirror scale",
                    right = C_SCALE_RIGHT,
                    left =
                        "C3/1q B2/2q A2/3q G2/1q | F2/2q E2/3q D2/4q C2/5q | " +
                            "D2/4q E2/3q F2/2q G2/1q | A2/3q B2/2q C3/1h",
                    tempoBpm = SCALE_TEMPO_BPM,
                    skills = setOf(Skills.CONTRARY_MOTION.id),
                    rights = exerciseRights("the C scale in contrary motion"),
                ),
                chordPassage(
                    id = "side-by-side-scale",
                    title = "Side by side",
                    right = C_SCALE_RIGHT,
                    left =
                        "C2/5q D2/4q E2/3q F2/2q | G2/1q A2/3q B2/2q C3/1q | " +
                            "B2/2q A2/3q G2/1q F2/2q | E2/3q D2/4q C2/5h",
                    tempoBpm = SCALE_TEMPO_BPM,
                    skills = setOf(Skills.PARALLEL_MOTION.id),
                    rights = exerciseRights("the C scale in parallel motion, two octaves apart"),
                ),
                chordPassage(
                    id = "g-scale-together",
                    title = "G scale together",
                    right =
                        "G4/1q A4/2q B4/3q C5/1q | D5/2q E5/3q F#5/4q G5/5q | " +
                            "F#5/4q E5/3q D5/2q C5/1q | B4/3q A4/2q G4/1h",
                    left =
                        "G2/5q A2/4q B2/3q C3/2q | D3/1q E3/3q F#3/2q G3/1q | " +
                            "F#3/2q E3/3q D3/1q C3/2q | B2/3q A2/4q G2/5h",
                    tempoBpm = SCALE_TEMPO_BPM,
                    skills = setOf(Skills.G_SCALE_HANDS_TOGETHER.id),
                    rights = exerciseRights("the G scale hands together"),
                    keySignature = KeySignature.G,
                ),
                chordPassage(
                    id = "joy-both-hands",
                    title = "Joy to the World, both hands",
                    right =
                        "C5/5h B4/4q. A4/3e | G4/2h. F4/1q | E4/3h D4/2h | C4/1h. G4/1q | " +
                            "A4/2h. A4/2q | B4/3h. B4/3q | C5/4w",
                    left =
                        "C3/1h B2/2q. A2/3e | G2/1h. F2/2q | E2/3h D2/4h | C2/5h. G2/1q | [A2/5 C3/3 F3/1]w | " +
                            "[B2/5 D3/3 G3/1]w | [C3/5 E3/3 G3/1]w",
                    tempoBpm = JOY_TEMPO_BPM,
                    skills = setOf(Skills.BOTH_HANDS_SONG.id, Skills.PARALLEL_MOTION.id),
                    rights =
                        publicDomainRights(
                            origin =
                                "Joy to the World, the tune \"Antioch\" arranged by Lowell Mason, 1839; the words " +
                                    "are by Isaac Watts, 1719",
                            basis =
                                "A tune arranged in 1839 with words from 1719, so it is in the public domain. " +
                                    "This simplified melody and the left hand (the doubled scale and the chords) " +
                                    "are our own arrangement.",
                        ),
                    piece = true,
                ),
            ),
    )
