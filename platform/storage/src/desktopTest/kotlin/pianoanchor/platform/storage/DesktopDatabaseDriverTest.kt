package pianoanchor.platform.storage

import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import pianoanchor.core.model.Band
import pianoanchor.core.model.DailyBudget
import pianoanchor.core.model.Instrument
import pianoanchor.core.model.MidiDevice
import pianoanchor.core.model.PassageComplete
import pianoanchor.core.model.Rating
import pianoanchor.core.model.SettingEntry
import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.time.Instant

class DesktopDatabaseDriverTest {
    private val directory: File = createTempDirectory("piano-anchor-db").toFile()
    private val file = File(directory, "nested/piano-anchor.db")

    @AfterTest
    fun deleteDirectory() {
        directory.deleteRecursively()
    }

    @Test
    fun dataSurvivesReopeningTheFile() =
        runTest {
            val seen = Instant.fromEpochMilliseconds(1_000)
            val piano = Instrument("usb-1", "Piano", identity = null, firstSeen = seen, lastSeen = seen)
            createPianoAnchorDatabaseDriver(file).use { driver ->
                SqlInstrumentRepositoryAdapter(driver, Dispatchers.Unconfined).upsert(piano)
            }
            createPianoAnchorDatabaseDriver(file).use { driver ->
                assertEquals(piano, SqlInstrumentRepositoryAdapter(driver, Dispatchers.Unconfined).get("usb-1"))
            }
        }

    @Test
    fun foreignKeysAreOn() {
        createPianoAnchorDatabaseDriver(file).use { driver ->
            assertFails {
                driver.exec(
                    "INSERT INTO attempt_event(attempt_id, seq, kind, t_nanos, step_index) " +
                        "VALUES ('none', 0, 'step_correct', 0, 0)",
                )
            }
        }
    }

    @Test
    fun migrationFromVersion1KeepsOldAttemptsWithNullTempoAndNoNotes() =
        runTest {
            file.parentFile.mkdirs()
            // The committed version-1 schema file, with an attempt and an event written the way version 1 did.
            File("src/commonMain/sqldelight/databases/1.db").copyTo(file)
            JdbcSqliteDriver("jdbc:sqlite:${file.path}").use { old ->
                old.exec("PRAGMA user_version = 1")
                old.exec(
                    "INSERT INTO attempt VALUES ('old-1', 'builtin:cde', 'usb-1', 1234, 5000, 3, 0, 0, 1.0, 'CLEAN')",
                )
                old.exec("INSERT INTO attempt_event VALUES ('old-1', 0, 'passage_complete', 0, 2, NULL, NULL)")
            }

            createPianoAnchorDatabaseDriver(file).use { driver ->
                val repository = SqlAttemptRepositoryAdapter(driver, Dispatchers.Unconfined)
                val old = assertNotNull(repository.get("old-1"))
                assertNull(old.tempoBpm)
                assertEquals(emptyList(), old.playedNotes)
                assertEquals(listOf(PassageComplete(0, 2)), old.events)
                assertEquals(Band.CLEAN, old.band)
                assertEquals(emptySet(), repository.cleanTempos("builtin:cde"))
            }
        }

    @Test
    fun migration2To3AddsTheCalibrationTableAndANullOffsetToOldAttempts() =
        runTest {
            file.parentFile.mkdirs()
            // The committed version-2 schema file, with a timed attempt written the way version 2 did.
            File("src/commonMain/sqldelight/databases/2.db").copyTo(file)
            JdbcSqliteDriver("jdbc:sqlite:${file.path}").use { old ->
                old.exec("PRAGMA user_version = 2")
                old.exec(
                    "INSERT INTO attempt VALUES " +
                        "('old-2', 'builtin:cde', 'usb-1', 1234, 5000, 3, 0, 0, 1.0, 'CLEAN', 80)",
                )
            }

            createPianoAnchorDatabaseDriver(file).use { driver ->
                val attempts = SqlAttemptRepositoryAdapter(driver, Dispatchers.Unconfined)
                val old = assertNotNull(attempts.get("old-2"))
                assertEquals(80, old.tempoBpm)
                assertNull(old.latencyOffsetNanos)

                val calibration = SqlCalibrationRepositoryAdapter(driver, Dispatchers.Unconfined)
                assertNull(calibration.latencyOffsetNanos("usb-1"))
                calibration.setLatencyOffsetNanos("usb-1", 38_000_000)
                assertEquals(38_000_000L, calibration.latencyOffsetNanos("usb-1"))
            }
        }

