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
import pianoanchor.engine.Tunables
import pianoanchor.engine.matcher.RunTimebase
import pianoanchor.engine.notation.Accidental
import pianoanchor.engine.notation.Engraved
import pianoanchor.engine.notation.Engraving
import pianoanchor.engine.notation.Staff
import pianoanchor.ui.shell.displayFontFamily
import pianoanchor.ui.shell.notationFontFamily
import pianoanchor.ui.shell.pianoAnchorColors

/** The play line's width. */
private val PLAY_LINE_WIDTH = 2.dp

/** How far right of the pinned clef, key and time signature the notes fade out, in dp. */
private const val FADE_WIDTH_DP = 24f

/** How the scrolling staff finds its position (see [StaffPosition]). */
internal sealed interface ScrollRun {
    /** The run has not armed: the first note waits at the right edge. */
    data object Ready : ScrollRun

    /** A timed run whose tick 0 sounds at [anchorNanos] on the frame clock; [quarterBpm] sets the pace. */
    data class Timed(
        val anchorNanos: Long,
        val quarterBpm: Int,
    ) : ScrollRun

    /** A timed run that stopped at [tick]. */
    data class Ended(
        val tick: Double,
    ) : ScrollRun

    /** Wait mode: the staff slides to put [step] on the play line. */
    data class Wait(
        val step: Int,
    ) : ScrollRun
}

/**
 * The practice staff: [passage] drawn by [scrollStaffLayout] and scrolled past a fixed plum play line, where each note
 * is to be played. The clef, key and time signature stay pinned at the left edge; notes fade out under them. In a
 * timed [run] the position is read from the frame clock (or [nowNanos]) each frame, so a frame redraws without
 * recomposing; a Wait run slides over `Tunables.WAIT_SLIDE_MS`, starting from the offset last drawn. Only what is on
 * screen is drawn. [bpm] is the quarter-note tempo that scales a Ready or Wait layout. TalkBack reads the same
 * description as the static staff and ignores the line.
 *
 * The frame time needs no mapping onto the run's clock: on Android both the frame clock (Choreographer) and
 * `AndroidClockAdapter` read `System.nanoTime()`, so `RunTimebase.tickAt(frameNanos)` is the judge's position.
 */
@Composable
internal fun ScrollingStaff(
    passage: Passage,
    steps: List<StepView>,
    run: ScrollRun,
    bpm: Int,
    modifier: Modifier = Modifier,
    liveMarks: Map<ScoreNoteRef, LiveMark> = emptyMap(),
    legend: Boolean = true,
    timed: Boolean = false,
    nowNanos: (() -> Long)? = null,
) {
    val colors = MaterialTheme.pianoAnchorColors
    val measurer = rememberTextMeasurer()
    val engraved = remember(passage) { Engraving.engrave(passage) }
    val notation = notationFontFamily
    val description = staffDescription(steps, passage.timeSignature, passage.keySignature, engraved, timed)
    val scene =
        StaffScene(
            passage,
            steps,
            engraved,
            liveMarks,
            rememberTimeNumbers(measurer, colors.upcomingNote, passage),
            rememberTags(liveMarks, measurer, colors.timing),
            remember(engraved) { placedNotes(engraved) },
        )
    val glyphs = remember(measurer, notation) { HashMap<Triple<String, Color, Float>, TextLayoutResult>() }
    val frame = remember { mutableLongStateOf(0L) }
    val ticking = run is ScrollRun.Timed && nowNanos == null
    LaunchedEffect(ticking) {
        while (ticking) withFrameNanos { frame.longValue = it }
    }
    Box(modifier.clipToBounds()) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val tempo = (run as? ScrollRun.Timed)?.quarterBpm ?: bpm
            val layout =
                remember(passage, tempo, maxWidth.value, engraved) {
                    scrollStaffLayout(passage, tempo, maxWidth.value, engraved)
                }
            val drawn = remember(layout) { floatArrayOf(Float.NaN) }
            val slide = rememberWaitSlide(run, layout, drawn)
            val timebase =
                remember(passage, run) {
                    (run as? ScrollRun.Timed)?.let {
                        RunTimebase(passage.timeSignature, it.quarterBpm, it.anchorNanos, countInBars = 0)
                    }
                }
            val background = MaterialTheme.colorScheme.background
            val primary = MaterialTheme.colorScheme.primary
            Canvas(Modifier.fillMaxSize().semantics { contentDescription = description }) {
                val position = run.position(slide.value, timebase) { nowNanos?.invoke() ?: frame.longValue }
                val scrollDp = layout.scrollDp(position)
                drawn[0] = scrollDp // where the next wait slide starts from (drawing reads, never writes, state)
                val painter = StaffPainter(this, colors, measurer, notation, engraved, layout.asStaffLayout(), glyphs)
                drawScrolled(painter, scene, layout, scrollDp)
                drawPinned(painter, layout, background, scene)
                playLine(layout.lineX.dp.toPx(), primary)
            }
            if (legend) Legend(colors, Modifier.align(Alignment.TopEnd))
        }
    }
}

/** The [StaffPosition] of this run: [slid] is the Wait slide, [timebase] and [now] place a timed run. */
internal fun ScrollRun.position(
    slid: Float,
    timebase: RunTimebase?,
    now: () -> Long,
): StaffPosition =
    when (this) {
        ScrollRun.Ready -> StaffPosition.Ready
        is ScrollRun.Ended -> StaffPosition.Ended(tick)
        is ScrollRun.Wait -> StaffPosition.Wait(slid)
        is ScrollRun.Timed -> StaffPosition.Timed(checkNotNull(timebase).tickAt(now()))
    }

