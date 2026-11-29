package pianoanchor.testing

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import pianoanchor.core.model.GoogleAccount
import pianoanchor.core.model.SignInResult
import pianoanchor.core.model.SyncFailure
import pianoanchor.core.model.SyncUnavailableException
import pianoanchor.core.ports.AccountPort

/**
 * In-memory [AccountPort], signed out at first. Tests steer it: [nextSignIn] is what the next [signIn] answers,
 * [available] is what the port reports, [signedIn] starts a test already signed in and [signOutCalls] counts sign-outs.
 */
class FakeAccount(
    override var available: Boolean = true,
) : AccountPort {
    private val current = MutableStateFlow<GoogleAccount?>(null)

    /** What the next [signIn] answers; a [SignInResult.Signed] also signs the fake in. */
    var nextSignIn: SignInResult = SignInResult.Signed(GoogleAccount("learner@example.com"))

    /** How many times [signOut] was called. */
    var signOutCalls: Int = 0
        private set

    /** How many times [signIn] was called. */
    var signInCalls: Int = 0
        private set

    /** The account now signed in, or null; set it to start a test signed in. */
    var signedIn: GoogleAccount?
        get() = current.value
        set(value) {
            current.value = value
        }

    override val account: Flow<GoogleAccount?> get() = current

    override suspend fun signIn(): SignInResult {
        signInCalls++
        val result = nextSignIn
        if (result is SignInResult.Signed) current.value = result.account
        return result
    }

    override suspend fun signOut() {
        signOutCalls++
        current.value = null
    }

    override suspend fun accessToken(): String =
        if (current.value == null) {
            throw SyncUnavailableException(SyncFailure.SIGNED_OUT, "signed out")
        } else {
            "token"
        }
}