    @Test
    fun migration3To4AddsEmptyReviewAndSkillStateTables() {
        file.parentFile.mkdirs()
        // The committed version-3 schema file, with a calibration row written the way version 3 did.
        File("src/commonMain/sqldelight/databases/3.db").copyTo(file)
        JdbcSqliteDriver("jdbc:sqlite:${file.path}").use { old ->
            old.exec("PRAGMA user_version = 3")
            old.exec("INSERT INTO calibration VALUES ('usb-1', 38000000)")
        }

        createPianoAnchorDatabaseDriver(file).use { driver ->
            assertEquals(0, driver.count("review"))
            assertEquals(0, driver.count("skill_state"))
            assertEquals(1, driver.count("calibration"))
        }
    }

    @Test
    fun migration4To5StartsRecalledChecksAtTheCleanCount() =
        runTest {
            file.parentFile.mkdirs()
            // The committed version-4 schema file, with a skill state written the way version 4 did.
            File("src/commonMain/sqldelight/databases/4.db").copyTo(file)
            JdbcSqliteDriver("jdbc:sqlite:${file.path}").use { old ->
                old.exec("PRAGMA user_version = 4")
                old.exec(
                    "INSERT INTO skill_state VALUES " +
                        "('pitch:c4', 3.5, 6.25, '2026-11-01', '2026-11-03', '2026-11-10', 2, 1)",
                )
            }

            createPianoAnchorDatabaseDriver(file).use { driver ->
                val state = SqlLearnerRepositoryAdapter(driver, Dispatchers.Unconfined).states().getValue("pitch:c4")
                assertEquals(2, state.cleanColdChecks)
                assertEquals(2, state.recalledColdChecks)
            }
        }

    @Test
    fun migration5To6AddsAnEmptySettingTable() {
        file.parentFile.mkdirs()
        // The committed version-5 schema file, with a skill state written the way version 5 did.
        File("src/commonMain/sqldelight/databases/5.db").copyTo(file)
        JdbcSqliteDriver("jdbc:sqlite:${file.path}").use { old ->
            old.exec("PRAGMA user_version = 5")
            old.exec(
                "INSERT INTO skill_state VALUES " +
                    "('pitch:c4', 3.5, 6.25, '2026-11-01', '2026-11-03', '2026-11-10', 2, 1, 2)",
            )
        }

        createPianoAnchorDatabaseDriver(file).use { driver ->
            assertEquals(0, driver.count("setting"))
            assertEquals(1, driver.count("skill_state"))
        }
    }

    @Test
    fun migration9To10MarksOldReviewsUnaidedAndBackfillsTheUnaidedRecalledChecks() =
        runTest {
            file.parentFile.mkdirs()
            // The committed version-9 schema file, with reviews and states written the way version 9 did.
            File("src/commonMain/sqldelight/databases/9.db").copyTo(file)
            JdbcSqliteDriver("jdbc:sqlite:${file.path}").use { old ->
                old.exec("PRAGMA user_version = 9")
                old.exec("INSERT INTO review VALUES ('pitch:c4', '2026-11-01', 'HARD', 'a-1')")
                old.exec("INSERT INTO review VALUES ('pitch:d4', '2026-11-01', 'GOOD', 'placement')")
                old.exec(
                    "INSERT INTO skill_state VALUES " +
                        "('pitch:c4', 3.5, 6.25, '2026-11-01', '2026-11-03', '2026-11-10', 1, 0, 3)",
                )
                old.exec(
                    "INSERT INTO skill_state VALUES " +
                        "('pitch:d4', 3.5, 6.25, '2026-11-01', '2026-11-01', '2026-11-10', 0, 1, 0)",
                )
            }

            createPianoAnchorDatabaseDriver(file).use { driver ->
                val repository = SqlLearnerRepositoryAdapter(driver, Dispatchers.Unconfined)
                assertEquals(true, repository.reviews("pitch:c4").single().unaided)
                val states = repository.states()
                assertEquals(3, states.getValue("pitch:c4").unaidedRecalledChecks)
                assertEquals(false, states.getValue("pitch:c4").learned)
                assertEquals(0, states.getValue("pitch:d4").unaidedRecalledChecks)
                assertEquals(true, states.getValue("pitch:d4").learned)
            }
        }

