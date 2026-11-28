package pianoanchor.platform.storage

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import pianoanchor.core.model.DailyBudget
import pianoanchor.core.model.Instrument
import pianoanchor.core.model.ProgressSnapshot
import pianoanchor.core.model.SettingEntry
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

private fun at(ms: Long) = Instant.fromEpochMilliseconds(ms)

/** The times the stores stamp on what sync merges: a setting changed, a learner named, a piano or calibration set. */
class SyncTimestampsTest {
    private val drivers = InMemoryDrivers()
    private val driver = drivers.open()
    private var clock = at(1_000)
    private val settings = SqlSettingsRepositoryAdapter(driver, Dispatchers.Unconfined) { clock }
    private val calibration = SqlCalibrationRepositoryAdapter(driver, Dispatchers.Unconfined) { clock }
    private val instruments = SqlInstrumentRepositoryAdapter(driver, Dispatchers.Unconfined)
    private var ids = 0
    private val profiles = SqlProfileRepositoryAdapter(driver, Dispatchers.Unconfined, { clock }) { "p${ids++}" }
    private val store = SqlSnapshotStoreAdapter(driver, Dispatchers.Unconfined)

    @AfterTest
    fun closeDrivers() = drivers.close()

    private suspend fun export(): ProgressSnapshot = store.export()

    private suspend fun settingsOf(profile: String): Map<String, SettingEntry> =
        export()
            .profiles
            .first { it.profile.id == profile }
            .settings
            .associateBy { it.key }

    @Test
    fun aChangedSettingIsStampedAndAnUnchangedOneKeepsItsTime() =
        runTest {
            settings.update { it.copy(dailyBudget = DailyBudget.MIN_30) }
            clock = at(2_000)
            settings.update { it.copy(clickOn = false) }
            val rows = settingsOf(OPEN_PROFILE_ID)
            assertEquals(SettingEntry("daily_budget", "MIN_30", at(1_000)), rows["daily_budget"])
            assertEquals(SettingEntry("click_on", "false", at(2_000)), rows["click_on"])
        }

    @Test
    fun aSettingFirstWrittenAsItsDefaultIsAsOldAsNoRow() =
        runTest {
            settings.update { it }
            assertEquals(at(0), settingsOf(OPEN_PROFILE_ID).getValue("click_on").changedAt)
            clock = at(3_000)
            settings.update { it.copy(clickOn = false) }
            settings.update { it.copy(clickOn = true) }
            assertEquals(SettingEntry("click_on", "true", at(3_000)), settingsOf(OPEN_PROFILE_ID)["click_on"])
        }

    @Test
    fun theLastPianoAndOtherPerPhoneSettingsAreNotInTheSnapshot() =
        runTest {
            settings.update { it.copy(updateCheckOn = false, dismissedUpdate = "1.2") }
            assertEquals(
                setOf(
                    "daily_budget",
                    "weekly_goal_days",
                    "click_on",
                    "onboarded",
                    "strictness",
                    "lesson_steps",
                    "pedal_control_on",
                    "note_names",
                    "paused_weeks",
                    "session_day",
                    "session_finished",
                    "session_completed",
                ),
                settingsOf(OPEN_PROFILE_ID).keys,
            )
        }

    @Test
    fun aCalibrationIsStampedWhenSet() =
        runTest {
            calibration.setLatencyOffsetNanos("usb-1", 5)
            clock = at(4_000)
            calibration.setLatencyOffsetNanos("usb-1", 7)
            calibration.setLatencyOffsetNanos("usb-2", 9)
            assertEquals(
                listOf(Triple("usb-1", 7L, at(4_000)), Triple("usb-2", 9L, at(4_000))),
                export().calibrations.map { Triple(it.deviceId, it.offsetNanos, it.updatedAt) },
            )
        }

    @Test
    fun aPianoKeepsTheUpdatedAtItWasGiven() =
        runTest {
            instruments.upsert(Instrument("usb-1", "Piano", null, at(1), at(2), updatedAt = at(3)))
            instruments.upsert(Instrument("usb-1", "Renamed", null, at(1), at(5)))
            assertEquals(at(5), instruments.get("usb-1")?.updatedAt)
            assertEquals(listOf(at(5)), export().instruments.map { it.updatedAt })
        }

    @Test
    fun aLearnerIsStampedWhenCreatedAndWhenRenamed() =
        runTest {
            val created = profiles.create("Ann")
            assertEquals(created.createdAt, created.updatedAt)
            clock = at(6_000)
            profiles.setActive(created.id)
            assertEquals(
                at(1_000),
                export()
                    .profiles
                    .first { it.profile.id == created.id }
                    .profile.updatedAt,
            )
            profiles.rename(created.id, "Anna")
            assertEquals(
                listOf("Anna" to at(6_000)),
                export()
                    .profiles
                    .filter {
                        it.profile.id == created.id
                    }.map { it.profile.name to it.profile.updatedAt },
            )
        }

    @Test
    fun deletingALearnerLeavesATombstoneAndAnUnknownIdLeavesNone() =
        runTest {
            val ann = profiles.create("Ann")
            clock = at(7_000)
            profiles.delete("nobody")
            assertEquals(emptyList(), export().tombstones)
            profiles.delete(ann.id)
            assertEquals(listOf(ann.id to at(7_000)), export().tombstones.map { it.profileId to it.deletedAt })
            assertEquals(listOf(OPEN_PROFILE_ID), export().profiles.map { it.profile.id })
        }
}
