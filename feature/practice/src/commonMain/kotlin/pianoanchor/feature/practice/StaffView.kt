package pianoanchor.feature.practice

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringArrayResource
import org.jetbrains.compose.resources.stringResource
import pianoanchor.core.model.KeySignature
import pianoanchor.core.model.MidiNote
import pianoanchor.core.model.Passage
import pianoanchor.core.model.ScoreNoteRef
import pianoanchor.core.model.TimeSignature
import pianoanchor.engine.notation.Accidental
import pianoanchor.engine.notation.Engraved
import pianoanchor.engine.notation.EngravedChord
import pianoanchor.engine.notation.Engraving
import pianoanchor.engine.notation.NoteValue
import pianoanchor.engine.notation.Staff
import pianoanchor.feature.practice.resources.Res
import pianoanchor.feature.practice.resources.practice_chord_join
import pianoanchor.feature.practice.resources.practice_legend_correct
import pianoanchor.feature.practice.resources.practice_legend_waiting
import pianoanchor.feature.practice.resources.practice_list_join
import pianoanchor.feature.practice.resources.practice_major_keys
import pianoanchor.feature.practice.resources.practice_staff_bass
import pianoanchor.feature.practice.resources.practice_staff_cursor
import pianoanchor.feature.practice.resources.practice_staff_done
import pianoanchor.feature.practice.resources.practice_staff_grand
import pianoanchor.feature.practice.resources.practice_staff_memory
import pianoanchor.feature.practice.resources.practice_staff_pedal
import pianoanchor.feature.practice.resources.practice_staff_pedal_each_bar
import pianoanchor.feature.practice.resources.practice_staff_short
import pianoanchor.feature.practice.resources.practice_staff_slurred
import pianoanchor.feature.practice.resources.practice_staff_treble
import pianoanchor.feature.practice.resources.practice_staff_waiting
import pianoanchor.feature.practice.resources.practice_time_key
import pianoanchor.feature.practice.resources.practice_time_signature
import pianoanchor.ui.shell.PianoAnchorColors
import pianoanchor.ui.shell.displayFontFamily
import pianoanchor.ui.shell.notationFontFamily
import pianoanchor.ui.shell.pianoAnchorColors

private const val STAFF_LINES = 5
private val LINE_GAP = STAFF_SPACE_DP.dp
private val LINE_WIDTH = 1.5.dp
private val NOTEHEAD = 19.dp to 14.dp
private val HOLLOW_RING = 2.5.dp
private val THICK_BAR_WIDTH = 3.dp
private val DOUBLE_BAR_SPACE = 3.dp
private const val NOTEHEAD_ANGLE = -18f
private val LEDGER_HALF_WIDTH = 15.dp
private val CURSOR_WIDTH = 3.dp
private val CURSOR_GAP = 22.dp
private const val CURSOR_ALPHA = 0.85f
private val ACCIDENTAL_GAP = 22.dp

/** The most sharps or flats a key signature has: the offset into the array of major keys, which starts at 7 flats. */
private const val MAX_ACCIDENTALS = 7
private val CLEF_LEFT = 6.dp

/** SMuFL code points of the Bravura glyphs the staff draws (https://w3c.github.io/smufl/latest/). */
private const val G_CLEF = "\uE050"
private const val F_CLEF = "\uE062"
private const val SHARP = "\uE262"
private const val FLAT = "\uE260"
private const val NATURAL = "\uE261"
private const val FLAG_EIGHTH_UP = "\uE240"
private const val FLAG_EIGHTH_DOWN = "\uE241"
private const val FLAG_SIXTEENTH_UP = "\uE242"
private const val FLAG_SIXTEENTH_DOWN = "\uE243"
private const val REST_WHOLE = "\uE4E3"
private const val REST_HALF = "\uE4E4"
private const val REST_QUARTER = "\uE4E5"
private const val REST_EIGHTH = "\uE4E6"
private const val REST_SIXTEENTH = "\uE4E7"
private const val AUGMENTATION_DOT = "\uE1E7"

/** One Bravura em is four staff spaces (the SMuFL rule). */
private const val EM_SPACES = 4

