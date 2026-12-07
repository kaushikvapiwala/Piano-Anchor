package pianoanchor.feature.practice

import pianoanchor.core.model.KeySignature
import pianoanchor.core.model.MidiNote
import pianoanchor.engine.notation.Engraving

private const val SEMITONES_PER_OCTAVE = 12
private const val LETTERS_PER_OCTAVE = 7
private const val KEY_STRIP_OCTAVES = 2

/** Letter index (C = 0 … B = 6) of each pitch class; a sharp shares its natural's letter. */
private val LETTER_OF_PITCH_CLASS = listOf(0, 0, 1, 1, 2, 3, 3, 4, 4, 5, 5, 6)
private val BLACK_PITCH_CLASSES = setOf(1, 3, 6, 8, 10)

/** E4, the treble staff's bottom line, as a diatonic index (octave × 7 + letter). */
private val BOTTOM_LINE = diatonicIndex(MidiNote(64))

/**
 * The key strip's note numbers: from the C at or below [lowestNote] to the B at or above [highestNote] (the passage's
 * lowest and highest notes), at least two octaves (C4 and E4 → C4–B5). Moved down an octave at a time where needed so
 * they stay within MIDI's 0–127, so the strip ends on B8 (note 119) at most: notes above it have no key
 * (built-in passages fit).
 */
internal fun keyStripRange(
    lowestNote: MidiNote,
    highestNote: MidiNote = lowestNote,
): IntRange {
    val octave = SEMITONES_PER_OCTAVE
    val minLength = KEY_STRIP_OCTAVES * octave
    val firstC = lowestNote.number - lowestNote.number % octave
    val lastB = highestNote.number - highestNote.number % octave + octave - 1
    val end = maxOf(lastB, firstC + minLength - 1)
    // Past the keyboard's top: slide the whole strip down by whole octaves.
    val shift = maxOf(0, end - MidiNote.RANGE.last + octave - 1) / octave * octave
    return (firstC - shift)..(end - shift)
}

/** Whether this is a black key. */
internal val MidiNote.isBlack: Boolean get() = number % SEMITONES_PER_OCTAVE in BLACK_PITCH_CLASSES

/**
 * Half staff spaces above the treble staff's bottom line (E4 = 0, F4 = 1, C4 = −2, F5 = 8). A sharp sits where its
 * natural does.
 */
internal val MidiNote.staffPosition: Int get() = diatonicIndex(this) - BOTTOM_LINE

/** Where this note sits in [key], spelled by `Engraving.spelledStep` so the head matches its accidental. */
internal fun MidiNote.staffPosition(key: KeySignature): Int = Engraving.spelledStep(this, key) - BOTTOM_LINE

private fun diatonicIndex(note: MidiNote): Int =
    note.number / SEMITONES_PER_OCTAVE * LETTERS_PER_OCTAVE + LETTER_OF_PITCH_CLASS[note.number % SEMITONES_PER_OCTAVE]
