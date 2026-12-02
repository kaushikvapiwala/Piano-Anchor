package pianoanchor.engine.notation

import pianoanchor.core.model.KeyMode
import pianoanchor.core.model.KeySignature
import pianoanchor.core.model.MidiNote
import pianoanchor.core.model.Passage
import pianoanchor.core.model.PedalSpan
import pianoanchor.core.model.ScoreNote
import pianoanchor.core.model.TICKS_PER_QUARTER
import kotlin.math.abs

/** The two staves of a grand staff. */
public enum class Staff { TREBLE, BASS }

private const val QUARTERS_PER_WHOLE = 4
private const val WHOLE_TICKS = QUARTERS_PER_WHOLE * TICKS_PER_QUARTER
private const val HALF_TICKS = WHOLE_TICKS / 2
private const val QUARTER_TICKS = TICKS_PER_QUARTER
private const val EIGHTH_TICKS = TICKS_PER_QUARTER / 2
private const val DOTTED_HALF_TICKS = HALF_TICKS + QUARTER_TICKS
private const val DOTTED_QUARTER_TICKS = QUARTER_TICKS + EIGHTH_TICKS

/** A written note value, with its length in ticks; the rules are in `docs/algorithms/engraving.md`. */
public enum class NoteValue(
    public val ticks: Int,
    public val dotted: Boolean,
) {
    WHOLE(WHOLE_TICKS, false),
    DOTTED_HALF(DOTTED_HALF_TICKS, true),
    HALF(HALF_TICKS, false),
    DOTTED_QUARTER(DOTTED_QUARTER_TICKS, true),
    QUARTER(QUARTER_TICKS, false),
    EIGHTH(EIGHTH_TICKS, false),
    ;

    public companion object {
        /** The value that is exactly [ticks] long, or null when there is none. */
        public fun exact(ticks: Int): NoteValue? = entries.firstOrNull { it.ticks == ticks }

        /** The value for [ticks]: the exact one, else the longest that fits, else the shortest value. */
        internal fun fitting(ticks: Int): NoteValue = entries.firstOrNull { it.ticks <= ticks } ?: EIGHTH
    }
}

/** An accidental sign drawn before a notehead. */
public enum class Accidental { SHARP, FLAT, NATURAL }

/** Which way a stem points; [NONE] for a note without one (a whole note). */
public enum class StemDirection { UP, DOWN, NONE }

/** One notehead of a chord: its [pitch] and the [accidental] drawn before it (null: none). */
public data class EngravedNote(
    val pitch: MidiNote,
    val accidental: Accidental?,
)

/**
 * The notes of step [stepIndex] that sit on [staff], low to high, written as one [value] starting at [onsetTicks].
 * [stem] is the shared stem; [flag] is true for a lone eighth; [beamGroup] numbers the beam an eighth belongs to
 * (null: none). [staccato] is true when every note of the chord is marked staccato.
 */
public data class EngravedChord(
    val stepIndex: Int,
    val staff: Staff,
    val onsetTicks: Int,
    val value: NoteValue,
    val notes: List<EngravedNote>,
    val stem: StemDirection,
    val flag: Boolean,
    val beamGroup: Int?,
    val staccato: Boolean = false,
)

/** A rest of [value] on [staff] starting at [onsetTicks]. */
public data class EngravedRest(
    val staff: Staff,
    val onsetTicks: Int,
    val value: NoteValue,
)

/**
 * One pedal mark: a line from [fromTicks] to [toTicks] with an inverted-V notch at each of [changeTicks], where one
 * span ends and the next starts.
 */
public data class EngravedPedalLine(
    val fromTicks: Int,
    val toTicks: Int,
    val changeTicks: List<Int>,
)

/** A slur arc over [staff] from the chord at [fromTicks] to the chord at [toTicks]. */
public data class EngravedSlur(
    val fromTicks: Int,
    val toTicks: Int,
    val staff: Staff,
)

/** A numbered bar with its exact onset and written length, both in ticks. */
public data class EngravedBar(
    val number: Int,
    val startTicks: Int,
    val lengthTicks: Int,
)

/** A chord symbol such as "Am", written above the treble staff at [onsetTicks], in the bar numbered [bar]. */
public data class EngravedChordSymbol(
    val onsetTicks: Int,
    val bar: Int,
    val text: String,
)

/**
 * A passage as symbols: [chords] by step then staff, [rests] by onset then staff, and the [key]. [pedal] are the
 * pedal lines, drawn under [pedalStaff]; [pedalEachBar] is true when every bar starts a pedal span. [bars] contains
 * the drawn interval of each bar in order. [chordSymbols] are the chord symbols of a lead sheet (a passage with a free
 * left hand), at each chord mark. [slurs] are the slur arcs.
 */
