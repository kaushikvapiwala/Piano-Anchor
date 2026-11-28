package pianoanchor.testing

import pianoanchor.core.ports.SyncPort

class FakeSyncContractTest : SyncPortContractTest() {
    override fun createSubject(): SyncPort = FakeSync()
}
