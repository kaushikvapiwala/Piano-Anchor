package pianoanchor.engine.sync

import pianoanchor.core.model.Attempt
import pianoanchor.core.model.ProfileData
import pianoanchor.core.model.ProgressSnapshot
import pianoanchor.core.model.Rating
import pianoanchor.core.model.Tombstone
import kotlin.random.Random

private val PROFILE_IDS = listOf("p1", "p2", "p3")
private val ATTEMPT_IDS = listOf("a1", "a2", "a3", "a4", "a5")
private val SKILLS = listOf("s1", "s2", "s3")
private val KEYS = listOf("k1", "k2", "k3")
private val DEVICES = listOf("d1", "d2", "d3")
private val NAMES = listOf("Ann", "Bea", "Cy")
private val VALUES = listOf("x", "y", "z")
private const val TIMES = 3

/**
 * Small random snapshots from a seeded [random], over small pools of ids so two snapshots clash often. One attempt id
 * always starts at the same time (as a real attempt's id names one run); its notes and events may differ between
 * snapshots. A review points at an attempt of its own profile in the same snapshot, or at a placement. With
 * [anyTombstones] false, tombstones are of ids no profile uses, which is where the merge is associative.
 */
internal class SnapshotGenerator(
    private val random: Random,
    private val anyTombstones: Boolean,
) {
    fun next(): ProgressSnapshot {
        val tombstoneIds = if (anyTombstones) PROFILE_IDS else listOf("t1", "t2", "t3")
        return snapshot(
            *PROFILE_IDS.filter { random.nextBoolean() }.map(::profile).toTypedArray(),
            instruments = DEVICES.filter { random.nextBoolean() }.map { piano(it, name(), time()) },
            calibrations =
                DEVICES
                    .filter {
                        random.nextBoolean()
                    }.map { calibration(it, random.nextLong(0, TIMES.toLong()), time()) },
            tombstones = tombstoneIds.filter { random.nextInt(TIMES) == 0 }.map { Tombstone(it, at(time())) },
        )
    }

    private fun profile(id: String): ProfileData {
        val attempts = ATTEMPT_IDS.filter { random.nextBoolean() }.map(::attempt)
        val targets = attempts.map { it.id } + "placement"
        return profileData(
            id,
            name = name(),
            updatedAt = time(),
            attempts = attempts,
            reviews =
                List(random.nextInt(0, 4)) {
                    review(
                        SKILLS.random(random),
                        targets.random(random),
                        random.nextInt(
                            1,
                            TIMES + 1,
                        ),
                        Rating.entries.random(random),
                    )
                },
            settings = KEYS.filter { random.nextBoolean() }.map { setting(it, VALUES.random(random), time()) },
        )
    }

    private fun name() = NAMES.random(random)

    private fun time() = random.nextLong(1, TIMES + 1L)

    private fun attempt(id: String): Attempt =
        attempt(
            id,
            startedAt = 1_000L + ATTEMPT_IDS.indexOf(id) / 2,
            notes = random.nextInt(0, 3),
            extraEvents = random.nextInt(0, 2),
        )
}