public data class Engraved(
    val chords: List<EngravedChord>,
    val rests: List<EngravedRest>,
    val key: KeySignature,
    val bars: List<EngravedBar>,
    val pedal: List<EngravedPedalLine> = emptyList(),
    val pedalStaff: Staff = Staff.BASS,
    val pedalEachBar: Boolean = false,
    val chordSymbols: List<EngravedChordSymbol> = emptyList(),
    val slurs: List<EngravedSlur> = emptyList(),
)

/** Turns a passage's steps into the symbols a staff draws. Pure music-theory rules; no drawing. */
public object Engraving {
    /**
     * The diatonic step of [pitch] as [key] spells it (octave × 7 + letter): a flat key writes black keys as flats,
     * and a minor key spells its raised 6th and 7th on their scale letters.
     */
    public fun spelledStep(
        pitch: MidiNote,
        key: KeySignature,
    ): Int = diatonic(pitch, key)

    /** Engraves [passage]; see `docs/algorithms/engraving.md` for every rule. */
    public fun engrave(passage: Passage): Engraved {
        val barTicks = passage.timeSignature.barTicks
        val beatTicks = beatTicks(passage.timeSignature)
        val lastNoteEnd = passage.steps.fold(0) { end, step -> maxOf(end, step.onsetTicks + step.notes.longest()) }
        val endTicks = (lastNoteEnd + barTicks - 1) / barTicks * barTicks
        val hasPickup = passage.pickupTicks > 0
        val firstTick = if (hasPickup) barTicks - passage.pickupTicks else 0
        val bars =
            (0 until endTicks step barTicks).mapIndexed { index, start ->
                val actualStart = maxOf(firstTick, start)
                val number = if (hasPickup) index else index + 1
                EngravedBar(number, actualStart, start + barTicks - actualStart)
            }
        val starts = passage.pedal.map { it.startTicks }.toSet()
        val groups = BeamNumbers()
        val chords = ArrayList<EngravedChord>()
        val rests = ArrayList<EngravedRest>()
        for (staff in Staff.entries) {
            val written = chordsOn(staff, passage)
            if (written.isEmpty()) continue
            chords += finish(staff, written, passage.keySignature, barTicks, beatTicks, groups)
            rests += restsOn(staff, written, barTicks, passage.timeSignature, endTicks, firstTick)
        }
        return Engraved(
            chords = chords.sortedWith(compareBy({ it.stepIndex }, { it.staff })),
            rests = rests.sortedWith(compareBy({ it.onsetTicks }, { it.staff })),
            key = passage.keySignature,
            pedal = pedalLines(passage.pedal),
            pedalStaff = if (chords.any { it.staff == Staff.BASS }) Staff.BASS else Staff.TREBLE,
            pedalEachBar = passage.pedal.isNotEmpty() && bars.all { it.startTicks in starts },
            bars = bars,
            chordSymbols = if (passage.freeLeftHand) chordSymbols(passage, bars) else emptyList(),
            slurs = passage.slurs.map { EngravedSlur(it.startTicks, it.endTicks, Staff.TREBLE) },
        )
    }
}

/** A chord before its stem, beam and accidentals are known: [lengthTicks] is the longest note's real length. */
internal class Written(
    val stepIndex: Int,
    val onsetTicks: Int,
    val pitches: List<MidiNote>,
    val value: NoteValue,
    val lengthTicks: Int,
    val staccato: Boolean,
)

/** The length of the longest note, in ticks. */
private fun Iterable<ScoreNote>.longest(): Int = fold(0) { longest, note -> maxOf(longest, note.lengthTicks) }

private fun staffOf(pitch: MidiNote): Staff = if (pitch.number < MIDDLE_C) Staff.BASS else Staff.TREBLE

private fun chordsOn(
    staff: Staff,
    passage: Passage,
): List<Written> =
    passage.steps.mapIndexedNotNull { index, step ->
        val notes = step.notes.filter { staffOf(it.pitch) == staff }
        if (notes.isEmpty()) {
            null
        } else {
            Written(
                stepIndex = index,
                onsetTicks = step.onsetTicks,
                pitches = notes.map { it.pitch }.sortedBy { it.number },
                value =
                    NoteValue.fitting(
                        notes.fold(Int.MAX_VALUE) { shortest, note -> minOf(shortest, note.lengthTicks) },
                    ),
                lengthTicks = notes.longest(),
                staccato = notes.all { it.staccato },
            )
        }
    }

