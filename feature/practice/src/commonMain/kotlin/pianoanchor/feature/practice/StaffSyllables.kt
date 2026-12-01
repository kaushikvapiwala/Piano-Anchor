package pianoanchor.feature.practice

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** How far below the bottom staff's lowest line count syllables sit, in dp (below middle C and cursor overhang). */
private val SYLLABLE_BELOW = 34.dp

/** Extra spacing below pedal marks when a passage with pedal lines shows count syllables, in dp. */
private val SYLLABLE_BELOW_PEDAL = 4.dp

/** The count syllables under the staff during tap runs, measured once in the staff label style. */
@Composable
internal fun rememberSyllables(
    syllables: List<Pair<Int, String>>,
    measurer: TextMeasurer,
    color: Color,
): List<Pair<Int, TextLayoutResult>> =
    remember(syllables, measurer, color) {
        if (syllables.isEmpty()) {
            emptyList()
        } else {
            val style = TextStyle(color, TAG_SP.sp, FontWeight.SemiBold)
            syllables.map { (tick, text) -> tick to measurer.measure(text, style) }
        }
    }

/** Count syllables aligned with each note/rest tick under the bottom staff during tap runs. */
internal fun DrawScope.drawSyllables(
    syllables: List<Pair<Int, TextLayoutResult>>,
    hasPedal: Boolean,
    staffBottomY: Float,
    layout: ScrollStaffLayout,
    visible: ClosedFloatingPointRange<Float>,
) {
    if (syllables.isEmpty()) return
    val offsetPx =
        if (hasPedal) {
            PEDAL_SPACE_DP.dp.toPx() + SYLLABLE_BELOW_PEDAL.toPx()
        } else {
            SYLLABLE_BELOW.toPx()
        }
    val y = staffBottomY + offsetPx
    for ((tick, text) in syllables) {
        val xDp = layout.x(tick.toDouble())
        if (xDp in visible) centered(text, Offset(xDp.dp.toPx(), y))
    }
}
