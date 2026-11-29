package pianoanchor.core.ports

import pianoanchor.core.model.ProgressSnapshot
import pianoanchor.core.model.Replacement
import pianoanchor.core.model.StorageUnavailableException

/**
 * Driven port: the learner and per-phone data that sync carries, read out as one [ProgressSnapshot] and written back
 * whole. Throws [StorageUnavailableException] when the store can't be read or written.
 * Contract: `pianoanchor.testing.SnapshotStorePortContractTest`.
 */
public interface SnapshotStorePort {
    /**
     * Every learner with their attempts, reviews and practice settings, every piano and calibration and the tombstones
     * of deleted learners, in one consistent read. The snapshot is in [pianoanchor.core.model.SNAPSHOT_FORMAT].
     * Skill states are not part of it.
     */
    public suspend fun export(): ProgressSnapshot

    /**
     * Atomic read-modify-write, like `SettingsRepositoryPort.update`: reads the current data as a snapshot, passes it
     * to [change] and replaces all learner and per-phone data with the [Replacement] it returns, all in one
     * transaction, so nothing saved meanwhile is lost: no other write interleaves between the read and the write. When
     * [change] or the write throws, nothing changes and the exception is rethrown. [Replacement.states] are stored in
     * the same transaction, so no profile has reviews without states. Which learner is active, when each was last
     * active and the per-phone settings (the last piano, the update check) stay as they are; when the active learner
     * is no longer in the new snapshot the oldest remaining one becomes active. [change] runs inside the transaction:
     * it must be quick and must not call this store.
     */
    public suspend fun update(change: (ProgressSnapshot) -> Replacement)

    /**
     * Gives the learner [fromId] the id [toId], moving every row that belongs to them (attempts with their events and
     * notes, reviews, skill states, practice settings) in one transaction, so no row is left under the old id and a
     * failure changes nothing. Which learner is active stays with the learner. Used when a learner on this phone turns
     * out to be a learner already in Google Drive. Does nothing when [fromId] is no learner here. Throws
     * [IllegalArgumentException] when a learner [toId] exists already (the rows would collide).
     */
    public suspend fun rekeyProfile(
        fromId: String,
        toId: String,
    )
}