    @Test
    fun migration10To11IndexesAttemptsByStartSoPracticeDayCountsSkipAScan() {
        file.parentFile.mkdirs()
        // The committed version-10 schema file, which has no index on started_at_ms alone.
        File("src/commonMain/sqldelight/databases/10.db").copyTo(file)
        JdbcSqliteDriver("jdbc:sqlite:${file.path}").use { old -> old.exec("PRAGMA user_version = 10") }

        createPianoAnchorDatabaseDriver(file).use { driver ->
            val plan =
                driver
                    .executeQuery(
                        identifier = null,
                        sql = "EXPLAIN QUERY PLAN SELECT started_at_ms FROM attempt WHERE started_at_ms >= 0",
                        mapper = { cursor ->
                            val details = mutableListOf<String>()
                            while (cursor.next().value) details += cursor.getString(PLAN_DETAIL_COLUMN).orEmpty()
                            QueryResult.Value(details.joinToString("\n"))
                        },
                        parameters = 0,
                    ).value
            assertContains(plan, "attempt_started")
        }
    }

    @Test
    fun migration11MovesSpotAttemptsToThePieceId() {
        file.parentFile.mkdirs()
        // The committed version-11 schema file: spot loops were saved under the slice's id.
        File("src/commonMain/sqldelight/databases/11.db").copyTo(file)
        JdbcSqliteDriver("jdbc:sqlite:${file.path}").use { old ->
            fun insert(
                id: String,
                passageId: String,
                spot: String,
            ) = old.exec(
                "INSERT INTO attempt(id, passage_id, device_id, started_at_ms, duration_nanos, step_count, " +
                    "wrong_notes, incomplete_chords, accuracy, band, spot_first_bar, spot_last_bar) " +
                    "VALUES ('$id', '$passageId', 'd', 1, 1, 1, 0, 0, 1.0, 'CLEAN', $spot)",
            )
            insert("a-1", "p1#bars5-6", "5, 6")
            insert("a-2", "p1#bars5-6", "NULL, NULL")
            insert("a-3", "p1", "5, 6")
            old.exec("PRAGMA user_version = 11")
        }

        createPianoAnchorDatabaseDriver(file).use { driver ->
            val ids =
                driver
                    .executeQuery(
                        identifier = null,
                        sql = "SELECT passage_id FROM attempt ORDER BY id",
                        mapper = { cursor ->
                            val found = mutableListOf<String>()
                            while (cursor.next().value) found += cursor.getString(0).orEmpty()
                            QueryResult.Value(found)
                        },
                        parameters = 0,
                    ).value
            assertEquals(listOf("p1", "p1#bars5-6", "p1"), ids)
        }
    }

    /** The committed version-12 schema file, with every kind of learner-owned row written the way version 12 did. */
    private fun writeVersion12Database() {
        file.parentFile.mkdirs()
        File("src/commonMain/sqldelight/databases/12.db").copyTo(file)
        JdbcSqliteDriver("jdbc:sqlite:${file.path}").use { old ->
            old.exec(
                "INSERT INTO attempt(id, passage_id, device_id, started_at_ms, duration_nanos, step_count, " +
                    "wrong_notes, incomplete_chords, accuracy, band) " +
                    "VALUES ('old-1', 'builtin:cde', 'usb-1', 1234, 5000, 3, 0, 0, 1.0, 'CLEAN')",
            )
            old.exec("INSERT INTO attempt_event VALUES ('old-1', 0, 'passage_complete', 0, 2, NULL, NULL)")
            old.exec("INSERT INTO attempt_note VALUES ('old-1', 0, 60, 80, 0, 1, 1)")
            old.exec("INSERT INTO review VALUES ('pitch:c4', '2026-11-01', 'HARD', 'old-1', 0)")
            old.exec("INSERT INTO review VALUES ('pitch:c4', '2026-11-02', 'GOOD', 'old-1', 1)")
            old.exec(
                "INSERT INTO skill_state VALUES ('pitch:c4', 3.5, 6.25, '2026-11-01', '2026-11-03', " +
                    "'2026-11-10', 2, 1, 2, 1)",
            )
            old.exec("INSERT INTO setting VALUES ('daily_budget', 'MIN_30'), ('click_on', 'false')")
            old.exec("INSERT INTO setting VALUES ('update_check_on', 'false'), ('last_piano', 'usb-1\nPiano')")
            old.exec("INSERT INTO calibration VALUES ('usb-1', 38000000)")
            old.exec(
                "INSERT INTO instrument(device_id, name, first_seen_ms, last_seen_ms) VALUES ('usb-1', 'P', 1, 2)",
            )
            old.exec("PRAGMA user_version = 12")
        }
    }

