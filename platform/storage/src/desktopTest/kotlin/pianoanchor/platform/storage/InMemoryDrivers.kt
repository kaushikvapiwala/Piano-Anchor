package pianoanchor.platform.storage

import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver

/** The profile [InMemoryDrivers.open] makes active: the one a migrated install has. */
internal const val OPEN_PROFILE_ID = "me"

/**
 * Fresh in-memory databases (current schema, foreign keys on) that [close] closes together. [open] gives one with an
 * active profile, as every install has once it started; [openEmpty] one with none, as a fresh install has.
 */
internal class InMemoryDrivers : AutoCloseable {
    private val opened = mutableListOf<SqlDriver>()

    fun open(): SqlDriver =
        openEmpty().also {
            it.exec("INSERT INTO profile(id, name, created_at_ms, active) VALUES ('$OPEN_PROFILE_ID', 'Me', 0, 1)")
        }

    fun openEmpty(): SqlDriver = jdbcDatabaseDriver(JdbcSqliteDriver.IN_MEMORY).also { opened += it }

    override fun close() = opened.forEach { it.close() }
}

/** Runs raw [sql] (no parameters), bypassing the adapters. */
internal fun SqlDriver.exec(sql: String) {
    execute(identifier = null, sql = sql, parameters = 0)
}

/** The number of rows in [table]. */
internal fun SqlDriver.count(table: String): Long =
    executeQuery(
        identifier = null,
        sql = "SELECT count(*) FROM $table",
        mapper = { cursor ->
            cursor.next()
            QueryResult.Value(checkNotNull(cursor.getLong(0)))
        },
        parameters = 0,
    ).value

/** The number of rows of [table] owned by the profile [profileId] (a child row of an attempt through its attempt). */
internal fun SqlDriver.count(
    table: String,
    profileId: String,
): Long {
    val owner =
        when (table) {
            "attempt_event", "attempt_note" -> "attempt_id IN (SELECT id FROM attempt WHERE profile_id = '$profileId')"
            else -> "profile_id = '$profileId'"
        }
    return executeQuery(
        identifier = null,
        sql = "SELECT count(*) FROM $table WHERE $owner",
        mapper = { cursor ->
            cursor.next()
            QueryResult.Value(checkNotNull(cursor.getLong(0)))
        },
        parameters = 0,
    ).value
}
