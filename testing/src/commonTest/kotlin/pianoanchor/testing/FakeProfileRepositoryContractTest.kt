package pianoanchor.testing

import pianoanchor.core.ports.ProfileRepositoryPort

class FakeProfileRepositoryContractTest : ProfileRepositoryPortContractTest() {
    private val fake = FakeProfileRepository()

    override fun createSubject(): ProfileRepositoryPort = fake

    override suspend fun seedOwnedData(profileId: String) = fake.addOwnedData(profileId)

    override suspend fun ownedDataCount(profileId: String): Int = fake.ownedDataCount(profileId)
}
