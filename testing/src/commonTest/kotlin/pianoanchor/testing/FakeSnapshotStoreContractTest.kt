package pianoanchor.testing

import pianoanchor.core.model.Attempt
import pianoanchor.core.model.ProfileData
import pianoanchor.core.model.Review
import pianoanchor.core.ports.SnapshotStorePort
import kotlin.test.Test
import kotlin.test.assertEquals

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

class FakeSnapshotStoreRekeyTest {
    @Test
    fun `rekeying moves the skill states and failing stops it`() =
        kotlinx.coroutines.test.runTest {
            val store = FakeSnapshotStore()
            store.replace(richSnapshot(), mapOf(ME_PROFILE_ID to emptyList(), "p2" to emptyList()))
            store.rekeyProfile(ME_PROFILE_ID, "drive")
            assertEquals(setOf("drive", "p2"), store.states.keys)
            store.failing = true
            kotlin.test.assertFailsWith<pianoanchor.core.model.StorageUnavailableException> {
                store.rekeyProfile("drive", "other")
            }
        }
}
