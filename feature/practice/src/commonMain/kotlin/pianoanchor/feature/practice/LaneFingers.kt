package pianoanchor.feature.practice

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private const val FINGER_SP = 13

/** The numbers grow with the font scale only up to 18 sp at scale 1, so they keep clear of the block letters. */
private const val FINGER_MAX_DP = 18
private const val FINGER_GAP_DP = 2
private const val FINGER_INSET_DP = 8

/** The [fingers] of a lane block stacked low to high above its [origin] (its top left), in [color], at most 18 sp. */
internal fun DrawScope.drawFingers(
    fingers: List<Int>,
    origin: Offset,
    color: Color,
    measurer: TextMeasurer,
) {
    val style = fingerStyle(color)
    var bottom = origin.y - FINGER_GAP_DP.dp.toPx()
    fingers.forEach { finger ->
        val text = measurer.measure(finger.toString(), style)
        bottom -= text.size.height
        drawText(text, topLeft = Offset(origin.x + FINGER_INSET_DP.dp.toPx(), bottom))
    }
}

/** The [fingers] (low to high) stacked high to low, reading downwards, from [origin] (top of the first), in [color]. */
internal fun DrawScope.drawFingersBelow(
    fingers: List<Int>,
    origin: Offset,
    color: Color,
    measurer: TextMeasurer,
) {
    val style = fingerStyle(color)
    var top = origin.y
    fingers.asReversed().forEach { finger ->
        val text = measurer.measure(finger.toString(), style)
        drawText(text, topLeft = Offset(origin.x + FINGER_INSET_DP.dp.toPx(), top))
        top += text.size.height
    }
}

/** How far a stack of [count] finger numbers reaches above its block, gap included, as [drawFingers] draws it. */
internal fun DrawScope.fingerStackHeight(
    count: Int,
    measurer: TextMeasurer,
): Float =
    if (count == 0) {
        0f
    } else {
        FINGER_GAP_DP.dp.toPx() + count * measurer.measure("0", fingerStyle(Color.Unspecified)).size.height
    }

private fun DrawScope.fingerStyle(color: Color) =
    TextStyle(color, minOf(FINGER_SP.sp.toPx(), FINGER_MAX_DP.dp.toPx()).toSp(), FontWeight.Medium)

/**
 * Top room the lane reserves above its blocks: the tallest finger stack in view, plus, when a spot loop is on, the
 * bracket gap, its stroke and the label above it. A passage with no fingers and no loop reserves nothing.
 */
internal fun laneTopRoom(
    tallestStack: Dp,
    looped: Boolean,
): Dp = if (looped) tallestStack + LOOP_BRACKET_GAP_DP.dp + LANE_LINE_WIDTH + LOOP_LABEL_RISE_DP.dp else tallestStack
