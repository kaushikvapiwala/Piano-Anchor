package pianoanchor.core.ports

import kotlinx.coroutines.flow.Flow
import pianoanchor.core.model.LearnerProfile
import pianoanchor.core.model.StorageUnavailableException

/**
 * Driven port: the learners of this phone and which one is active. The stores of learner data (attempts, reviews and
 * skill states, per-learner settings) read and write only the active learner's rows; their ports take no profile.
 * Names are trimmed before they are checked (1 to `PROFILE_NAME_MAX_LENGTH` characters, not blank). Throws
 * [StorageUnavailableException] when the store can't be read or written.
 * Contract: `pianoanchor.testing.ProfileRepositoryPortContractTest`.
 */
public interface ProfileRepositoryPort {
    /** Every learner, oldest first; emitted on collection and again after every change. */
    public val profiles: Flow<List<LearnerProfile>>

    /**
     * Every learner, the one made active (or created) most recently first: the "Who's practising?" order. Setting the
     * learner who is already active still moves them first. Emitted like [profiles].
     */
    public val byLastActive: Flow<List<LearnerProfile>>

    /** The active learner; null only before the first one exists. Emitted on collection and after every change. */
    public val active: Flow<LearnerProfile?>

    /**
     * Adds a learner named [name], first in [byLastActive]. The first learner becomes active; later ones don't (call
     * [setActive]). [IllegalArgumentException] for a bad name.
     */
    public suspend fun create(name: String): LearnerProfile

    /** Renames the learner [id], keeping the id. [IllegalArgumentException] for a bad name or an unknown id. */
    public suspend fun rename(
        id: String,
        name: String,
    )

    /**
     * Makes the learner [id] the active one and first in [byLastActive]. [IllegalArgumentException] for an unknown id.
     */
    public suspend fun setActive(id: String)

    /**
     * Deletes the learner [id] with their attempts, reviews, skill states and settings; other learners' data stays.
     * Deleting the active learner makes the oldest remaining one active (and first in
     * [byLastActive]). An unknown id changes nothing. [IllegalStateException] for the last learner.
     */
    public suspend fun delete(id: String)
}
