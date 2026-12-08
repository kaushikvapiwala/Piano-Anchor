package pianoanchor.feature.practice

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.jetbrains.compose.resources.stringResource
import pianoanchor.core.model.BarRange
import pianoanchor.core.model.MidiNote
import pianoanchor.core.model.Passage
import pianoanchor.core.model.ScoreNoteRef
import pianoanchor.engine.matcher.RunTimebase
import pianoanchor.feature.practice.resources.Res
import pianoanchor.feature.practice.resources.lane_count_in
import pianoanchor.feature.practice.resources.lane_hold
import pianoanchor.feature.practice.resources.lane_loop
import pianoanchor.feature.practice.resources.lane_next
import pianoanchor.feature.practice.resources.lane_play_line
import pianoanchor.feature.practice.resources.lane_play_next
import pianoanchor.feature.practice.resources.lane_rest
import pianoanchor.feature.practice.resources.practice_next_key_done
import pianoanchor.ui.shell.PianoAnchorColors
import pianoanchor.ui.shell.pianoAnchorColors
import pianoanchor.ui.shell.rememberReduceMotion

/** The tag of the lane. */
internal const val NOTE_LANE_TAG = "note-lane"

private const val BLOCK_HEIGHT_DP = 40f
private const val RING_RADIUS_DP = 20f
private const val PLAYED_ALPHA = 0.4f
internal const val LOOP_BRACKET_GAP_DP = 10
internal const val LOOP_LABEL_RISE_DP = 16
private const val BLOCK_CORNER_DP = 8
private const val TICK_INSET_DP = 6
private const val TEXT_INSET_DP = 8
private const val LABEL_SP = 16
private const val SMALL_SP = 11
private const val NEXT_NOTES_SHOWN = 3
internal val LANE_LINE_WIDTH = 2.dp
private val MARK_OUTLINE_WIDTH = 2.dp

/**
 * The note lane: where practice hides the staff, [passage] as letter blocks that move to a plum play line on the
 * staff's own clock ([run], `scrollStaffLayout` and `scrollDp`), so what comes next and when to play it show.
 * [countIn] draws the lead-in on the line; [loop] brackets a spot loop's bars. With [reduceMotion] the blocks stay
 * still and the plum marker steps along them, as on the staff. The spoken "Next: …" comes from [nextFrom].
 */
@Composable
internal fun NoteLane(
    passage: Passage,
    steps: List<StepView>,
    run: ScrollRun,
    bpm: Int,
    countIn: CountInView?,
    loop: BarRange?,
    liveMarks: Map<ScoreNoteRef, LiveMark>,
    nowNanos: (() -> Long)?,
    reduceMotion: Boolean,
    modifier: Modifier = Modifier,
    fingers: Map<Int, List<Int>> = emptyMap(),
    nextFrom: List<StepView> = steps,
) {
    val measurer = rememberTextMeasurer()
    val frame = remember { mutableLongStateOf(0L) }
    val ticking = run is ScrollRun.Timed && nowNanos == null
    LaunchedEffect(ticking) {
        while (ticking) withFrameNanos { frame.longValue = it }
    }
    val showOctave = remember(passage) { laneOctaveRule(passage) }
    val next = nextDescription(passage, nextFrom, showOctave)
    Column(modifier.clipToBounds().testTag(NOTE_LANE_TAG)) {
        // The row stays when empty, so the blocks don't jump as the count-in starts and ends.
        Text(
            countIn?.let { stringResource(Res.string.lane_count_in, it.click, it.clicks) }.orEmpty(),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.fillMaxWidth().height(20.dp),
        )
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
            LaneCanvas(
                passage,
                steps,
                run,
                bpm,
                maxWidth.value,
                countIn,
                loop,
                liveMarks,
                fingers,
                reduceMotion,
                { nowNanos?.invoke() ?: frame.longValue },
                measurer,
                showOctave,
                Modifier.fillMaxSize().semantics {
                    // Polite only in Wait: a timed run would announce on every beat.
                    if (run is ScrollRun.Wait) liveRegion = LiveRegionMode.Polite
                    contentDescription = next
                },
            )
        }
    }
}

