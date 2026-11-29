package pianoanchor.platform.androidnetwork

import android.accounts.Account
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.auth.api.identity.RevokeAccessRequest
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.api.Scope
import com.google.android.gms.tasks.Task
import kotlinx.coroutines.suspendCancellableCoroutine
import pianoanchor.core.model.ExcludeFromCoverage
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

private const val GLUE = "thin Google Play services glue; checked on a device (owner check M8.3)"

private const val GMS_PACKAGE = "com.google.android.gms"
private const val GOOGLE_ACCOUNT_TYPE = "com.google"
private const val DRIVE_APPDATA_SCOPE = "https://www.googleapis.com/auth/drive.appdata"
private const val EMAIL_SCOPE = "email"
private const val PREFERENCES = "piano_anchor_sync_account"
private const val KEY_EMAIL = "email"

/**
 * Shows the consent screen of [PlayServicesAuth.signIn]: starts [consent] from the foreground activity and answers its
 * result [Intent] (null when the learner cancelled or no activity is there to show it). The composition root
 * implements it with an activity result launcher; the adapter module needs no activity of its own.
 */
public fun interface ConsentLauncher {
    public suspend fun launch(consent: PendingIntent): Intent?
}

/**
 * Creates the account adapter over Play services. [launcher] shows the consent screen, [signInKeyRegistered] says
 * whether this build is signed with a key registered with Google (release, or the fixed debug key); without it
 * [PlayServicesAccountAdapter.available] is false. The email of the signed-in account is kept in private preferences.
 */
@ExcludeFromCoverage(GLUE)
public fun PlayServicesAccountAdapter(
    context: Context,
    launcher: ConsentLauncher,
    signInKeyRegistered: Boolean,
): PlayServicesAccountAdapter {
    val app = context.applicationContext
    return PlayServicesAccountAdapter(
        PlayServicesAuthClient(app, launcher, signInKeyRegistered),
        PreferencesSignedInStore(app.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)),
    )
}

/** [SignedInStore] in private shared preferences. */
@ExcludeFromCoverage(GLUE)
internal class PreferencesSignedInStore(
    private val preferences: SharedPreferences,
) : SignedInStore {
    override fun load(): String? = preferences.getString(KEY_EMAIL, null)

    override fun save(email: String?) {
        preferences.edit().apply { if (email == null) remove(KEY_EMAIL) else putString(KEY_EMAIL, email) }.apply()
    }
}

/**
 * [PlayServicesAuth] over `Identity.getAuthorizationClient`. [usable] looks for the Play services package and the
 * registered key without calling it (the package needs the `queries` entry of the app manifest).
 */
@ExcludeFromCoverage(GLUE)
internal class PlayServicesAuthClient(
    private val context: Context,
    private val launcher: ConsentLauncher,
    private val signInKeyRegistered: Boolean,
) : PlayServicesAuth {
    override val usable: Boolean
        get() = signInKeyRegistered && playServicesInstalled()

    private val client get() = Identity.getAuthorizationClient(context)

    private fun playServicesInstalled(): Boolean =
        try {
            context.packageManager.getPackageInfo(GMS_PACKAGE, 0)
            true
        } catch (_: PackageManager.NameNotFoundException) {
            false
        }

    private fun request(email: String?): AuthorizationRequest =
        AuthorizationRequest
            .builder()
            .setRequestedScopes(listOf(Scope(DRIVE_APPDATA_SCOPE), Scope(EMAIL_SCOPE)))
            .apply { if (email != null) setAccount(Account(email, GOOGLE_ACCOUNT_TYPE)) }
            .build()

    override suspend fun signIn(): AuthResult =
        attempt {
            val result = client.authorize(request(null)).await()
            if (result.hasResolution()) {
                val data = launcher.launch(checkNotNull(result.pendingIntent))
                if (data == null) AuthResult.Cancelled else granted(client.getAuthorizationResultFromIntent(data))
            } else {
                granted(result)
            }
        }

    override suspend fun token(email: String): AuthResult =
        attempt {
            val result = client.authorize(request(email)).await()
            if (result.hasResolution()) AuthResult.NeedsConsent else granted(result)
        }

    override suspend fun revoke(email: String) {
        val request =
            RevokeAccessRequest
                .builder()
                .setScopes(listOf(Scope(DRIVE_APPDATA_SCOPE), Scope(EMAIL_SCOPE)))
                .setAccount(Account(email, GOOGLE_ACCOUNT_TYPE))
                .build()
        client.revokeAccess(request).await()
    }

    // The authorization API's only way to the account's email is the deprecated GoogleSignInAccount it carries.
    @Suppress("DEPRECATION")
    private fun granted(result: AuthorizationResult): AuthResult {
        val token = result.accessToken ?: return AuthResult.Failed("Google gave no access token")
        return AuthResult.Granted(token, result.toGoogleSignInAccount()?.email)
    }

    /** Runs [block], mapping Play services' failures: a cancel, an unknown key (developer error) or anything else. */
    @Suppress("TooGenericExceptionCaught")
    private suspend fun attempt(block: suspend () -> AuthResult): AuthResult =
        try {
            block()
        } catch (e: ApiException) {
            when (e.statusCode) {
                CommonStatusCodes.CANCELED, CommonStatusCodes.INTERRUPTED -> {
                    AuthResult.Cancelled
                }

                CommonStatusCodes.DEVELOPER_ERROR, CommonStatusCodes.API_NOT_CONNECTED -> {
                    AuthResult.Unavailable
                }

                else -> {
                    AuthResult.Failed(
                        "Play services failed: ${CommonStatusCodes.getStatusCodeString(e.statusCode)}",
                    )
                }
            }
        }
}

/** Waits for this Play services [Task]; cancelling the coroutine abandons it. */
@ExcludeFromCoverage(GLUE)
private suspend fun <T> Task<T>.await(): T =
    suspendCancellableCoroutine { continuation ->
        addOnSuccessListener { continuation.resume(it) }
        addOnFailureListener { continuation.resumeWithException(it) }
        addOnCanceledListener { continuation.cancel() }
    }
