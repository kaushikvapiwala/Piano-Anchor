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
import androidx.compose.foundation.layout.wrapContentWidth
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
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import pianoanchor.engine.lesson.NodeState
import pianoanchor.engine.lesson.PathNode
import pianoanchor.engine.lesson.PathUnit
import pianoanchor.feature.today.resources.Res
import pianoanchor.feature.today.resources.today_path_complete
import pianoanchor.feature.today.resources.today_path_here_chip
import pianoanchor.feature.today.resources.today_path_more_songs
import pianoanchor.feature.today.resources.today_path_unit
import pianoanchor.ui.shell.displayFontFamily
import kotlin.math.roundToInt

internal val NodeSize = 56.dp
internal val HereSize = 72.dp
private val WaveOffset = 36.dp
private val SlotWidth = 104.dp
private val NodeAreaHeight = HereSize + WaveOffset * 2
internal val LineWidth = 4.dp
private val BannerMinHeight = 28.dp
private val StartPadding = 16.dp
private val EndSlotWidth = 160.dp
internal val BubbleGap = 8.dp
private val BubbleWidth = 320.dp
private val BannerTextSize = 16.sp
private val BannerStyle = TextStyle(fontFamily = null, fontWeight = FontWeight.Bold, fontSize = BannerTextSize)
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
 * The course as a row that scrolls left to right: a banner above the first node of each unit, a node per concept on a
 * gentle wave joined by a line (solid up to "you are here", dotted after), and [hero] (today's session) in a bubble
 * above the "you are here" node (above the last node once the course is done). Opens with that node at 40 % of the
 * pane's width; a chip brings it back from off-screen. Nothing animates but the chip's scroll, so screenshots stay
 * still.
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
    val complete = hereIndex == null
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val viewportPx = constraints.maxWidth
        val density = LocalDensity.current
        val anchorCenterPx = with(density) { (StartPadding + SlotWidth * anchorIndex + SlotWidth / 2).toPx() }
        val target = (anchorCenterPx - viewportPx * HERE_AT_FRACTION).roundToInt().coerceAtLeast(0)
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
            // The end slot is wide enough for a bubble anchored on the last node to get its full width.
            val endWidth = maxOf(EndSlotWidth, BubbleWidth - SlotWidth)
            val total = StartPadding + SlotWidth * slots.size + endWidth
            Row(modifier = Modifier.width(total).heightIn(min = BannerMinHeight).padding(start = StartPadding)) {
                for (slot in slots) {
                    Box(Modifier.width(SlotWidth)) {
                        if (slot.first) UnitBanner(slot, complete && slot.unit == path.last())
                    }
                }
            }
            if (hero != null) {
                Box(Modifier.width(total).padding(vertical = 4.dp)) {
                    // The bubble's left edge is the anchor node's slot edge, so the node sits under its left part.
                    Box(Modifier.padding(start = StartPadding + SlotWidth * anchorIndex).width(BubbleWidth)) { hero() }
                }
            }
            Row(modifier = Modifier.padding(start = StartPadding)) {
                for (slot in slots) {
                    NodeSlot(slot, slots, hereIndex, onOpenLesson)
                }
                Box(Modifier.width(endWidth).height(NodeAreaHeight), contentAlignment = Alignment.Center) {
                    TextButton(onClick = onMoreSongs, modifier = Modifier.heightIn(min = TouchTarget)) {
                        Text(stringResource(Res.string.today_path_more_songs))
                    }
                }
            }
        }
        offScreen?.let { side -> HereChip(side, onClick = { scope.launch { scroll.animateScrollTo(target) } }) }
    }
}

@Composable
private fun UnitBanner(
    slot: Slot,
    courseComplete: Boolean,
) {
    val width = SlotWidth * slot.unit.nodes.size - BubbleGap
    Column(modifier = Modifier.wrapContentWidth(Alignment.Start, unbounded = true).width(width)) {
        Text(
            stringResource(Res.string.today_path_unit, slot.unitNumber, slot.unit.title),
            style = BannerStyle.copy(fontFamily = displayFontFamily),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (courseComplete) {
            Text(
                stringResource(Res.string.today_path_complete),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

/** One node on its wave, with the line to the next node drawn behind it. */
@Composable
private fun NodeSlot(
    slot: Slot,
    slots: List<Slot>,
    hereIndex: Int?,
    onOpenLesson: (String) -> Unit,
) {
    val plum = MaterialTheme.colorScheme.primary
    val divider = MaterialTheme.colorScheme.outlineVariant
    val hasNext = slot.index < slots.lastIndex
    val solid = hereIndex == null || slot.index < hereIndex
    Box(
        modifier =
            Modifier
                .width(SlotWidth)
                .height(NodeAreaHeight)
                .drawBehind {
                    if (hasNext) {
                        val centerY = size.height / 2
                        val from = Offset(size.width / 2, centerY + waveOf(slot.index).toPx())
                        val to = Offset(size.width * 3 / 2, centerY + waveOf(slot.index + 1).toPx())
                        drawLine(
                            color = if (solid) plum else divider,
                            start = from,
                            end = to,
                            strokeWidth = LineWidth.toPx(),
                            pathEffect = if (solid) null else PathEffect.dashPathEffect(dashOf(density)),
                        )
                    }
                },
        contentAlignment = Alignment.Center,
    ) {
        NodeView(slot, onOpenLesson, Modifier.offset(y = waveOf(slot.index)))
    }
}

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
