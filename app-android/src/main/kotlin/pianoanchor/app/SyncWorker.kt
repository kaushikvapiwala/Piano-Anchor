package pianoanchor.app

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import pianoanchor.core.model.ExcludeFromCoverage
import pianoanchor.core.model.StorageUnavailableException
import pianoanchor.core.model.SyncFailure
import pianoanchor.engine.Tunables
import pianoanchor.engine.sync.SyncResult
import pianoanchor.engine.sync.SyncUseCase
import java.util.concurrent.TimeUnit

/** The name of the unique work: one pending sync at any time. */
internal const val SYNC_WORK_NAME = "piano-anchor-sync"

/**
 * [SyncWork] over WorkManager: one unique work with [ExistingWorkPolicy.KEEP], so triggers while one is pending add
 * nothing, a `CONNECTED` network constraint (mobile data or Wi-Fi), so a sync that couldn't run offline runs when the
 * network returns, and exponential backoff from [Tunables.SYNC_BACKOFF_MINUTES].
 */
internal class WorkManagerSyncWork(
    private val workManager: WorkManager,
) : SyncWork {
    constructor(context: Context) : this(WorkManager.getInstance(context))

    override fun enqueue() {
        val request =
            OneTimeWorkRequestBuilder<SyncWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, Tunables.SYNC_BACKOFF_MINUTES, TimeUnit.MINUTES)
                .build()
        workManager.enqueueUniqueWork(SYNC_WORK_NAME, ExistingWorkPolicy.KEEP, request)
    }

    override fun cancel() {
        workManager.cancelUniqueWork(SYNC_WORK_NAME)
    }
}

/**
 * Runs one [SyncUseCase.sync]. A sync that couldn't finish for a reason that may pass (no network, a clash, a server
 * error) is retried with backoff; one that needs the learner (signed out, full Drive, newer format) or that waits for
 * the "same learner?" answer ends here, since Settings shows the reason and the next trigger tries again.
 */
@ExcludeFromCoverage("WorkManager instantiates it; the decision is checked in SyncWorkerRulesTest, the run on a device")
class SyncWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params),
    KoinComponent {
    private val sync: SyncUseCase by inject()

    override suspend fun doWork(): Result =
        try {
            if (shouldRetry(sync.sync())) Result.retry() else Result.success()
        } catch (_: StorageUnavailableException) {
            Result.retry()
        }
}

/** Whether [result] is worth another try later. */
internal fun shouldRetry(result: SyncResult): Boolean =
    result is SyncResult.Failed &&
        result.reason in setOf(SyncFailure.OFFLINE, SyncFailure.CLASH, SyncFailure.OTHER)
