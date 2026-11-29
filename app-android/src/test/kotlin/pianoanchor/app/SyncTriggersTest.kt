package pianoanchor.app

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import pianoanchor.core.model.GoogleAccount
import pianoanchor.core.model.SyncFailure
import pianoanchor.engine.sync.SyncResult
import pianoanchor.testing.FakeAccount
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Instant

private class RecordingWork : SyncWork {
    val calls = mutableListOf<String>()

    override fun enqueue() {
        calls += "enqueue"
    }

    override fun cancel() {
        calls += "cancel"
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class SyncTriggersTest {
    private val account = FakeAccount()
    private val work = RecordingWork()
    private val triggers = SyncTriggers(account, work)

    @Test
    fun `session end enqueues sync only when signed in`() =
        runTest {
            triggers.request()
            assertEquals(emptyList(), work.calls)
            account.signedIn = GoogleAccount("a@example.com")
            triggers.request()
            assertEquals(listOf("enqueue"), work.calls)
        }

    @Test
    fun `app start and sign in enqueue and sign out cancels`() =
        runTest {
            val job = launch { triggers.follow() }
            advanceUntilIdle()
            assertEquals(listOf("cancel"), work.calls)
            account.signedIn = GoogleAccount("a@example.com")
            advanceUntilIdle()
            account.signOut()
            advanceUntilIdle()
            assertEquals(listOf("cancel", "enqueue", "cancel"), work.calls)
            job.cancel()
        }

    @Test
    fun `only failures that may pass are retried`() {
        val retried = SyncFailure.entries.filter { shouldRetry(SyncResult.Failed(it)) }
        assertEquals(listOf(SyncFailure.OFFLINE, SyncFailure.CLASH, SyncFailure.OTHER), retried)
        assertFalse(shouldRetry(SyncResult.Synced(Instant.fromEpochSeconds(0))))
        assertFalse(shouldRetry(SyncResult.Waiting))
        assertTrue(SyncFailure.entries.isNotEmpty())
    }
}
