package pianoanchor.platform.storage

import app.cash.sqldelight.db.SqlDriver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import pianoanchor.core.model.StorageUnavailableException
import pianoanchor.core.ports.ProfileRepositoryPort
import pianoanchor.testing.ProfileRepositoryPortContractTest
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.time.Instant

// A constant clock: every profile ties on created_at_ms, so the order comes from the row order, and the last-active
// order from the adapter keeping each stamp above the others.
private val CREATED = Instant.fromEpochMilliseconds(1_000)

class SqlProfileRepositoryAdapterTest : ProfileRepositoryPortContractTest() {
    private val drivers = InMemoryDrivers()
    private var driver: SqlDriver = drivers.openEmpty()
    private var ids = 0

    private fun subject(on: SqlDriver) =
        SqlProfileRepositoryAdapter(on, Dispatchers.Unconfined, {
            CREATED
        }, { "id-${ids++}" })

    override fun createSubject(): ProfileRepositoryPort = subject(drivers.openEmpty().also { driver = it })

    // Rows of every learner-owned table, as the stores write them, plus rows no profile owns.
    override suspend fun seedOwnedData(profileId: String) {
        val attempt = "attempt-of-$profileId"
        driver.exec(
            "INSERT INTO attempt(id, passage_id, device_id, started_at_ms, duration_nanos, step_count, wrong_notes, " +
                "incomplete_chords, accuracy, band, profile_id) " +
                "VALUES ('$attempt', 'p', 'usb-1', 1, 1, 1, 0, 0, 1.0, 'CLEAN', '$profileId')",
        )
        driver.exec("INSERT INTO attempt_event VALUES ('$attempt', 0, 'passage_complete', 0, 0, NULL, NULL)")
        driver.exec("INSERT INTO attempt_note VALUES ('$attempt', 0, 60, 80, 0, 1, 1)")
        driver.exec("INSERT INTO review VALUES ('$profileId', 'pitch:c4', '2026-11-01', 'GOOD', '$attempt', 1)")
        driver.exec(
            "INSERT INTO skill_state VALUES ('$profileId', 'pitch:c4', 3.5, 6.25, '2026-11-01', '2026-11-01', " +
                "'2026-11-04', 1, 0, 1, 1)",
        )
        driver.exec("INSERT INTO setting(profile_id, key, text_value) VALUES ('$profileId', 'click_on', 'false')")
        driver.exec(
            "INSERT OR IGNORE INTO setting(profile_id, key, text_value) VALUES ('', 'update_check_on', 'false')",
        )
        driver.exec("INSERT OR IGNORE INTO calibration(device_id, latency_offset_nanos) VALUES ('usb-1', 1)")
    }

    override suspend fun ownedDataCount(profileId: String): Int =
        listOf("attempt", "attempt_event", "attempt_note", "review", "skill_state", "setting")
            .sumOf { driver.count(it, profileId) }
            .toInt()

    @AfterTest
    fun closeDrivers() = drivers.close()

    @Test
    fun deleteKeepsTheSharedRows() =
        runTest {
            val repository = createSubject()
            val ann = repository.create("Ann")
            repository.create("Ben")
            seedOwnedData(ann.id)
            repository.delete(ann.id)
            assertEquals(1, driver.count("setting", ""))
            assertEquals(1, driver.count("calibration"))
        }

    @Test
    fun theMigrationDefaultNameIsMe() = assertEquals("Me", DEFAULT_PROFILE_NAME)

    @Test
    fun allMethodsThrowStorageUnavailableExceptionWhenTheDriverFails() =
        runTest {
            val failing = FailingDriver(drivers.open()).apply { failing = true }
            val repository = subject(failing)

            assertFailsWith<StorageUnavailableException> { repository.create("Ann") }
            assertFailsWith<StorageUnavailableException> { repository.rename("me", "Ann") }
            assertFailsWith<StorageUnavailableException> { repository.setActive("me") }
            assertFailsWith<StorageUnavailableException> { repository.delete("me") }
            assertFailsWith<StorageUnavailableException> { repository.profiles.collect {} }
            assertFailsWith<StorageUnavailableException> { repository.active.collect {} }
        }
}