/** What the staff draws, measured once: the passage, its engraving and the live marks with their text. */
private class StaffScene(
    val passage: Passage,
    val steps: List<StepView>,
    val engraved: Engraved,
    val liveMarks: Map<ScoreNoteRef, LiveMark>,
    val timeNumbers: Pair<TextLayoutResult, TextLayoutResult>,
    val tags: Map<ScoreNoteRef, TextLayoutResult>,
    val placed: Map<ScoreNoteRef, Pair<Staff, Accidental?>>,
)

/** The time signature's two numbers, measured once per colour and metre. */
@Composable
private fun rememberTimeNumbers(
    measurer: TextMeasurer,
    color: Color,
    passage: Passage,
): Pair<TextLayoutResult, TextLayoutResult> {
    val display = displayFontFamily
    val time = passage.timeSignature
    return remember(measurer, color, display, time) {
        val style = TextStyle(color, 26.sp, FontWeight.Bold, fontFamily = display)
        measurer.measure(time.beats.toString(), style) to measurer.measure(time.beatUnit.toString(), style)
    }
}

/** The timing tags of [liveMarks] ("+92 ms"), measured once per set of marks. */
@Composable
private fun rememberTags(
    liveMarks: Map<ScoreNoteRef, LiveMark>,
    measurer: TextMeasurer,
    color: Color,
): Map<ScoreNoteRef, TextLayoutResult> {
    val texts = timingTags(liveMarks)
    return remember(texts, measurer, color) {
        val style = TextStyle(color, TAG_SP.sp, FontWeight.SemiBold)
        texts.mapValues { (_, text) -> measurer.measure(text, style) }
    }
}

/**
 * The Wait scroll in dp: it slides over `Tunables.WAIT_SLIDE_MS` (ease-out) to put the waiting step of [run] on the
 * play line, starting from the offset last [drawn] (NaN before the first frame), so there is no jump.
 */
@Composable
private fun rememberWaitSlide(
    run: ScrollRun,
    layout: ScrollStaffLayout,
    drawn: FloatArray,
): Animatable<Float, AnimationVector1D> {
    val target = (run as? ScrollRun.Wait)?.let { layout.noteX[it.step.coerceIn(layout.noteX.indices)] - layout.lineX }
    val slide = remember(layout) { Animatable(target ?: 0f) }
    LaunchedEffect(target, slide) {
        if (target == null) return@LaunchedEffect
        if (!drawn[0].isNaN()) slide.snapTo(drawn[0])
        slide.animateTo(target, tween(Tunables.WAIT_SLIDE_MS, easing = LinearOutSlowInEasing))
    }
    return slide
}

/** The scrolled part: bar lines, pedal marks, rests, notes with their tags, stems and beams in the visible range. */
private fun DrawScope.drawScrolled(
    painter: StaffPainter,
    scene: StaffScene,
    layout: ScrollStaffLayout,
    scrollDp: Float,
) {
    val visible = layout.visibleRange(scrollDp)
    val colors = painter.colors
    translate(left = -scrollDp.dp.toPx()) {
        barLines(painter.layout, painter.spanY, colors.staffLine)
        drawPedalMarks(painter.layout, colors.staffLine, painter.y(scene.engraved.pedalBase) + PEDAL_BELOW.toPx())
        painter.drawRests(visible)
        scene.steps.forEachIndexed { i, step ->
            if (layout.noteX[i] !in visible) return@forEachIndexed
            val x = layout.noteX[i].dp.toPx()
            step.notes.forEach { note ->
                val ref = ScoreNoteRef(i, note)
                val (staff, accidental) = scene.placed.getValue(ref)
                val mark = scene.liveMarks[ref]
                val hollow = note in layout.hollow[i] || mark is LiveMark.TimingOff
                painter.drawNote(note, x, mark.color(step.status, colors), hollow, staff, accidental)
                scene.tags[ref]?.let {
                    val head = Offset(x, painter.y(note.staffPosition(scene.engraved.key)))
                    centered(it, head - Offset(0f, TAG_GAP.toPx()))
                }
            }
        }
        painter.drawStemsAndBeams(scene.steps, scene.liveMarks, visible)
    }
}

/** The page colour over the pinned left edge, a fade, the lines under both, then the clef, key and time on top. */
private fun DrawScope.drawPinned(
    painter: StaffPainter,
    layout: ScrollStaffLayout,
    background: Color,
    scene: StaffScene,
) {
    val pinnedPx = (CLEF_AREA_DP + layout.keyWidth + TIME_SIGNATURE_AREA_DP).dp.toPx()
    val fadeEnd = pinnedPx + FADE_WIDTH_DP.dp.toPx()
    drawRect(background, Offset.Zero, Size(pinnedPx, size.height))
    drawRect(
        Brush.horizontalGradient(listOf(background, Color.Transparent), startX = pinnedPx, endX = fadeEnd),
        Offset(pinnedPx, 0f),
        Size(fadeEnd - pinnedPx, size.height),
    )
    painter.drawLines(0f, fadeEnd)
    painter.drawClefKeyTime(scene.passage.keySignature.sharps, scene.timeNumbers)
}

/** The plum play line at [x] over the staff's full height. */
private fun DrawScope.playLine(
    x: Float,
    color: Color,
) {
    drawRect(color, Offset(x - PLAY_LINE_WIDTH.toPx() / 2, 0f), Size(PLAY_LINE_WIDTH.toPx(), size.height))
}
