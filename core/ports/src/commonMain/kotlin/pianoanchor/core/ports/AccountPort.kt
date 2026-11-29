package pianoanchor.core.ports

import kotlinx.coroutines.flow.Flow
import pianoanchor.core.model.GoogleAccount
import pianoanchor.core.model.SignInResult
import pianoanchor.core.model.SyncUnavailableException

/**
 * Driven port: the Google account sync runs under (Play services on Android). The port takes no Android types: the
 * adapter gets the activity for the consent screen from a launcher the composition root registers. Nothing here talks
 * to Google until [signIn] is called, so a learner who never signs in never reaches Play services.
 * Contract: `pianoanchor.testing.AccountPortContractTest`.
 */
public interface AccountPort {
    /** The signed-in account, emitted on collection and after every change; null while signed out. */
    public val account: Flow<GoogleAccount?>

    /** False when Play services is missing or this build's signing key isn't registered with Google. */
    public val available: Boolean

    /** Asks the learner to sign in and allow the app's hidden Drive folder. A cancel leaves the account as it was. */
    public suspend fun signIn(): SignInResult

    /** Signs out and revokes the token; the data on the phone and the copy in Drive stay. */
    public suspend fun signOut()

    /**
     * A bearer token for Drive. Throws [SyncUnavailableException] (reason `SIGNED_OUT`) when there is no account or
     * Google revoked it.
     */
    public suspend fun accessToken(): String
}