/** Extra height of the cursor above and below the staff lines it spans, in dp. */
private val CURSOR_OVERHANG = 23.dp
internal const val TAG_SP = 11
internal val TAG_GAP = 20.dp

/** The gap between a chord symbol's foot and the treble staff's top line. */
private val SYMBOL_ABOVE = 10.dp

/** Staff positions (half spaces above E4) of each staff's bottom and top line; ledger lines start beyond them. */
internal const val TREBLE_BOTTOM = 0
internal const val TREBLE_TOP = 8
internal const val BASS_BOTTOM = -12
internal const val BASS_TOP = -4

/** The treble clef curls round the G line (position 2); the bass clef's dots sit either side of the F line (-6). */
private const val G_LINE = 2
private const val F_LINE = -6

/** Positions above a staff's bottom line: its middle line (rests centre on it) and the line a whole rest hangs from. */
private const val MIDDLE_ABOVE_BOTTOM = 4
private const val WHOLE_REST_ABOVE_BOTTOM = 6

/** Positions above a staff's bottom line the time signature's numbers centre on: the upper and lower halves. */
private const val TIME_TOP_ABOVE_BOTTOM = 6
private const val TIME_BOTTOM_ABOVE_BOTTOM = 2

/**
 * The staff of [passage] as [Engraving] writes it: the staves that carry notes (treble, bass or both as a grand
 * staff), each with its clef, key signature and time signature; one notehead (or stacked chord) per step spaced by
 * onset ([staffLayout]) and coloured by the matching [steps] entry's [StepStatus], hollow from a half note up, with
 * stems, flags, beams, augmentation dots, accidentals and rests; bar lines and a final double bar, a cursor left of
 * the waiting step and a legend. Every music glyph is Bravura. TalkBack reads one description: the time signature (and
 * key), the notes and the one being waited for; a lead sheet adds "Bar 2: chord F." for each bar a chord starts in.
 */
@Composable
internal fun StaffView(
    passage: Passage,
    steps: List<StepView>,
    modifier: Modifier = Modifier,
    liveMarks: Map<ScoreNoteRef, LiveMark> = emptyMap(),
    timed: Boolean = false,
    legend: Boolean = true,
    heat: StaffHeat? = null,
) {
    val colors = MaterialTheme.pianoAnchorColors
    val measurer = rememberTextMeasurer()
    val engraved = remember(passage) { Engraving.engrave(passage) }
    val notation = notationFontFamily
    val time = passage.timeSignature
    val display = displayFontFamily
    val timeNumbers =
        remember(measurer, colors.upcomingNote, display, time) {
            val style = TextStyle(colors.upcomingNote, 26.sp, FontWeight.Bold, fontFamily = display)
            measurer.measure(time.beats.toString(), style) to measurer.measure(time.beatUnit.toString(), style)
        }
    val description = staffDescription(steps, time, passage.keySignature, engraved, timed)
    val tags = timingTags(liveMarks)
    val tagStyle = TextStyle(colors.timing, TAG_SP.sp, FontWeight.SemiBold)
    val okTagStyle = TextStyle(colors.correct, TAG_SP.sp, FontWeight.SemiBold)
    val primary = MaterialTheme.colorScheme.primary
    val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant
    val cache = remember(measurer, notation) { StaffCache() }
    val placed = remember(engraved) { placedNotes(engraved) }
    Box(modifier) {
        Canvas(Modifier.fillMaxSize().semantics { contentDescription = description }) {
            val layout = cache.layout(passage, size.width.toDp().value, engraved)
            val painter = StaffPainter(this, colors, measurer, notation, engraved, layout, cache.glyphs)
            if (heat !=
                null
            ) {
                drawHeat(heat, layout, colors, measurer, tagStyle.copy(color = onSurfaceVariant), painter.spanY)
            }
            painter.drawStaves(passage.keySignature.sharps, timeNumbers)
            painter.drawRests()
            painter.drawChordSymbols(chordSymbolStyle(colors))
            drawPedalMarks(layout, colors.staffLine, painter.y(engraved.pedalBase) + PEDAL_BELOW.toPx())
            steps.forEachIndexed { i, step ->
                val x = layout.noteX[i].dp.toPx()
                step.notes.forEach { note ->
                    val ref = ScoreNoteRef(i, note)
                    val mark = liveMarks[ref]
                    val color = mark.color(step.status, colors)
                    val (staff, accidental) = placed.getValue(ref)
                    val hollow = note in layout.hollow[i] || mark.isOnsetTimingOff()
                    painter.drawNote(note, x, color, hollow, staff, accidental)
                    tags[ref]?.let { tag ->
                        val head = Offset(x, painter.y(note.staffPosition(engraved.key)))
                        val style = if (tag.ok) okTagStyle else tagStyle
                        centered(measurer.measure(tag.text, style), head - Offset(0f, TAG_GAP.toPx()))
                    }
                }
                if (step.status == StepStatus.WAITING) painter.drawCursor(x, primary)
            }
            painter.drawStemsAndBeams(steps, liveMarks)
        }
        if (legend) Legend(colors, Modifier.align(Alignment.TopEnd))
    }
}

