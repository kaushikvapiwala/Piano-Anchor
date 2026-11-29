package pianoanchor.testing

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import pianoanchor.core.model.Attempt
import pianoanchor.core.model.ProgressSnapshot
import pianoanchor.core.model.Replacement
import pianoanchor.core.model.Review
import pianoanchor.core.model.SNAPSHOT_FORMAT
import pianoanchor.core.model.SkillState
import pianoanchor.core.model.StorageUnavailableException
import pianoanchor.core.ports.SnapshotStorePort
import pianoanchor.engine.sync.SnapshotMerge

/**
 * In-memory [SnapshotStorePort]: [update] stores the replacement whole (and its [states]) or, when it breaks a rule the
 * SQL store enforces with keys (a repeated attempt id), changes nothing; [rekeyProfile] renames a learner. [export]
 * lists in the order the port documents. Forgets everything when the process ends.
 */
class FakeSnapshotStore(
    initial: ProgressSnapshot =
        ProgressSnapshot(SNAPSHOT_FORMAT, emptyList(), emptyList(), emptyList(), emptyList()),
) : SnapshotStorePort {
    private val updates = Mutex()
    private var snapshot: ProgressSnapshot = SnapshotMerge.sorted(initial)

    /** The skill states by profile id the last [update] was given. */
    var states: Map<String, List<SkillState>> = emptyMap()
        private set

    /** How many times [update] succeeded. */
    var replaceCount: Int = 0
        private set

    /** While true, every call throws [StorageUnavailableException]. */
    var failing: Boolean = false

    override suspend fun export(): ProgressSnapshot {
        failIfFailing("export")
        return snapshot
    }

    override suspend fun update(change: (ProgressSnapshot) -> Replacement) {
        failIfFailing("update")
        updates.withLock {
            val replacement = change(snapshot)
            val ids = replacement.snapshot.profiles.flatMap { data -> data.attempts.map { it.id } }
            require(ids.size == ids.toSet().size) { "an attempt id is repeated" }
            snapshot = SnapshotMerge.sorted(replacement.snapshot)
            states = replacement.states
            replaceCount++
        }
    }

    override suspend fun rekeyProfile(
        fromId: String,
        toId: String,
    ) {
        failIfFailing("rekey")
        updates.withLock {
            if (snapshot.profiles.none { it.profile.id == fromId }) return
            require(snapshot.profiles.none { it.profile.id == toId }) { "a learner $toId exists already" }
            snapshot =
                SnapshotMerge.sorted(
                    snapshot.copy(
                        profiles =
                            snapshot.profiles.map {
                                if (it.profile.id == fromId) it.copy(profile = it.profile.copy(id = toId)) else it
                            },
                    ),
                )
            states = states.mapKeys { (id, _) -> if (id == fromId) toId else id }
        }
    }

    /** Saves [attempt] and [review] for the learner [profileId] as the normal stores do, between two updates. */
    suspend fun saveRun(
        profileId: String,
        attempt: Attempt,
        review: Review,
    ) {
        updates.withLock {
            snapshot =
                SnapshotMerge.sorted(
                    snapshot.copy(
                        profiles =
                            snapshot.profiles.map {
                                if (it.profile.id == profileId) {
                                    it.copy(attempts = it.attempts + attempt, reviews = it.reviews + review)
                                } else {
                                    it
                                }
                            },
                    ),
                )
        }
    }

    private fun failIfFailing(operation: String) {
        if (failing) throw StorageUnavailableException("$operation failed")
    }
}

/** Replaces everything in this store with [snapshot] and [states], whatever it held (an [SnapshotStorePort.update]). */
suspend fun SnapshotStorePort.replace(
    snapshot: ProgressSnapshot,
    states: Map<String, List<SkillState>> = emptyMap(),
) = update { Replacement(snapshot, states) }
