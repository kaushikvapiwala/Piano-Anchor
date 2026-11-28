package pianoanchor.engine.sync

import kotlinx.datetime.LocalDate
import pianoanchor.core.model.Attempt
import pianoanchor.core.model.CalibrationEntry
import pianoanchor.core.model.Instrument
import pianoanchor.core.model.LearnerProfile
import pianoanchor.core.model.ProfileData
import pianoanchor.core.model.ProgressSnapshot
import pianoanchor.core.model.Review
import pianoanchor.core.model.SNAPSHOT_FORMAT
import pianoanchor.core.model.SettingEntry
import pianoanchor.core.model.Tombstone
import kotlin.time.Instant

/**
 * Merges two phones' [ProgressSnapshot]s so nothing practised on either is lost (`docs/algorithms/sync-merge.md`).
 * The merge is commutative and idempotent: no rule prefers "local" or "remote", and every clash ends in a comparison of
 * the two values' canonical JSON, so the result does not depend on which side is which.
 */
public object SnapshotMerge {
    /**
     * The merge of [a] and [b], in [SNAPSHOT_FORMAT], every list sorted by its stable key.
     * @throws NewerSnapshotFormatException when either has a newer format than this app knows.
     */
    public fun merge(
        a: ProgressSnapshot,
        b: ProgressSnapshot,
    ): ProgressSnapshot {
        listOf(a, b).forEach { if (it.format > SNAPSHOT_FORMAT) throw NewerSnapshotFormatException(it.format) }
        val tombstones = mergeTombstones(a.tombstones + b.tombstones)
        val deleted = tombstones.associateBy { it.profileId }
        val profiles =
            (a.profiles + b.profiles)
                .groupBy { it.profile.id }
                .values
                .map { versions -> mergeProfile(versions) }
                .filter { data -> deleted[data.profile.id].let { it == null || it.deletedAt < data.profile.updatedAt } }
        return sorted(
            ProgressSnapshot(
                format = SNAPSHOT_FORMAT,
                profiles = profiles,
                instruments = newest(a.instruments + b.instruments, { it.deviceId }, instrumentOrder),
                calibrations = newest(a.calibrations + b.calibrations, { it.deviceId }, calibrationOrder),
                tombstones = tombstones,
            ),
        )
    }

    /** [snapshot] with every list in the order of its stable key: ids, reviews by (skill, day). */
    public fun sorted(snapshot: ProgressSnapshot): ProgressSnapshot =
        snapshot.copy(
            profiles =
                snapshot.profiles
                    .map { data ->
                        data.copy(
                            attempts = data.attempts.sortedBy { it.id },
                            reviews = data.reviews.sortedWith(compareBy({ it.skillId }, { it.day })),
                            settings = data.settings.sortedBy { it.key },
                        )
                    }.sortedBy { it.profile.id },
            instruments = snapshot.instruments.sortedBy { it.deviceId },
            calibrations = snapshot.calibrations.sortedBy { it.deviceId },
            tombstones = snapshot.tombstones.sortedBy { it.profileId },
        )

    /** Rule 1: one tombstone per profile id, the later `deletedAt`. */
    private fun mergeTombstones(all: List<Tombstone>): List<Tombstone> =
        all.groupBy { it.profileId }.values.map { versions -> versions.maxBy { it.deletedAt } }

    /** Rules 1 to 4 for the versions of one learner (one or two): their name, attempts, reviews and settings. */
    private fun mergeProfile(versions: List<ProfileData>): ProfileData {
        val profile = versions.map { it.profile }.maxWith(profileOrder)
        val attempts = newest(versions.flatMap { it.attempts }, { it.id }, attemptOrder)
        val startedAt = attempts.associate { it.id to it.startedAt }
        return ProfileData(
            profile = profile,
            attempts = attempts,
            reviews = newest(versions.flatMap { it.reviews }, ::reviewKey, reviewOrder(startedAt)),
            settings = newest(versions.flatMap { it.settings }, { it.key }, settingOrder),
        )
    }

    /** The one value per key that is greatest by [order]: with a total order, which side held it never matters. */
    private fun <T, K> newest(
        all: List<T>,
        key: (T) -> K,
        order: Comparator<T>,
    ): List<T> = all.groupBy(key).values.map { it.maxWith(order) }

    private fun reviewKey(review: Review): Pair<String, LocalDate> = review.skillId to review.day

    private val profileOrder: Comparator<LearnerProfile> =
        compareBy<LearnerProfile> { it.updatedAt }.thenBy { canonicalJson(it.toDto()) }

    /** Rule 2: more played notes, then more events, then the greater canonical JSON, wins. */
    private val attemptOrder: Comparator<Attempt> =
        compareBy<Attempt> { it.playedNotes.size }
            .thenBy { it.events.size }
            .thenBy { canonicalJson(it.toDto()) }

    /** Rule 3: the review of the attempt that started later, then of the greater attempt id, then the greater JSON. */
    private fun reviewOrder(startedAt: Map<String, Instant>): Comparator<Review> =
        compareBy<Review, Instant?>(nullsFirst()) { startedAt[it.attemptId] }
            .thenBy { it.attemptId }
            .thenBy { canonicalJson(it.toDto()) }

    private val settingOrder: Comparator<SettingEntry> = compareBy<SettingEntry> { it.changedAt }.thenBy { it.value }

    private val instrumentOrder: Comparator<Instrument> =
        compareBy<Instrument> { it.updatedAt }.thenBy { canonicalJson(it.toDto()) }

    private val calibrationOrder: Comparator<CalibrationEntry> =
        compareBy<CalibrationEntry> { it.updatedAt }.thenBy { canonicalJson(it.toDto()) }
}
