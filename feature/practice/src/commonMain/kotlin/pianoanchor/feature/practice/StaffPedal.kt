package pianoanchor.feature.practice

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.dp
import pianoanchor.engine.notation.Engraved
import pianoanchor.engine.notation.Staff
import pianoanchor.ui.shell.drawPedalLine

/** How far below its staff's bottom line the pedal line runs (clear of the play line's overhang). */
internal val PEDAL_BELOW = 28.dp

/** The staff position of the bottom line of the staff the pedal lines hang under. */
internal fun Engraved.pedalBase(): Int = if (pedalStaff == Staff.TREBLE) TREBLE_BOTTOM else BASS_BOTTOM

/** The height a staff with pedal lines gains: [PEDAL_BELOW] plus the 10 dp tick that rises from the line. */
internal const val PEDAL_SPACE_DP = 38f

/** The pedal lines of [layout] at [lineY], under the staff the engraving names. */
internal fun DrawScope.drawPedalMarks(
    layout: StaffLayout,
    color: Color,
    lineY: Float,
) = layout.pedal.forEach { line ->
    drawPedalLine(color, lineY, line.x1.dp.toPx(), line.x2.dp.toPx(), line.notchXs.map { it.dp.toPx() })
}
