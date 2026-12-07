package pianoanchor.feature.practice

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private const val FINGER_SP = 13
private const val FINGER_GAP_DP = 2
private const val FINGER_INSET_DP = 8

/** The [fingers] of a lane block stacked low to high above its [origin] (its top left), in [color]. */
internal fun DrawScope.drawFingers(
    fingers: List<Int>,
    origin: Offset,
    color: Color,
    measurer: TextMeasurer,
) {
    var bottom = origin.y - FINGER_GAP_DP.dp.toPx()
    fingers.forEach { finger ->
        val text = measurer.measure(finger.toString(), TextStyle(color, FINGER_SP.sp, FontWeight.Medium))
        bottom -= text.size.height
        drawText(text, topLeft = Offset(origin.x + FINGER_INSET_DP.dp.toPx(), bottom))
    }
}
