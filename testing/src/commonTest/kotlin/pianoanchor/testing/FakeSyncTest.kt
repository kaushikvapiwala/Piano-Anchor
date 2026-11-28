package pianoanchor.testing

import kotlinx.coroutines.test.runTest
import pianoanchor.core.model.Replacement
import pianoanchor.core.model.StorageUnavailableException
import pianoanchor.core.model.SyncFailure
import pianoanchor.core.model.SyncUnavailableException
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull

class FakeSyncTest {
    @Test
    fun `every call throws the reason while failing`() =
        runTest {
            val remote = FakeSync()
            remote.failWith = SyncFailure.OFFLINE
            assertEquals(SyncFailure.OFFLINE, assertFailsWith<SyncUnavailableException> { remote.read() }.reason)
            assertEquals(
                SyncFailure.OFFLINE,
                assertFailsWith<SyncUnavailableException> {
                    remote.write(byteArrayOf(1), null)
                }.reason,
            )
            assertEquals(SyncFailure.OFFLINE, assertFailsWith<SyncUnavailableException> { remote.delete() }.reason)
            assertEquals(0, remote.writeCalls)
        }

    @Test
    fun `a write by another phone before the check makes the write clash`() =
        runTest {
            val remote = FakeSync()
            remote.beforeWrite = { remote.put(byteArrayOf(7)) }
            assertFalse(remote.write(byteArrayOf(1), expectedVersion = null))
            assertContentEquals(byteArrayOf(7), remote.stored)
            assertEquals(1, remote.writeCalls)
        }

    @Test
    fun `stored is null on an empty remote`() {
        assertNull(FakeSync().stored)
    }
}

class FakeSnapshotStoreTest {
    @Test
    fun `calls throw while failing`() =
        runTest {
            val store = FakeSnapshotStore()
            store.failing = true
            assertFailsWith<StorageUnavailableException> { store.export() }
            assertFailsWith<StorageUnavailableException> { store.update { Replacement(emptySnapshot(), emptyMap()) } }
            assertEquals(0, store.replaceCount)
        }

    @Test
    fun `replace keeps the states it was given`() =
        runTest {
            val store = FakeSnapshotStore()
            store.replace(richSnapshot(), mapOf(ME_PROFILE_ID to emptyList()))
            assertEquals(setOf(ME_PROFILE_ID), store.states.keys)
            assertEquals(1, store.replaceCount)
        }
}
