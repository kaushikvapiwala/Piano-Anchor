package pianoanchor.feature.practice

import pianoanchor.core.model.MidiNote
import pianoanchor.core.model.Passage
import pianoanchor.core.model.TICKS_PER_QUARTER
import pianoanchor.engine.Tunables
import pianoanchor.engine.matcher.scoreTickAt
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
) {
    /** The x of [tick], in dp from the passage's start. */
    fun x(tick: Double): Float = (tick * dpPerTick).toFloat()

    /** The scroll before a run arms: the first note just inside the right edge. */
    val readyScroll: Float get() = noteX.first() - (viewWidthDp - READY_INSET_DP)

    /** This layout as a [StaffLayout], for the painter that draws both. */
    fun asStaffLayout() = StaffLayout(noteX, barLineX, finalBarX, hollow, keyWidth, restX, chords, beams, pedal)
}

/**
 * Lays [passage] out for a run at [bpm] on a staff [viewWidthDp] wide. The play line stands
 * `Tunables.PLAY_LINE_FRACTION` of the way across the space right of the pinned clef, key and time signature;
 * `Tunables.STAFF_LOOKAHEAD_S` seconds of music fill the width right of it, or less where the smallest gap between two
 * steps or rests (the last one and the final bar count) would fall under [MIN_GAP_DP] (a dense passage scales up). A
 * long passage is as wide as it needs: nothing is squeezed to the screen.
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
    val events = (onsets + engraved.rests.map { it.onsetTicks }).toSortedSet()
    val smallestGap = (events + endTicks).zipWithNext { a, b -> b - a }.filter { it > 0 }.minOrNull()
    val keyWidth = abs(passage.keySignature.sharps) * KEY_SHARP_WIDTH_DP
    val pinnedEnd = CLEF_AREA_DP + keyWidth + TIME_SIGNATURE_AREA_DP
    val lineX = pinnedEnd + Tunables.PLAY_LINE_FRACTION * (viewWidthDp - pinnedEnd).coerceAtLeast(0f)
    val lookAheadTicks = Tunables.STAFF_LOOKAHEAD_S * bpm / SECONDS_PER_MINUTE * TICKS_PER_QUARTER
    val lookAheadScale = (viewWidthDp - lineX).coerceAtLeast(0f) / lookAheadTicks
    val dpPerTick = maxOf(lookAheadScale, smallestGap?.let { MIN_GAP_DP / it } ?: 0f)

    fun x(tick: Int) = tick * dpPerTick
    val noteX = onsets.map(::x)
    val (chords, beams) = chordShapes(engraved, noteX)
    return ScrollStaffLayout(
        dpPerTick = dpPerTick,
        noteX = noteX,
        barLineX =
            (barTicks until endTicks step barTicks).map { tick ->
                if (tick in events) x(tick) - BAR_LINE_LEAD_DP else x(tick)
            },
        finalBarX = x(endTicks),
        hollow = hollowPitches(steps.size, engraved),
        keyWidth = keyWidth,
        restX = engraved.rests.map { x(it.onsetTicks) },
        chords = chords,
        beams = beams,
        pedal =
            engraved.pedal.map { line ->
                PedalShape(x(line.fromTicks), x(line.toTicks), line.changeTicks.map(::x))
            },
        lineX = lineX,
        viewWidthDp = viewWidthDp,
    )
}

/**
 * The staff's scroll offset in dp: how far the layout is pulled left so the score position meets the play line. A
 * timed run follows [nowNanos] at constant speed but never sits further right than [ScrollStaffLayout.readyScroll]:
 * the staff rests there until the approach catches up, then glides so the first note meets the line on the downbeat
 * (no jump when the run arms). An ended run keeps where it stopped; wait mode uses its slide, [slid]. A click is
 * [ticksPerBeat] ticks.
 */
internal fun ScrollStaffLayout.scrollDp(
    scroll: StaffScroll,
    slid: Float,
    ticksPerBeat: Int,
    nowNanos: () -> Long,
): Float =
    when (scroll) {
        is StaffScroll.Wait -> {
            slid
        }

        StaffScroll.Ready -> {
            readyScroll
        }

        is StaffScroll.Ended -> {
            maxOf(readyScroll, x(scroll.tick) - lineX)
        }

        is StaffScroll.Timed -> {
            val tick = scoreTickAt(nowNanos(), scroll.startNanos, scroll.beatNanos.toDouble() / ticksPerBeat)
            maxOf(readyScroll, x(tick) - lineX)
        }
    }

/** The layout x (dp) worth drawing at scroll [scrollDp]: the view and a margin either side. */
internal fun ScrollStaffLayout.visibleRange(scrollDp: Float): ClosedFloatingPointRange<Float> =
    scrollDp - DRAW_MARGIN_DP..scrollDp + viewWidthDp + DRAW_MARGIN_DP
