package pianoanchor.engine.sync

import pianoanchor.core.model.MidiNote
import pianoanchor.core.model.ProgressSnapshot
import pianoanchor.core.model.Rating
import pianoanchor.core.model.SNAPSHOT_FORMAT
import pianoanchor.core.model.Tombstone
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class SnapshotMergeTest {
    private fun merge(
        a: ProgressSnapshot,
        b: ProgressSnapshot,
    ) = SnapshotMerge.merge(a, b)

    private fun both(
        a: ProgressSnapshot,
        b: ProgressSnapshot,
    ): ProgressSnapshot {
        val ab = merge(a, b)
        assertEquals(ab.bytes(), merge(b, a).bytes(), "merge must not depend on the order")
        return ab
    }

    /** A snapshot of learner "p" with attempt [id] (started at [startedAt]) and a review of skill "s" from it. */
    private fun reviewed(
        id: String,
        startedAt: Long,
    ) = snapshot(profileData("p", attempts = listOf(attempt(id, startedAt)), reviews = listOf(review("s", id))))

    private fun placed(rating: Rating) =
        snapshot(profileData("p", reviews = listOf(review("s", "placement", rating = rating))))

    private fun missingChord(vararg notes: Int) =
        snapshot(profileData("p", attempts = listOf(attempt("a1", missing = notes.mapTo(LinkedHashSet(), ::MidiNote)))))

    @Test
    fun `attempts union by id`() {
        val a = snapshot(profileData("p", attempts = listOf(attempt("a1"), attempt("a2"))))
        val b = snapshot(profileData("p", attempts = listOf(attempt("a2"), attempt("a3"))))
        assertEquals(
            listOf("a1", "a2", "a3"),
            both(a, b)
                .profiles
                .single()
                .attempts
                .map { it.id },
        )
    }

    @Test
    fun `same attempt id keeps more played notes`() {
        val a = snapshot(profileData("p", attempts = listOf(attempt("a1", notes = 1))))
        val b = snapshot(profileData("p", attempts = listOf(attempt("a1", notes = 3))))
        assertEquals(
            3,
            both(a, b)
                .profiles
                .single()
                .attempts
                .single()
                .playedNotes.size,
        )
    }

    @Test
    fun `same attempt id with equal notes keeps more events`() {
        val a = snapshot(profileData("p", attempts = listOf(attempt("a1", extraEvents = 0))))
        val b = snapshot(profileData("p", attempts = listOf(attempt("a1", extraEvents = 2))))
        assertEquals(
            4,
            both(a, b)
                .profiles
                .single()
                .attempts
                .single()
                .events.size,
        )
    }

    @Test
    fun `same attempt id with equal sizes keeps the greater canonical JSON either way round`() {
        val a = snapshot(profileData("p", attempts = listOf(attempt("a1", startedAt = 1_000))))
        val b = snapshot(profileData("p", attempts = listOf(attempt("a1", startedAt = 2_000))))
        assertEquals(
            at(2_000),
            both(a, b)
                .profiles
                .single()
                .attempts
                .single()
                .startedAt,
        )
    }

    @Test
    fun `missing notes are written in note order`() {
        val a = missingChord(64, 60)
        val b = missingChord(60, 64)
        assertEquals(both(a, a).bytes(), both(b, b).bytes())
    }

    @Test
    fun `review clash keeps the later attempt`() {
        val a = reviewed("a1", 1_000)
        val b = reviewed("a2", 2_000)
        assertEquals(
            "a2",
            both(a, b)
                .profiles
                .single()
                .reviews
                .single()
                .attemptId,
        )
    }

    @Test
    fun `review clash with equal start keeps the greater attempt id`() {
        val a = reviewed("a1", 1_000)
        val b = reviewed("a9", 1_000)
        assertEquals(
            "a9",
            both(a, b)
                .profiles
                .single()
                .reviews
                .single()
                .attemptId,
        )
    }

    @Test
    fun `review of an unknown attempt counts as earliest`() {
        val a = snapshot(profileData("p", attempts = listOf(attempt("a1")), reviews = listOf(review("s", "a1"))))
        val b = snapshot(profileData("p", reviews = listOf(review("s", "placement"))))
        assertEquals(
            "a1",
            both(a, b)
                .profiles
                .single()
                .reviews
                .single()
                .attemptId,
        )
    }

    @Test
    fun `review clash with the same attempt keeps the greater canonical review`() {
        val a = placed(Rating.EASY)
        val b = placed(Rating.AGAIN)
        assertEquals(
            Rating.EASY,
            both(a, b)
                .profiles
                .single()
                .reviews
                .single()
                .rating,
        )
    }

    @Test
    fun `reviews of different days or skills are all kept in skill and day order`() {
        val a = snapshot(profileData("p", reviews = listOf(review("b", "x", day = 2), review("a", "x", day = 3))))
        val b = snapshot(profileData("p", reviews = listOf(review("a", "x", day = 1))))
        val reviews = both(a, b).profiles.single().reviews
        assertEquals(listOf("a" to 1, "a" to 3, "b" to 2), reviews.map { it.skillId to it.day.day })
    }

    @Test
    fun `setting newer changedAt wins`() {
        val a = snapshot(profileData("p", settings = listOf(setting("click_on", "false", 200))))
        val b = snapshot(profileData("p", settings = listOf(setting("click_on", "true", 100), setting("o", "x", 1))))
        assertEquals(
            listOf("click_on" to "false", "o" to "x"),
            both(a, b)
                .profiles
                .single()
                .settings
                .map { it.key to it.value },
        )
    }

    @Test
    fun `setting tie picks the greater value either way round`() {
        val a = snapshot(profileData("p", settings = listOf(setting("daily_budget", "MIN_15", 100))))
        val b = snapshot(profileData("p", settings = listOf(setting("daily_budget", "MIN_30", 100))))
        assertEquals(
            "MIN_30",
            both(a, b)
                .profiles
                .single()
                .settings
                .single()
                .value,
        )
    }

    @Test
    fun `instrument newer updatedAt wins`() {
        val a = snapshot(instruments = listOf(piano("usb-1", name = "Old", updatedAt = 100)))
        val b = snapshot(instruments = listOf(piano("usb-1", name = "New", updatedAt = 200), piano("ble-2")))
        val names = both(a, b).instruments.map { it.deviceId to it.name }
        assertEquals(listOf("ble-2" to "Piano", "usb-1" to "New"), names)
    }

    @Test
    fun `the newer pedal setting wins`() {
        val a = snapshot(instruments = listOf(piano("usb-1", updatedAt = 100)))
        val b = snapshot(instruments = listOf(piano("usb-1", updatedAt = 200).copy(sustainPedal = false)))
        assertEquals(false, both(a, b).instruments.single().sustainPedal)
        assertEquals(false, both(b, a).instruments.single().sustainPedal)
    }

    @Test
    fun `instrument tie picks the greater canonical JSON`() {
        val a = snapshot(instruments = listOf(piano("usb-1", name = "A")))
        val b = snapshot(instruments = listOf(piano("usb-1", name = "B")))
        assertEquals("B", both(a, b).instruments.single().name)
    }

    @Test
    fun `calibration newer updatedAt wins and a tie picks the greater JSON`() {
        val newer = snapshot(calibrations = listOf(calibration("usb-1", 5, 200)))
        val older = snapshot(calibrations = listOf(calibration("usb-1", 9, 100)))
        assertEquals(5, both(newer, older).calibrations.single().offsetNanos)
        val tie = snapshot(calibrations = listOf(calibration("usb-1", 9, 200)))
        assertEquals(9, both(newer, tie).calibrations.single().offsetNanos)
    }

    @Test
    fun `profile name tie is order independent`() {
        val a = snapshot(profileData("p", name = "Ann", updatedAt = 100))
        val b = snapshot(profileData("p", name = "Bea", updatedAt = 100))
        assertEquals(
            "Bea",
            both(a, b)
                .profiles
                .single()
                .profile.name,
        )
    }

    @Test
    fun `newer updatedAt gives the profile name`() {
        val a = snapshot(profileData("p", name = "Ann", updatedAt = 100))
        val b = snapshot(profileData("p", name = "Zed", updatedAt = 50))
        assertEquals(
            "Ann",
            both(a, b)
                .profiles
                .single()
                .profile.name,
        )
    }

    @Test
    fun `tombstone at or after updatedAt deletes the profile and its data`() {
        val kept = profileData("q", updatedAt = 100)
        val a = snapshot(profileData("p", updatedAt = 100, attempts = listOf(attempt("a1"))), kept)
        val b = snapshot(tombstones = listOf(Tombstone("p", at(100))))
        val merged = both(a, b)
        assertEquals(listOf("q"), merged.profiles.map { it.profile.id })
        assertEquals(listOf(Tombstone("p", at(100))), merged.tombstones)
    }

    @Test
    fun `profile updated after its tombstone survives`() {
        val a = snapshot(profileData("p", updatedAt = 101, attempts = listOf(attempt("a1"))))
        val b = snapshot(tombstones = listOf(Tombstone("p", at(100))))
        assertEquals(
            listOf("a1"),
            both(a, b)
                .profiles
                .single()
                .attempts
                .map { it.id },
        )
    }

    @Test
    fun `tombstones are unioned and the later deletion is kept`() {
        val a = snapshot(tombstones = listOf(Tombstone("p", at(100)), Tombstone("q", at(5))))
        val b = snapshot(tombstones = listOf(Tombstone("p", at(300))))
        assertEquals(listOf(Tombstone("p", at(300)), Tombstone("q", at(5))), both(a, b).tombstones)
    }

    @Test
    fun `newer format is refused`() {
        val newer = snapshot(format = SNAPSHOT_FORMAT + 1)
        assertEquals(
            SNAPSHOT_FORMAT + 1,
            assertFailsWith<NewerSnapshotFormatException> { merge(snapshot(), newer) }.format,
        )
        assertFailsWith<NewerSnapshotFormatException> { merge(newer, snapshot()) }
    }

    @Test
    fun `sorted orders every list by its key`() {
        val unsorted =
            snapshot(
                profileData("b"),
                profileData("a", attempts = listOf(attempt("z"), attempt("y"))),
                instruments = listOf(piano("z"), piano("a")),
                calibrations = listOf(calibration("z", 1, 1), calibration("a", 1, 1)),
                tombstones = listOf(Tombstone("z", at(1)), Tombstone("a", at(1))),
            )
        val sorted = SnapshotMerge.sorted(unsorted)
        assertEquals(listOf("a", "b"), sorted.profiles.map { it.profile.id })
        assertEquals(
            listOf("y", "z"),
            sorted.profiles
                .first()
                .attempts
                .map { it.id },
        )
        assertEquals(listOf("a", "z"), sorted.instruments.map { it.deviceId })
        assertEquals(listOf("a", "z"), sorted.calibrations.map { it.deviceId })
        assertEquals(listOf("a", "z"), sorted.tombstones.map { it.profileId })
        assertTrue(sorted == SnapshotMerge.sorted(sorted))
    }

    @Test
    fun `merge is commutative`() {
        for (seed in SEEDS) {
            val random = Random(seed)
            val a = SnapshotGenerator(random, anyTombstones = true).next()
            val b = SnapshotGenerator(random, anyTombstones = true).next()
            assertEquals(merge(a, b).bytes(), merge(b, a).bytes(), "seed $seed")
        }
    }

    @Test
    fun `merge is idempotent`() {
        for (seed in SEEDS) {
            val random = Random(seed)
            val merged =
                merge(
                    SnapshotGenerator(random, anyTombstones = true).next(),
                    SnapshotGenerator(random, anyTombstones = true).next(),
                )
            assertEquals(merged.bytes(), merge(merged, merged).bytes(), "seed $seed")
        }
    }

    @Test
    fun `merge is associative`() {
        for (seed in SEEDS) {
            val random = Random(seed)
            val (a, b, c) = List(3) { SnapshotGenerator(random, anyTombstones = false).next() }
            assertEquals(merge(merge(a, b), c).bytes(), merge(a, merge(b, c)).bytes(), "seed $seed")
        }
    }

    @Test
    fun `merging the generated snapshots keeps every attempt that survives`() {
        val random = Random(SEEDS.last)
        val a = SnapshotGenerator(random, anyTombstones = false).next()
        val b = SnapshotGenerator(random, anyTombstones = false).next()
        val ids = (a.profiles + b.profiles).flatMap { data -> data.attempts.map { data.profile.id to it.id } }.toSet()
        val merged = merge(a, b).profiles.flatMap { data -> data.attempts.map { data.profile.id to it.id } }.toSet()
        assertEquals(ids, merged)
    }
}

private val SEEDS = 1L..300L