/** The staff position of the bottom line of the staff the pedal marks sit under. */
internal val Engraved.pedalBase: Int get() = if (pedalStaff == Staff.TREBLE) TREBLE_BOTTOM else BASS_BOTTOM

/** Every x. */
private val ALL_X = Float.NEGATIVE_INFINITY..Float.POSITIVE_INFINITY

/** The staff and accidental of every note of [engraved]. */
internal fun placedNotes(engraved: Engraved): Map<ScoreNoteRef, Pair<Staff, Accidental?>> =
    engraved.chords
        .flatMap { c -> c.notes.map { ScoreNoteRef(c.stepIndex, it.pitch) to (c.staff to it.accidental) } }
        .toMap()

/** What a staff keeps between frames: the last layout (for its passage and width) and every glyph measured so far. */
private class StaffCache {
    val glyphs = HashMap<Triple<String, Color, Float>, TextLayoutResult>()
    private var key: Pair<Passage, Float>? = null
    private var layout: StaffLayout? = null

    fun layout(
        passage: Passage,
        widthDp: Float,
        engraved: Engraved,
    ): StaffLayout =
        layout.takeIf { key == passage to widthDp } ?: staffLayout(passage, widthDp, engraved).also {
            key = passage to widthDp
            layout = it
        }
}

/**
 * Draws one [engraved] passage laid out by [layout] into [scope]: the staves that carry notes (treble, bass or both),
 * and the symbols on them. Vertical places are staff positions (half spaces above E4) turned into y by [y].
 */
