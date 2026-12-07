package pianoanchor.engine.content

import pianoanchor.core.model.MidiNote
import pianoanchor.core.model.ScoreNote
import pianoanchor.core.model.Slur
import pianoanchor.core.model.Step
import pianoanchor.core.model.TICKS_PER_QUARTER
import pianoanchor.core.model.TimeSignature

/** Parsed notes with padded timing positions, the length of the pickup, if present, and the written [slurs]. */
public data class ParsedNotes(
    val steps: List<Step>,
    val pickupTicks: Int,
    val slurs: List<Slur> = emptyList(),
)

/** Parser for the note text a passage's notes are written in; the grammar is in `docs/algorithms/note-text.md`. */
public object NoteText {
    /**
     * Parses note text into steps using the padded timing positions. Use [parseWithPickup] when building a passage
     * that needs the pickup length. Throws [IllegalArgumentException] naming the token on bad input.
     */
    public fun parse(
        text: String,
        timeSignature: TimeSignature,
    ): List<Step> = parseWithPickup(text, timeSignature).steps

    /** Parses the steps and any short first bar named by a bar line. */
    public fun parseWithPickup(
        text: String,
        timeSignature: TimeSignature,
    ): ParsedNotes {
        val tokens = tokenize(text)
        require(tokens.isNotEmpty()) { "note text is empty" }
        val barTicks = timeSignature.barTicks
        val steps = ArrayList<Step>()
        var position = 0
        var barStart = 0
        var pickupTicks = 0
        val slurs = SlurTracker()
        for (token in tokens) {
            if (token.text == BAR_LINE) {
                val length = position - barStart
                if (barStart == 0 && length in 1 until barTicks) {
                    pickupTicks = length
                } else {
                    token.check(length == barTicks) { "bar has $length ticks, expected $barTicks for $timeSignature" }
                }
                barStart = position
            } else {
                slurs.mark(token, position)
                val (notes, length) = token.parseEvent()
                if (notes.isNotEmpty()) steps += Step(position, notes)
                position += length
            }
        }
        slurs.requireClosed()
        val lastBar = position - barStart
        val incompleteTicks =
            when {
                barStart == 0 -> lastBar % barTicks
                lastBar == barTicks -> 0
                else -> lastBar
            }
        require(
            incompleteTicks == 0,
        ) { "the last bar has $incompleteTicks ticks, expected $barTicks for $timeSignature" }
        require(steps.isNotEmpty()) { "note text has no notes, only rests" }
        val shift = if (pickupTicks == 0) 0 else barTicks - pickupTicks
        return ParsedNotes(
            if (shift == 0) steps else steps.map { it.copy(onsetTicks = it.onsetTicks + shift) },
            pickupTicks,
            slurs.shifted(shift),
        )
    }
}

/** Collects the slurs of a note text: `(` opens one at an event's onset, `)` closes it there. */
private class SlurTracker {
    private val slurs = ArrayList<Slur>()
    private var start: Int? = null

    /** Applies the slur marks of [token], an event at [position] ticks. */
    fun mark(
        token: Token,
        position: Int,
    ) {
        if (token.opensSlur) {
            token.check(start == null) { "a slur cannot start inside another slur" }
            start = position
        }
        if (token.closesSlur) {
            val opened = start ?: token.fail("')' closes a slur that was not opened")
            token.check(opened != position) { "a slur needs at least two notes" }
            slurs += Slur(opened, position)
            start = null
        }
    }

    fun requireClosed() = require(start == null) { "a slur opened at $start ticks is never closed with ')'" }

    /** The slurs moved [shift] ticks later, as a pickup moves the steps. */
    fun shifted(shift: Int): List<Slur> = slurs.map { Slur(it.startTicks + shift, it.endTicks + shift) }
}

