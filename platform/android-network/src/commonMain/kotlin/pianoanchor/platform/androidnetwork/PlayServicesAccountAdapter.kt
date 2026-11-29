package pianoanchor.platform.androidnetwork

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import pianoanchor.core.model.GoogleAccount
import pianoanchor.core.model.SignInResult
import pianoanchor.core.model.SyncFailure
import pianoanchor.core.model.SyncUnavailableException
import pianoanchor.core.ports.AccountPort

/** What asking Google for the Drive grant came to (the seam's answer, [PlayServicesAuth]). */
internal sealed interface AuthResult {
    /** Granted: a bearer [token] and, for a sign-in, the account's [email]. */
    data class Granted(
        val token: String,
        val email: String?,
    ) : AuthResult

    /** The grant is gone or needs the learner (revoked, expired): only a sign-in with the consent screen helps. */
    data object NeedsConsent : AuthResult

    /** The learner backed out of the consent screen. */
    data object Cancelled : AuthResult

    /** Play services is missing or Google doesn't know this build's key. */
    data object Unavailable : AuthResult

    /** Anything else, such as no network; [message] is for the log. */
    data class Failed(
        val message: String,
    ) : AuthResult
}

/** Seam between [PlayServicesAccountAdapter] and Google Play services, so the adapter's rules run on the JVM. */
internal interface PlayServicesAuth {
    /** Whether sign-in can work here at all, decided without calling Play services (see [AccountPort.available]). */
    val usable: Boolean

    /** Asks for the grant with the consent screen and account chooser; never called before the learner taps sign in. */
    suspend fun signIn(): AuthResult

    /** A token for [email] without any screen: [AuthResult.NeedsConsent] when it needs one. */
    suspend fun token(email: String): AuthResult

    /** Takes the grant of [email] back from Google. */
    suspend fun revoke(email: String)
}

/** Where the signed-in account's email is kept between app starts, so a start needs no call to Play services. */
internal interface SignedInStore {
    fun load(): String?

    fun save(email: String?)
}

/**
 * [AccountPort] over Google Play services' authorization API ([auth]), asking for `drive.appdata` and `email`. The
 * signed-in email is kept locally in [store], so the app knows its state at start without calling Play services; it
 * only reaches Play services in [signIn], [accessToken] (once signed in) and [signOut]. Sign-out forgets the account
 * first and then tells Google to revoke the grant, which is best effort: offline, the grant stays at Google until the
 * learner removes it there. Create it on Android with `PlayServicesAccountAdapter(context, launcher, keyRegistered)`.
 * Contract: `AccountPortContractTest`; details in `docs/protocols/drive-sync.md`.
 */
public class PlayServicesAccountAdapter internal constructor(
    private val auth: PlayServicesAuth,
    private val store: SignedInStore,
) : AccountPort {
    private val current = MutableStateFlow(store.load()?.let(::GoogleAccount))

    override val account: Flow<GoogleAccount?> = current.asStateFlow()

    override val available: Boolean get() = auth.usable

    override suspend fun signIn(): SignInResult {
        if (!available) return SignInResult.Unavailable
        return when (val result = auth.signIn()) {
            is AuthResult.Granted -> granted(result)
            AuthResult.Cancelled -> SignInResult.Cancelled
            AuthResult.Unavailable -> SignInResult.Unavailable
            AuthResult.NeedsConsent -> SignInResult.Failed("Google asked for consent again")
            is AuthResult.Failed -> SignInResult.Failed(result.message)
        }
    }

    private fun granted(result: AuthResult.Granted): SignInResult {
        val email = result.email ?: return SignInResult.Failed("Google gave no email address")
        store.save(email)
        val account = GoogleAccount(email)
        current.value = account
        return SignInResult.Signed(account)
    }

    override suspend fun signOut() {
        val signedIn = current.value ?: return
        store.save(null)
        current.value = null
        try {
            auth.revoke(signedIn.email)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Best effort: the account is forgotten here whatever Google says.
        }
    }

    override suspend fun accessToken(): String {
        val signedIn = current.value ?: throw signedOut("not signed in")
        val result = auth.token(signedIn.email)
        if (result is AuthResult.Granted) return result.token
        throw unauthorised(result)
    }

    /** Why [result], which holds no token, means no sync: only a failed attempt (no network) is worth retrying. */
    private fun unauthorised(result: AuthResult): SyncUnavailableException =
        if (result is AuthResult.Failed) {
            SyncUnavailableException(SyncFailure.OFFLINE, result.message)
        } else {
            signedOut("the Drive grant is gone or Google can't authorise this phone")
        }

    private fun signedOut(message: String) = SyncUnavailableException(SyncFailure.SIGNED_OUT, message)
}
