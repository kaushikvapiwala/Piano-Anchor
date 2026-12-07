package pianoanchor.app

import android.app.PendingIntent
import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import kotlinx.coroutines.CompletableDeferred
import pianoanchor.core.model.ExcludeFromCoverage
import pianoanchor.platform.androidnetwork.ConsentLauncher

/**
 * Shows Google's consent screen from the foreground activity for the account adapter. The activity [attach]es itself
 * in `onCreate`; with no activity there (a background sync) the consent is declined, which is what a sync wants,
 * since only a tap on "Sign in with Google" may open a screen.
 */
@ExcludeFromCoverage("Android activity glue; checked on a device (owner check M8.3)")
class ActivityConsentLauncher : ConsentLauncher {
    private var launcher: ActivityResultLauncher<IntentSenderRequest>? = null
    private var pending: CompletableDeferred<Intent?>? = null
    private var host: AutoConnectHost? = null

    /** Tells [host] while the consent screen is open, so the piano is held meanwhile. */
    fun attach(
        activity: ComponentActivity,
        host: AutoConnectHost,
    ) {
        this.host = host
        launcher =
            activity.registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
                host?.endExternal() // first: before anything else can return
                pending?.complete(result.data)
                pending = null
            }
    }

    override suspend fun launch(consent: PendingIntent): Intent? {
        val active = launcher ?: return null
        val answer = CompletableDeferred<Intent?>()
        pending = answer
        host?.beginExternal()
        try {
            active.launch(IntentSenderRequest.Builder(consent.intentSender).build())
        } catch (e: ActivityNotFoundException) {
            host?.endExternal()
            throw e
        }
        return answer.await()
    }
}