@Suppress("TooManyFunctions") // One small function per symbol drawn.
internal class StaffPainter(
    internal val scope: DrawScope,
    val colors: PianoAnchorColors,
    private val measurer: TextMeasurer,
    private val notation: FontFamily,
    internal val engraved: Engraved,
    val layout: StaffLayout,
    private val glyphs: MutableMap<Triple<String, Color, Float>, TextLayoutResult>,
) {
    private val gap = with(scope) { LINE_GAP.toPx() }
    private val staves = Staff.entries.filter { staff -> engraved.chords.any { it.staff == staff } }
    private val top = if (Staff.TREBLE in staves) TREBLE_TOP else BASS_TOP
    private val bottom = if (Staff.BASS in staves) BASS_BOTTOM else TREBLE_BOTTOM
    private val originY = scope.size.height / 2 + (top + bottom) * gap / 4

    fun y(position: Number): Float = originY - position.toFloat() * gap / 2

    /** The y of the top line of the top staff and of the bottom line of the bottom staff. */
    val spanY: ClosedFloatingPointRange<Float> get() = y(top)..y(bottom)

    private fun Staff.bottom() = if (this == Staff.TREBLE) TREBLE_BOTTOM else BASS_BOTTOM

    private fun px(dp: Float) = with(scope) { dp.dp.toPx() }

    private fun glyph(
        text: String,
        color: Color,
    ) = glyphs.getOrPut(Triple(text, color, gap)) {
        measurer.measure(text, TextStyle(color, with(scope) { (EM_SPACES * gap).toSp() }, fontFamily = notation))
    }

    /** Draws a Bravura glyph with its origin (left edge, baseline) at [origin]. */
    private fun music(
        text: String,
        color: Color,
        origin: Offset,
    ) = glyph(text, color).let { scope.drawText(it, topLeft = Offset(origin.x, origin.y - it.firstBaseline)) }

    /** Draws a Bravura glyph horizontally centred on [x] with its baseline at [baselineY]. */
    private fun musicCentered(
        text: String,
        color: Color,
        x: Float,
        baselineY: Float,
    ) = glyph(text, color).let {
        scope.drawText(it, topLeft = Offset(x - it.size.width / 2f, baselineY - it.firstBaseline))
    }

    /**
     * The y of the chord symbols' foot: above the top line and above the highest notehead, with the room a timing tag
     * (above a head) or a heat tag (above the top line) takes, so the row never overlaps either.
     */
    private val symbolFootY: Float
        get() {
            val peak =
                engraved.chords.maxOfOrNull { chord ->
                    chord.notes.maxOf { it.pitch.staffPosition(engraved.key) }
                }
            return y(maxOf(top, peak ?: top)) - with(scope) { (TAG_GAP + SYMBOL_ABOVE).toPx() }
        }

    /** The chord symbols of a lead sheet above the top staff, each left-aligned at its layout x. */
    fun drawChordSymbols(
        style: TextStyle,
        visible: ClosedFloatingPointRange<Float> = 0f..Float.MAX_VALUE,
    ) = with(scope) {
        engraved.chordSymbols.forEachIndexed { i, symbol ->
            val x = layout.symbolX[i]
            if (x !in visible) return@forEachIndexed
            val text = measurer.measure(symbol.text, style)
            drawText(text, topLeft = Offset(x.dp.toPx(), symbolFootY - text.size.height))
        }
    }

    /** Lines, clef, key signature and time signature of each staff, then the bar lines. */
    fun drawStaves(
        sharps: Int,
        timeNumbers: Pair<TextLayoutResult, TextLayoutResult>,
    ) = with(scope) {
        drawLines(0f, size.width)
        drawClefKeyTime(sharps, timeNumbers)
        barLines(layout, y(top)..y(bottom), colors.staffLine)
    }

    /** The five lines of each staff from [fromX] to [toX] (pixels). */
    fun drawLines(
        fromX: Float,
        toX: Float,
    ) = with(scope) {
        staves.forEach { staff ->
            val base = staff.bottom()
            repeat(STAFF_LINES) { n ->
                drawLine(
                    colors.staffLine,
                    Offset(fromX, y(base + n * 2)),
                    Offset(toX, y(base + n * 2)),
                    LINE_WIDTH.toPx(),
                )
            }
        }
    }

    /** The clef, key signature and time signature of each staff, and the line joining a grand staff. */
    fun drawClefKeyTime(
        sharps: Int,
        timeNumbers: Pair<TextLayoutResult, TextLayoutResult>,
    ) = with(scope) {
        val line = colors.staffLine
        val keyGlyph = if (sharps < 0) FLAT else SHARP
        staves.forEach { staff ->
            val base = staff.bottom()
            val (clef, clefLine) = if (staff == Staff.TREBLE) G_CLEF to G_LINE else F_CLEF to F_LINE
            music(clef, line, Offset(CLEF_LEFT.toPx(), y(clefLine)))
            keySignaturePositions(sharps, staff).forEachIndexed { i, position ->
                music(keyGlyph, line, Offset(px(CLEF_AREA_DP + i * KEY_SHARP_WIDTH_DP), y(position)))
            }
            val timeX = px(CLEF_AREA_DP + layout.keyWidth + TIME_SIGNATURE_AREA_DP / 2)
            centered(timeNumbers.first, Offset(timeX, y(base + TIME_TOP_ABOVE_BOTTOM)))
            centered(timeNumbers.second, Offset(timeX, y(base + TIME_BOTTOM_ABOVE_BOTTOM)))
        }
        if (staves.size == 2) drawLine(line, Offset(0f, y(top)), Offset(0f, y(bottom)), LINE_WIDTH.toPx())
    }

    /** The rests whose x lies in [visible] (layout dp); all of them by default. */
    fun drawRests(visible: ClosedFloatingPointRange<Float> = ALL_X) {
        engraved.rests.forEachIndexed { i, rest ->
            if (layout.restX[i] !in visible) return@forEachIndexed
            val base = rest.staff.bottom()
            val (text, position) =
                when (rest.value) {
                    NoteValue.WHOLE -> REST_WHOLE to base + WHOLE_REST_ABOVE_BOTTOM
                    NoteValue.HALF -> REST_HALF to base + MIDDLE_ABOVE_BOTTOM
                    NoteValue.QUARTER, NoteValue.DOTTED_QUARTER -> REST_QUARTER to base + MIDDLE_ABOVE_BOTTOM
                    NoteValue.EIGHTH, NoteValue.DOTTED_EIGHTH -> REST_EIGHTH to base + MIDDLE_ABOVE_BOTTOM
                    else -> REST_SIXTEENTH to base + MIDDLE_ABOVE_BOTTOM
                }
            musicCentered(text, colors.staffLine, px(layout.restX[i]), y(position))
            if (rest.value.dotted) {
                val dotAt = px(layout.restX[i] + REST_DOT_OFFSET_DP)
                musicCentered(AUGMENTATION_DOT, colors.staffLine, dotAt, y(base + MIDDLE_ABOVE_BOTTOM + 1))
            }
        }
    }

    /** A notehead with its ledger lines and accidental. */
    fun drawNote(
        note: MidiNote,
        x: Float,
        color: Color,
        hollow: Boolean,
        staff: Staff,
        accidental: Accidental?,
    ) = with(scope) {
        val position = note.staffPosition(engraved.key)
        ledgerLines(position, x, ::y, colors.staffLine, staff)
        notehead(Offset(x, y(position)), color, hollow)
        when (accidental) {
            Accidental.SHARP -> SHARP
            Accidental.FLAT -> FLAT
            Accidental.NATURAL -> NATURAL
            null -> null
        }?.let { musicCentered(it, color, x - ACCIDENTAL_GAP.toPx(), y(position)) }
    }

    /** The cursor left of the waiting step at [x], spanning every drawn staff. */
    fun drawCursor(
        x: Float,
        color: Color,
    ) = with(scope) {
        val spanTop = maxOf(0f, y(top) - CURSOR_OVERHANG.toPx())
        val spanBottom = minOf(scope.size.height, y(bottom) + CURSOR_OVERHANG.toPx())
        drawRect(
            color.copy(alpha = CURSOR_ALPHA),
            topLeft = Offset(x - CURSOR_GAP.toPx(), spanTop),
            size = Size(CURSOR_WIDTH.toPx(), spanBottom - spanTop),
        )
    }

    /** Stems, flags and dots in each chord's colour, then the beams. */
    fun drawStemsAndBeams(
        steps: List<StepView>,
        liveMarks: Map<ScoreNoteRef, LiveMark>,
        visible: ClosedFloatingPointRange<Float> = ALL_X,
        revealed: Set<ScoreNoteRef>? = null,
    ) = with(scope) {
        engraved.chords.forEachIndexed { i, chord ->
            val shape = layout.chords[i]
            if (layout.noteX[chord.stepIndex] !in visible) return@forEachIndexed
            if (!chord.showsNotation(revealed)) return@forEachIndexed
            val ref = ScoreNoteRef(chord.stepIndex, chord.notes.first().pitch)
            val color = liveMarks[ref].color(steps[chord.stepIndex].status, colors)
            shape.stem?.let { stem ->
                val x = px(stem.x)
                drawLine(color, Offset(x, y(stem.fromPosition)), Offset(x, y(stem.tipPosition)), px(STEM_WIDTH_DP))
                if (shape.flags > 0) {
                    val origin = Offset(x - px(STEM_WIDTH_DP) / 2, y(stem.tipPosition))
                    val glyph = FLAG_GLYPHS.getValue(shape.flags to stem.up)
                    music(glyph, color, origin)
                }
            }
            shape.dotPositions.forEach { musicCentered(AUGMENTATION_DOT, color, px(shape.dotX), y(it)) }
        }
        layout.beams.forEach { beam ->
            if (beam.x2 < visible.start || beam.x1 > visible.endInclusive) return@forEach
            val chords = engraved.chords.filter { it.beamGroup == beam.group }
            if (chords.any { !it.showsNotation(revealed) }) return@forEach
            val statuses = chords.map { steps[it.stepIndex].status }
            val color = (statuses.firstOrNull { it != StepStatus.DONE } ?: StepStatus.DONE).color(colors)
            val thickness = px(BEAM_THICKNESS_DP)
            val half = px(STEM_WIDTH_DP) / 2
            val inward = beam.level * px(BEAM_THICKNESS_DP + BEAM_GAP_DP)
            val edge = y(beam.position) + if (beam.up) inward else -inward
            drawRect(
                color,
                topLeft = Offset(px(beam.x1) - half, if (beam.up) edge else edge - thickness),
                size = Size(px(beam.x2) - px(beam.x1) + 2 * half, thickness),
            )
        }
        drawArticulations(steps, liveMarks, visible, revealed)
    }

    /** Recall reveals noteheads independently. Chord stems and beams show after all their notes have been recalled. */
    private fun EngravedChord.showsNotation(revealed: Set<ScoreNoteRef>?): Boolean =
        revealed == null || notes.all { ScoreNoteRef(stepIndex, it.pitch) in revealed }
}

