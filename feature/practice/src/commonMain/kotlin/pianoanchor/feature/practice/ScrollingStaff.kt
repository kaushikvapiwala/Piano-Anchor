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
import androidx.compose.ui.platform.testTag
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
import pianoanchor.engine.matcher.leadInBars
import pianoanchor.engine.matcher.pulseBpm
import pianoanchor.engine.notation.Accidental
import pianoanchor.engine.notation.Engraved
import pianoanchor.engine.notation.Engraving
import pianoanchor.engine.notation.Staff
import pianoanchor.ui.shell.displayFontFamily
import pianoanchor.ui.shell.notationFontFamily
import pianoanchor.ui.shell.pianoAnchorColors
import pianoanchor.ui.shell.rememberReduceMotion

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
 * When [reduceMotion] is true, the staff stays still and the plum marker moves across it instead: page turns jump
 * without animation whenever the marker passes `Tunables.STILL_STAFF_TURN_FRACTION` of the view width, returning the
 * marker to `lineX`. In the lead-in the marker starts one lead-in left of tick 0 (at `lineX`) and walks to it with the
 * clicks; in Wait it sits on the current step's note.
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
    memory: Boolean = false,
    syllables: List<Pair<Int, String>> = emptyList(),
    fingers: Map<Int, List<Int>> = emptyMap(),
    currentStep: Int = 0,
    nowNanos: (() -> Long)? = null,
    reduceMotion: Boolean = rememberReduceMotion(),
) {
    val colors = MaterialTheme.pianoAnchorColors
    val measurer = rememberTextMeasurer()
    val engraved = remember(passage) { Engraving.engrave(passage) }
    val notation = notationFontFamily
    val description = staffDescription(steps, passage.timeSignature, passage.keySignature, engraved, timed, memory)
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val scene =
        StaffScene(
            passage,
            steps,
            engraved,
            liveMarks,
            memory,
            rememberTimeNumbers(measurer, colors.upcomingNote, passage),
            rememberTags(liveMarks, measurer, colors.timing, colors.correct),
            rememberSyllables(syllables, measurer, labelColor),
            remember(engraved) { placedNotes(engraved) },
            fingers,
            currentStep,
        )
    val glyphs = remember(measurer, notation) { HashMap<Triple<String, Color, Float>, TextLayoutResult>() }
    val frame = remember { mutableLongStateOf(0L) }
    val ticking = run is ScrollRun.Timed && nowNanos == null
    LaunchedEffect(ticking) {
        while (ticking) withFrameNanos { frame.longValue = it }
    }
    Box(modifier.clipToBounds()) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            ScrollingStaffCanvas(
                passage = passage,
                scene = scene,
                run = run,
                tempo = (run as? ScrollRun.Timed)?.quarterBpm ?: bpm,
                viewWidthDp = maxWidth.value,
                description = description,
                legend = legend,
                reduceMotion = reduceMotion,
                frameNanos = { nowNanos?.invoke() ?: frame.longValue },
                measurer = measurer,
                notation = notation,
                glyphs = glyphs,
            )
        }
    }
}

