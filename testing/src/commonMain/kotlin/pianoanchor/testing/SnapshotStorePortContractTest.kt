@file:Suppress("MagicNumber") // The fixture is data: milliseconds, notes and velocities, not thresholds.

package pianoanchor.testing

import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import pianoanchor.core.model.Attempt
import pianoanchor.core.model.Band
import pianoanchor.core.model.BarRange
import pianoanchor.core.model.CalibrationEntry
import pianoanchor.core.model.ChordIncomplete
import pianoanchor.core.model.HintLevel
import pianoanchor.core.model.Instrument
import pianoanchor.core.model.InstrumentIdentity
import pianoanchor.core.model.LearnerProfile
import pianoanchor.core.model.MidiNote
import pianoanchor.core.model.PassageComplete
import pianoanchor.core.model.PlayedNote
import pianoanchor.core.model.ProfileData
import pianoanchor.core.model.ProgressSnapshot
import pianoanchor.core.model.Rating
import pianoanchor.core.model.Replacement
import pianoanchor.core.model.Review
import pianoanchor.core.model.RunMode
import pianoanchor.core.model.SNAPSHOT_FORMAT
import pianoanchor.core.model.SettingEntry
import pianoanchor.core.model.StepCorrect
import pianoanchor.core.model.Tombstone
import pianoanchor.core.model.WrongNote
import pianoanchor.core.ports.SnapshotStorePort
import pianoanchor.engine.sync.SnapshotMerge
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlin.time.Instant

/**
 * Behaviour every [SnapshotStorePort] adapter must satisfy. Subclass it once per adapter, over a store that holds the
 * learner [ME_PROFILE_ID] and nothing else. Every instant is a whole number of milliseconds, the finest an adapter
 * keeps.
 */
abstract class SnapshotStorePortContractTest {
    protected abstract fun createSubject(): SnapshotStorePort

    /**
     * Saves [attempt] and [review] to the learner [ME_PROFILE_ID] of the store [createSubject] last made, the way the
     * app's own stores do, not through the store under test.
     */
    protected abstract suspend fun saveBehindTheStore(
        attempt: Attempt,
        review: Review,
    )

    @Test
    fun exportThenReplaceRoundTripsEveryTable() =
        runTest {
            val store = createSubject()
            val snapshot = richSnapshot()
            store.replace(snapshot, emptyMap())
            assertEquals(SnapshotMerge.sorted(snapshot), store.export())
            // Exporting and replacing what was exported changes nothing.
            store.replace(store.export(), emptyMap())
            assertEquals(SnapshotMerge.sorted(snapshot), store.export())
        }

    @Test
    fun replaceDropsWhatTheSnapshotNoLongerHolds() =
        runTest {
            val store = createSubject()
            store.replace(richSnapshot(), emptyMap())
            val smaller =
                emptySnapshot().copy(
                    profiles = listOf(ProfileData(profile(ME_PROFILE_ID), emptyList(), emptyList(), emptyList())),
                )
            store.replace(smaller, emptyMap())
            assertEquals(smaller, store.export())
        }

    @Test
    fun updateSeesWritesMadeAfterAnEarlierExport() =
        runTest {
            val store = createSubject()
            store.replace(richSnapshot())
            val earlier = store.export()
            val late = completeRun.copy(id = "late", startedAt = Instant.fromEpochMilliseconds(9_000))
            val lateReview = Review("late-skill", LocalDate(2026, 12, 1), Rating.GOOD, "late", unaided = true)
            saveBehindTheStore(late, lateReview)
            store.update { current ->
                assertTrue(
                    current.profiles
                        .first { it.profile.id == ME_PROFILE_ID }
                        .attempts
                        .any { it.id == "late" },
                )
                Replacement(SnapshotMerge.merge(current, earlier), emptyMap())
            }
            val me = store.export().profiles.first { it.profile.id == ME_PROFILE_ID }
            assertEquals(listOf("a1", "a2", "late"), me.attempts.map { it.id })
            assertTrue(lateReview in me.reviews)
        }

    @Test
    fun rekeyProfileMovesEveryRowAndRemovesTheOldProfile() =
        runTest {
            val store = createSubject()
            store.replace(richSnapshot())
            val before = store.export()
            store.rekeyProfile(ME_PROFILE_ID, "from-drive")
            val moved = before.profiles.first { it.profile.id == ME_PROFILE_ID }
            val expected =
                before.copy(
                    profiles =
                        before.profiles.map {
                            if (it === moved) it.copy(profile = it.profile.copy(id = "from-drive")) else it
                        },
                )
            assertEquals(SnapshotMerge.sorted(expected), store.export())
        }

    @Test
    fun rekeyProfileOfAnUnknownLearnerChangesNothing() =
        runTest {
            val store = createSubject()
            store.replace(richSnapshot())
            val before = store.export()
            store.rekeyProfile("nobody", "from-drive")
            assertEquals(before, store.export())
        }

    @Test
    fun rekeyProfileOntoAnExistingLearnerFailsAndChangesNothing() =
        runTest {
            val store = createSubject()
            store.replace(richSnapshot())
            val before = store.export()
            assertFailsWith<IllegalArgumentException> { store.rekeyProfile(ME_PROFILE_ID, "p2") }
            assertEquals(before, store.export())
        }

