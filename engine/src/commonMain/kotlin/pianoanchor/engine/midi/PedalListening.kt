package pianoanchor.engine.midi

import pianoanchor.core.model.InputOpened
import pianoanchor.core.model.LinkDropped
import pianoanchor.core.model.MidiEvent

/**
 * Whether a pedal reader is listening after [event]: true from [InputOpened], false from [LinkDropped],
 * else [listening].
 */
public fun pedalListening(
    listening: Boolean,
    event: MidiEvent,
): Boolean =
    when (event) {
        is InputOpened -> true
        is LinkDropped -> false
        else -> listening
    }
