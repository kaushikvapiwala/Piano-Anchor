package pianoanchor.testing

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import pianoanchor.core.model.GoogleAccount
import pianoanchor.core.model.SignInResult
import pianoanchor.core.model.SyncFailure
import pianoanchor.core.model.SyncUnavailableException
import pianoanchor.core.ports.AccountPort
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertNull

/** Behaviour every [AccountPort] adapter must satisfy. Subclass it once per adapter. */
abstract class AccountPortContractTest {
    /** A signed-out port whose learner signs in as [account] when asked. */
    protected abstract fun createSigningIn(account: GoogleAccount): AccountPort

    /** A signed-out port whose learner backs out of the sign-in. */
    protected abstract fun createCancelling(): AccountPort

    private val someone = GoogleAccount("learner@example.com")

    @Test
    fun signedOutEmitsNull() =
        runTest {
            assertNull(createSigningIn(someone).account.first())
        }

    @Test
    fun signInEmitsTheAccount() =
        runTest {
            val port = createSigningIn(someone)
            assertEquals(SignInResult.Signed(someone), port.signIn())
            assertEquals(someone, port.account.first())
            assertNotEquals("", port.accessToken())
        }

    @Test
    fun signOutEmitsNullAndAccessTokenThrows() =
        runTest {
            val port = createSigningIn(someone)
            port.signIn()
            port.signOut()
            assertNull(port.account.first())
            val failure = assertFailsWith<SyncUnavailableException> { port.accessToken() }
            assertEquals(SyncFailure.SIGNED_OUT, failure.reason)
        }

    @Test
    fun cancelLeavesSignedOut() =
        runTest {
            val port = createCancelling()
            assertEquals(SignInResult.Cancelled, port.signIn())
            assertNull(port.account.first())
            assertFailsWith<SyncUnavailableException> { port.accessToken() }
        }

    @Test
    fun accessTokenWhileSignedOutThrows() =
        runTest {
            assertFailsWith<SyncUnavailableException> { createSigningIn(someone).accessToken() }
        }
}
