package pianoanchor.testing

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import pianoanchor.core.ports.ProfileRepositoryPort
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

class FakeProfileRepositoryContractTest : ProfileRepositoryPortContractTest() {
    // A constant clock, as the SQL adapter's test has: the contract compares profiles whole, updatedAt included.
    private val fake = FakeProfileRepository(now = { Instant.fromEpochMilliseconds(1_000) })

    override fun createSubject(): ProfileRepositoryPort = fake

    override suspend fun seedOwnedData(profileId: String) = fake.addOwnedData(profileId)

    override suspend fun ownedDataCount(profileId: String): Int = fake.ownedDataCount(profileId)
}

class FakeProfileRepositoryUpdatedAtTest {
    @Test
    fun `rename stamps the time of the rename and keeps the creation time`() =
        runTest {
            var clock = Instant.fromEpochSeconds(10)
            val fake = FakeProfileRepository({ clock }) { "p1" }
            val created = fake.create("Ann")
            clock = Instant.fromEpochSeconds(20)
            fake.rename(created.id, "Anna")
            val renamed = fake.profiles.first().single()
            assertEquals(Instant.fromEpochSeconds(10), renamed.createdAt)
            assertEquals(Instant.fromEpochSeconds(20), renamed.updatedAt)
        }
}
