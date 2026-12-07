package pianoanchor.feature.practice

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.unit.dp

/** The fingers of the steps in [visible], stacked low to high above each step's top note head (rule 3a). */
internal fun DrawScope.drawStaffFingers(
    painter: StaffPainter,
    scene: StaffScene,
    layout: ScrollStaffLayout,
    visible: ClosedFloatingPointRange<Float>,
    measurer: TextMeasurer,
) {
    val colors = painter.colors
    scene.fingers.forEach { (i, fingers) ->
        if (layout.noteX[i] !in visible) return@forEach
        val top = scene.steps[i].notes.minOf { painter.y(it.staffPosition(scene.engraved.key)) }
        drawFingers(
            fingers,
            Offset(layout.noteX[i].dp.toPx() - STAFF_FINGER_LEFT_DP.dp.toPx(), top - STAFF_FINGER_ABOVE_DP.dp.toPx()),
            if (i == scene.currentStep) colors.waiting else colors.upcomingNote,
            measurer,
        )
    }
}

/** The numeral's left edge sits this far left of the note head's centre, so the digit is centred on it. */
private const val STAFF_FINGER_LEFT_DP = 12

/** Clears the head's half height, so the number does not touch the head. */
private const val STAFF_FINGER_ABOVE_DP = 10
