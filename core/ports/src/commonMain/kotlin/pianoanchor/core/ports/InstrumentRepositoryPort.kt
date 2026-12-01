package pianoanchor.core.ports

import pianoanchor.core.model.Instrument
import pianoanchor.core.model.StorageUnavailableException
import kotlin.time.Instant

/**
 * Driven port: the pianos the app has seen, kept across app restarts and keyed by [Instrument.deviceId].
 * Contract: `pianoanchor.testing.InstrumentRepositoryPortContractTest`.
 */
public interface InstrumentRepositoryPort {
    /**
     * Stores [instrument]. When its device id is already stored, replaces name and lastSeen and keeps the earlier of
     * the stored and the given firstSeen. For a stable device id (`isStableDeviceId`) the identity is replaced only
     * when the given one is non-null: a null identity keeps the stored one, so a lost Identity Reply doesn't erase it.
     * For an unstable id (`sys:`, which may later name another piano) the given identity always replaces the stored
     * one, so null clears it. A new device is stored with the given [Instrument.sustainPedal]; a stored one keeps its
     * stored value: only [setSustainPedal] changes it. Throws [StorageUnavailableException] when the store can't be
     * read or written.
     */
    public suspend fun upsert(instrument: Instrument)

    /**
     * The stored instrument with [deviceId], or null if none is stored. Throws [StorageUnavailableException] when the
     * store can't be read or written.
     */
    public suspend fun get(deviceId: String): Instrument?

    /**
     * Sets whether the stored piano [deviceId] has a sustain pedal and stamps its updatedAt with [at] (sync keeps the
     * newest record). Does nothing when no piano with that id is stored. Changes no other field. Throws
     * [StorageUnavailableException] when the store can't be read or written.
     */
    public suspend fun setSustainPedal(
        deviceId: String,
        sustainPedal: Boolean,
        at: Instant,
    )

    /**
     * The stored piano seen most recently (greatest lastSeen; on a tie the smallest deviceId), or null when none is
     * stored. Throws [StorageUnavailableException] when the store can't be read or written.
     */
    public suspend fun latest(): Instrument?
}
