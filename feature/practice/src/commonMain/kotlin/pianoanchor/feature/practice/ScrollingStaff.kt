package pianoanchor.feature.practice

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableLongState
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pianoanchor.core.model.Passage
import pianoanchor.core.model.ScoreNoteRef
import pianoanchor.core.model.TimeSignature
import pianoanchor.engine.Tunables
import pianoanchor.engine.matcher.scoreTickAt
import pianoanchor.engine.notation.Engraving
import pianoanchor.ui.shell.displayFontFamily
import pianoanchor.ui.shell.notationFontFamily
import pianoanchor.ui.shell.pianoAnchorColors

/** The play line's width. */
private val PLAY_LINE_WIDTH = 3.dp

/** Extra height of the play line above and below the staff lines it spans. */
private val PLAY_LINE_OVERHANG = 23.dp

/** How far right of the pinned clef, key and time signature the notes fade out, in dp. */
private const val FADE_WIDTH_DP = 24f

/**
 * The practice staff: [passage] drawn by [scrollStaffLayout] and scrolled past a fixed play line at
 * `Tunables.PLAY_LINE_FRACTION` of the width, where each note is to be played. The clef, key and time signature stay
 * pinned at the left edge over the page colour; notes fade out under them. [scroll] says where the staff is (see
 * [StaffScroll]); in a timed run the position is read from [nowNanos] each frame, by default Compose's frame clock
 * (the same monotonic clock the run's anchors come from). [bpm] sets the scale. Live marks and their tags stay on the
 * notes as they pass. TalkBack reads the same description as the static staff.
 */
@Composable
internal fun ScrollingStaff(
    passage: Passage,
    steps: List<StepView>,
    scroll: StaffScroll,
    bpm: Int,
    modifier: Modifier = Modifier,
    liveMarks: Map<ScoreNoteRef, LiveMark> = emptyMap(),
    legend: Boolean = true,
    nowNanos: (() -> Long)? = null,
) {
    val colors = MaterialTheme.pianoAnchorColors
    val background = MaterialTheme.colorScheme.background
    val primary = MaterialTheme.colorScheme.primary
    val measurer = rememberTextMeasurer()
    val engraved = remember(passage) { Engraving.engrave(passage) }
    val notation = notationFontFamily
    val time = passage.timeSignature
    val timeNumbers = rememberTimeNumbers(measurer, colors.upcomingNote, time)
    val description = staffDescription(steps, time, passage.keySignature, engraved, timed = scroll !is StaffScroll.Wait)
    val tags = timingTags(liveMarks)
    val tagStyle = TextStyle(colors.timing, TAG_SP.sp, FontWeight.SemiBold)
    val glyphs = remember(measurer, notation) { HashMap<Triple<String, Color, Float>, TextLayoutResult>() }
    val placed = remember(engraved) { placedNotes(engraved) }
    val frame = frameClock(scroll is StaffScroll.Timed && nowNanos == null)
    Box(modifier.clipToBounds()) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val widthDp = maxWidth.value
            val layout =
                remember(passage, bpm, widthDp, engraved) { scrollStaffLayout(passage, bpm, widthDp, engraved) }
            val lineX = widthDp * Tunables.PLAY_LINE_FRACTION
            val slide = rememberWaitSlide(scroll, layout, lineX)
            Canvas(Modifier.fillMaxSize().semantics { contentDescription = description }) {
                val scrollDp = scrollDp(scroll, layout, lineX, slide.value, passage, nowNanos ?: { frame.longValue })
                val painter = StaffPainter(this, colors, measurer, notation, engraved, layout.asStaffLayout(), glyphs)
                val pinnedPx = (CLEF_AREA_DP + layout.keyWidth + TIME_SIGNATURE_AREA_DP).dp.toPx()
                painter.drawLines(0f, size.width)
                translate(left = -scrollDp.dp.toPx()) {
                    barLines(painter.layout, painter.spanY, colors.staffLine)
                    drawPedalMarks(
                        painter.layout,
                        colors.staffLine,
                        painter.y(engraved.pedalBase()) + PEDAL_BELOW.toPx(),
                    )
                    painter.drawRests()
                    steps.forEachIndexed { i, step ->
                        val x = layout.noteX[i].dp.toPx()
                        step.notes.forEach { note ->
                            val ref = ScoreNoteRef(i, note)
                            val (staff, accidental) = placed.getValue(ref)
                            val mark = liveMarks[ref]
                            val hollow = note in layout.hollow[i] || mark is LiveMark.TimingOff
                            painter.drawNote(note, x, mark.color(step.status, colors), hollow, staff, accidental)
                            tags[ref]?.let {
                                val head = Offset(x, painter.y(note.staffPosition(engraved.key)))
                                centered(measurer.measure(it, tagStyle), head - Offset(0f, TAG_GAP.toPx()))
                            }
                        }
                    }
                    painter.drawStemsAndBeams(steps, liveMarks)
                }
                drawPinned(painter, pinnedPx, background, passage.keySignature.sharps, timeNumbers)
                playLine(lineX.dp.toPx(), painter.spanY, primary)
            }
            if (legend) Legend(colors, Modifier.align(Alignment.TopEnd))
        }
    }
}

