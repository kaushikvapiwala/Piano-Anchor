package pianoanchor.testing

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import pianoanchor.core.model.PROFILE_NAME_MAX_LENGTH
import pianoanchor.core.ports.ProfileRepositoryPort
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

/**
 * Behaviour every [ProfileRepositoryPort] adapter must satisfy. Subclass it once per adapter. The learner-owned stores
 * are outside the port, so the subclass says how to put data of a learner into them ([seedOwnedData]) and how much of
 * it is left ([ownedDataCount]).
 */
abstract class ProfileRepositoryPortContractTest {
    protected abstract fun createSubject(): ProfileRepositoryPort

    /** Stores at least one attempt, review, skill state and setting of the learner [profileId], and none shared. */
    protected abstract suspend fun seedOwnedData(profileId: String)

    /** How many attempts, reviews, skill states and settings of the learner [profileId] are stored. */
    protected abstract suspend fun ownedDataCount(profileId: String): Int

    @Test
    fun noProfileBeforeTheFirstCreate() =
        runTest {
            val repository = createSubject()
            assertEquals(emptyList(), repository.profiles.first())
            assertNull(repository.active.first())
        }

    @Test
    fun firstCreateMakesItActive() =
        runTest {
            val repository = createSubject()
            val ann = repository.create("Ann")
            assertEquals(ann, repository.active.first())
            assertEquals("Ann", ann.name)
            repository.create("Ben")
            assertEquals(ann, repository.active.first())
        }

    @Test
    fun profilesOldestFirst() =
        runTest {
            val repository = createSubject()
            val names = listOf("Ann", "Ben", "Cy", "Di")
            val created = names.map { repository.create(it) }
            assertEquals(created, repository.profiles.first())
            assertEquals(created.map { it.id }.toSet().size, created.size)
        }

    @Test
    fun createTrimsTheName() =
        runTest {
            assertEquals("Ann", createSubject().create("  Ann ").name)
        }

    @Test
    fun blankOrTooLongNameRejected() =
        runTest {
            val repository = createSubject()
            val ann = repository.create("Ann")
            listOf("", "   ", "x".repeat(PROFILE_NAME_MAX_LENGTH + 1)).forEach { name ->
                assertFailsWith<IllegalArgumentException> { repository.create(name) }
                assertFailsWith<IllegalArgumentException> { repository.rename(ann.id, name) }
            }
            assertEquals(listOf(ann), repository.profiles.first())
        }

    @Test
    fun renameKeepsId() =
        runTest {
            val repository = createSubject()
            val ann = repository.create("Ann")
            val ben = repository.create("Ben")
            repository.rename(ann.id, " Anna ")
            assertEquals(listOf(ann.copy(name = "Anna"), ben), repository.profiles.first())
            assertEquals(ann.copy(name = "Anna"), repository.active.first())
        }

    @Test
    fun renameUnknownIdRejected() =
        runTest {
            val repository = createSubject()
            repository.create("Ann")
            assertFailsWith<IllegalArgumentException> { repository.rename("nobody", "Ben") }
        }

    @Test
    fun setActiveSwitchesTheActiveProfile() =
        runTest {
            val repository = createSubject()
            repository.create("Ann")
            val ben = repository.create("Ben")
            repository.setActive(ben.id)
            assertEquals(ben, repository.active.first())
        }

    @Test
    fun setActiveUnknownIdRejected() =
        runTest {
            val repository = createSubject()
            val ann = repository.create("Ann")
            assertFailsWith<IllegalArgumentException> { repository.setActive("nobody") }
            assertEquals(ann, repository.active.first())
        }

    @Test
    fun deleteTheLastProfileRejected() =
        runTest {
            val repository = createSubject()
            val ann = repository.create("Ann")
            assertFailsWith<IllegalStateException> { repository.delete(ann.id) }
            assertEquals(listOf(ann), repository.profiles.first())
        }

    @Test
    fun deleteUnknownIdChangesNothing() =
        runTest {
            val repository = createSubject()
            val ann = repository.create("Ann")
            repository.delete("nobody")
            assertEquals(listOf(ann), repository.profiles.first())
        }

    @Test
    fun deleteRemovesTheProfilesAttemptsReviewsStatesAndSettingsNotAnothers() =
        runTest {
            val repository = createSubject()
            val ann = repository.create("Ann")
            val ben = repository.create("Ben")
            seedOwnedData(ann.id)
            seedOwnedData(ben.id)
            val benRows = ownedDataCount(ben.id)

            repository.delete(ann.id)

            assertEquals(listOf(ben), repository.profiles.first())
            assertEquals(0, ownedDataCount(ann.id))
            assertEquals(benRows, ownedDataCount(ben.id))
        }

    @Test
    fun deletingTheActiveProfileActivatesTheOldestRemaining() =
        runTest {
            val repository = createSubject()
            val ann = repository.create("Ann")
            val ben = repository.create("Ben")
            val cy = repository.create("Cy")
            repository.setActive(cy.id)
            repository.delete(cy.id)
            assertEquals(ann, repository.active.first())
            repository.delete(ann.id)
            assertEquals(ben, repository.active.first())
        }

    @Test
    fun deletingAnotherProfileKeepsTheActiveOne() =
        runTest {
            val repository = createSubject()
            val ann = repository.create("Ann")
            val ben = repository.create("Ben")
            repository.delete(ben.id)
            assertEquals(ann, repository.active.first())
        }

    @Test
    fun byLastActiveListsTheMostRecentlyActivatedFirst() =
        runTest {
            val repository = createSubject()
            val ann = repository.create("Ann")
            val ben = repository.create("Ben")
            val cy = repository.create("Cy")
            // A new learner counts as touched when created.
            assertEquals(listOf(cy, ben, ann), repository.byLastActive.first())
            repository.setActive(ben.id)
            assertEquals(listOf(ben, cy, ann), repository.byLastActive.first())
            repository.setActive(ann.id)
            assertEquals(listOf(ann, ben, cy), repository.byLastActive.first())
            // profiles stays oldest first.
            assertEquals(listOf(ann, ben, cy), repository.profiles.first())
        }

    @Test
    fun setActiveOnTheAlreadyActiveProfileStillMovesItFirst() =
        runTest {
            val repository = createSubject()
            val ann = repository.create("Ann")
            val ben = repository.create("Ben")
            assertEquals(listOf(ben, ann), repository.byLastActive.first())
            repository.setActive(ann.id)
            assertEquals(listOf(ann, ben), repository.byLastActive.first())
        }

    @Test
    fun renameKeepsTheLastActiveOrder() =
        runTest {
            val repository = createSubject()
            val ann = repository.create("Ann")
            val ben = repository.create("Ben")
            repository.rename(ann.id, "Anna")
            assertEquals(listOf(ben, ann.copy(name = "Anna")), repository.byLastActive.first())
        }

    @Test
    fun deletingTheActiveProfileMovesTheNewActiveOneFirst() =
        runTest {
            val repository = createSubject()
            val ann = repository.create("Ann")
            val ben = repository.create("Ben")
            val cy = repository.create("Cy")
            repository.setActive(cy.id)
            repository.delete(cy.id)
            assertEquals(listOf(ann, ben), repository.byLastActive.first())
            repository.delete(ben.id)
            assertEquals(listOf(ann), repository.byLastActive.first())
        }
}