/** A space-separated token (a chord with its spaces is one token) and its 1-based [index], for error messages. */
private class Token(
    val index: Int,
    val text: String,
) {
    inline fun check(
        ok: Boolean,
        message: () -> String,
    ) = require(ok) { "token $index '$text': ${message()}" }

    fun fail(message: String): Nothing = throw IllegalArgumentException("token $index '$text': $message")

    val opensSlur: Boolean = text.startsWith(SLUR_OPEN)
    val closesSlur: Boolean = text.endsWith(SLUR_CLOSE)

    /** The event without its slur marks. */
    private val body: String = text.removePrefix(SLUR_OPEN.toString()).removeSuffix(SLUR_CLOSE.toString())

    /** The notes (none for a rest) and the length in ticks. */
    fun parseEvent(): Pair<Set<ScoreNote>, Int> {
        check(SLUR_OPEN !in body && SLUR_CLOSE !in body) { "a slur mark belongs directly before or after an event" }
        val text = body
        check(!(text.startsWith(REST) && (opensSlur || closesSlur))) { "a slur mark cannot sit on a rest" }
        if (text.startsWith(REST)) return emptySet<ScoreNote>() to length(text.drop(1))
        val pitches = ArrayList<Int>()
        val fingers = ArrayList<Int?>()
        val lengthText: String
        if (text.startsWith(CHORD_OPEN)) {
            val close = text.indexOf(CHORD_CLOSE)
            check(close > 1) { "empty chord" }
            text.substring(1, close).split(' ').forEach {
                val (pitch, afterPitch) = pitchAt(it)
                val (finger, rest) = fingerAt(afterPitch)
                check(rest.isEmpty()) { "give a chord one length after ']', not '$rest' on '$it'" }
                pitches += pitch
                fingers += finger
            }
            lengthText = text.substring(close + 1)
        } else {
            val (pitch, afterPitch) = pitchAt(text)
            val (finger, rest) = fingerAt(afterPitch)
            pitches += pitch
            fingers += finger
            lengthText = rest
        }
        check(pitches.toSet().size == pitches.size) { "the same pitch twice in a chord" }
        val staccato = lengthText.endsWith(STACCATO)
        val length = length(lengthText.removeSuffix(STACCATO.toString()))
        return pitches.indices.mapTo(LinkedHashSet()) {
            ScoreNote(MidiNote(pitches[it]), length, staccato, fingers[it])
        } to length
    }

    /** The finger written as `/n` at the start of [text] (null when absent), and the text after it. */
    private fun fingerAt(text: String): Pair<Int?, String> {
        if (!text.startsWith(FINGER_MARK)) return null to text
        val digits = text.drop(1).takeWhile { it.isDigit() }
        check(digits.isNotEmpty()) { "expected a finger number after '$FINGER_MARK'" }
        val finger = digits.toIntOrNull()
        check(finger != null && finger in MIN_FINGER..MAX_FINGER) { "finger must be $MIN_FINGER-$MAX_FINGER" }
        return finger to text.substring(1 + digits.length)
    }

    /** The MIDI pitch of the note name at the start of [name], and the text after it. */
    private fun pitchAt(name: String): Pair<Int, String> {
        check(name.firstOrNull() in 'A'..'G') { "unknown note name" }
        val match = PITCH_REGEX.find(name) ?: fail("expected an octave number after the note name")
        val (letter, accidental, octaveText) = match.destructured
        val octave = octaveText.toIntOrNull() ?: fail("octave $octaveText out of range $MIN_OCTAVE..$MAX_OCTAVE")
        check(octave in MIN_OCTAVE..MAX_OCTAVE) { "octave $octave out of range $MIN_OCTAVE..$MAX_OCTAVE" }
        val midi = (octave + 1) * SEMITONES + PITCH_CLASS.getValue(letter.single()) + ACCIDENTAL.getValue(accidental)
        check(midi in 0..MAX_MIDI) { "pitch $midi is outside MIDI 0..$MAX_MIDI" }
        return midi to name.substring(match.value.length)
    }

    private fun length(code: String): Int {
        val base = LENGTHS[code.removeSuffix(DOT)] ?: fail("unknown length '$code'")
        return if (code.endsWith(DOT)) base + base / 2 else base
    }
}

/** Splits on spaces, keeping a bracketed chord together as one token. */
private fun tokenize(text: String): List<Token> {
    val tokens = ArrayList<Token>()
    val parts = text.split(WHITESPACE).filter { it.isNotEmpty() }.iterator()
    while (parts.hasNext()) {
        var part = parts.next()
        val index = tokens.size + 1
        while (part.removePrefix(SLUR_OPEN.toString()).startsWith(CHORD_OPEN) && CHORD_CLOSE !in part) {
            require(parts.hasNext()) { "token $index '$part': chord is not closed with ']'" }
            part += " " + parts.next()
        }
        tokens += Token(index, part)
    }
    return tokens
}

private const val BAR_LINE = "|"
private const val REST = "r"
private const val DOT = "."
private const val SLUR_OPEN = '('
private const val SLUR_CLOSE = ')'
private const val STACCATO = '\''
private const val CHORD_OPEN = '['
private const val CHORD_CLOSE = ']'
private const val FINGER_MARK = '/'
private const val MIN_FINGER = 1
private const val MAX_FINGER = 5
private const val SEMITONES = 12
private const val MIN_OCTAVE = -1
private const val MAX_OCTAVE = 9
private const val MAX_MIDI = 127
private const val WHOLE_TICKS = 4 * TICKS_PER_QUARTER
private val WHITESPACE = Regex("\\s+")
private val PITCH_REGEX = Regex("^([A-G])([#b]?)(-?\\d+)")
private val PITCH_CLASS = mapOf('C' to 0, 'D' to 2, 'E' to 4, 'F' to 5, 'G' to 7, 'A' to 9, 'B' to 11)
private val ACCIDENTAL = mapOf("" to 0, "#" to 1, "b" to -1)
private val LENGTHS =
    mapOf(
        "w" to WHOLE_TICKS,
        "h" to WHOLE_TICKS / 2,
        "q" to WHOLE_TICKS / 4,
        "e" to WHOLE_TICKS / 8,
        "s" to WHOLE_TICKS / 16,
    )
