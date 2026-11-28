package pianoanchor.core.ports

import pianoanchor.core.model.ProgressSnapshot
import pianoanchor.core.model.SkillState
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
     * Replaces all learner and per-phone data with [snapshot] in one transaction: either all of it is written or, when
     * it fails, none. [states] are the rebuilt skill states by profile id (a profile without an entry has none), stored
     * in the same transaction so no profile has reviews without states. Which learner is active, when each was last
     * active and the per-phone settings (the last piano, the update check) stay as they are; when the active learner
     * is no longer in [snapshot] the oldest remaining one becomes active.
     */
    public suspend fun replace(
        snapshot: ProgressSnapshot,
        states: Map<String, List<SkillState>>,
    )
}