/** The string naming the staves drawn: treble, bass or both as a grand staff. */
internal fun staffNameResource(engraved: Engraved): StringResource {
    val treble = engraved.chords.any { it.staff == Staff.TREBLE }
    val bass = engraved.chords.any { it.staff == Staff.BASS }
    return when {
        treble && bass -> Res.string.practice_staff_grand
        bass -> Res.string.practice_staff_bass
        else -> Res.string.practice_staff_treble
    }
}

/**
 * TalkBack's text for the staff: "Treble staff, 4/4. Notes C4, D4, E4. Waiting for D4." (or "… Done."); in a [timed]
 * run the cursor is read instead: "… Cursor on D4." A passage with pedal marks adds "Pedal changes each bar." when
 * every bar starts a span, else "With pedal."; slurs add "Slurred notes." and staccato "Short notes."
 */
@Composable
internal fun staffDescription(
    steps: List<StepView>,
    time: TimeSignature,
    key: KeySignature,
    engraved: Engraved,
    timed: Boolean,
    memory: Boolean = false,
): String {
    val staffName = stringResource(staffNameResource(engraved))
    val signature = stringResource(Res.string.practice_time_signature, time.beats.toString(), time.beatUnit.toString())
    val timeText =
        if (key == KeySignature.C) {
            signature
        } else {
            val keyName = stringArrayResource(Res.array.practice_major_keys)[key.sharps + MAX_ACCIDENTALS]
            stringResource(Res.string.practice_time_key, signature, keyName)
        }
    if (memory) return stringResource(Res.string.practice_staff_memory, staffName, timeText)
    val names = steps.map { it.notes.chordName() }.joinToString(stringResource(Res.string.practice_list_join))
    val waiting = steps.firstOrNull { it.status == StepStatus.WAITING }
    val text =
        if (waiting == null) {
            stringResource(Res.string.practice_staff_done, staffName, timeText, names)
        } else {
            val template = if (timed) Res.string.practice_staff_cursor else Res.string.practice_staff_waiting
            stringResource(template, staffName, timeText, names, waiting.notes.chordName())
        }
    val withChords = text + chordsText(engraved)
    val withPedal =
        when {
            engraved.pedal.isEmpty() -> withChords
            engraved.pedalEachBar -> "$withChords ${stringResource(Res.string.practice_staff_pedal_each_bar)}"
            else -> "$withChords ${stringResource(Res.string.practice_staff_pedal)}"
        }
    val slurred = if (engraved.slurs.isEmpty()) "" else " ${stringResource(Res.string.practice_staff_slurred)}"
    val short = if (engraved.chords.any { it.staccato }) " ${stringResource(Res.string.practice_staff_short)}" else ""
    return withPedal + slurred + short
}

