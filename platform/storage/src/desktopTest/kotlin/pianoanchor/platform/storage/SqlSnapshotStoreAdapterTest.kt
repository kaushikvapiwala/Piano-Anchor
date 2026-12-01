package pianoanchor.platform.storage

import app.cash.sqldelight.db.SqlDriver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import pianoanchor.core.model.Attempt
import pianoanchor.core.model.Instrument
import pianoanchor.core.model.MemoryState
import pianoanchor.core.model.ProfileData
import pianoanchor.core.model.Review
import pianoanchor.core.model.SkillState
import pianoanchor.core.model.StorageUnavailableException
import pianoanchor.core.ports.SnapshotStorePort
import pianoanchor.testing.ME_PROFILE_ID
import pianoanchor.testing.SnapshotStorePortContractTest
import pianoanchor.testing.emptySnapshot
import pianoanchor.testing.profile
import pianoanchor.testing.replace
import pianoanchor.testing.richSnapshot
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.time.Instant

class SqlSnapshotStoreAdapterTest : SnapshotStorePortContractTest() {
    private val drivers = InMemoryDrivers()

    private lateinit var driver: SqlDriver

    override fun createSubject(): SnapshotStorePort {
        driver = drivers.open()
        return SqlSnapshotStoreAdapter(driver, Dispatchers.Unconfined)
    }

    override suspend fun saveBehindTheStore(
        attempt: Attempt,
        review: Review,
    ) {
        SqlAttemptRepositoryAdapter(driver, Dispatchers.Unconfined).save(attempt)
        SqlLearnerRepositoryAdapter(driver, Dispatchers.Unconfined)
            .record(review, state.copy(skillId = review.skillId))
    }

    @AfterTest
    fun closeDrivers() = drivers.close()

    private val day = LocalDate(2026, 11, 20)
    private val state =
        SkillState(
            skillId = "skill-a",
            memory = MemoryState(3.5, 6.25),
            introducedDay = day,
            lastReviewDay = day,
            dueDay = LocalDate(2026, 11, 24),
            cleanColdChecks = 1,
            recalledColdChecks = 2,
            unaidedRecalledChecks = 1,
            learned = true,
        )

    @Test
    fun aPianosPedalSettingRoundTripsThroughASnapshot() =
        runTest {
            val seen = Instant.fromEpochMilliseconds(1_000)
            val source = drivers.open()
            val pianos = SqlInstrumentRepositoryAdapter(source, Dispatchers.Unconfined)
            pianos.upsert(Instrument("usb-1", "Piano", null, seen, seen))
            pianos.setSustainPedal("usb-1", false, Instant.fromEpochMilliseconds(2_000))
            val snapshot = SqlSnapshotStoreAdapter(source, Dispatchers.Unconfined).export()

            val target = drivers.open()
            SqlSnapshotStoreAdapter(target, Dispatchers.Unconfined).replace(snapshot, emptyMap())
            assertEquals(
                false,
                SqlInstrumentRepositoryAdapter(target, Dispatchers.Unconfined).get("usb-1")?.sustainPedal,
            )
        }

    @Test
    fun replaceStoresTheSkillStatesOfEachLearner() =
        runTest {
            val driver = drivers.open()
            SqlSnapshotStoreAdapter(driver, Dispatchers.Unconfined)
                .replace(
                    richSnapshot(),
                    mapOf(
                        ME_PROFILE_ID to listOf(state, state.copy(skillId = "skill-b", learned = false)),
                        "p2" to emptyList(),
                    ),
                )
            val learner = SqlLearnerRepositoryAdapter(driver, Dispatchers.Unconfined)
            assertEquals(
                mapOf("skill-a" to state, "skill-b" to state.copy(skillId = "skill-b", learned = false)),
                learner.states(),
            )
            assertEquals(2, driver.count("skill_state"))
        }

    @Test
    fun rekeyProfileKeepsTheSkillStatesTheLearnerIsActiveAndThePerPhoneSettings() =
        runTest {
            val driver = drivers.open()
            val store = SqlSnapshotStoreAdapter(driver, Dispatchers.Unconfined)
            store.replace(richSnapshot(), mapOf(ME_PROFILE_ID to listOf(state)))
            driver.exec("INSERT INTO setting(profile_id, key, text_value) VALUES ('', 'last_piano', 'usb-1')")
            store.rekeyProfile(ME_PROFILE_ID, "from-drive")
            assertEquals(1, driver.count("skill_state", "from-drive"))
            assertEquals(0, driver.count("skill_state", ME_PROFILE_ID))
            assertEquals(2, driver.count("setting", "from-drive"))
            assertEquals(1, driver.count("setting", ""))
            val profiles =
                SqlProfileRepositoryAdapter(
                    driver,
                    Dispatchers.Unconfined,
                    { Instant.fromEpochMilliseconds(9_000) },
                    { "new" },
                )
            assertEquals("from-drive", profiles.active.first()?.id)
            assertEquals(
                mapOf("skill-a" to state),
                SqlLearnerRepositoryAdapter(driver, Dispatchers.Unconfined).states(),
            )
        }

