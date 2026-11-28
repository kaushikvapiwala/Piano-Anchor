package pianoanchor.engine.sync

import pianoanchor.core.model.ProgressSnapshot
import pianoanchor.core.model.Replacement
import pianoanchor.core.model.SNAPSHOT_FORMAT
import pianoanchor.core.model.SyncFailure
import pianoanchor.core.model.SyncUnavailableException
import pianoanchor.core.ports.RemoteSnapshot
import pianoanchor.core.ports.SnapshotStorePort
import pianoanchor.core.ports.SyncPort
import pianoanchor.engine.Tunables
import pianoanchor.engine.learner.ReviewReplay
import kotlin.time.Clock
import kotlin.time.Instant

/** How a [SyncUseCase.sync] ended. */
public sealed interface SyncResult {
    /** Local and remote now hold the same merged data, as of [at]. */
    public data class Synced(
        val at: Instant,
    ) : SyncResult

    /** Nothing changed on this phone. [reason] says why (see [SyncFailure]). */
    public data class Failed(
        val reason: SyncFailure,
    ) : SyncResult
}

/**
 * One round of sync (`docs/algorithms/sync-merge.md`): reads what this phone knows from [store], merges it with the
 * remote snapshot, writes the merge to [remote] and only then replaces this phone's data with it, with each learner's
 * skill states rebuilt from their reviews by [replay]. [clock] is the wall clock.
 */
public class SyncUseCase(
    private val store: SnapshotStorePort,
    private val remote: SyncPort,
    private val replay: ReviewReplay,
    private val clock: Clock,
) {
    /**
     * Merges this phone with the remote. [SyncResult.Failed] with [SyncFailure.NEWER_FORMAT] when the remote was
     * written by a newer app (both sides stay as they were), with [SyncFailure.OTHER] when its bytes can't be read (it
     * is never overwritten), with [SyncFailure.CLASH] when other phones kept writing for more than
     * [Tunables.SYNC_MAX_CLASH_RETRIES] re-reads, and with the reason of a [SyncUnavailableException] of the remote
     * (this phone's data is untouched then). A storage failure of [store] is thrown.
     */
    public suspend fun sync(): SyncResult =
        try {
            mergeAndStore()
        } catch (e: SyncUnavailableException) {
            SyncResult.Failed(e.reason)
        } catch (_: NewerSnapshotFormatException) {
            SyncResult.Failed(SyncFailure.NEWER_FORMAT)
        }

    private suspend fun mergeAndStore(): SyncResult {
        val local = store.export()
        repeat(Tunables.SYNC_MAX_CLASH_RETRIES + 1) { round(local)?.let { return it } }
        return SyncResult.Failed(SyncFailure.CLASH)
    }

    /** One read, merge and write; null when the write clashed with another phone's. */
    private suspend fun round(local: ProgressSnapshot): SyncResult? {
        val current = remote.read()
        val other = if (current == null) NOTHING else decode(current)
        return if (other == null) {
            SyncResult.Failed(SyncFailure.OTHER)
        } else {
            write(SnapshotMerge.merge(local, other), current?.version)
        }
    }

    /** Writes [merged] over the remote version [version] and, if that took, over this phone's data; else null. */
    private suspend fun write(
        merged: ProgressSnapshot,
        version: String?,
    ): SyncResult? {
        if (!remote.write(SnapshotCodec.encode(merged), version)) return null
        // Merged into what is stored now, not stored over it: a run saved since the export survives.
        store.update { local ->
            val result = SnapshotMerge.merge(local, merged)
            Replacement(result, result.profiles.associate { it.profile.id to replay.statesOf(it.reviews) })
        }
        return SyncResult.Synced(clock.now())
    }

    /** The snapshot in [current], or null when its bytes are not one (it is then left as it is, never overwritten). */
    private fun decode(current: RemoteSnapshot): ProgressSnapshot? =
        try {
            SnapshotCodec.decode(current.bytes)
        } catch (_: IllegalArgumentException) {
            null
        }
}

private val NOTHING = ProgressSnapshot(SNAPSHOT_FORMAT, emptyList(), emptyList(), emptyList(), emptyList())
