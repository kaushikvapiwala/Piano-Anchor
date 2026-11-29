package pianoanchor.feature.practice

import pianoanchor.core.model.MidiNote
import pianoanchor.core.model.Passage
import pianoanchor.core.model.TICKS_PER_QUARTER
import pianoanchor.engine.Tunables
import pianoanchor.engine.notation.Engraved
import pianoanchor.engine.notation.Engraving
import kotlin.math.abs

private const val SECONDS_PER_MINUTE = 60f

/** A bar line that falls on a step sits this far before it, in dp: half the smallest gap between two steps. */
private const val BAR_LINE_LEAD_DP = MIN_GAP_DP / 2

/**
 * Where the scrolling staff draws a passage, in dp from the passage's start (tick 0 is x = 0, the play line meets it on
 * the first downbeat): each step's [noteX], the inner [barLineX], the [finalBarX] double bar, per step the pitches
 * drawn [hollow], the width [keyWidth] the key signature reserves, each rest's [restX] and the [chords], [beams] and
 * [pedal] lines, as in [StaffLayout] but on one scale: x is linear in ticks, [dpPerTick] for every stretch, so distance
 * on screen is time.
 */
internal data class ScrollStaffLayout(
    val dpPerTick: Float,
    val noteX: List<Float>,
    val barLineX: List<Float>,
    val finalBarX: Float,
    val hollow: List<Set<MidiNote>>,
    val keyWidth: Float,
    val restX: List<Float>,
    val chords: List<ChordShape>,
    val beams: List<BeamShape>,
    val pedal: List<PedalShape>,
) {
    /** The x of [tick], in dp from the passage's start. */
    fun x(tick: Double): Float = (tick * dpPerTick).toFloat()

    /** This layout as a [StaffLayout], for the painter that draws both. */
    fun asStaffLayout() = StaffLayout(noteX, barLineX, finalBarX, hollow, keyWidth, restX, chords, beams, pedal)
}

/**
 * Lays [passage] out for a run at [bpm] on a staff [viewWidthDp] wide: `Tunables.STAFF_LOOKAHEAD_S` seconds of music
 * fill the width right of the play line (`Tunables.PLAY_LINE_FRACTION`), or less where the smallest gap between two
 * steps (the last one and the final bar count) would fall under [MIN_GAP_DP] (a dense passage scales up). A long
 * passage is as wide as it needs: nothing is squeezed to the screen.
 */
internal fun scrollStaffLayout(
    passage: Passage,
    bpm: Int,
    viewWidthDp: Float,
    engraved: Engraved = Engraving.engrave(passage),
): ScrollStaffLayout {
    val steps = passage.steps
    val barTicks = passage.timeSignature.barTicks
    val noteEnd = steps.maxOf { step -> step.onsetTicks + step.notes.maxOf { it.lengthTicks } }
    val endTicks = maxOf(noteEnd, engraved.rests.maxOfOrNull { it.endTicks(barTicks) } ?: 0)
    val onsets = steps.map { it.onsetTicks }
    val smallestGap = (onsets.distinct() + endTicks).zipWithNext { a, b -> b - a }.filter { it > 0 }.minOrNull()
    val lookAheadTicks = Tunables.STAFF_LOOKAHEAD_S * bpm / SECONDS_PER_MINUTE * TICKS_PER_QUARTER
    val lookAheadScale = viewWidthDp * (1 - Tunables.PLAY_LINE_FRACTION) / lookAheadTicks
    val dpPerTick = maxOf(lookAheadScale, smallestGap?.let { MIN_GAP_DP / it } ?: 0f)

    fun x(tick: Int) = tick * dpPerTick
    val noteX = onsets.map(::x)
    val (chords, beams) = chordShapes(engraved, noteX)
    return ScrollStaffLayout(
        dpPerTick = dpPerTick,
        noteX = noteX,
        barLineX =
            (barTicks until endTicks step barTicks).map { tick ->
                if (tick in onsets) x(tick) - BAR_LINE_LEAD_DP else x(tick)
            },
        finalBarX = x(endTicks),
        hollow = hollowPitches(steps.size, engraved),
        keyWidth = abs(passage.keySignature.sharps) * KEY_SHARP_WIDTH_DP,
        restX = engraved.rests.map { x(it.onsetTicks) },
        chords = chords,
        beams = beams,
        pedal =
            engraved.pedal.map { line ->
                PedalShape(x(line.fromTicks), x(line.toTicks), line.changeTicks.map(::x))
            },
    )
}
