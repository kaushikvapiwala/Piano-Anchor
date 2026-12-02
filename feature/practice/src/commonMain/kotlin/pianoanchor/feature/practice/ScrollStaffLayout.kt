package pianoanchor.feature.practice

import pianoanchor.core.model.MidiNote
import pianoanchor.core.model.Passage
import pianoanchor.core.model.TICKS_PER_QUARTER
import pianoanchor.engine.Tunables
import pianoanchor.engine.notation.Engraved
import pianoanchor.engine.notation.Engraving
import kotlin.math.abs

private const val SECONDS_PER_MINUTE = 60f

/** A bar line that falls on a step or rest sits this far before it, in dp: half the smallest gap between two steps. */
private const val BAR_LINE_LEAD_DP = MIN_GAP_DP / 2

/** Before a run arms, the first note's centre sits this far inside the right edge, in dp: its head and sharp show. */
private const val READY_INSET_DP = 16f

/** What is drawn beyond each edge of the view, in dp: a chord's accidental, dot or tag that pokes in. */
private const val DRAW_MARGIN_DP = 48f

/**
 * Where the scrolling staff draws a passage, in dp from the passage's start (tick 0 is x = 0, the play line meets it on
 * the first downbeat): each step's [noteX], the inner [barLineX], the [finalBarX] double bar, per step the pitches
 * drawn [hollow], the width [keyWidth] the key signature reserves, each rest's [restX] and the [chords], [beams] and
 * [pedal] lines, as in [StaffLayout] but on one scale: x is linear in ticks, [dpPerTick] for every stretch, so distance
 * on screen is time. [lineX] is where the play line stands on a view [viewWidthDp] wide.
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
    val lineX: Float,
    val viewWidthDp: Float,
    val symbolX: List<Float> = emptyList(),
    val dots: List<StaccatoDot> = emptyList(),
    val slurs: List<SlurShape> = emptyList(),
) {
    /** The x of [tick], in dp from the passage's start. */
    fun x(tick: Double): Float = (tick * dpPerTick).toFloat()

    /** The scroll before a run arms: the first note just inside the right edge. */
    val readyScroll: Float get() = noteX.first() - (viewWidthDp - READY_INSET_DP)

    /** This layout as a [StaffLayout], for the painter that draws both. */
    fun asStaffLayout() =
        StaffLayout(noteX, barLineX, finalBarX, hollow, keyWidth, restX, chords, beams, pedal, symbolX, dots, slurs)
}

/**
 * Lays [passage] out on a staff [viewWidthDp] wide at [quarterBpm] quarter notes per minute, as supplied by
 * `RunTimebase.quarterBpm`. The play line sits [Tunables.PLAY_LINE_FRACTION] of the way across the space right of the
 * pinned clef, key and time signature. The width right of the line fits [Tunables.STAFF_LOOKAHEAD_S] seconds of music.
 * Dense passages scale up to keep [MIN_GAP_DP] between consecutive step or rest onsets and before the final bar.
 */
