package pianoanchor.engine.sight

import pianoanchor.core.model.ChordMark
import pianoanchor.core.model.ChordQuality
import pianoanchor.core.model.Passage
import pianoanchor.engine.Tunables

private const val CHORD_LEVEL = 8
private const val LEAD_SHEET_LEVEL = 18
private const val C4_TONIC = 60
private const val PITCH_CLASS_F = 5
private const val PITCH_CLASS_G = 7
private const val F3_MIDI = 53
private const val B2_MIDI = 47

/**
 * Level 18: level 8's right-hand tune and C/F/G progression for [seed], with the written left hand dropped,
 * `chords` set to the progression, and `freeLeftHand = true`.
 */
internal fun leadSheet(seed: Long): Passage {
    val base = SightReadingGenerator.passage(CHORD_LEVEL, seed)
    val barTicks = base.timeSignature.barTicks
    val chords =
        (0 until Tunables.SIGHT_BARS).map { bar ->
            val left =
                base.steps
                    .first { it.onsetTicks == bar * barTicks }
                    .notes
                    .map { it.pitch.number }
                    .filter { it < C4_TONIC }
            val root =
                when {
                    F3_MIDI in left -> PITCH_CLASS_F
                    B2_MIDI in left -> PITCH_CLASS_G
                    else -> 0
                }
            ChordMark(bar * barTicks, root, ChordQuality.MAJOR)
        }
    val steps =
        base.steps.map { step ->
            step.copy(notes = step.notes.filterTo(LinkedHashSet()) { it.pitch.number >= C4_TONIC })
        }
    return base.copy(
        id = SightReadingGenerator.idOf(LEAD_SHEET_LEVEL, seed),
        title = "Sight-reading level $LEAD_SHEET_LEVEL",
        steps = steps,
        chords = chords,
        freeLeftHand = true,
    )
}
