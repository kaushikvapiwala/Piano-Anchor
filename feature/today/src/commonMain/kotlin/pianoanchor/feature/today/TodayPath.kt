package pianoanchor.feature.today

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AssistChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import pianoanchor.engine.lesson.NodeState
import pianoanchor.engine.lesson.PathNode
import pianoanchor.engine.lesson.PathUnit
import pianoanchor.feature.today.resources.Res
import pianoanchor.feature.today.resources.today_path_here_chip
import pianoanchor.feature.today.resources.today_path_more_songs
import kotlin.math.roundToInt

internal val NodeSize = 56.dp
internal val HereSize = 72.dp
private val WaveOffset = 36.dp
internal val SlotWidth = 104.dp
internal val NodeAreaHeight = HereSize + WaveOffset * 2
internal val LineWidth = 4.dp
private val StartPadding = 16.dp
private val EndSlotWidth = 160.dp
internal val BubbleGap = 8.dp
private val BubbleWidth = 320.dp
private val BubbleSlotWidth = BubbleWidth + BubbleGap * 2
internal val LabelWidth = 96.dp
private val LabelSpace = 36.dp
private val SlotHeight = NodeAreaHeight + LabelSpace
private const val HERE_AT_FRACTION = 0.4f
private const val DASH_LENGTH_DP = 8f

/** One node in the flat row of the path: its place in the whole path and in its unit. */
internal data class Slot(
    val node: PathNode,
    val unitNumber: Int,
    val unit: PathUnit,
    val index: Int,
    val first: Boolean,
)

/**
 * The course as a row that scrolls left to right: a node per concept on a gentle wave, each with its title under it,
 * joined by a line (solid up to "you are here", dotted after); a unit banner that stays at the pane's left edge while
 * its unit is in view; and [hero] (today's session) in a bubble just right of the "you are here" node (of the last
 * node once the course is done). Opens with that node at 40 % of the pane's width, or as far left as the bubble needs
 * to fit; a chip brings it back from off-screen. Nothing animates but the chip's scroll, so screenshots stay still.
 */
@Composable
internal fun CoursePathPane(
    path: List<PathUnit>,
    onOpenLesson: (String) -> Unit,
    onMoreSongs: () -> Unit,
    modifier: Modifier = Modifier,
    hero: (@Composable () -> Unit)? = null,
) {
    if (path.isEmpty()) {
        // Nothing to draw: the session hero stands alone.
        Box(modifier) { hero?.invoke() }
    } else {
        CoursePathRow(path, onOpenLesson, onMoreSongs, modifier, hero)
    }
}

@Composable
private fun CoursePathRow(
    path: List<PathUnit>,
    onOpenLesson: (String) -> Unit,
    onMoreSongs: () -> Unit,
    modifier: Modifier,
    hero: (@Composable () -> Unit)?,
) {
    val slots =
        path
            .flatMapIndexed { unitNumber, unit ->
                unit.nodes.mapIndexed { i, node -> Slot(node, unitNumber, unit, 0, first = i == 0) }
            }.mapIndexed { index, slot -> slot.copy(index = index) }
    val hereIndex = slots.indexOfFirst { it.node.state == NodeState.HERE }.takeIf { it >= 0 }
    val anchorIndex = hereIndex ?: slots.lastIndex
    val bubbleSlot = if (hero != null) BubbleSlotWidth else 0.dp

    // Where slot [index] starts: the bubble's slot sits right after the anchor node.
    fun xOf(index: Int): Dp = StartPadding + SlotWidth * index + if (index > anchorIndex) bubbleSlot else 0.dp
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val viewportPx = constraints.maxWidth
        val density = LocalDensity.current
        val anchorCenterPx = with(density) { (xOf(anchorIndex) + SlotWidth / 2).toPx() }
        val bubbleRightPx = with(density) { (xOf(anchorIndex) + SlotWidth + bubbleSlot).toPx() }
        val target =
            maxOf(
                anchorCenterPx - viewportPx * HERE_AT_FRACTION,
                bubbleRightPx - viewportPx,
            ).roundToInt().coerceAtLeast(0)
        LaunchedEffect(anchorIndex, viewportPx) { scroll.scrollTo(target) }
        val offScreen by remember(anchorCenterPx, viewportPx) {
            derivedStateOf {
                when {
                    anchorCenterPx < scroll.value -> Alignment.CenterStart
                    anchorCenterPx > scroll.value + viewportPx -> Alignment.CenterEnd
                    else -> null
                }
            }
        }
        Column(modifier = Modifier.horizontalScroll(scroll)) {
            val total = StartPadding + SlotWidth * slots.size + bubbleSlot + EndSlotWidth
            BannerLane(path, hereIndex == null, total, scroll, ::xOf)
            NodeRow(slots, hereIndex, anchorIndex, hero, onOpenLesson, onMoreSongs)
        }
        offScreen?.let { side -> HereChip(side, onClick = { scope.launch { scroll.animateScrollTo(target) } }) }
    }
}