    @Test
    fun migrationMovesExistingRowsToTheMeProfile() =
        runTest {
            writeVersion12Database()
            createPianoAnchorDatabaseDriver(file).use { driver ->
                val profiles =
                    SqlProfileRepositoryAdapter(
                        driver,
                        Dispatchers.Unconfined,
                        { Instant.fromEpochMilliseconds(5) },
                        { "new" },
                    )
                val me = profiles.profiles.first().single()
                assertEquals(DEFAULT_PROFILE_NAME, me.name)
                assertEquals(me, profiles.active.first())
                assertEquals(Instant.fromEpochMilliseconds(0), me.createdAt)

                val attempt = assertNotNull(SqlAttemptRepositoryAdapter(driver, Dispatchers.Unconfined).get("old-1"))
                assertEquals(listOf(PassageComplete(0, 2)), attempt.events)
                assertEquals(1, attempt.playedNotes.size)
                val learner = SqlLearnerRepositoryAdapter(driver, Dispatchers.Unconfined)
                assertEquals(listOf(Rating.HARD, Rating.GOOD), learner.reviews("pitch:c4").map { it.rating })
                assertEquals(2, learner.states().getValue("pitch:c4").cleanColdChecks)
                val settings = SqlSettingsRepositoryAdapter(driver, Dispatchers.Unconfined).settings.first()
                assertEquals(DailyBudget.MIN_30, settings.dailyBudget)
                assertEquals(false, settings.clickOn)
                assertEquals(false, settings.updateCheckOn)
                assertEquals(MidiDevice("usb-1", "Piano"), settings.lastPiano)
                assertEquals(1, driver.count("calibration"))
                assertEquals(1, driver.count("instrument"))

                // Every row is the profile's, and the per-phone settings are nobody's.
                assertEquals(1, driver.count("attempt", me.id))
                assertEquals(1, driver.count("attempt_event", me.id))
                assertEquals(1, driver.count("attempt_note", me.id))
                assertEquals(2, driver.count("review", me.id))
                assertEquals(1, driver.count("skill_state", me.id))
                assertEquals(2, driver.count("setting", me.id))
                assertEquals(2, driver.count("setting", ""))

                // A second learner starts empty and the migrated one survives its being deleted around.
                val ben = profiles.create("Ben")
                profiles.setActive(ben.id)
                assertNull(SqlAttemptRepositoryAdapter(driver, Dispatchers.Unconfined).get("old-1"))
                assertEquals(
                    false,
                    SqlSettingsRepositoryAdapter(driver, Dispatchers.Unconfined).settings.first().updateCheckOn,
                )
            }
        }

    @Test
    fun migration13To14StartsEachLearnerAtTheirCreationTime() =
        runTest {
            file.parentFile.mkdirs()
            File("src/commonMain/sqldelight/databases/13.db").copyTo(file)
            JdbcSqliteDriver("jdbc:sqlite:${file.path}").use { old ->
                old.exec("INSERT INTO profile(id, name, created_at_ms, active) VALUES ('me', 'Me', 0, 1)")
                old.exec("INSERT INTO profile(id, name, created_at_ms, active) VALUES ('ben', 'Ben', 500, 0)")
                old.exec("PRAGMA user_version = 13")
            }
            createPianoAnchorDatabaseDriver(file).use { driver ->
                val profiles =
                    SqlProfileRepositoryAdapter(
                        driver,
                        Dispatchers.Unconfined,
                        { Instant.fromEpochMilliseconds(1_000) },
                        { "new" },
                    )
                assertEquals(listOf("Ben", "Me"), profiles.byLastActive.first().map { it.name })
                assertEquals(listOf("Me", "Ben"), profiles.profiles.first().map { it.name })
                // The migrated "Me" is still active; choosing it puts it first.
                profiles.setActive("me")
                assertEquals(listOf("Me", "Ben"), profiles.byLastActive.first().map { it.name })
            }
        }

