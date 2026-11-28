package pianoanchor.platform.storage

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import app.cash.sqldelight.coroutines.mapToOneOrNull
import app.cash.sqldelight.db.SqlDriver
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import pianoanchor.core.model.LearnerProfile
import pianoanchor.core.model.toProfileName
import pianoanchor.core.ports.ProfileRepositoryPort
import pianoanchor.platform.storage.db.PianoAnchorDatabase
import kotlin.time.Instant

/**
 * The name of the one profile that schema 13's migration gave an existing install (id `me`, active, owner of every
 * earlier row).
 */
public const val DEFAULT_PROFILE_NAME: String = "Me"

private const val ACTIVE = 1L
private const val INACTIVE = 0L

/**
 * [ProfileRepositoryPort] in the on-device SQLite database. The active profile is a flag on its row, which the other
 * adapters' queries read in SQL on every call: switching it changes what they read at once and nothing caches an id.
 * [driver] comes from `createPianoAnchorDatabaseDriver`; every query runs on [dispatcher] (`Dispatchers.IO` in the
 * app). [now] stamps new profiles, renames and the tombstones of deleted ones, and [newId] gives new profiles their id
 * (a random UUID in the app). Deleting a learner leaves a tombstone, so sync does not bring them back.
 */
public class SqlProfileRepositoryAdapter(
    driver: SqlDriver,
    private val dispatcher: CoroutineDispatcher,
    private val now: () -> Instant,
    private val newId: () -> String,
) : ProfileRepositoryPort {
    private val queries = PianoAnchorDatabase(driver).profileQueries

    override val profiles: Flow<List<LearnerProfile>> =
        queries
            .selectAll(::toProfile)
            .asFlow()
            .mapToList(dispatcher)
            .storage("profiles")

    override val byLastActive: Flow<List<LearnerProfile>> =
        queries
            .selectByLastActive(::toProfile)
            .asFlow()
            .mapToList(dispatcher)
            .storage("profiles by last active")

    override val active: Flow<LearnerProfile?> =
        queries
            .selectActive(::toProfile)
            .asFlow()
            .mapToOneOrNull(dispatcher)
            .storage("active profile")

    override suspend fun create(name: String): LearnerProfile {
        val trimmed = name.toProfileName()
        return withContext(dispatcher) {
            storage("create") {
                queries.transactionWithResult {
                    val profile = LearnerProfile(newId(), trimmed, now())
                    val first = queries.count().executeAsOne() == 0L
                    queries.insert(
                        profile.id,
                        profile.name,
                        profile.createdAt.toEpochMilliseconds(),
                        if (first) ACTIVE else INACTIVE,
                        profile.createdAt.toEpochMilliseconds(),
                        profile.createdAt.toEpochMilliseconds(),
                    )
                    profile
                }
            }
        }
    }

    override suspend fun rename(
        id: String,
        name: String,
    ) {
        val trimmed = name.toProfileName()
        withContext(dispatcher) {
            storage("rename") {
                queries.transaction {
                    requireKnown(id)
                    queries.rename(trimmed, now().toEpochMilliseconds(), id)
                }
            }
        }
    }

    override suspend fun setActive(id: String): Unit =
        withContext(dispatcher) {
            storage("setActive") {
                queries.transaction {
                    requireKnown(id)
                    queries.clearActive()
                    queries.setActive(now().toEpochMilliseconds(), id)
                }
            }
        }

    override suspend fun delete(id: String): Unit =
        withContext(dispatcher) {
            storage("delete") {
                queries.transaction {
                    if (!queries.exists(id).executeAsOne()) return@transaction
                    check(queries.count().executeAsOne() > 1L) { "the last learner can't be deleted" }
                    val successor = queries.selectOldestExcept(id).executeAsOne()
                    val wasActive = queries.selectActive { activeId, _, _, _ -> activeId }.executeAsOneOrNull() == id
                    queries.deleteNotes(id)
                    queries.deleteEvents(id)
                    queries.deleteAttempts(id)
                    queries.deleteReviews(id)
                    queries.deleteSkillStates(id)
                    queries.deleteSettings(id)
                    queries.delete(id)
                    queries.insertTombstone(id, now().toEpochMilliseconds())
                    if (wasActive) queries.setActive(now().toEpochMilliseconds(), successor)
                }
            }
        }

    private fun requireKnown(id: String) = require(queries.exists(id).executeAsOne()) { "unknown learner $id" }
}

internal fun toProfile(
    id: String,
    name: String,
    createdAtMs: Long,
    updatedAtMs: Long,
) = LearnerProfile(id, name, Instant.fromEpochMilliseconds(createdAtMs), Instant.fromEpochMilliseconds(updatedAtMs))
