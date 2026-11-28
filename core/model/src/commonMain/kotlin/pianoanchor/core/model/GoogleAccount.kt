package pianoanchor.core.model

/** The Google account sync is signed in with; [email] is all the app keeps of it. */
public data class GoogleAccount(
    val email: String,
)

/** How a sign-in ended (`AccountPort.signIn`). */
public sealed interface SignInResult {
    /** Signed in as [account]. */
    public data class Signed(
        val account: GoogleAccount,
    ) : SignInResult

    /** The learner backed out; nothing changed. */
    public data object Cancelled : SignInResult

    /** This phone or build can't sign in (no Play services, or a key Google doesn't know). */
    public data object Unavailable : SignInResult

    /** Sign-in broke for another reason; [message] is for the log, not for the learner. */
    public data class Failed(
        val message: String,
    ) : SignInResult
}