@Composable
private fun nextDescription(
    passage: Passage,
    steps: List<StepView>,
    showOctave: (MidiNote) -> Boolean,
): String {
    val first = steps.indexOfFirst { it.status != StepStatus.DONE }
    if (first < 0) return stringResource(Res.string.practice_next_key_done)
    val names =
        passage.steps
            .drop(first)
            .take(NEXT_NOTES_SHOWN)
            .joinToString(", ") { laneLabel(it.pitches.toList(), showOctave) }
    return stringResource(Res.string.lane_next, names)
}

/** What the lane draws each frame, measured and resolved once: colours, texts and the marks of the run. */
private class LaneScene(
    val steps: List<StepView>,
    val blocks: List<LaneBlock>,
    val rests: List<LaneRest>,
    val labels: Map<Int, String>,
    val liveMarks: Map<ScoreNoteRef, LiveMark>,
    val fingers: Map<Int, List<Int>>,
    val colors: PianoAnchorColors,
    val scheme: ColorScheme,
    val measurer: TextMeasurer,
    val texts: LaneTexts,
)

private class LaneTexts(
    val rest: String,
    val line: String,
    val playNext: String,
    val loop: String?,
)

@Composable
private fun LaneCanvas(
    passage: Passage,
    steps: List<StepView>,
    run: ScrollRun,
    bpm: Int,
    viewWidthDp: Float,
    countIn: CountInView?,
    loop: BarRange?,
    liveMarks: Map<ScoreNoteRef, LiveMark>,
    fingers: Map<Int, List<Int>>,
    reduceMotion: Boolean,
    frameNanos: () -> Long,
    measurer: TextMeasurer,
    showOctave: (MidiNote) -> Boolean,
    modifier: Modifier,
) {
    val tempo = (run as? ScrollRun.Timed)?.quarterBpm ?: bpm
    val layout = remember(passage, tempo, viewWidthDp) { scrollStaffLayout(passage, tempo, viewWidthDp) }
    val blocks = remember(passage, layout) { laneBlocks(passage, layout, showOctave) }
    val scene =
        LaneScene(
            steps,
            blocks,
            remember(passage, layout) { laneRests(passage, layout) },
            laneLabelTexts(blocks, Res.string.lane_hold),
            liveMarks,
            fingers,
            MaterialTheme.pianoAnchorColors,
            MaterialTheme.colorScheme,
            measurer,
            LaneTexts(
                stringResource(Res.string.lane_rest),
                stringResource(Res.string.lane_play_line),
                stringResource(Res.string.lane_play_next),
                loop?.let { stringResource(Res.string.lane_loop, it.first, it.last) },
            ),
        )
    val drawn = remember(layout) { floatArrayOf(Float.NaN) }
    val slide = rememberWaitSlide(run, layout, drawn, reduceMotion)
    val timebase =
        remember(passage, run) {
            (run as? ScrollRun.Timed)?.let { RunTimebase(passage.timeSignature, it.quarterBpm, it.anchorNanos, 0) }
        }
    val pageScroll = remember(layout, reduceMotion) { floatArrayOf(Float.NaN) }
    val stillAnchor = remember(layout, reduceMotion) { longArrayOf(Long.MIN_VALUE) }
    Canvas(modifier) {
        val (scrollDp, lineDp) =
            if (reduceMotion) {
                stillDrawCoordinates(passage, tempo, run, layout, timebase, pageScroll, stillAnchor, frameNanos)
            } else {
                val scroll = layout.scrollDp(run.position(slide.value, timebase, frameNanos))
                drawn[0] = scroll
                scroll to layout.lineX
            }
        drawLane(scene, layout, scrollDp, lineDp)
        countIn?.let { drawRing(it, lineDp.dp.toPx(), size.height / 2, scene) }
    }
}