/** Hands out beam numbers across both staves. */
private class BeamNumbers {
    private var next = 0

    fun take(): Int = next++
}

private fun finish(
    staff: Staff,
    written: List<Written>,
    key: KeySignature,
    barTicks: Int,
    beatTicks: Int,
    groups: BeamNumbers,
): List<EngravedChord> {
    val beamOf = HashMap<Int, Int>()
    val stemOf = HashMap<Int, StemDirection>()
    beamRuns(written, barTicks, beatTicks).forEach { run ->
        val number = groups.take()
        val direction = stemFor(staff, run.flatMap { written[it].pitches }, key)
        run.forEach { index ->
            beamOf[index] = number
            stemOf[index] = direction
        }
    }
    val bars = AccidentalState(key, barTicks)
    return written.mapIndexed { index, chord ->
        val lone = index !in beamOf
        val stem =
            stemOf[index]
                ?: if (chord.value == NoteValue.WHOLE) StemDirection.NONE else stemFor(staff, chord.pitches, key)
        EngravedChord(
            stepIndex = chord.stepIndex,
            staff = staff,
            onsetTicks = chord.onsetTicks,
            value = chord.value,
            notes = chord.pitches.map { EngravedNote(it, bars.accidentalFor(it, chord.onsetTicks)) },
            stem = stem,
            flag = lone && chord.value == NoteValue.EIGHTH,
            beamGroup = beamOf[index],
            staccato = chord.staccato,
        )
    }
}

/** Index runs (two or more) of consecutive eighths with no rest between them, all inside one beat. */
private fun beamRuns(
    written: List<Written>,
    barTicks: Int,
    beatTicks: Int,
): List<List<Int>> {
    val runs = ArrayList<List<Int>>()
    var run = ArrayList<Int>()

    fun close() {
        if (run.size >= 2) runs += run
        run = ArrayList()
    }
    written.forEachIndexed { index, chord ->
        val previous = run.lastOrNull()?.let { written[it] }
        val continues =
            chord.value == NoteValue.EIGHTH &&
                previous != null &&
                previous.onsetTicks + previous.value.ticks == chord.onsetTicks &&
                beatIn(previous.onsetTicks, barTicks, beatTicks) == beatIn(chord.onsetTicks, barTicks, beatTicks)
        if (!continues) close()
        if (chord.value == NoteValue.EIGHTH) run += index
    }
    close()
    return runs
}

/** The beat a tick falls in, as (bar, beat within the bar), so a beat never spans a bar line. */
private fun beatIn(
    tick: Int,
    barTicks: Int,
    beatTicks: Int,
): Pair<Int, Int> = tick / barTicks to tick % barTicks / beatTicks

/** Up when the note farthest from the middle line is below it, down when it is on or above it. */
private fun stemFor(
    staff: Staff,
    pitches: List<MidiNote>,
    key: KeySignature,
): StemDirection {
    val middle = if (staff == Staff.TREBLE) TREBLE_MIDDLE else BASS_MIDDLE
    val farthest = pitches.map { diatonic(it, key) - middle }.maxWith(compareBy({ abs(it) }, { it }))
    return if (farthest < 0) StemDirection.UP else StemDirection.DOWN
}

/** Tracks which accidental each letter and octave carries in the current bar of one staff. */
private class AccidentalState(
    private val key: KeySignature,
    private val barTicks: Int,
) {
    private var bar = -1
    private val state = HashMap<Int, Int>()

    /** The sign [pitch] needs at [onset] (null when the key or an earlier sign in the bar already says it). */
    fun accidentalFor(
        pitch: MidiNote,
        onset: Int,
    ): Accidental? {
        if (onset / barTicks != bar) {
            bar = onset / barTicks
            state.clear()
        }
        val spelled = spell(pitch, key)
        val slot = spelled.slot
        val letter = slot % LETTERS
        val direction = key.sharps.coerceIn(-1, 1)
        val written = spelled.written
        val current = state[slot] ?: if (letter in key.alteredLetters) direction else 0
        state[slot] = written
        return when {
            written == current -> null
            written > 0 -> Accidental.SHARP
            written < 0 -> Accidental.FLAT
            else -> Accidental.NATURAL
        }
    }
}

private const val MIDDLE_C = 60
private const val SEMITONES = 12
private const val LETTERS = 7
private val BLACK_PITCH_CLASSES = setOf(1, 3, 6, 8, 10)

