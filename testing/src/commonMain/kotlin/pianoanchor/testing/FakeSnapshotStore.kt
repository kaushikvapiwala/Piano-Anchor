package pianoanchor.testing

import pianoanchor.core.model.ProgressSnapshot
import pianoanchor.core.model.SNAPSHOT_FORMAT
import pianoanchor.core.model.SkillState
import pianoanchor.core.model.StorageUnavailableException
import pianoanchor.core.ports.SnapshotStorePort
import pianoanchor.engine.sync.SnapshotMerge

/**
 * In-memory [SnapshotStorePort]: [replace] stores the snapshot whole (and its [states]) or, when it breaks a rule the
 * SQL store enforces with keys (a repeated attempt id), changes nothing. [export] lists in the order the port
 * documents. Forgets everything when the process ends.
 */
class FakeSnapshotStore(
    initial: ProgressSnapshot =
        ProgressSnapshot(SNAPSHOT_FORMAT, emptyList(), emptyList(), emptyList(), emptyList()),
) : SnapshotStorePort {
    private var snapshot: ProgressSnapshot = SnapshotMerge.sorted(initial)

    /** The skill states by profile id the last [replace] was given. */
    var states: Map<String, List<SkillState>> = emptyMap()
        private set

    /** How many times [replace] succeeded. */
    var replaceCount: Int = 0
        private set

    /** While true, every call throws [StorageUnavailableException]. */
    var failing: Boolean = false

    override suspend fun export(): ProgressSnapshot {
        failIfFailing("export")
        return snapshot
    }

    override suspend fun replace(
        snapshot: ProgressSnapshot,
        states: Map<String, List<SkillState>>,
    ) {
        failIfFailing("replace")
        val ids = snapshot.profiles.flatMap { data -> data.attempts.map { it.id } }
        require(ids.size == ids.toSet().size) { "an attempt id is repeated" }
        this.snapshot = SnapshotMerge.sorted(snapshot)
        this.states = states
        replaceCount++
    }

    private fun failIfFailing(operation: String) {
        if (failing) throw StorageUnavailableException("$operation failed")
    }
}
