package pianoanchor.testing

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import pianoanchor.core.model.LearnerProfile
import pianoanchor.core.model.StorageUnavailableException
import pianoanchor.core.model.toProfileName
import pianoanchor.core.ports.ProfileRepositoryPort
import kotlin.time.Clock
import kotlin.time.Instant
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/**
 * In-memory [ProfileRepositoryPort]: safe to call from any thread, forgets everything when the process ends.
 * It does not scope the other fakes; tests of a screen that needs that give those their own data.
 */
@OptIn(ExperimentalUuidApi::class)
class FakeProfileRepository(
    private val now: () -> Instant = { Clock.System.now() },
    private val newId: () -> String = { Uuid.random().toString() },
) : ProfileRepositoryPort {
    private data class State(
        val profiles: List<LearnerProfile> = emptyList(),
        val activeId: String? = null,
        /** Ids, the most recently created or activated first. */
        val recency: List<String> = emptyList(),
    )

    private val state = MutableStateFlow(State())

    /** How many rows of learner data each profile id owns, as [addOwnedData] counted them; delete clears them. */
    private val owned = MutableStateFlow(emptyMap<String, Int>())

    /** While true, every call throws [StorageUnavailableException]. */
    var failing: Boolean = false

    override val profiles: Flow<List<LearnerProfile>> = state.map { it.profiles }

    override val byLastActive: Flow<List<LearnerProfile>> =
        state.map { s -> s.recency.map { id -> s.profiles.first { it.id == id } } }

    override val active: Flow<LearnerProfile?> = state.map { s -> s.profiles.firstOrNull { it.id == s.activeId } }

    override suspend fun create(name: String): LearnerProfile {
        failIfFailing("create")
        val profile = LearnerProfile(newId(), name.toProfileName(), now())
        state.update {
            it.copy(
                profiles = it.profiles + profile,
                activeId = it.activeId ?: profile.id,
                recency = listOf(profile.id) + it.recency,
            )
        }
        return profile
    }

    override suspend fun rename(
        id: String,
        name: String,
    ) {
        failIfFailing("rename")
        val trimmed = name.toProfileName()
        require(state.value.profiles.any { it.id == id }) { "unknown learner $id" }
        val renamedAt = now()
        state.update { s ->
            s.copy(
                profiles =
                    s.profiles.map {
                        if (it.id ==
                            id
                        ) {
                            it.copy(name = trimmed, updatedAt = renamedAt)
                        } else {
                            it
                        }
                    },
            )
        }
    }

    override suspend fun setActive(id: String) {
        failIfFailing("setActive")
        require(state.value.profiles.any { it.id == id }) { "unknown learner $id" }
        state.update { it.copy(activeId = id, recency = listOf(id) + (it.recency - id)) }
    }

    override suspend fun delete(id: String) {
        failIfFailing("delete")
        val current = state.value
        if (current.profiles.none { it.id == id }) return
        check(current.profiles.size > 1) { "the last learner can't be deleted" }
        val remaining = current.profiles.filter { it.id != id }
        val successor = remaining.first().id
        val recency = current.recency - id
        state.value =
            if (current.activeId == id) {
                State(remaining, successor, listOf(successor) + (recency - successor))
            } else {
                State(remaining, current.activeId, recency)
            }
        owned.update { it - id }
    }

    /** Records one row of learner data owned by [profileId], which [delete] of that profile removes. */
    fun addOwnedData(profileId: String) = owned.update { it + (profileId to it.getOrDefault(profileId, 0) + 1) }

    /** The rows [addOwnedData] recorded for [profileId] that are still stored. */
    fun ownedDataCount(profileId: String): Int = owned.value.getOrDefault(profileId, 0)

    private fun failIfFailing(operation: String) {
        if (failing) throw StorageUnavailableException("$operation failed")
    }
}
