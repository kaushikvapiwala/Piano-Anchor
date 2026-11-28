package pianoanchor.app

import android.app.Application
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.koin.android.ext.android.inject
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin
import pianoanchor.core.model.StorageUnavailableException
import pianoanchor.core.ports.ProfileRepositoryPort
import pianoanchor.platform.storage.DEFAULT_PROFILE_NAME

private const val TAG = "PianoAnchorApplication"

/** Starts dependency injection (Koin) for the whole app; the wiring is in [appModule]. */
class PianoAnchorApplication : Application() {
    private val profiles: ProfileRepositoryPort by inject()

    override fun onCreate() {
        super.onCreate()
        startKoin {
            androidContext(this@PianoAnchorApplication)
            modules(appModule)
        }
        ensureAProfile()
    }

    /**
     * A fresh install has no learner, and the stores write only to the active one: make one named "Me" active before
     * any screen reads. (An upgraded install got its "Me" from the schema migration.)
     */
    private fun ensureAProfile() =
        runBlocking(Dispatchers.IO) {
            try {
                if (profiles.profiles.first().isEmpty()) profiles.create(DEFAULT_PROFILE_NAME)
            } catch (e: StorageUnavailableException) {
                // The screens report the unreadable storage themselves.
                Log.w(TAG, "no learner profile: storage unavailable", e)
            }
        }
}