/** The inner bar lines and the final double bar of [layout], spanning [staff] (top to bottom y). */
internal fun DrawScope.barLines(
    layout: StaffLayout,
    staff: ClosedFloatingPointRange<Float>,
    color: Color,
) {
    fun bar(
        x: Float,
        width: Dp,
    ) = drawLine(color, Offset(x, staff.start), Offset(x, staff.endInclusive), width.toPx())
    layout.barLineX.forEach { bar(it.dp.toPx(), LINE_WIDTH) }
    val finalX = layout.finalBarX.dp.toPx()
    bar(finalX, LINE_WIDTH)
    bar(finalX + (LINE_WIDTH / 2 + DOUBLE_BAR_SPACE + THICK_BAR_WIDTH / 2).toPx(), THICK_BAR_WIDTH)
}

/** The notes of a step, low to high, joined as a chord ("C4+E4+G4"; one note is its name). */
@Composable
internal fun Set<MidiNote>.chordName(): String =
    sortedBy { it.number }.joinToString(stringResource(Res.string.practice_chord_join)) { it.name }

/** Draws [text] centred on [center]. */
internal fun DrawScope.centered(
    text: TextLayoutResult,
    center: Offset,
) = drawText(text, topLeft = Offset(center.x - text.size.width / 2f, center.y - text.size.height / 2f))