@Composable
private fun ScrollingStaffCanvas(
    passage: Passage,
    scene: StaffScene,
    run: ScrollRun,
    tempo: Int,
    viewWidthDp: Float,
    description: String,
    legend: Boolean,
    reduceMotion: Boolean,
    frameNanos: () -> Long,
    measurer: TextMeasurer,
    notation: androidx.compose.ui.text.font.FontFamily,
    glyphs: HashMap<Triple<String, Color, Float>, TextLayoutResult>,
) {
    val colors = MaterialTheme.pianoAnchorColors
    val layout =
        remember(passage, tempo, viewWidthDp, scene.engraved) {
            scrollStaffLayout(passage, tempo, viewWidthDp, scene.engraved)
        }
    val drawn = remember(layout) { floatArrayOf(Float.NaN) }
    val slide = rememberWaitSlide(run, layout, drawn, reduceMotion)
    val timebase =
        remember(passage, run) {
            (run as? ScrollRun.Timed)?.let {
                RunTimebase(passage.timeSignature, it.quarterBpm, it.anchorNanos, countInBars = 0)
            }
        }
    val pageScroll = remember(layout, reduceMotion) { floatArrayOf(Float.NaN) }
    val stillAnchor = remember(layout, reduceMotion) { longArrayOf(Long.MIN_VALUE) }
    val background = MaterialTheme.colorScheme.background
    val primary = MaterialTheme.colorScheme.primary
    Box(Modifier.fillMaxSize()) {
        Canvas(Modifier.fillMaxSize().testTag(SCROLLING_STAFF_TAG).semantics { contentDescription = description }) {
            val (scrollDp, lineXDp) =
                if (reduceMotion) {
                    stillDrawCoordinates(passage, tempo, run, layout, timebase, pageScroll, stillAnchor, frameNanos)
                } else {
                    val position = run.position(slide.value, timebase, frameNanos)
                    val scroll = layout.scrollDp(position)
                    drawn[0] = scroll // where the next wait slide starts from (drawing reads, never writes, state)
                    scroll to layout.lineX
                }
            val painter = StaffPainter(this, colors, measurer, notation, scene.engraved, layout.asStaffLayout(), glyphs)
            painter.drawLines(0f, size.width)
            drawScrolled(painter, scene, layout, scrollDp, scrollDp + lineXDp, measurer)
            drawPinned(painter, layout, background, scene)
            playLine(lineXDp.dp.toPx(), primary)
        }
        if (legend) Legend(colors, Modifier.align(Alignment.TopEnd))
    }
}

internal const val SCROLLING_STAFF_TAG = "scrolling-staff"

/**
 * Computes `(scrollDp, markerXDp)` for one frame in still (reduced-motion) mode without writing Compose state.
 * [pageScroll] holds the current page scroll across frames (reset to NaN when layout changes or a new timed run
 * starts); [stillAnchor] tracks the anchor nanos of the active timed run so restarting resets the page to the lead-in.
 */
internal fun stillDrawCoordinates(
    passage: Passage,
    tempo: Int,
    run: ScrollRun,
    layout: ScrollStaffLayout,
    timebase: RunTimebase?,
    pageScroll: FloatArray,
    stillAnchor: LongArray,
    now: () -> Long,
): Pair<Float, Float> {
    val tick =
        when (run) {
            ScrollRun.Ready -> {
                stillAnchor[0] = READY_KEY
                val leadInStart = leadInStartTick(passage, tempo)
                pageScroll[0] = layout.stillStartDp(leadInStart)
                return pageScroll[0] to layout.lineX
            }

            is ScrollRun.Timed -> {
                val leadIn = leadInStartTick(passage, tempo)
                if (stillAnchor[0] != run.anchorNanos) {
                    stillAnchor[0] = run.anchorNanos
                    pageScroll[0] = layout.stillStartDp(leadIn)
                }
                maxOf(leadIn, checkNotNull(timebase).tickAt(now()))
            }

            is ScrollRun.Ended -> {
                run.tick
            }

            is ScrollRun.Wait -> {
                if (stillAnchor[0] != WAIT_KEY) {
                    stillAnchor[0] = WAIT_KEY
                    pageScroll[0] = Float.NaN
                }
                passage.steps[run.step.coerceIn(passage.steps.indices)].onsetTicks.toDouble()
            }
        }
    val previous = pageScroll[0]
    val nextPage =
        if (previous.isNaN() || layout.x(tick) - previous < layout.lineX - BACKWARD_EPSILON_DP) {
            layout.stillStartDp(tick)
        } else {
            layout.stillScrollDp(previous, tick)
        }
    pageScroll[0] = nextPage
    return nextPage to (layout.x(tick) - nextPage)
}

private const val READY_KEY = Long.MIN_VALUE
private const val WAIT_KEY = Long.MIN_VALUE + 1
private const val BACKWARD_EPSILON_DP = 1f