/** The time signature's two numbers, measured once per colour and metre. */
@Composable
private fun rememberTimeNumbers(
    measurer: TextMeasurer,
    color: Color,
    time: TimeSignature,
): Pair<TextLayoutResult, TextLayoutResult> {
    val display = displayFontFamily
    return remember(measurer, color, display, time) {
        val style = TextStyle(color, 26.sp, FontWeight.Bold, fontFamily = display)
        measurer.measure(time.beats.toString(), style) to measurer.measure(time.beatUnit.toString(), style)
    }
}

/**
 * The wait-mode scroll in dp: it slides over `Tunables.WAIT_SLIDE_MS` (ease-out) to put the waiting step of [scroll]
 * on the play line at [lineX]; it starts there when the staff first shows.
 */
@Composable
private fun rememberWaitSlide(
    scroll: StaffScroll,
    layout: ScrollStaffLayout,
    lineX: Float,
): Animatable<Float, AnimationVector1D> {
    val target = (scroll as? StaffScroll.Wait)?.let { layout.noteX[it.step.coerceIn(layout.noteX.indices)] - lineX }
    val slide = remember(layout) { Animatable(target ?: 0f) }
    LaunchedEffect(target, slide) {
        if (target != null) slide.animateTo(target, tween(Tunables.WAIT_SLIDE_MS, easing = LinearOutSlowInEasing))
    }
    return slide
}

/**
 * The pinned left edge over the scrolled notes: the page colour up to [pinnedPx], a fade to transparent over
 * [FADE_WIDTH_DP], the staff lines under both, and the clef, key and time signature on top.
 */
private fun DrawScope.drawPinned(
    painter: StaffPainter,
    pinnedPx: Float,
    background: Color,
    sharps: Int,
    timeNumbers: Pair<TextLayoutResult, TextLayoutResult>,
) {
    val fadeEnd = pinnedPx + FADE_WIDTH_DP.dp.toPx()
    drawRect(background, Offset.Zero, Size(pinnedPx, size.height))
    drawRect(
        Brush.horizontalGradient(listOf(background, Color.Transparent), startX = pinnedPx, endX = fadeEnd),
        Offset(pinnedPx, 0f),
        Size(fadeEnd - pinnedPx, size.height),
    )
    painter.drawLines(0f, fadeEnd)
    painter.drawClefKeyTime(sharps, timeNumbers)
}

/**
 * The staff's scroll offset in dp: how far the layout is pulled left so the score position meets the play line at
 * [lineX]. A timed run's position never falls behind the count-in's first click (the staff rests there before the
 * clock reaches it, so arming does not make it jump).
 */
private fun scrollDp(
    scroll: StaffScroll,
    layout: ScrollStaffLayout,
    lineX: Float,
    slid: Float,
    passage: Passage,
    nowNanos: () -> Long,
): Float =
    when (scroll) {
        is StaffScroll.Wait -> {
            slid
        }

        is StaffScroll.Ready -> {
            layout.x(-scroll.preRollTicks.toDouble()) - lineX
        }

        is StaffScroll.Timed -> {
            val nanosPerTick = scroll.beatNanos.toDouble() / ticksPerBeat(passage)
            val tick = scoreTickAt(nowNanos(), scroll.startNanos, nanosPerTick)
            layout.x(maxOf(tick, scoreTickAt(scroll.anchorNanos, scroll.startNanos, nanosPerTick))) - lineX
        }
    }

/**
 * The frame clock's latest frame time while [running]; the staff reads it in its draw phase, so a frame redraws without
 * recomposing. Nothing runs (and no frame is requested) when it is not needed: tests and idle screens settle.
 */
@Composable
private fun frameClock(running: Boolean): MutableLongState {
    val frame = remember { mutableLongStateOf(0L) }
    LaunchedEffect(running) {
        while (running) withFrameNanos { frame.longValue = it }
    }
    return frame
}

/** The play line centred on [x], spanning [staff] (top to bottom y) and a little beyond, inside the canvas. */
private fun DrawScope.playLine(
    x: Float,
    staff: ClosedFloatingPointRange<Float>,
    color: Color,
) {
    val spanTop = maxOf(0f, staff.start - PLAY_LINE_OVERHANG.toPx())
    val spanBottom = minOf(size.height, staff.endInclusive + PLAY_LINE_OVERHANG.toPx())
    drawRect(
        color,
        topLeft = Offset(x - PLAY_LINE_WIDTH.toPx() / 2, spanTop),
        size = Size(PLAY_LINE_WIDTH.toPx(), spanBottom - spanTop),
    )
}
