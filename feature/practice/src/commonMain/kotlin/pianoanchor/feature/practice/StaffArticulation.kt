package pianoanchor.feature.practice

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import pianoanchor.core.model.ScoreNoteRef
import pianoanchor.engine.notation.Engraved
import pianoanchor.engine.notation.EngravedChord
import pianoanchor.engine.notation.Staff
import pianoanchor.engine.notation.StemDirection

/** Radius of a staccato dot, in dp: a quarter of a staff space, as large as an augmentation dot. */
private const val STACCATO_RADIUS_DP = STAFF_SPACE_DP / 4

/** Stroke of a slur arc, in dp: thin, like a stem. */
private const val SLUR_WIDTH_DP = 1.5f

/** The arc rises this fraction of its span, at most [SLUR_MAX_RISE_DP], in dp. */
private const val SLUR_RISE_PER_SPAN = 0.12f
private const val SLUR_MAX_RISE_DP = 20f

/** A slur's ends sit this many half spaces beyond the farthest head under it, clear of a staccato dot. */
private const val SLUR_CLEARANCE_POSITIONS = 3

/** A staccato dot sits one half space beyond a head on a line, two (the next space) beyond a head in a space. */
private const val DOT_FROM_LINE_HEAD = 1
private const val DOT_FROM_SPACE_HEAD = 2

/** The staccato dot of chord [chord] (an index into the engraved chords) centred at [x], at staff [position]. */
internal data class StaccatoDot(
    val chord: Int,
    val x: Float,
    val position: Int,
)

/**
 * One slur arc from [x1] to [x2] (dp) with both ends at staff [position], bulging [above] or below; it joins the steps
 * [firstStep] to [lastStep].
 */
internal data class SlurShape(
    val x1: Float,
    val x2: Float,
    val position: Int,
    val above: Boolean,
    val firstStep: Int,
    val lastStep: Int,
)

/**
 * The staccato dots and slur arcs of [engraved], over steps drawn at [noteX]. A dot sits on the notehead side opposite
 * the stem, centred on the head, half a space away (the next space when the head is in a space, so it is clear of the
 * line); a slur runs over the treble chords it joins: below when every stem under it points up, else above.
 */
internal fun articulationShapes(
    engraved: Engraved,
    noteX: List<Float>,
): Pair<List<StaccatoDot>, List<SlurShape>> {
    val dots =
        engraved.chords.mapIndexedNotNull { i, chord ->
            if (!chord.staccato) return@mapIndexedNotNull null
            val positions = chord.notes.map { it.pitch.staffPosition(engraved.key) }
            val below = chord.stem == StemDirection.UP
            val head = if (below) positions.min() else positions.max()
            val away = if (head % 2 == 0) DOT_FROM_LINE_HEAD else DOT_FROM_SPACE_HEAD
            StaccatoDot(i, noteX[chord.stepIndex], if (below) head - away else head + away)
        }
    val slurs =
        engraved.slurs.filter { it.staff == Staff.TREBLE }.map { slur ->
            val chords =
                engraved.chords.filter { it.staff == slur.staff && it.onsetTicks in slur.fromTicks..slur.toTicks }
            val above = !chords.all { it.stem == StemDirection.UP }
            val positions = chords.flatMap { chord -> chord.notes.map { it.pitch.staffPosition(engraved.key) } }
            SlurShape(
                x1 = noteX[chords.first().stepIndex],
                x2 = noteX[chords.last().stepIndex],
                position =
                    if (above) {
                        positions.max() + SLUR_CLEARANCE_POSITIONS
                    } else {
                        positions.min() -
                            SLUR_CLEARANCE_POSITIONS
                    },
                above = above,
                firstStep = chords.first().stepIndex,
                lastStep = chords.last().stepIndex,
            )
        }
    return dots to slurs
}

/**
 * Draws the staccato dots and slur arcs of the painter's layout that fall in [visible]: dots in their chord's colour,
 * arcs in the colour of the first step not yet done. With [revealed] set (recall) only fully revealed chords draw.
 */
internal fun StaffPainter.drawArticulations(
    steps: List<StepView>,
    liveMarks: Map<ScoreNoteRef, LiveMark>,
    visible: ClosedFloatingPointRange<Float>,
    revealed: Set<ScoreNoteRef>?,
) {
    drawDots(steps, liveMarks, visible, revealed)
    drawSlurs(steps, visible, revealed)
}

/** Whether every notehead of [chord] is revealed ([revealed] null: all are). */
private fun EngravedChord.isRevealed(revealed: Set<ScoreNoteRef>?) =
    revealed == null || notes.all { ScoreNoteRef(stepIndex, it.pitch) in revealed }

private fun StaffPainter.drawDots(
    steps: List<StepView>,
    liveMarks: Map<ScoreNoteRef, LiveMark>,
    visible: ClosedFloatingPointRange<Float>,
    revealed: Set<ScoreNoteRef>?,
) {
    layout.dots.forEach { dot ->
        val chord = engraved.chords[dot.chord]
        if (dot.x !in visible || !chord.isRevealed(revealed)) return@forEach
        val ref = ScoreNoteRef(chord.stepIndex, chord.notes.first().pitch)
        val color = liveMarks[ref].color(steps[chord.stepIndex].status, colors)
        with(scope) { drawCircle(color, STACCATO_RADIUS_DP.dp.toPx(), Offset(dot.x.dp.toPx(), y(dot.position))) }
    }
}

private fun StaffPainter.drawSlurs(
    steps: List<StepView>,
    visible: ClosedFloatingPointRange<Float>,
    revealed: Set<ScoreNoteRef>?,
) {
    layout.slurs.forEach { slur ->
        if (slur.x2 < visible.start || slur.x1 > visible.endInclusive) return@forEach
        val under = engraved.chords.filter { it.staff == Staff.TREBLE && it.stepIndex in slur.firstStep..slur.lastStep }
        if (under.any { !it.isRevealed(revealed) }) return@forEach
        val statuses = (slur.firstStep..slur.lastStep).map { steps[it].status }
        val color = (statuses.firstOrNull { it != StepStatus.DONE } ?: StepStatus.DONE).color(colors)
        with(scope) {
            val x1 = slur.x1.dp.toPx()
            val x2 = slur.x2.dp.toPx()
            val edge = y(slur.position)
            val rise = minOf((x2 - x1) * SLUR_RISE_PER_SPAN, SLUR_MAX_RISE_DP.dp.toPx())
            val control = Offset((x1 + x2) / 2, if (slur.above) edge - 2 * rise else edge + 2 * rise)
            val arc =
                Path().apply {
                    moveTo(x1, edge)
                    quadraticTo(control.x, control.y, x2, edge)
                }
            drawPath(arc, color, style = Stroke(SLUR_WIDTH_DP.dp.toPx()))
        }
    }
}
