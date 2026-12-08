package pianoanchor.engine.onboarding

import pianoanchor.core.model.MidiNote
import pianoanchor.core.model.NoteOn
import pianoanchor.engine.Tunables

private const val SEMITONES_PER_OCTAVE = 12

/** The pitch classes of the chord the onboarding plays: C, E and G. */
private val ECHO_PITCH_CLASSES = listOf(0, 4, 7)

/**
 * True when [played] (NoteOns in order) has the pitch classes C, E, G in that order, ignoring octave, with at most
 * one wrong note before C. Notes after the G don't matter.
 */
public fun echoMatches(played: List<NoteOn>): Boolean =
    (0..Tunables.ONBOARDING_ECHO_MAX_STRAY_NOTES).any { strays ->
        val notes = pitchClasses(played).drop(strays)
        notes.size >= ECHO_PITCH_CLASSES.size && notes.take(ECHO_PITCH_CLASSES.size) == ECHO_PITCH_CLASSES
    }

/**
 * True while [played] could still become a match with more notes: it is a start of C, E, G after at most one stray
 * note. When it is false and [echoMatches] is too, the attempt is a miss.
 */
public fun echoCanStillMatch(played: List<NoteOn>): Boolean =
    (0..Tunables.ONBOARDING_ECHO_MAX_STRAY_NOTES).any { strays ->
        val notes = pitchClasses(played).drop(strays)
        notes.size <= ECHO_PITCH_CLASSES.size && notes == ECHO_PITCH_CLASSES.take(notes.size)
    }

private fun pitchClasses(played: List<NoteOn>) = played.map { it.note.number % SEMITONES_PER_OCTAVE }

/**
 * How far an attempt has got: [accepted] of C, E, G in order (0-3); [wrong] is the note that just broke it, with the
 * pitch class that was [expected] (null when nothing broke). A broken attempt has [accepted] 0: it starts again.
 */
public data class EchoProgress(
    val accepted: Int,
    val wrong: MidiNote? = null,
    val expected: Int? = null,
)

/** The progress of [played] (the current attempt's NoteOns in order), using the same rules as [echoMatches]. */
public fun echoProgress(played: List<NoteOn>): EchoProgress {
    val tries =
        (0..Tunables.ONBOARDING_ECHO_MAX_STRAY_NOTES).map { strays ->
            val notes = played.drop(strays)
            val run =
                notes
                    .map { it.note.number % SEMITONES_PER_OCTAVE }
                    .zip(ECHO_PITCH_CLASSES)
                    .takeWhile { (a, b) ->
                        a ==
                            b
                    }.size
            Try(run, notes.getOrNull(run)?.takeIf { run < ECHO_PITCH_CLASSES.size }?.note)
        }
    // An attempt that still fits (no breaking note) beats one that doesn't; then the longer run wins.
    val best = tries.filter { it.broken == null }.maxByOrNull { it.run } ?: tries.maxBy { it.run }
    val broken = best.broken ?: return EchoProgress(best.run)
    return EchoProgress(0, broken, ECHO_PITCH_CLASSES[best.run])
}

private class Try(
    val run: Int,
    val broken: MidiNote?,
)
