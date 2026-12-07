package pianoanchor.feature.practice

import pianoanchor.core.model.MidiNote
import pianoanchor.core.model.PITCH_CLASS_NAMES
import pianoanchor.core.model.Passage
import pianoanchor.core.model.TICKS_PER_QUARTER
import pianoanchor.engine.notation.Engraving

/** The gap between two blocks, in dp. */
internal const val BLOCK_GAP_DP = 8f

/** A note this long or longer (two beats) is marked "(hold)" when the text fits. */
private const val HOLD_TICKS = 2 * TICKS_PER_QUARTER

/** The narrowest block that still has room for "C (hold)", in dp. */
private const val HOLD_MIN_WIDTH_DP = 76f

/** The narrowest block the lane draws, in dp: a letter stays readable. */
private const val MIN_BLOCK_WIDTH_DP = 24f
internal const val OCTAVE = 12
private const val B4 = 71

/** A drawn block: its [step], where it starts ([x] dp from the passage start), its [width] and its text. */
internal data class LaneBlock(
    val step: Int,
    val x: Float,
    val width: Float,
    val label: String,
    val held: Boolean,
    val shortTicks: List<Float>,
)

/** A rest bar of at least a quarter: [x] and [width] in dp. */
internal data class LaneRest(
    val x: Float,
    val width: Float,
)

/** Whether a block or rest from [x] dp, [width] wide, has any part in [visible]: a long one stays while it sounds. */
internal fun inView(
    x: Float,
    width: Float,
    visible: ClosedFloatingPointRange<Float>,
): Boolean = x <= visible.endInclusive && x + width >= visible.start

/** The text on a lane block: letter (+ accidental), octave when [showOctave], chord letters low→high. */
internal fun laneLabel(
    notes: List<MidiNote>,
    showOctave: (MidiNote) -> Boolean,
): String =
    notes.sortedBy { it.number }.joinToString(" ") { note ->
        val letter = PITCH_CLASS_NAMES[note.number % OCTAVE].replace('#', '♯')
        if (showOctave(note)) "$letter${note.number / OCTAVE - 1}" else letter
    }

/** The octave rule: a passage over more than one octave names the octave of every C and of notes outside C4–B4. */
internal fun laneOctaveRule(passage: Passage): (MidiNote) -> Boolean {
    val pitches = passage.steps.flatMap { it.pitches }.map { it.number }
    val spans = pitches.max() - pitches.min() >= OCTAVE
    return { note -> spans && (note.number % OCTAVE == 0 || note.number !in MidiNote.MIDDLE_C.number..B4) }
}

/** The blocks of [passage] on [layout]: one per step, as wide as its longest note less the gap. */
internal fun laneBlocks(
    passage: Passage,
    layout: ScrollStaffLayout,
    showOctave: (MidiNote) -> Boolean,
): List<LaneBlock> =
    passage.steps.mapIndexed { i, step ->
        val longest = step.notes.maxOf { it.lengthTicks }
        val width = maxOf(MIN_BLOCK_WIDTH_DP, longest * layout.dpPerTick - BLOCK_GAP_DP)
        LaneBlock(
            step = i,
            x = layout.noteX[i],
            width = width,
            label = laneLabel(step.pitches.toList(), showOctave),
            held = longest >= HOLD_TICKS && width >= HOLD_MIN_WIDTH_DP,
            shortTicks =
                step.notes.filter { it.lengthTicks < longest }.map { it.lengthTicks * layout.dpPerTick - BLOCK_GAP_DP },
        )
    }

/** The rests of at least a quarter, as bars. */
internal fun laneRests(
    passage: Passage,
    layout: ScrollStaffLayout,
): List<LaneRest> {
    val barTicks = passage.timeSignature.barTicks
    return Engraving
        .engrave(passage)
        .rests
        .filter { it.value.ticks >= TICKS_PER_QUARTER }
        .distinctBy { it.onsetTicks }
        .map { rest ->
            val start = layout.x(rest.onsetTicks.toDouble())
            LaneRest(start, layout.x(rest.endTicks(barTicks).toDouble()) - start - BLOCK_GAP_DP)
        }
}