private fun DrawScope.drawLane(
    scene: LaneScene,
    layout: ScrollStaffLayout,
    scrollDp: Float,
    lineDp: Float,
) {
    val scheme = scene.scheme
    val stack = scene.fingers.values.maxOfOrNull { it.size } ?: 0
    val stackHeight = fingerStackHeight(stack, scene.measurer).toDp()
    val room = laneTopRoom(stackHeight, scene.texts.loop != null).toPx()
    // Blocks sit in the lane below the room reserved for finger stacks and the bracket, centred in what is left.
    val top = room + maxOf(0f, (size.height - room - BLOCK_HEIGHT_DP.dp.toPx()) / 2)
    val visible = layout.visibleRange(scrollDp)
    val firstOpen = scene.steps.indexOfFirst { it.status != StepStatus.DONE }
    translate(left = -scrollDp.dp.toPx()) {
        for (barX in layout.barLineX) {
            val x = barX.dp.toPx()
            val line = scene.colors.staffLine.copy(alpha = 0.5f)
            drawLine(line, Offset(x, top), Offset(x, top + BLOCK_HEIGHT_DP.dp.toPx()))
        }
        // A long block stays while any part of it is in view, not only its start.
        scene.rests.filter { inView(it.x, it.width, visible) }.forEach { drawRest(scene, it, top) }
        scene.blocks
            .filter { inView(it.x, it.width, visible) }
            .forEach { drawBlock(scene, it, top, it.step == firstOpen) }
        scene.texts.loop?.let {
            // Above the tallest finger stack: the lane reserved room for both, so nothing is clipped.
            val y = top - LOOP_BRACKET_GAP_DP.dp.toPx() - stackHeight.toPx()
            val end = layout.finalBarX.dp.toPx()
            drawLine(scheme.primary, Offset(0f, y), Offset(end, y), strokeWidth = LANE_LINE_WIDTH.toPx())
            drawText(
                scene.measurer.measure(it, smallStyle(scheme)),
                topLeft =
                    Offset(
                        scrollDp.dp.toPx() + TEXT_INSET_DP.dp.toPx(),
                        y - LOOP_LABEL_RISE_DP.dp.toPx(),
                    ),
            )
        }
    }
    val lineX = lineDp.dp.toPx()
    drawRect(scheme.primary, Offset(lineX - LANE_LINE_WIDTH.toPx() / 2, 0f), Size(LANE_LINE_WIDTH.toPx(), size.height))
    val foot = scene.measurer.measure(scene.texts.line, smallStyle(scheme))
    drawText(foot, topLeft = Offset(lineX + 6.dp.toPx(), size.height - foot.size.height))
}

private fun smallStyle(scheme: ColorScheme) = TextStyle(fontSize = SMALL_SP.sp, color = scheme.onSurfaceVariant)

private fun DrawScope.drawRest(
    scene: LaneScene,
    rest: LaneRest,
    top: Float,
) {
    val y = top + BLOCK_HEIGHT_DP.dp.toPx() / 2
    val start = rest.x.dp.toPx()
    drawLine(scene.scheme.outline, Offset(start, y), Offset(start + rest.width.dp.toPx(), y), LANE_LINE_WIDTH.toPx())
    drawText(
        scene.measurer.measure(scene.texts.rest, smallStyle(scene.scheme)),
        topLeft = Offset(start, y + 4.dp.toPx()),
    )
}

