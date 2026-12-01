package pianoanchor.engine.midi

import pianoanchor.core.model.LinkResumed
import pianoanchor.core.model.MidiEvent
import pianoanchor.core.model.MidiNote
import pianoanchor.core.model.NoteOff
import pianoanchor.core.model.NoteOn
import pianoanchor.core.model.Passage
import pianoanchor.engine.Tunables
import kotlin.time.Duration.Companion.milliseconds

/** Checks whether a hardware Start key is outside the music's range. */
public object StartKey {
    /** True if [key] clears the pitch margin and the run does not accept any key as music. */
    public fun safeFor(
        key: Int,
        passage: Passage,
        anyKeyTask: Boolean = false,
    ): Boolean {
        if (anyKeyTask) return false
        var lowest = MidiNote.RANGE.last
        var highest = MidiNote.RANGE.first
        for (step in passage.steps) {
            for (note in step.pitches) {
                lowest = minOf(lowest, note.number)
                highest = maxOf(highest, note.number)
            }
        }
        val margin = Tunables.START_KEY_MARGIN_SEMITONES
        return key <= lowest - margin || key >= highest + margin
    }
}

/** A note down and up on the Start key, completed within the configured tap limit. */
public class StartKeyTap(
    private val key: Int,
) {
    private var downAt: Long? = null
    private var held = false

    /** Whether [event] is a press or release of the configured key. */
    public fun matches(event: MidiEvent): Boolean =
        when (event) {
            is NoteOn -> event.note.number == key
            is NoteOff -> event.note.number == key
            else -> false
        }

    /** True when [event] completes a fresh tap. A reconnect discards the earlier key state. */
    public fun onEvent(event: MidiEvent): Boolean {
        if (event is LinkResumed) {
            held = false
            reset()
        }
        return when {
            !matches(event) -> {
                false
            }

            event is NoteOn -> {
                if (!held) downAt = event.timestampNanos
                held = true
                false
            }

            else -> {
                releasedAt(event.timestampNanos)
            }
        }
    }

    private fun releasedAt(at: Long): Boolean {
        val down = downAt
        held = false
        reset()
        val maxHold = Tunables.START_KEY_MAX_HOLD_MS.milliseconds.inWholeNanoseconds
        return down != null && at - down in 0..maxHold
    }

    /** Begins a readiness window. An already-held key must be released first. */
    public fun reset() {
        downAt = null
    }
}