/** A notehead at [center]: filled, or a [HOLLOW_RING] ring of the same outer size when [hollow]. */
private fun DrawScope.notehead(
    center: Offset,
    color: Color,
    hollow: Boolean,
) {
    val (width, height) = NOTEHEAD
    val inset = if (hollow) HOLLOW_RING.toPx() / 2 else 0f
    rotate(NOTEHEAD_ANGLE, pivot = center) {
        drawOval(
            color,
            topLeft = Offset(center.x - width.toPx() / 2 + inset, center.y - height.toPx() / 2 + inset),
            size = Size(width.toPx() - 2 * inset, height.toPx() - 2 * inset),
            style = if (hollow) Stroke(HOLLOW_RING.toPx()) else Fill,
        )
    }
}

/** Ledger lines from [staff]'s lines out to [position] (every even position beyond its bottom or top line). */
private fun DrawScope.ledgerLines(
    position: Int,
    x: Float,
    y: (Int) -> Float,
    color: Color,
    staff: Staff,
) {
    val bottom = if (staff == Staff.TREBLE) TREBLE_BOTTOM else BASS_BOTTOM
    val top = if (staff == Staff.TREBLE) TREBLE_TOP else BASS_TOP
    val ledgers =
        when {
            position < bottom -> (bottom - 2 downTo position step 2)
            position > top -> (top + 2..position step 2)
            else -> IntProgression.fromClosedRange(0, -1, 1)
        }
    val half = LEDGER_HALF_WIDTH.toPx()
    ledgers.forEach { line -> drawLine(color, Offset(x - half, y(line)), Offset(x + half, y(line)), LINE_WIDTH.toPx()) }
}

@Composable
internal fun Legend(
    colors: PianoAnchorColors,
    modifier: Modifier = Modifier,
) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        LegendEntry(colors.correct, stringResource(Res.string.practice_legend_correct))
        LegendEntry(colors.waiting, stringResource(Res.string.practice_legend_waiting))
    }
}

@Composable
internal fun LegendEntry(
    color: Color,
    label: String,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).background(color, CircleShape))
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.offset(x = 4.dp),
        )
    }
}

/** The SMuFL flag for a (flag count, stem up) pair: 1 is an eighth, 2 a sixteenth. */
private val FLAG_GLYPHS =
    mapOf(
        (1 to true) to FLAG_EIGHTH_UP,
        (1 to false) to FLAG_EIGHTH_DOWN,
        (2 to true) to FLAG_SIXTEENTH_UP,
        (2 to false) to FLAG_SIXTEENTH_DOWN,
    )
