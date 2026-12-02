package pianoanchor.engine.content

import pianoanchor.core.model.CurriculumUnit
import pianoanchor.core.model.KeySignature

private const val SCALE_TEMPO_BPM = 60
private const val JOY_TEMPO_BPM = 66

/** The right hand of the one-octave C scale up and down, shared by the two C-scale passages. */
private const val C_SCALE_RIGHT = "C4q D4q E4q F4q | G4q A4q B4q C5q | B4q A4q G4q F4q | E4q D4q C4h"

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
                    left = "C3q B2q A2q G2q | F2q E2q D2q C2q | D2q E2q F2q G2q | A2q B2q C3h",
                    tempoBpm = SCALE_TEMPO_BPM,
                    skills = setOf(Skills.CONTRARY_MOTION.id),
                    rights = exerciseRights("the C scale in contrary motion"),
                ),
                chordPassage(
                    id = "side-by-side-scale",
                    title = "Side by side",
                    right = C_SCALE_RIGHT,
                    left = "C2q D2q E2q F2q | G2q A2q B2q C3q | B2q A2q G2q F2q | E2q D2q C2h",
                    tempoBpm = SCALE_TEMPO_BPM,
                    skills = setOf(Skills.PARALLEL_MOTION.id),
                    rights = exerciseRights("the C scale in parallel motion, two octaves apart"),
                ),
                chordPassage(
                    id = "g-scale-together",
                    title = "G scale together",
                    right = "G4q A4q B4q C5q | D5q E5q F#5q G5q | F#5q E5q D5q C5q | B4q A4q G4h",
                    left = "G2q A2q B2q C3q | D3q E3q F#3q G3q | F#3q E3q D3q C3q | B2q A2q G2h",
                    tempoBpm = SCALE_TEMPO_BPM,
                    skills = setOf(Skills.G_SCALE_HANDS_TOGETHER.id),
                    rights = exerciseRights("the G scale hands together"),
                    keySignature = KeySignature.G,
                ),
                chordPassage(
                    id = "joy-both-hands",
                    title = "Joy to the World, both hands",
                    right = "C5h B4q. A4e | G4h. F4q | E4h D4h | C4h. G4q | A4h. A4q | B4h. B4q | C5w",
                    left =
                        "C3h B2q. A2e | G2h. F2q | E2h D2h | C2h. G2q | [A2 C3 F3]w | [B2 D3 G3]w | [C3 E3 G3]w",
                    tempoBpm = JOY_TEMPO_BPM,
                    skills = setOf(Skills.BOTH_HANDS_SONG.id, Skills.PARALLEL_MOTION.id),
                    rights =
                        publicDomainRights(
                            origin =
                                "Joy to the World, the tune \"Antioch\" arranged by Lowell Mason, 1839; the words " +
                                    "are by Isaac Watts, 1719",
                            basis =
                                "A tune arranged in 1839 with words from 1719, so it is in the public domain. " +
                                    "This simplified melody and the left-hand chords are our own arrangement; " +
                                    "the left-hand doubling is our own.",
                        ),
                    piece = true,
                ),
            ),
    )