/** The nodes in a row, the bubble's slot after the anchor node and the "More songs" link at the end. */
@Composable
private fun NodeRow(
    slots: List<Slot>,
    hereIndex: Int?,
    anchorIndex: Int,
    hero: (@Composable () -> Unit)?,
    onOpenLesson: (String) -> Unit,
    onMoreSongs: () -> Unit,
) {
    Row(modifier = Modifier.padding(start = StartPadding)) {
        for (slot in slots) {
            val bubbleNext = hero != null && slot.index == anchorIndex
            NodeSlot(slot, slots, hereIndex, gapAfter = bubbleNext, onOpenLesson)
            if (hero != null && bubbleNext) BubbleSlot(slot, slots, solid = hereIndex == null, hero)
        }
        Box(Modifier.width(EndSlotWidth).height(SlotHeight), contentAlignment = Alignment.TopCenter) {
            TextButton(
                onClick = onMoreSongs,
                modifier = Modifier.offset(y = NodeAreaHeight / 2 - TouchTarget / 2).heightIn(min = TouchTarget),
            ) {
                Text(stringResource(Res.string.today_path_more_songs))
            }
        }
    }
}

/** One node on its wave, with the line to the next node drawn behind it. */
@Composable
private fun NodeSlot(
    slot: Slot,
    slots: List<Slot>,
    hereIndex: Int?,
    gapAfter: Boolean,
    onOpenLesson: (String) -> Unit,
) {
    val style = lineStyle(solid = hereIndex == null || slot.index < hereIndex)
    val hasNext = slot.index < slots.lastIndex
    Box(
        modifier =
            Modifier
                .width(SlotWidth)
                .height(SlotHeight)
                .drawBehind {
                    if (hasNext) {
                        val from = Offset(size.width / 2, lineY(slot.index))
                        // Before the bubble's slot the line runs level to the slot's edge; the bubble's slot goes on.
                        val to =
                            if (gapAfter) {
                                Offset(size.width, from.y)
                            } else {
                                Offset(
                                    size.width * 3 / 2,
                                    lineY(slot.index + 1),
                                )
                            }
                        style.draw(this, from, to)
                    }
                },
        contentAlignment = Alignment.TopCenter,
    ) {
        NodeView(slot, onOpenLesson, waveOf(slot.index))
    }
}

/** The room right of the anchor node: [hero] in a bubble, with the line behind it to the next node. */
@Composable
private fun BubbleSlot(
    anchor: Slot,
    slots: List<Slot>,
    solid: Boolean,
    hero: @Composable () -> Unit,
) {
    val style = lineStyle(solid)
    val hasNext = anchor.index < slots.lastIndex
    Box(
        modifier =
            Modifier
                .width(BubbleSlotWidth)
                .heightIn(min = SlotHeight)
                .drawBehind {
                    if (hasNext) {
                        style.draw(
                            this,
                            Offset(0f, lineY(anchor.index)),
                            Offset(
                                size.width + SlotWidth.toPx() / 2,
                                lineY(anchor.index + 1),
                            ),
                        )
                    }
                }.padding(horizontal = BubbleGap),
    ) {
        Box(Modifier.width(BubbleWidth)) { hero() }
    }
}

/** How the line before a node is drawn: solid plum up to "you are here", dotted divider colour after. */
private class LineStyle(
    private val color: Color,
    private val solid: Boolean,
) {
    fun draw(
        scope: DrawScope,
        from: Offset,
        to: Offset,
    ) {
        scope.drawLine(
            color = color,
            start = from,
            end = to,
            strokeWidth = with(scope) { LineWidth.toPx() },
            pathEffect = if (solid) null else PathEffect.dashPathEffect(dashOf(scope.density)),
        )
    }
}

@Composable
private fun lineStyle(solid: Boolean) =
    LineStyle(if (solid) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, solid)

private fun DrawScope.lineY(index: Int): Float = (NodeAreaHeight / 2 + waveOf(index)).toPx()

private fun dashOf(density: Float) = floatArrayOf(DASH_LENGTH_DP * density, DASH_LENGTH_DP * density)

/** Nodes alternate above and below the line's centre. */
private fun waveOf(index: Int): Dp = if (index % 2 == 0) -WaveOffset else WaveOffset

@Composable
private fun BoxScope.HereChip(
    side: Alignment,
    onClick: () -> Unit,
) {
    AssistChip(
        onClick = onClick,
        label = { Text(stringResource(Res.string.today_path_here_chip)) },
        modifier = Modifier.align(side).padding(horizontal = 8.dp).heightIn(min = TouchTarget),
    )
}
