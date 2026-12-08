package pianoanchor.core.model

/**
 * One MIDI message received from an instrument.
 * [timestampNanos] is in the monotonic clock domain of `ClockPort.nowNanos()`; only differences are meaningful.
 */
public sealed interface MidiEvent {
    public val timestampNanos: Long
}

/** Valid range of a MIDI channel as sent on the wire (shown to people as 1–16). */
private val CHANNEL_RANGE: IntRange = 0..15

/** Valid range of a MIDI data byte. */
private val DATA_RANGE: IntRange = 0..127

/** A key went down. [channel] is the wire value 0–15 (shown to people as 1–16); [velocity] is 1–127. */
public data class NoteOn(
    override val timestampNanos: Long,
    val channel: Int,
    val note: MidiNote,
    val velocity: Int,
) : MidiEvent {
    init {
        require(channel in CHANNEL_RANGE) { "channel must be in $CHANNEL_RANGE, was $channel" }
        require(velocity in VELOCITY_RANGE) { "velocity must be in $VELOCITY_RANGE, was $velocity" }
    }

    public companion object {
        public val VELOCITY_RANGE: IntRange = 1..127
    }
}

/** A key came up. [velocity] is the release velocity, 0–127. */
public data class NoteOff(
    override val timestampNanos: Long,
    val channel: Int,
    val note: MidiNote,
    val velocity: Int,
) : MidiEvent {
    init {
        require(channel in CHANNEL_RANGE) { "channel must be in $CHANNEL_RANGE, was $channel" }
        require(velocity in DATA_RANGE) { "velocity must be in $DATA_RANGE, was $velocity" }
    }
}

/** A controller moved, e.g. the sustain pedal (controller 64). [controller] and [value] are 0–127. */
public data class ControlChange(
    override val timestampNanos: Long,
    val channel: Int,
    val controller: Int,
    val value: Int,
) : MidiEvent {
    init {
        require(channel in CHANNEL_RANGE) { "channel must be in $CHANNEL_RANGE, was $channel" }
        require(controller in DATA_RANGE) { "controller must be in $DATA_RANGE, was $controller" }
        require(value in DATA_RANGE) { "value must be in $DATA_RANGE, was $value" }
    }
}

/** A complete System Exclusive message. [payload] holds the bytes between 0xF0 and 0xF7 (exclusive), each 0–127. */
public data class SysEx(
    override val timestampNanos: Long,
    val payload: List<Int>,
) : MidiEvent {
    init {
        payload.forEach { require(it in DATA_RANGE) { "payload byte must be in $DATA_RANGE, was $it" } }
    }
}

/**
 * The device's link dropped and the adapter is waiting for it to come back (up to `BLE_DROP_GRACE_MS`): nothing
 * arrives until a [LinkResumed], or the flow completes if the device stays gone. Readers that offer a control on the
 * piano (a pedal tap) stop offering it; readers that tolerate a gap ignore it.
 */
public data class LinkDropped(
    override val timestampNanos: Long,
) : MidiEvent

/**
 * The device's link dropped and was reopened; messages sent during the gap were lost. Readers that need every
 * message (a timed take) start over; readers that tolerate a gap (a wait-mode run, the monitor) ignore it.
 */
public data class LinkResumed(
    override val timestampNanos: Long,
) : MidiEvent

/**
 * The reader's input is open and this collector owns it: from here on, messages reach it. Emitted first by
 * `MidiInputPort.events` and again after each [LinkResumed]. Readers that don't care ignore it.
 */
public data class InputOpened(
    override val timestampNanos: Long,
) : MidiEvent
