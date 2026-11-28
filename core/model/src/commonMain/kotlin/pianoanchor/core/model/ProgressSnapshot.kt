package pianoanchor.core.model

import kotlin.time.Instant

/** The version of the snapshot format this app writes and reads. A snapshot with a higher one is never merged. */
public const val SNAPSHOT_FORMAT: Int = 1

/**
 * Everything one phone knows that sync carries, as one value (`docs/algorithms/sync-merge.md`): every learner with
 * their attempts, reviews and practice settings, the pianos, the latency calibrations and the tombstones of deleted
 * learners. Skill states are not carried: they are rebuilt from the reviews. The lists are sorted by a stable key in
 * a merged snapshot, so equal snapshots serialise to equal bytes. [format] is [SNAPSHOT_FORMAT] when this app wrote it.
 */
public data class ProgressSnapshot(
    val format: Int,
    val profiles: List<ProfileData>,
    val instruments: List<Instrument>,
    val calibrations: List<CalibrationEntry>,
    val tombstones: List<Tombstone>,
)

/**
 * What a store is to hold after a read-modify-write: the [snapshot] and the rebuilt skill [states] by profile id (a
 * profile without an entry has none).
 */
public data class Replacement(
    val snapshot: ProgressSnapshot,
    val states: Map<String, List<SkillState>>,
)

/** One learner's data in a [ProgressSnapshot]: the [profile], their full [attempts], [reviews] and [settings]. */
public data class ProfileData(
    val profile: LearnerProfile,
    val attempts: List<Attempt>,
    val reviews: List<Review>,
    val settings: List<SettingEntry>,
)

/** One per-learner practice setting as stored: its [key], its text [value] and when it last [changedAt]. */
public data class SettingEntry(
    val key: String,
    val value: String,
    val changedAt: Instant,
)

/** The latency [offsetNanos] of the piano [deviceId] and when it was [updatedAt] (set by the last calibration). */
public data class CalibrationEntry(
    val deviceId: String,
    val offsetNanos: Long,
    val updatedAt: Instant,
)

/** A deleted learner: [profileId] was [deletedAt] this moment, so no phone brings them back (unless renamed later). */
public data class Tombstone(
    val profileId: String,
    val deletedAt: Instant,
)

/** Why a sync did not finish, for [SyncUnavailableException] and the engine's sync result. */
public enum class SyncFailure { OFFLINE, SIGNED_OUT, REMOTE_FULL, NEWER_FORMAT, CLASH, OTHER }

/**
 * Thrown by a `SyncPort` when the remote can't be reached or refuses: offline, signed out, a full Drive or a server
 * error. [reason] says which; a failed write leaves the remote as it was, never half written.
 */
public class SyncUnavailableException(
    public val reason: SyncFailure,
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause)