    @Test
    fun migration14To15AddsTheTimesSyncComparesAndAnEmptyTombstoneTable() =
        runTest {
            file.parentFile.mkdirs()
            File("src/commonMain/sqldelight/databases/14.db").copyTo(file)
            JdbcSqliteDriver("jdbc:sqlite:${file.path}").use { old ->
                old.exec("INSERT INTO profile(id, name, created_at_ms, active) VALUES ('me', 'Me', 500, 1)")
                old.exec("INSERT INTO setting(profile_id, key, text_value) VALUES ('me', 'click_on', 'false')")
                old.exec(
                    "INSERT INTO instrument(device_id, name, first_seen_ms, last_seen_ms) " +
                        "VALUES ('usb-1', 'Piano', 1000, 2000)",
                )
                old.exec("INSERT INTO calibration(device_id, latency_offset_nanos) VALUES ('usb-1', 5)")
                old.exec("PRAGMA user_version = 14")
            }
            createPianoAnchorDatabaseDriver(file).use { driver ->
                val snapshot = SqlSnapshotStoreAdapter(driver, Dispatchers.Unconfined).export()
                val me = snapshot.profiles.single()
                assertEquals(Instant.fromEpochMilliseconds(500), me.profile.updatedAt)
                assertEquals(
                    listOf(SettingEntry("click_on", "false", Instant.fromEpochMilliseconds(0))),
                    me.settings,
                )
                assertEquals(Instant.fromEpochMilliseconds(2_000), snapshot.instruments.single().updatedAt)
                assertEquals(Instant.fromEpochMilliseconds(0), snapshot.calibrations.single().updatedAt)
                assertEquals(5, snapshot.calibrations.single().offsetNanos)
                assertEquals(emptyList(), snapshot.tombstones)
            }
        }

    @Test
    fun migration15To16GivesEveryStoredPianoASustainPedal() =
        runTest {
            file.parentFile.mkdirs()
            File("src/commonMain/sqldelight/databases/15.db").copyTo(file)
            JdbcSqliteDriver("jdbc:sqlite:${file.path}").use { old ->
                old.exec(
                    "INSERT INTO instrument(device_id, name, first_seen_ms, last_seen_ms) " +
                        "VALUES ('usb-1', 'Piano', 1000, 2000)",
                )
                old.exec("PRAGMA user_version = 15")
            }
            createPianoAnchorDatabaseDriver(file).use { driver ->
                val piano = SqlInstrumentRepositoryAdapter(driver, Dispatchers.Unconfined).get("usb-1")
                assertEquals(true, piano?.sustainPedal)
            }
        }

    @Test
    fun migration16To17ReadsOldAttemptsWithNoPedalPresses() =
        runTest {
            file.parentFile.mkdirs()
            File("src/commonMain/sqldelight/databases/16.db").copyTo(file)
            JdbcSqliteDriver("jdbc:sqlite:${file.path}").use { old ->
                old.exec("INSERT INTO profile(id, name, created_at_ms, active) VALUES ('me', 'Me', 0, 1)")
                old.exec(
                    "INSERT INTO attempt(id, passage_id, device_id, started_at_ms, duration_nanos, step_count, " +
                        "wrong_notes, incomplete_chords, accuracy, band, profile_id) " +
                        "VALUES ('a-1', 'c-d-e', 'usb-1', 1000, 1, 1, 0, 0, 1.0, 'CLEAN', 'me')",
                )
                old.exec("PRAGMA user_version = 16")
            }
            createPianoAnchorDatabaseDriver(file).use { driver ->
                val attempt = SqlAttemptRepositoryAdapter(driver, Dispatchers.Unconfined).get("a-1")
                assertEquals(0, attempt?.pedalPresses)
            }
        }
}

// EXPLAIN QUERY PLAN rows are (id, parent, notused, detail).
private const val PLAN_DETAIL_COLUMN = 3
