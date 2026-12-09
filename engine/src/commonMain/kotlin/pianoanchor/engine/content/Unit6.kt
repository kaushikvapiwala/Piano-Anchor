package pianoanchor.engine.content

import pianoanchor.core.model.CurriculumUnit
import pianoanchor.core.model.PedalSpan

/** The C chord in the left hand, a dotted half note (one 3/4 bar). */
private const val C_DH = "[$C_TRIAD]h."

/**
 * The C chord in second inversion (G C E) in the left hand, a dotted half note: under the right hand's G3 it keeps
 * the same key out of one step twice (a step cannot hold a pitch twice).
 */
private const val C2_DH = "[G2/5 C3/3 E3/1]h."

/** The F chord in first inversion (A C F) in the left hand, a dotted half note. */
private const val F1_DH = "[$F_FIRST_INVERSION]h."

/** The G chord in first inversion (B D G) in the left hand, a dotted half note. */
private const val G1_DH = "[$G_FIRST_INVERSION]h."

private const val F1_W = "[$F_FIRST_INVERSION]w"
private const val FOUR_BARS = 4
private const val AMAZING_GRACE_BARS = 15

/** One pedal span per bar for the bars [first] until [end] (0-based), each [barTicks] long. */
private fun barSpans(
    first: Int,
    end: Int,
    barTicks: Int,
): List<PedalSpan> = (first until end).map { PedalSpan(it * barTicks, (it + 1) * barTicks) }

private val FOUR_FOUR_BAR_TICKS = FOUR_FOUR.barTicks

/**
 * Unit 6, "Legato and the pedal": joined notes, the sustain pedal held and changed with the chord, Amazing Grace in
 * 3/4 with a pedal change every bar, and Evening song, the pedal-free legato song that ends the unit on a piano
 * without a sustain pedal.
 */
internal val UNIT_6: CurriculumUnit =
    CurriculumUnit(
        id = "unit-6",
        title = "Legato and the pedal",
        skills =
            listOf(
                Skills.LEGATO_TOUCH.id,
                Skills.SUSTAIN_PEDAL.id,
                Skills.PEDAL_CHANGES.id,
                Skills.PEDAL_SONG.id,
                Skills.LEGATO_SONG.id,
            ),
        passages =
            listOf(
                builtinPassage(
                    id = "joined-steps",
                    title = "Joined steps",
                    notes = "C4/1h D4/2h | E4/3h F4/4h | G4/5h F4/4h | E4/3h D4/2h | C4/1w",
                    tempoBpm = 66,
                    skills = setOf(Skills.LEGATO_TOUCH.id),
                    rights = exerciseRights("joining each note to the next, with no gap between them"),
                ),
                chordPassage(
                    id = "ringing-chords",
                    title = "Ringing chords",
                    right = "E4/1q G4/3q C5/5h | rw | G4/5q E4/3q C4/1h | rw",
                    left = "$C_H rh | rw | $C_H rh | rw",
                    tempoBpm = 60,
                    skills = setOf(Skills.SUSTAIN_PEDAL.id),
                    rights = exerciseRights("the sustain pedal, which keeps the sound ringing through the rest bars"),
                    // A pedal mark may not pass the last bar with a note, so the second span stops at bar 3's end.
                    pedal =
                        listOf(
                            PedalSpan(0, 2 * FOUR_FOUR_BAR_TICKS),
                            PedalSpan(2 * FOUR_FOUR_BAR_TICKS, 3 * FOUR_FOUR_BAR_TICKS),
                        ),
                ),
                chordPassage(
                    id = "pedal-changes",
                    title = "Pedal changes",
                    right = "E4/3h G4/5h | F4/4h E4/3h | D4/2h F4/4h | E4/3w",
                    left = "$C_W | $F1_W | $G1_W | $C_W",
                    tempoBpm = 60,
                    skills = setOf(Skills.PEDAL_CHANGES.id),
                    rights = exerciseRights("changing the pedal once in each bar, with the chord"),
                    pedal = barSpans(0, FOUR_BARS, FOUR_FOUR_BAR_TICKS),
                ),
                // Before Amazing Grace, which carries the same skill: a concept's Use passage is its first passage.
                chordPassage(
                    id = "evening-song",
                    title = "Evening song",
                    right =
                        "E4/3h F4/4q | G4/5h. | F4/4h E4/3q | D4/2h. | " +
                            "E4/3h F4/4q | G4/5h E4/3q | F4/4h D4/2q | C4/1h.",
                    left = "$C_DH | $C_DH | $F1_DH | $G1_DH | $C_DH | $C_DH | $G1_DH | $C_DH",
                    tempoBpm = 66,
                    skills = setOf(Skills.LEGATO_SONG.id),
                    rights = originalPieceRights("A slow legato song in 3/4 over held C, F and G chords"),
                    piece = true,
                    timeSignature = THREE_FOUR,
                ),
                chordPassage(
                    id = "amazing-grace",
                    title = "Amazing Grace",
                    right =
                        "G3/1q | C4/3h E4/5e C4/3e | E4/5h D4/4q | C4/3h A3/2q | G3/1h G3/1q | C4/3h E4/5e C4/3e | " +
                            "E4/3h D4/2q | G4/5h E4/3q | G4/5h E4/3e C4/1e | " +
                            "E4/3h D4/2q | C4/3h A3/2q | G3/1h G3/1q | " +
                            "C4/3h E4/5e C4/3e | E4/5h D4/4q | C4/3h.",
                    left =
                        "rq | $C_DH | $C_DH | $F1_DH | $C2_DH | $C_DH | $C_DH | $G1_DH | $C_DH | $C_DH | " +
                            "$F1_DH | $C2_DH | $C_DH | $G1_DH | $C_DH",
                    tempoBpm = 72,
                    skills =
                        setOf(
                            Skills.PEDAL_SONG.id,
                            Skills.PEDAL_CHANGES.id,
                            Skills.LEGATO_TOUCH.id,
                            Skills.LEGATO_SONG.id,
                        ),
                    rights =
                        publicDomainRights(
                            origin =
                                "Amazing Grace, the hymn tune \"New Britain\", printed in 1829; the words are by " +
                                    "John Newton, 1779",
                            basis =
                                "A hymn tune printed in 1829 with words from 1779, so it is in the public domain. " +
                                    "This simplified melody and the left-hand chords are our own arrangement.",
                        ),
                    piece = true,
                    timeSignature = THREE_FOUR,
                    pedal = barSpans(1, AMAZING_GRACE_BARS, THREE_FOUR.barTicks),
                ),
            ),
    )