/** One block: plum when [current], else grey; faded once played; outlined by its live mark; short notes ticked. */
private fun DrawScope.drawBlock(
    scene: LaneScene,
    block: LaneBlock,
    top: Float,
    current: Boolean,
) {
    val scheme = scene.scheme
    val step = scene.steps[block.step]
    val ink = (if (current) scheme.onPrimary else scheme.onSurfaceVariant).copy(alpha = block.alpha(step.status))
    val origin = Offset(block.x.dp.toPx(), top)
    val size = Size(block.width.dp.toPx(), BLOCK_HEIGHT_DP.dp.toPx())
    val corner = CornerRadius(BLOCK_CORNER_DP.dp.toPx())
    val fill = if (current) scheme.primary else scheme.surfaceVariant
    drawRoundRect(fill.copy(alpha = block.alpha(step.status)), origin, size, corner)
    step.notes.firstNotNullOfOrNull { scene.liveMarks[ScoreNoteRef(block.step, it)] }?.let {
        drawRoundRect(
            it.color(step.status, scene.colors),
            origin,
            size,
            corner,
            style = Stroke(MARK_OUTLINE_WIDTH.toPx()),
        )
    }
    block.shortTicks.forEach { end ->
        val x = origin.x + end.dp.toPx()
        drawLine(ink, Offset(x, top + TICK_INSET_DP.dp.toPx()), Offset(x, top + size.height - TICK_INSET_DP.dp.toPx()))
    }
    val text =
        scene.measurer.measure(
            scene.labels.getValue(block.step),
            TextStyle(fontSize = LABEL_SP.sp, fontWeight = FontWeight.SemiBold),
        )
    drawText(
        text,
        color = ink,
        topLeft = origin + Offset(TEXT_INSET_DP.dp.toPx(), (size.height - text.size.height) / 2),
    )
    drawFingers(
        scene.fingers[block.step].orEmpty(),
        origin,
        if (current) scheme.primary else scheme.onSurfaceVariant,
        scene.measurer,
    )
}

private fun LaneBlock.alpha(status: StepStatus): Float = if (status == StepStatus.DONE) PLAYED_ALPHA else 1f

/** The text of every block; a long note's "(hold)" comes from the string resource. */
@Composable
private fun laneLabelTexts(
    blocks: List<LaneBlock>,
    hold: org.jetbrains.compose.resources.StringResource,
): Map<Int, String> =
    blocks.associate { block ->
        block.step to
            if (block.held) {
                stringResource(hold, block.label)
            } else {
                block.label
            }
    }

/** The count-in ring on the line: the meter's pulses left, or "Play next" on the last click. */
private fun DrawScope.drawRing(
    view: CountInView,
    x: Float,
    y: Float,
    scene: LaneScene,
) {
    val last = view.click == view.clicks
    val ink = scene.scheme.onPrimary
    val text =
        scene.measurer.measure(
            if (last) scene.texts.playNext else view.beatsLeftInBar.toString(),
            TextStyle(ink, LABEL_SP.sp, FontWeight.Bold),
        )
    val radius = RING_RADIUS_DP.dp.toPx()
    if (last) {
        val width = text.size.width + 2 * radius
        drawRoundRect(
            scene.scheme.primary,
            Offset(x - width / 2, y - radius),
            Size(width, 2 * radius),
            CornerRadius(radius),
        )
    } else {
        drawCircle(scene.scheme.primary, radius, Offset(x, y))
    }
    drawText(text, topLeft = Offset(x - text.size.width / 2f, y - text.size.height / 2f))
}

/** The lane for [state]: used where the staff is hidden. */
@Composable
internal fun PracticeState.NoteLaneView(
    modifier: Modifier = Modifier,
    nowNanos: (() -> Long)? = null,
    reduceMotion: Boolean = rememberReduceMotion(),
) = NoteLane(
    passage = passage,
    steps = shownSteps,
    run = scrollRun(),
    bpm = rung.bpm(passage) ?: DEFAULT_WAIT_BPM,
    countIn = countInView,
    loop = spotLoop?.bars,
    liveMarks = liveMarks,
    nowNanos = nowNanos,
    reduceMotion = reduceMotion,
    modifier = modifier,
    fingers = laneFingers,
    // The live region follows the learner's steps, not the Listen demo, so TalkBack stays quiet over the sound.
    nextFrom = steps,
)