    @Test
    fun updateIsAtomicOnFailure() =
        runTest {
            val store = createSubject()
            store.replace(richSnapshot())
            val before = store.export()
            assertFails { store.update { error("the change failed") } }
            assertEquals(before, store.export())
        }

    @Test
    fun replaceIsAtomicOnFailure() =
        runTest {
            val store = createSubject()
            val before = richSnapshot()
            store.replace(before, emptyMap())
            val twice =
                before.profiles
                    .first()
                    .attempts
                    .first()
            val broken =
                emptySnapshot().copy(
                    profiles =
                        listOf(
                            ProfileData(profile(ME_PROFILE_ID), listOf(twice, twice), emptyList(), emptyList()),
                        ),
                    instruments = listOf(instrument("usb-9")),
                )
            assertFails { store.replace(broken, emptyMap()) }
            assertEquals(SnapshotMerge.sorted(before), store.export())
        }
}

/** The id of the learner every store of the contract test starts with. */
const val ME_PROFILE_ID: String = "me"

/** An empty snapshot in [SNAPSHOT_FORMAT]. */
fun emptySnapshot(): ProgressSnapshot =
    ProgressSnapshot(SNAPSHOT_FORMAT, emptyList(), emptyList(), emptyList(), emptyList())

/** A learner [id] created at epoch millisecond 1000. */
fun profile(id: String): LearnerProfile = LearnerProfile(id, "Learner $id", Instant.fromEpochMilliseconds(1_000))

/** A piano [deviceId] seen at epoch milliseconds 1000 to 2000, with no identity. */
fun instrument(deviceId: String): Instrument =
    Instrument(
        deviceId,
        "Piano $deviceId",
        null,
        Instant.fromEpochMilliseconds(1_000),
        Instant.fromEpochMilliseconds(2_000),
    )

private val completeRun =
    Attempt(
        id = "a1",
        passageId = "twinkle",
        deviceId = "usb-1",
        startedAt = Instant.fromEpochMilliseconds(5_000),
        durationNanos = 4_000_000_000,
        stepCount = 3,
        wrongNotes = 1,
        incompleteChords = 1,
        accuracy = 0.75,
        band = Band.GOOD,
        events =
            listOf(
                StepCorrect(0, 0),
                WrongNote(1_000, 1, MidiNote(61)),
                ChordIncomplete(2_000, 1, setOf(MidiNote(64), MidiNote(60))),
                PassageComplete(3_000, 2),
            ),
        tempoBpm = 80,
        playedNotes = listOf(PlayedNote(MidiNote(60), 70, 0, 500, 700), PlayedNote(MidiNote(64), 90, 600, 900, 900)),
        latencyOffsetNanos = -20_000_000,
        hintLevel = HintLevel.DELAYED,
        hintShown = false,
        mode = RunMode.PERFORM,
        pedalPresses = 2,
    )

private val spotLoop =
    completeRun.copy(
        id = "a2",
        startedAt = Instant.fromEpochMilliseconds(6_000),
        events = emptyList(),
        playedNotes = emptyList(),
        tempoBpm = null,
        latencyOffsetNanos = null,
        hintLevel = HintLevel.FULL,
        hintShown = true,
        mode = RunMode.PRACTICE,
        spot = BarRange(2, 3),
    )

private val firstLearner =
    ProfileData(
        profile(ME_PROFILE_ID).copy(updatedAt = Instant.fromEpochMilliseconds(3_000)),
        attempts = listOf(completeRun, spotLoop),
        reviews =
            listOf(
                Review("skill-a", LocalDate(2026, 11, 20), Rating.GOOD, "a1", unaided = true),
                Review("skill-b", LocalDate(2026, 11, 21), Rating.EASY, "placement", unaided = false),
            ),
        settings =
            listOf(
                SettingEntry("daily_budget", "MIN_30", Instant.fromEpochMilliseconds(4_000)),
                SettingEntry("click_on", "false", Instant.fromEpochMilliseconds(4_500)),
            ),
    )

private val identity = InstrumentIdentity(listOf(0x00, 0x21, 0x7F), 16_383, 2, listOf(1, 0, 0, 127))

/**
 * A snapshot with something in every table: two learners (one with every kind of event, played notes, a spot loop, a
 * review and settings), two pianos (one with an identity), a calibration and a tombstone.
 */
fun richSnapshot(): ProgressSnapshot =
    ProgressSnapshot(
        format = SNAPSHOT_FORMAT,
        profiles = listOf(firstLearner, ProfileData(profile("p2"), emptyList(), emptyList(), emptyList())),
        instruments =
            listOf(
                instrument("usb-1").copy(identity = identity, updatedAt = Instant.fromEpochMilliseconds(2_500)),
                instrument("ble-2").copy(sustainPedal = false),
            ),
        calibrations = listOf(CalibrationEntry("usb-1", 12_000_000, Instant.fromEpochMilliseconds(7_000))),
        tombstones = listOf(Tombstone("gone", Instant.fromEpochMilliseconds(8_000))),
    )
