package pianoanchor.feature.today

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.jetbrains.compose.resources.stringResource
import pianoanchor.engine.lesson.PathUnit
import pianoanchor.feature.today.resources.Res
import pianoanchor.feature.today.resources.today_path_complete
import pianoanchor.feature.today.resources.today_path_unit
import pianoanchor.ui.shell.displayFontFamily

private val BannerMinHeight = 28.dp
private val BannerWidth = 240.dp
private val BannerTextSize = 16.sp
private val BannerStyle = TextStyle(fontFamily = null, fontWeight = FontWeight.Bold, fontSize = BannerTextSize)

/** The unit banners, each pinned to the pane's left edge while its unit is in view. */
@Composable
internal fun BannerLane(
    path: List<PathUnit>,
    complete: Boolean,
    total: Dp,
    scroll: ScrollState,
    xOf: (Int) -> Dp,
) {
    Box(modifier = Modifier.width(total).heightIn(min = BannerMinHeight)) {
        var first = 0
        for (unit in path) {
            val last = first + unit.nodes.size - 1
            StickyBanner(
                Slot(unit.nodes.first(), path.indexOf(unit), unit, first, first = true),
                courseComplete = complete && unit == path.last(),
                start = xOf(first),
                // The last unit's banner may follow the pane to the end of the row, past the bubble.
                end = if (unit == path.last()) total else xOf(last) + SlotWidth,
                scroll = scroll,
            )
            first = last + 1
        }
    }
}

/** The unit's banner: it follows the pane's left edge while the unit is in view, between [start] and [end]. */
@Composable
private fun StickyBanner(
    slot: Slot,
    courseComplete: Boolean,
    start: Dp,
    end: Dp,
    scroll: ScrollState,
) {
    val width = minOf(end - start, BannerWidth) - BubbleGap
    Column(
        modifier =
            Modifier
                .offset {
                    val startPx = start.roundToPx()
                    val lastPx = maxOf(startPx, end.roundToPx() - width.roundToPx())
                    IntOffset((scroll.value + BubbleGap.roundToPx()).coerceIn(startPx, lastPx), 0)
                }.width(width),
    ) {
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
