package pianoanchor.app

import kotlinx.coroutines.flow.first
import pianoanchor.core.ports.AccountPort

/** The one queue of sync work: [enqueue] asks for a sync that runs when the network allows, [cancel] drops it. */
interface SyncWork {
    fun enqueue()

    fun cancel()
}

/**
 * When sync runs (`docs/protocols/drive-sync.md`): only while signed in. [follow] covers the app start and a sign-in
 * (queued as soon as an account is there) and a sign-out (queued work is cancelled); [request] covers the end of a
 * session. All of them go to the one [work] queue, which keeps a single pending sync.
 */
class SyncTriggers(
    private val account: AccountPort,
    private val work: SyncWork,
) {
    /** Follows the account while the caller lives: queues a sync for a signed-in account, cancels on sign-out. */
    suspend fun follow() {
        account.account.collect { if (it != null) work.enqueue() else work.cancel() }
    }

    /** A session ended: queues a sync, when signed in. */
    suspend fun request() {
        if (account.account.first() != null) work.enqueue()
    }
}
