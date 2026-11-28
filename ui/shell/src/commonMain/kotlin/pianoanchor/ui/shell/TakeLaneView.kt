package pianoanchor.ui.shell

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import pianoanchor.engine.progress.LaneDot

private val LaneHeight = 20.dp
private val DotRadius = 5.dp

/**
 * The timing lane of a take: a dot per played note along the take's length, blue on the beat and timing orange off
 * it. TalkBack reads [description]. Shared by Progress ("Day 1 vs today") and the Songs takes sheet.
 */
@Composable
public fun TakeLaneView(
    dots: List<LaneDot>,
    description: String,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.pianoAnchorColors
    val track = MaterialTheme.colorScheme.outlineVariant
    Canvas(
        modifier =
            modifier
                .fillMaxWidth()
                .height(LaneHeight)
                .clearAndSetSemantics { contentDescription = description },
    ) {
        val radius = DotRadius.toPx()
        val span = (dots.maxOfOrNull { it.offsetMs } ?: 0L).coerceAtLeast(1L)
        val width = size.width - 2 * radius
        val y = size.height / 2
        drawLine(track, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
        dots.forEach { dot ->
            val x = radius + width * dot.offsetMs / span
            drawCircle(if (dot.onBeat) colors.correct else colors.timing, radius, Offset(x, y))
        }
    }
}
