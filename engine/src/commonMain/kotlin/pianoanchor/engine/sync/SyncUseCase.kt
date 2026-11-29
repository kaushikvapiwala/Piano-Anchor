package pianoanchor.engine.sync

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import pianoanchor.core.model.LearnerProfile
import pianoanchor.core.model.ProgressSnapshot
import pianoanchor.core.model.Replacement
import pianoanchor.core.model.SNAPSHOT_FORMAT
import pianoanchor.core.model.SyncFailure
import pianoanchor.core.model.SyncUnavailableException
import pianoanchor.core.ports.RemoteSnapshot
import pianoanchor.core.ports.SettingsRepositoryPort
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

    /**
     * Nothing was synced: this phone has never synced and some of its learners may be learners already in Drive. The
     * learner answers "same learner?" first ([SyncUseCase.planFirstSync], [SyncUseCase.firstSync]).
     */
    public data object Waiting : SyncResult

    /** Nothing changed on this phone. [reason] says why (see [SyncFailure]). */
    public data class Failed(
        val reason: SyncFailure,
    ) : SyncResult
}

/** What the first sync of a phone needs ([SyncUseCase.planFirstSync]). */
public sealed interface FirstSyncPlan {
    /** Nothing to ask: no learner here could be one in Drive, or this phone has synced before. */
    public data object SyncNow : FirstSyncPlan

    /**
     * Learners of this phone are not in Drive: ask "same learner?" for each [proposals] entry, offering the [remote]
     * learners (those Drive holds that this phone doesn't) or a new learner.
     */
    public data class Ask(
        val remote: List<LearnerProfile>,
        val proposals: List<MatchProposal>,
    ) : FirstSyncPlan

    /** The remote couldn't be read; [reason] says why. */
    public data class Failed(
        val reason: SyncFailure,
    ) : FirstSyncPlan
}

/**
 * One round of sync (`docs/algorithms/sync-merge.md`): reads what this phone knows from [store], merges it with the
 * remote snapshot, writes the merge to [remote] and only then replaces this phone's data with it, with each learner's
 * skill states rebuilt from their reviews by [replay]. [clock] is the wall clock. [settings] keeps whether this phone
 * has synced once: until then [sync] doesn't run when learners here might be learners in Drive, because it would upload
 * them as separate learners; the learner answers "same learner?" through [planFirstSync] and [firstSync] first.
 */
public class SyncUseCase(
    private val store: SnapshotStorePort,
    private val remote: SyncPort,
    private val replay: ReviewReplay,
    private val clock: Clock,
    private val settings: SettingsRepositoryPort,
) {
    private val mutableStatus = MutableStateFlow<SyncFailure?>(null)

    /**
     * Why the last sync did not finish ([SyncFailure]), or null after one that did (and before any). Settings turns the
     * reasons only the learner can fix into the "Sync paused" line.
     */
    public val status: StateFlow<SyncFailure?> = mutableStatus.asStateFlow()

    /**
     * Merges this phone with the remote. [SyncResult.Failed] with [SyncFailure.NEWER_FORMAT] when the remote was
     * written by a newer app (both sides stay as they were), with [SyncFailure.OTHER] when its bytes can't be read (it
     * is never overwritten), with [SyncFailure.CLASH] when other phones kept writing for more than
     * [Tunables.SYNC_MAX_CLASH_RETRIES] re-reads, and with the reason of a [SyncUnavailableException] of the remote
     * (this phone's data is untouched then). A storage failure of [store] is thrown.
     */
    public suspend fun sync(): SyncResult =
        when (val plan = planFirstSync()) {
            is FirstSyncPlan.Ask -> SyncResult.Waiting
            is FirstSyncPlan.Failed -> record(SyncResult.Failed(plan.reason))
            FirstSyncPlan.SyncNow -> merge()
        }

    /**
     * Whether the first sync of this phone has to ask "same learner?": reads the remote and compares. [FirstSyncPlan.SyncNow]
     * when this phone has synced before, when there is no remote file, or when every learner here is in the remote (or
     * was deleted there). Else [FirstSyncPlan.Ask] for the learners here that Drive doesn't know, with a proposal from
     * [LearnerMatch] for each. Nothing is changed.
     */
    public suspend fun planFirstSync(): FirstSyncPlan {
        if (settings.settings.first().firstSyncDone) return FirstSyncPlan.SyncNow
        return try {
            val current = remote.read()
            val other = current?.let(::decode)
            when {
                current == null -> FirstSyncPlan.SyncNow
                other == null -> FirstSyncPlan.Failed(SyncFailure.OTHER)
                else -> plan(store.export(), other)
            }
        } catch (e: SyncUnavailableException) {
            FirstSyncPlan.Failed(e.reason)
        } catch (_: NewerSnapshotFormatException) {
            FirstSyncPlan.Failed(SyncFailure.NEWER_FORMAT)
        }
    }

    private fun plan(
        local: ProgressSnapshot,
        other: ProgressSnapshot,
    ): FirstSyncPlan {
        val known = other.profiles.map { it.profile.id }.toSet()
        val deleted = other.tombstones.associate { it.profileId to it.deletedAt }
        val unknown =
            local.profiles.map { it.profile }.filter { profile ->
                profile.id !in known && deleted[profile.id].let { it == null || it < profile.updatedAt }
            }
        if (unknown.isEmpty()) return FirstSyncPlan.SyncNow
        val here = local.profiles.map { it.profile.id }.toSet()
        val choices = other.profiles.map { it.profile }.filter { it.id !in here }
        return FirstSyncPlan.Ask(choices, LearnerMatch.propose(unknown, choices))
    }

    /**
     * The first sync after the learner answered "same learner?": every [matches] entry with a remote learner gives that
     * learner here the Drive learner's id (`SnapshotStorePort.rekeyProfile`), so the merge unions their runs and
     * reviews; the others stay separate learners. An entry is skipped when its local learner is gone, when its Drive
     * learner already exists here or was already taken by an earlier entry. Then merges like [sync], without asking
     * again. A storage failure of [store] is thrown.
     */
    public suspend fun firstSync(matches: List<MatchProposal>): SyncResult {
        val here =
            store
                .export()
                .profiles
                .map { it.profile.id }
                .toSet()
        val taken = mutableSetOf<String>()
        matches.forEach { match ->
            val remoteId = match.remote?.id
            if (remoteId != null && match.local.id in here && remoteId !in here) {
                if (taken.add(remoteId)) store.rekeyProfile(match.local.id, remoteId)
            }
        }
        return merge()
    }

    /** Deletes the remote file; this phone's data stays. Throws [SyncUnavailableException] when it can't be reached. */
    public suspend fun deleteRemote() {
        remote.delete()
        mutableStatus.value = null
    }

    private suspend fun merge(): SyncResult =
        record(
            try {
                mergeAndStore()
            } catch (e: SyncUnavailableException) {
                SyncResult.Failed(e.reason)
            } catch (_: NewerSnapshotFormatException) {
                SyncResult.Failed(SyncFailure.NEWER_FORMAT)
            },
        )

    /** Keeps [result] as [status] and, after a sync that finished, remembers that this phone has synced. */
    private suspend fun record(result: SyncResult): SyncResult {
        mutableStatus.value = (result as? SyncResult.Failed)?.reason
        if (result is SyncResult.Synced) settings.update { it.copy(firstSyncDone = true) }
        return result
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