/** Negative tick where the lead-in begins: `-countInPulses * pulse.ticks`. */
internal fun leadInStartTick(
    passage: Passage,
    quarterBpm: Int,
): Double {
    val time = passage.timeSignature
    val base = RunTimebase(time, quarterBpm, firstBeatNanos = 0L, countInBars = leadInBars(pulseBpm(time, quarterBpm)))
    return (-base.countInPulses * base.pulse.ticks).toDouble()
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
internal class StaffScene(
    val passage: Passage,
    val steps: List<StepView>,
    val engraved: Engraved,
    val liveMarks: Map<ScoreNoteRef, LiveMark>,
    val memory: Boolean,
    val timeNumbers: Pair<TextLayoutResult, TextLayoutResult>,
    val tags: Map<ScoreNoteRef, TextLayoutResult>,
    val syllables: List<Pair<Int, TextLayoutResult>>,
    val placed: Map<ScoreNoteRef, Pair<Staff, Accidental?>>,
    val fingers: Map<Int, List<Int>>,
    val currentStep: Int,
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

/** The tags of [liveMarks] ("+92 ms", "Held", "Short", "Long"), measured once per set of marks. */
@Composable
private fun rememberTags(
    liveMarks: Map<ScoreNoteRef, LiveMark>,
    measurer: TextMeasurer,
    timingColor: Color,
    okColor: Color,
): Map<ScoreNoteRef, TextLayoutResult> {
    val tags = timingTags(liveMarks)
    return remember(tags, measurer, timingColor, okColor) {
        val timingStyle = TextStyle(timingColor, TAG_SP.sp, FontWeight.SemiBold)
        val okStyle = TextStyle(okColor, TAG_SP.sp, FontWeight.SemiBold)
        tags.mapValues { (_, tag) -> measurer.measure(tag.text, if (tag.ok) okStyle else timingStyle) }
    }
}

/**
 * The Wait scroll in dp: it slides over `Tunables.WAIT_SLIDE_MS` (ease-out) to put the waiting step of [run] on the
 * play line, starting from the offset last [drawn] (NaN before the first frame), so there is no jump.
 */
@Composable
internal fun rememberWaitSlide(
    run: ScrollRun,
    layout: ScrollStaffLayout,
    drawn: FloatArray,
    reduceMotion: Boolean,
): Animatable<Float, AnimationVector1D> {
    val target = (run as? ScrollRun.Wait)?.let { layout.noteX[it.step.coerceIn(layout.noteX.indices)] - layout.lineX }
    val slide = remember(layout) { Animatable(target ?: 0f) }
    LaunchedEffect(target, slide, reduceMotion) {
        if (target == null || reduceMotion) return@LaunchedEffect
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
    playLineDp: Float,
    measurer: TextMeasurer,
) {
    val visible = layout.visibleRange(scrollDp)
    val colors = painter.colors
    translate(left = -scrollDp.dp.toPx()) {
        barLines(painter.layout, painter.spanY, colors.staffLine)
        drawPedalMarks(painter.layout, colors.staffLine, painter.y(scene.engraved.pedalBase) + PEDAL_BELOW.toPx())
        val symbolRange = if (scene.memory) visible.start..minOf(visible.endInclusive, playLineDp) else visible
        painter.drawChordSymbols(chordSymbolStyle(colors), symbolRange)
        painter.drawRests(if (scene.memory) visible.start..minOf(visible.endInclusive, playLineDp) else visible)
        scene.steps.forEachIndexed { i, step ->
            if (layout.noteX[i] !in visible) return@forEachIndexed
            val x = layout.noteX[i].dp.toPx()
            step.notes.forEach { note ->
                val ref = ScoreNoteRef(i, note)
                val (staff, accidental) = scene.placed.getValue(ref)
                val mark = scene.liveMarks[ref]
                if (scene.memory && mark == null) return@forEach
                val hollow = note in layout.hollow[i] || mark.isOnsetTimingOff()
                painter.drawNote(note, x, mark.color(step.status, colors), hollow, staff, accidental)
                scene.tags[ref]?.let {
                    val head = Offset(x, painter.y(note.staffPosition(scene.engraved.key)))
                    centered(it, head - Offset(0f, TAG_GAP.toPx()))
                }
            }
        }
        painter.drawStemsAndBeams(scene.steps, scene.liveMarks, visible, scene.liveMarks.keys.takeIf { scene.memory })
        drawStaffFingers(painter, scene, layout, visible, measurer)
        drawSyllables(
            scene.syllables,
            scene.engraved.pedal.isNotEmpty(),
            painter.spanY.endInclusive,
            layout,
            visible,
        )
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
