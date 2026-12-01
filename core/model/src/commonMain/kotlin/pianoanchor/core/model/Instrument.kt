package pianoanchor.core.model

import kotlin.time.Instant

/**
 * A piano the app has seen. [deviceId] is its [MidiDevice.id], which is not always stable (see [isStableDeviceId]);
 * [name] is the platform's display name; [identity] is null when the piano did not answer the Identity Request.
 * [lastSeen] is never before [firstSeen]. [updatedAt] is when this entry was last written (the last sighting by
 * default): the sync merge keeps the newer entry of a device.
 */
public data class Instrument(
    val deviceId: String,
    val name: String,
    val identity: InstrumentIdentity?,
    val firstSeen: Instant,
    val lastSeen: Instant,
    val updatedAt: Instant = lastSeen,
    /** Whether the piano has a sustain pedal (CC 64); true until set otherwise. Synced with the piano's record. */
    val sustainPedal: Boolean = true,
) {
    init {
        require(deviceId.isNotBlank()) { "instrument device id must not be blank" }
        require(lastSeen >= firstSeen) { "lastSeen ($lastSeen) must not be before firstSeen ($firstSeen)" }
    }
}
