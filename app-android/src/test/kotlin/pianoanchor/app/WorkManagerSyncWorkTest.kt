package pianoanchor.app

import androidx.work.Configuration
import androidx.work.NetworkType
import androidx.work.WorkInfo
import androidx.work.WorkManager
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import kotlin.test.assertEquals

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = android.app.Application::class)
class WorkManagerSyncWorkTest {
    /** The process-wide WorkManager, started once with a synchronous executor and emptied for each test. */
    private fun manager(): WorkManager {
        val context = RuntimeEnvironment.getApplication()
        try {
            WorkManager.initialize(context, Configuration.Builder().setExecutor { it.run() }.build())
        } catch (_: IllegalStateException) {
            // Started by an earlier test of this process.
        }
        return WorkManager.getInstance(context).also {
            it.cancelAllWork().result.get()
            it.pruneWork().result.get()
        }
    }

    private fun WorkManager.infos() = getWorkInfosForUniqueWork(SYNC_WORK_NAME).get()

    @Test
    fun `unique work keeps one pending sync`() {
        val manager = manager()
        val work = WorkManagerSyncWork(manager)
        work.enqueue()
        work.enqueue()
        work.enqueue()
        val infos = manager.infos()
        assertEquals(1, infos.size)
        assertEquals(WorkInfo.State.ENQUEUED, infos.single().state)
    }

    @Test
    fun `the work waits for a network`() {
        val manager = manager()
        WorkManagerSyncWork(manager).enqueue()
        assertEquals(
            NetworkType.CONNECTED,
            manager
                .infos()
                .single()
                .constraints.requiredNetworkType,
        )
    }

    @Test
    fun `cancel drops the pending sync`() {
        val manager = manager()
        val work = WorkManagerSyncWork(manager)
        work.enqueue()
        work.cancel()
        assertEquals(WorkInfo.State.CANCELLED, manager.infos().single().state)
    }
}