internal fun scrollStaffLayout(
    passage: Passage,
    quarterBpm: Int,
    viewWidthDp: Float,
    engraved: Engraved = Engraving.engrave(passage),
): ScrollStaffLayout {
    val steps = passage.steps
    val barTicks = passage.timeSignature.barTicks
    val noteEnd = steps.maxOf { step -> step.onsetTicks + step.notes.maxOf { it.lengthTicks } }
    val endTicks = maxOf(noteEnd, engraved.rests.maxOfOrNull { it.endTicks(barTicks) } ?: 0)
    val onsets = steps.map { it.onsetTicks }
    val events = (onsets + engraved.rests.map { it.onsetTicks }).toSet()
    val smallestGap = (events.sorted() + endTicks).zipWithNext { a, b -> b - a }.filter { it > 0 }.minOrNull()
    val keyWidth = abs(passage.keySignature.sharps) * KEY_SHARP_WIDTH_DP
    val pinnedEnd = CLEF_AREA_DP + keyWidth + TIME_SIGNATURE_AREA_DP
    val lineX = pinnedEnd + Tunables.PLAY_LINE_FRACTION * (viewWidthDp - pinnedEnd).coerceAtLeast(0f)
    val lookAheadTicks = Tunables.STAFF_LOOKAHEAD_S * quarterBpm / SECONDS_PER_MINUTE * TICKS_PER_QUARTER
    val lookAheadScale = (viewWidthDp - lineX).coerceAtLeast(0f) / lookAheadTicks
    val dpPerTick = maxOf(lookAheadScale, smallestGap?.let { MIN_GAP_DP / it } ?: 0f)

    fun x(tick: Int) = tick * dpPerTick
    val noteX = onsets.map(::x)
    val (chords, beams) = chordShapes(engraved, noteX)
    val (dots, slurs) = articulationShapes(engraved, noteX)
    val barLineX =
        engraved.bars.drop(1).map { bar ->
            val tick = bar.startTicks
            if (tick in events) x(tick) - BAR_LINE_LEAD_DP else x(tick)
        }
    return ScrollStaffLayout(
        dpPerTick = dpPerTick,
        noteX = noteX,
        barLineX = barLineX,
        finalBarX = x(endTicks),
        hollow = hollowPitches(steps.size, engraved),
        keyWidth = keyWidth,
        restX = engraved.rests.map { x(it.onsetTicks) },
        chords = chords,
        beams = beams,
        dots = dots,
        slurs = slurs,
        pedal =
            engraved.pedal.map { line ->
                PedalShape(x(line.fromTicks), x(line.toTicks), line.changeTicks.map(::x))
            },
        lineX = lineX,
        viewWidthDp = viewWidthDp,
        symbolX =
            engraved.chordSymbols.map { symbol ->
                val bar = engraved.bars.drop(1).indexOfFirst { it.startTicks == symbol.onsetTicks }
                when {
                    symbol.onsetTicks in onsets -> x(symbol.onsetTicks) - SYMBOL_NOTE_OFFSET_DP
                    bar >= 0 -> barLineX[bar]
                    else -> x(symbol.onsetTicks)
                }
            },
    )
}

/** Where the score is, as the screen knows it. */
internal sealed interface StaffPosition {
    data object Ready : StaffPosition

    /** The tick from the run timebase, which is negative in the lead-in. */
    data class Timed(
        val tick: Double,
    ) : StaffPosition

    /** The slide offset in dp. */
    data class Wait(
        val slidDp: Float,
    ) : StaffPosition

    /** The tick where the run stopped. */
    data class Ended(
        val tick: Double,
    ) : StaffPosition
}

/**
 * The staff's scroll offset in dp. Timed and ended positions align their tick to the play line, clamped to
 * [ScrollStaffLayout.readyScroll] to keep the staff from jumping right as the run arms. Wait uses its slide offset.
 */
internal fun ScrollStaffLayout.scrollDp(position: StaffPosition): Float =
    when (position) {
        StaffPosition.Ready -> readyScroll
        is StaffPosition.Timed -> maxOf(readyScroll, x(position.tick) - lineX)
        is StaffPosition.Wait -> position.slidDp
        is StaffPosition.Ended -> maxOf(readyScroll, x(position.tick) - lineX)
    }

/** The layout x (dp) worth drawing at scroll [scrollDp]: the view and a margin either side. */
internal fun ScrollStaffLayout.visibleRange(scrollDp: Float): ClosedFloatingPointRange<Float> =
    scrollDp - DRAW_MARGIN_DP..scrollDp + viewWidthDp + DRAW_MARGIN_DP

/** The page scroll when a still run starts at [startTick] (negative in the lead-in): the marker stands at lineX. */
internal fun ScrollStaffLayout.stillStartDp(startTick: Double): Float = x(startTick) - lineX

/** The page scroll after the marker moved to [tick]: [previousDp], or a page turn that puts the marker at lineX. */
internal fun ScrollStaffLayout.stillScrollDp(
    previousDp: Float,
    tick: Double,
): Float = if (x(tick) - previousDp > Tunables.STILL_STAFF_TURN_FRACTION * viewWidthDp) x(tick) - lineX else previousDp
