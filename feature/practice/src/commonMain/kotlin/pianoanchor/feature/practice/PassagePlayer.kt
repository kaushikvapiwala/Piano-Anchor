package pianoanchor.feature.practice

import pianoanchor.core.model.MidiDevice
import pianoanchor.core.model.MidiDeviceUnavailableException
import pianoanchor.core.model.Passage
import pianoanchor.core.model.TICKS_PER_QUARTER
import pianoanchor.core.model.Tone
import pianoanchor.core.ports.MidiOutputPort
import pianoanchor.core.ports.TonePort
import pianoanchor.engine.midi.canPlayOn
import pianoanchor.engine.midi.playTones

private const val MILLIS_PER_MINUTE = 60_000L

/**
 * Plays a passage for the learner to hear: on [device] when [output] lists it, else on the speaker through [tone]. A
 * MIDI send that fails moves the rest of this player's life to the speaker, as the ear trainer does.
 */
public class PassagePlayer(
    private val device: MidiDevice,
    private val output: MidiOutputPort,
    private val tone: TonePort,
) {
    private var speakerOnly = false

    /**
     * Plays [tones] and returns when they have ended; cancelling stops the sound. A piano that fails midway hands the
     * rest to the speaker: only the tones not yet struck, moved so the first sounds at once (the failure happens at its
     * onset), which keeps the sound on the timeline the screen's cursor follows.
     */
    internal suspend fun play(tones: List<Tone>) {
        var rest = tones
        if (!speakerOnly && output.canPlayOn(device)) {
            var struck = 0
            try {
                output.playTones(device, tones) { struck++ }
                return
            } catch (_: MidiDeviceUnavailableException) {
                speakerOnly = true
                rest = tones.sortedBy { it.startMs }.drop(struck)
            }
        }
        val from = rest.minOfOrNull { it.startMs } ?: return
        tone.play(rest.map { it.copy(startMs = it.startMs - from) })
    }
}

/** The passage's notes as tones at its written tempo: each starts at its step's onset and lasts its written length. */
internal fun Passage.tones(): List<Tone> =
    steps.flatMap { step ->
        step.notes.map {
            Tone(
                it.pitch,
                step.onsetTicks.toMillis(tempoBpm),
                maxOf(1L, it.lengthTicks.toMillis(tempoBpm)),
            )
        }
    }

/**
 * The passage's rhythm as tones at [bpm] quarter notes per minute on a single pitch ([TAP_DEMO_PITCH]): each step
 * starts at its onset and lasts half of its shortest note length (clamped to at least 1 ms) so repeated notes sound
 * distinct.
 */
internal fun Passage.rhythmTones(bpm: Int): List<Tone> =
    steps.map { step ->
        val lengthTicks = step.notes.minOf { it.lengthTicks }
        Tone(
            TAP_DEMO_PITCH,
            step.onsetTicks.toMillis(bpm),
            maxOf(1L, lengthTicks.toMillis(bpm) / 2),
        )
    }

private val TAP_DEMO_PITCH = pianoanchor.core.model.MidiNote(60)

/** Ticks as milliseconds at [bpm] quarter notes a minute. */
internal fun Int.toMillis(bpm: Int): Long = this * MILLIS_PER_MINUTE / (TICKS_PER_QUARTER.toLong() * bpm)