/** Letter index (C = 0 … B = 6) of each pitch class; a sharp shares its natural's letter (a flat takes the next). */
private val LETTER_OF_PITCH_CLASS = listOf(0, 0, 1, 1, 2, 3, 3, 4, 4, 5, 5, 6)

private const val MINOR_THIRD = 3
private const val FIFTH_SEMITONES = 7
private const val FIFTH_LETTERS = 4
private const val RAISED_SIXTH_SEMITONES = 9
private const val RAISED_SEVENTH_SEMITONES = 11
private const val SIXTH_LETTER_FROM_MAJOR_TONIC = 3
private const val SEVENTH_LETTER_FROM_MAJOR_TONIC = 4
private val NATURAL_PITCH_CLASS_OF_LETTER = listOf(0, 2, 4, 5, 7, 9, 11)

/** A note as written: its diatonic [slot] (octave x 7 + letter) and its [written] sign (1 sharp, 0 none, -1 flat). */
private class Spelled(
    val slot: Int,
    val written: Int,
)

/**
 * Spells [note] in [key]. A black key is a sharp in C and sharp keys and the flat of the letter above in flat keys.
 * In a minor key the raised 6th and 7th sit on their scale letters instead (C-sharp in D minor), unless that needs
 * a double sharp: then the black-key rule above applies.
 */
private fun spell(
    note: MidiNote,
    key: KeySignature,
): Spelled {
    val pitchClass = note.number % SEMITONES
    val raised = if (key.mode == KeyMode.MINOR) raisedDegree(pitchClass, key.sharps) else null
    if (raised != null) {
        // The letter's natural note (a B-sharp sits an octave below its pitch number); shifted to stay non-negative.
        val octave = (note.number - raised.written + SEMITONES) / SEMITONES - 1
        return Spelled(octave * LETTERS + raised.slot, raised.written)
    }
    val black = pitchClass in BLACK_PITCH_CLASSES
    val flat = key.sharps < 0 && black
    val letter = LETTER_OF_PITCH_CLASS[pitchClass] + if (flat) 1 else 0
    val written =
        if (!black) {
            0
        } else if (flat) {
            -1
        } else {
            1
        }
    return Spelled(note.number / SEMITONES * LETTERS + letter, written)
}

/** Letter and sign of a minor key's raised 6th or 7th that [pitchClass] is, or null (also for a double sharp). */
private fun raisedDegree(
    pitchClass: Int,
    sharps: Int,
): Spelled? {
    val majorTonic = (sharps * FIFTH_SEMITONES).mod(SEMITONES)
    val majorLetter = (sharps * FIFTH_LETTERS).mod(LETTERS)
    val tonic = (majorTonic - MINOR_THIRD).mod(SEMITONES)
    val degrees =
        listOf(
            (tonic + RAISED_SIXTH_SEMITONES) % SEMITONES to (majorLetter + SIXTH_LETTER_FROM_MAJOR_TONIC) % LETTERS,
            (tonic + RAISED_SEVENTH_SEMITONES) % SEMITONES to (majorLetter + SEVENTH_LETTER_FROM_MAJOR_TONIC) % LETTERS,
        )
    val (_, letter) = degrees.firstOrNull { it.first == pitchClass } ?: return null
    val offset = (pitchClass - NATURAL_PITCH_CLASS_OF_LETTER[letter] + SEMITONES / 2).mod(SEMITONES) - SEMITONES / 2
    return if (offset > 1) null else Spelled(letter, offset)
}

/** The pedal spans as lines: spans that meet join into one line with a notch at the joint. */
private fun pedalLines(spans: List<PedalSpan>): List<EngravedPedalLine> {
    val lines = ArrayList<EngravedPedalLine>()
    spans.forEach { span ->
        val last = lines.lastOrNull()
        if (last != null && last.toTicks == span.startTicks) {
            lines[lines.lastIndex] =
                last.copy(toTicks = span.endTicks, changeTicks = last.changeTicks + span.startTicks)
        } else {
            lines += EngravedPedalLine(span.startTicks, span.endTicks, emptyList())
        }
    }
    return lines
}

/** Diatonic slot of a note: octave x 7 + letter, so neighbours on the staff differ by one; see [spell]. */
private fun diatonic(
    note: MidiNote,
    key: KeySignature = KeySignature.C,
): Int = spell(note, key).slot

/** B4, the treble staff's middle line. */
private val TREBLE_MIDDLE = diatonic(MidiNote(71))

/** D3, the bass staff's middle line. */
private val BASS_MIDDLE = diatonic(MidiNote(50))
