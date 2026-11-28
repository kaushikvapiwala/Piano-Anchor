package pianoanchor.testing

import pianoanchor.core.model.ProfileData
import pianoanchor.core.ports.SnapshotStorePort

class FakeSnapshotStoreContractTest : SnapshotStorePortContractTest() {
    override fun createSubject(): SnapshotStorePort =
        FakeSnapshotStore(
            emptySnapshot().copy(
                profiles = listOf(ProfileData(profile(ME_PROFILE_ID), emptyList(), emptyList(), emptyList())),
            ),
        )
}