    @Test
    fun rekeyProfileThrowsStorageUnavailableExceptionWhenTheDriverFails() =
        runTest {
            val driver = FailingDriver(drivers.open()).apply { failing = true }
            assertFailsWith<StorageUnavailableException> {
                SqlSnapshotStoreAdapter(driver, Dispatchers.Unconfined).rekeyProfile("a", "b")
            }
        }

    @Test
    fun replaceDropsTheOldStatesAndRowsOfEveryLearner() =
        runTest {
            val driver = drivers.open()
            val store = SqlSnapshotStoreAdapter(driver, Dispatchers.Unconfined)
            store.replace(richSnapshot(), mapOf(ME_PROFILE_ID to listOf(state)))
            store.replace(
                emptySnapshot().copy(
                    profiles = listOf(ProfileData(profile(ME_PROFILE_ID), emptyList(), emptyList(), emptyList())),
                ),
                emptyMap(),
            )
            listOf(
                "attempt",
                "attempt_event",
                "attempt_note",
                "review",
                "skill_state",
                "instrument",
                "calibration",
                "profile_tombstone",
            ).forEach { assertEquals(0, driver.count(it), it) }
            assertEquals(0, driver.count("setting", ME_PROFILE_ID))
        }

    @Test
    fun replaceLeavesThePerPhoneSettingsActiveLearnerAndRecencyAlone() =
        runTest {
            val driver = drivers.open()
            driver.exec(
                "INSERT INTO profile(id, name, created_at_ms, active, last_active_ms) " +
                    "VALUES ('p2', 'Two', 1000, 0, 777)",
            )
            driver.exec("UPDATE profile SET last_active_ms = 555 WHERE id = 'me'")
            driver.exec("INSERT INTO setting(profile_id, key, text_value) VALUES ('', 'last_piano', 'usb-1')")
            SqlSnapshotStoreAdapter(driver, Dispatchers.Unconfined).replace(richSnapshot(), emptyMap())
            val profiles =
                SqlProfileRepositoryAdapter(
                    driver,
                    Dispatchers.Unconfined,
                    { Instant.fromEpochMilliseconds(9_000) },
                    { "new" },
                )
            assertEquals(ME_PROFILE_ID, profiles.active.first()?.id)
            assertEquals(listOf("p2", "me"), profiles.byLastActive.first().map { it.id })
            assertEquals(1, driver.count("setting", ""))
        }

    @Test
    fun aLearnerNewToThisPhoneStartsInactiveAndFirstInThePicker() =
        runTest {
            val driver = drivers.open()
            SqlSnapshotStoreAdapter(driver, Dispatchers.Unconfined).replace(richSnapshot(), emptyMap())
            val profiles =
                SqlProfileRepositoryAdapter(
                    driver,
                    Dispatchers.Unconfined,
                    { Instant.fromEpochMilliseconds(9_000) },
                    { "new" },
                )
            assertEquals(ME_PROFILE_ID, profiles.active.first()?.id)
            assertEquals(
                listOf("p2", "me"),
                profiles.byLastActive
                    .first()
                    .map { it.id },
            )
        }

    @Test
    fun theOldestLearnerBecomesActiveWhenTheActiveOneIsGone() =
        runTest {
            val driver = drivers.open()
            val others =
                emptySnapshot().copy(
                    profiles =
                        listOf(
                            ProfileData(
                                profile("young").copy(createdAt = Instant.fromEpochMilliseconds(5_000)),
                                emptyList(),
                                emptyList(),
                                emptyList(),
                            ),
                            ProfileData(profile("old"), emptyList(), emptyList(), emptyList()),
                        ),
                )
            SqlSnapshotStoreAdapter(driver, Dispatchers.Unconfined).replace(others, emptyMap())
            val profiles =
                SqlProfileRepositoryAdapter(
                    driver,
                    Dispatchers.Unconfined,
                    { Instant.fromEpochMilliseconds(9_000) },
                    { "new" },
                )
            assertEquals("old", profiles.active.first()?.id)
        }

    @Test
    fun exportAndReplaceThrowStorageUnavailableExceptionWhenTheDriverFails() =
        runTest {
            val driver = FailingDriver(drivers.open()).apply { failing = true }
            val store = SqlSnapshotStoreAdapter(driver, Dispatchers.Unconfined)
            assertFailsWith<StorageUnavailableException> { store.export() }
            assertFailsWith<StorageUnavailableException> { store.replace(richSnapshot(), emptyMap()) }
        }
}
