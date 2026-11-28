package pianoanchor.testing

import pianoanchor.core.model.Attempt
import pianoanchor.core.model.ProfileData
import pianoanchor.core.model.Review
import pianoanchor.core.ports.SnapshotStorePort

class FakeSnapshotStoreContractTest : SnapshotStorePortContractTest() {
    private lateinit var fake: FakeSnapshotStore

    override suspend fun saveBehindTheStore(
        attempt: Attempt,
        review: Review,
    ) = fake.saveRun(ME_PROFILE_ID, attempt, review)

    override fun createSubject(): SnapshotStorePort {
        val me = ProfileData(profile(ME_PROFILE_ID), emptyList(), emptyList(), emptyList())
        return FakeSnapshotStore(emptySnapshot().copy(profiles = listOf(me))).also { fake = it }
    }
}
