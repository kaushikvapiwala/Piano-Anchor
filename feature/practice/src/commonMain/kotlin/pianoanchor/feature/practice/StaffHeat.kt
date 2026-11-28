package pianoanchor.feature.practice

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import pianoanchor.ui.shell.PianoAnchorColors

/**
 * The bar heat a staff shows: the background [alphas] of each bar (0 = untinted), and the [tag] written above bar
 * [tagBar] (0-based; none when null).
 */
internal data class StaffHeat(
    val alphas: List<Float>,
    val tagBar: Int?,
    val tag: String,
)

/**
 * Tints each bar of [heat] behind the staff (the timing colour at the bar's alpha) between the staff's [span] and
 * writes the heat's tag, in [tagStyle], above its worst bar. A bar runs from the time signature (the clef's side is
 * left clear) to its bar line.
 */
internal fun DrawScope.drawHeat(
    heat: StaffHeat,
    layout: StaffLayout,
    colors: PianoAnchorColors,
    measurer: TextMeasurer,
    tagStyle: TextStyle,
    span: ClosedFloatingPointRange<Float>,
) {
    val firstX = (CLEF_AREA_DP + layout.keyWidth + TIME_SIGNATURE_AREA_DP).dp.toPx()
    val ends = layout.barLineX.map { it.dp.toPx() } + layout.finalBarX.dp.toPx()
    heat.alphas.forEachIndexed { bar, alpha ->
        val left = if (bar == 0) firstX else ends[bar - 1]
        val right = ends[bar]
        if (alpha > 0f) {
            drawRect(
                colors.timing.copy(alpha = alpha),
                Offset(left, span.start),
                Size(
                    right - left,
                    span.endInclusive - span.start,
                ),
            )
        }
        if (bar == heat.tagBar) {
            val tag = measurer.measure(heat.tag, tagStyle)
            centered(tag, Offset((left + right) / 2, span.start - HEAT_TAG_GAP.toPx()))
        }
    }
}

/** The gap from the staff's top line to the middle of the heat tag above it. */
private val HEAT_TAG_GAP = 20.dp
