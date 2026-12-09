package pianoanchor.feature.practice

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.unit.dp
import pianoanchor.core.model.MidiNote
import pianoanchor.core.model.Passage
import pianoanchor.core.model.ScoreNoteRef
import pianoanchor.engine.notation.Accidental
import pianoanchor.engine.notation.Engraved
import pianoanchor.engine.notation.Staff

/**
 * The fingers of the steps in [visible]: those of treble-staff notes stacked low to high above the step's top treble
 * head, those of bass-staff notes stacked high to low below its lowest bass head (rule 3a).
 */
internal fun DrawScope.drawStaffFingers(
    painter: StaffPainter,
    scene: StaffScene,
    layout: ScrollStaffLayout,
    visible: ClosedFloatingPointRange<Float>,
    measurer: TextMeasurer,
) {
    val colors = painter.colors
    val key = scene.engraved.key
    scene.fingers.keys.forEach { i ->
        if (layout.noteX[i] !in visible) return@forEach
        val color = if (i == scene.currentStep) colors.waiting else colors.upcomingNote
        val x = layout.noteX[i].dp.toPx() - STAFF_FINGER_LEFT_DP.dp.toPx()
        val onStaff = scene.steps[i].notes.groupBy { staffOf(scene.placed, i, it) }
        fingersByStaff(scene.passage, scene.placed, i).forEach { (staff, fingers) ->
            val ys = onStaff.getValue(staff).map { painter.y(it.staffPosition(key)) }
            if (staff == Staff.TREBLE) {
                drawFingers(fingers, Offset(x, ys.min() - STAFF_FINGER_ABOVE_DP.dp.toPx()), color, measurer)
            } else {
                drawFingersBelow(fingers, Offset(x, ys.max() + STAFF_FINGER_ABOVE_DP.dp.toPx()), color, measurer)
            }
        }
    }
}

/** The fingers of step [step], low key first, split by the staff their notes are engraved on. */
internal fun fingersByStaff(
    passage: Passage,
    placed: Map<ScoreNoteRef, Pair<Staff, Accidental?>>,
    step: Int,
): Map<Staff, List<Int>> =
    passage.steps[step]
        .notes
        .sortedBy { it.pitch.number }
        .mapNotNull { n -> n.finger?.let { staffOf(placed, step, n.pitch) to it } }
        .groupBy({ it.first }, { it.second })

private fun staffOf(
    placed: Map<ScoreNoteRef, Pair<Staff, Accidental?>>,
    step: Int,
    pitch: MidiNote,
): Staff = placed[ScoreNoteRef(step, pitch)]?.first ?: Staff.TREBLE

/** The numeral's left edge sits this far left of the note head's centre, so the digit is centred on it. */
private const val STAFF_FINGER_LEFT_DP = 12

/** Clears the head's half height, so the number does not touch the head. */
private const val STAFF_FINGER_ABOVE_DP = 10

/** A finger numeral's line height as the staff box reserves it (the numeral is at most 18 sp). */
private const val STAFF_FINGER_LINE_DP = 20

/**
 * The extra height the staff box needs so the bass-staff finger stacks of [passage] stay inside it: the staff sits
 * centred, so room below it comes from growing the box by twice the overhang past the margin under the bass staff.
 */
internal fun bassFingerRoomDp(
    passage: Passage,
    engraved: Engraved,
): Float {
    val placed = placedNotes(engraved)
    val margin = (staffHeightDp(engraved) - spanDp(engraved)) / 2
    val overhang =
        passage.steps.indices.maxOfOrNull { i ->
            val bass = fingersByStaff(passage, placed, i)[Staff.BASS] ?: return@maxOfOrNull 0f
            val lowest = passage.steps[i].notes.filter { staffOf(placed, i, it.pitch) == Staff.BASS }
            val below = (BASS_BOTTOM - lowest.minOf { it.pitch.staffPosition(engraved.key) }) * STAFF_SPACE_DP / 2
            below + STAFF_FINGER_ABOVE_DP + bass.size * STAFF_FINGER_LINE_DP - margin
        } ?: 0f
    return 2 * overhang.coerceAtLeast(0f)
}

/** The distance between the top line of the top staff and the bottom line of the bottom staff, in dp. */
private fun spanDp(engraved: Engraved): Float {
    val staves = engraved.chords.map { it.staff }.toSet()
    val top = if (Staff.TREBLE in staves) TREBLE_TOP else BASS_TOP
    val bottom = if (Staff.BASS in staves) BASS_BOTTOM else TREBLE_BOTTOM
    return (top - bottom) * STAFF_SPACE_DP / 2
}
