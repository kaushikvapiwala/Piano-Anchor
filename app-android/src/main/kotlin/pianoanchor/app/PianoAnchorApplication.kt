package pianoanchor.app

import android.app.Application
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin

/**
 * Starts dependency injection (Koin) for the whole app; the wiring is in [appModule]. A fresh install has no learner
 * profile until the onboarding's name step creates one, and nothing reads or writes learner data before it.
 */
class PianoAnchorApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        val koin =
            startKoin {
                androidContext(this@PianoAnchorApplication)
                modules(appModule)
            }.koin
        // The app start trigger: a sync is queued while signed in and cancelled on sign-out (SyncTriggers). Signed out,
        // nothing here reaches Play services.
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch { koin.get<SyncTriggers>().follow() }
    }
}
