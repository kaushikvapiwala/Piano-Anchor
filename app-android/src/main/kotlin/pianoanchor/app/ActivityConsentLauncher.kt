package pianoanchor.app

import android.app.PendingIntent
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

    fun attach(activity: ComponentActivity) {
        launcher =
            activity.registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
                pending?.complete(result.data)
                pending = null
            }
    }

    override suspend fun launch(consent: PendingIntent): Intent? {
        val active = launcher ?: return null
        val answer = CompletableDeferred<Intent?>()
        pending = answer
        active.launch(IntentSenderRequest.Builder(consent.intentSender).build())
        return answer.await()
    }
}
