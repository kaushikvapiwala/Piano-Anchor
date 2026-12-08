package pianoanchor.engine.midi

import pianoanchor.core.model.ControlChange
import pianoanchor.core.model.InputOpened
import pianoanchor.core.model.LinkDropped
import pianoanchor.core.model.LinkResumed
import pianoanchor.core.model.MidiEvent
import pianoanchor.core.model.NoteOff
import pianoanchor.core.model.NoteOn
import pianoanchor.core.model.SysEx

/**
 * Canonical bytes for a [MidiEvent]: the status byte is always present (no running status) and SysEx is framed
 * with 0xF0…0xF7. `MidiParser().feed(encode(event), t)` gives back exactly `listOf(event)` stamped with `t`.
 * Fails for `LinkDropped` and `LinkResumed`: the adapter makes them up, no instrument sends them.
 */
public object MidiEncoder {
    /** The MIDI 1.0 bytes of [event]. */
    public fun encode(event: MidiEvent): ByteArray =
        when (event) {
            is NoteOn -> channelMessage(NOTE_ON, event.channel, event.note.number, event.velocity)
            is NoteOff -> channelMessage(NOTE_OFF, event.channel, event.note.number, event.velocity)
            is ControlChange -> channelMessage(CONTROL_CHANGE, event.channel, event.controller, event.value)
            is LinkDropped -> throw IllegalArgumentException("LinkDropped is not a MIDI message and has no bytes")
            is LinkResumed -> throw IllegalArgumentException("LinkResumed is not a MIDI message and has no bytes")
            is InputOpened -> throw IllegalArgumentException("InputOpened is not a MIDI message and has no bytes")
            is SysEx -> (listOf(START_OF_SYSEX) + event.payload + END_OF_SYSEX).toBytes()
        }

    private fun channelMessage(
        kind: Int,
        channel: Int,
        first: Int,
        second: Int,
    ): ByteArray = listOf(kind or channel, first, second).toBytes()

    private fun List<Int>.toBytes() = ByteArray(size) { this[it].toByte() }
}

private const val NOTE_OFF = 0x80
private const val NOTE_ON = 0x90
private const val CONTROL_CHANGE = 0xB0
private const val START_OF_SYSEX = 0xF0
private const val END_OF_SYSEX = 0xF7
