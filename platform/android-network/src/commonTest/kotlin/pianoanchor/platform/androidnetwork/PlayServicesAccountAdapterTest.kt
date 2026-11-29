package pianoanchor.platform.androidnetwork

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import pianoanchor.core.model.GoogleAccount
import pianoanchor.core.model.SignInResult
import pianoanchor.core.model.SyncFailure
import pianoanchor.core.model.SyncUnavailableException
import pianoanchor.core.ports.AccountPort
import pianoanchor.testing.AccountPortContractTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** A [PlayServicesAuth] that answers what the test says and records what it was asked. */
internal class FakeAuth(
    override var usable: Boolean = true,
    var signInResult: AuthResult = AuthResult.Cancelled,
    var tokenResult: AuthResult = AuthResult.Granted("token", null),
) : PlayServicesAuth {
    val calls = mutableListOf<String>()
    var revokeFailure: Exception? = null

    override suspend fun signIn(): AuthResult {
        calls += "signIn"
        return signInResult
    }

    override suspend fun token(email: String): AuthResult {
        calls += "token $email"
        return tokenResult
    }

    override suspend fun revoke(email: String) {
        calls += "revoke $email"
        revokeFailure?.let { throw it }
    }
}

internal class MemorySignedInStore(
    var email: String? = null,
) : SignedInStore {
    override fun load(): String? = email

    override fun save(email: String?) {
        this.email = email
    }
}

class PlayServicesAccountAdapterContractTest : AccountPortContractTest() {
    override fun createSigningIn(account: GoogleAccount): AccountPort =
        PlayServicesAccountAdapter(
            FakeAuth(signInResult = AuthResult.Granted("token", account.email)),
            MemorySignedInStore(),
        )

    override fun createCancelling(): AccountPort =
        PlayServicesAccountAdapter(FakeAuth(signInResult = AuthResult.Cancelled), MemorySignedInStore())
}

class PlayServicesAccountAdapterTest {
    private val auth = FakeAuth()
    private val store = MemorySignedInStore()
    private val ann = GoogleAccount("ann@example.com")

    private fun adapter() = PlayServicesAccountAdapter(auth, store)

    @Test
    fun `a start while signed out never calls Play services`() =
        runTest {
            val adapter = adapter()
            assertNull(adapter.account.first())
            assertTrue(adapter.available)
            assertTrue(auth.calls.isEmpty())
        }

    @Test
    fun `a start after sign-in knows the account without calling Play services`() =
        runTest {
            store.email = ann.email
            val adapter = adapter()
            assertEquals(ann, adapter.account.first())
            assertTrue(auth.calls.isEmpty())
        }

    @Test
    fun `available follows the seam and a missing one makes sign-in unavailable without calling Play services`() =
        runTest {
            auth.usable = false
            val adapter = adapter()
            assertFalse(adapter.available)
            assertEquals(SignInResult.Unavailable, adapter.signIn())
            assertTrue(auth.calls.isEmpty())
        }

    @Test
    fun `sign in keeps the email for the next start`() =
        runTest {
            auth.signInResult = AuthResult.Granted("t", ann.email)
            assertEquals(SignInResult.Signed(ann), adapter().signIn())
            assertEquals(ann.email, store.email)
            assertEquals(ann, adapter().account.first())
        }

    @Test
    fun `the other sign-in answers map to results and leave the account alone`() =
        runTest {
            val adapter = adapter()
            auth.signInResult = AuthResult.Granted("t", null)
            assertEquals(SignInResult.Failed("Google gave no email address"), adapter.signIn())
            auth.signInResult = AuthResult.Unavailable
            assertEquals(SignInResult.Unavailable, adapter.signIn())
            auth.signInResult = AuthResult.NeedsConsent
            assertIs<SignInResult.Failed>(adapter.signIn())
            auth.signInResult = AuthResult.Failed("network")
            assertEquals(SignInResult.Failed("network"), adapter.signIn())
            assertNull(adapter.account.first())
            assertNull(store.email)
        }

    @Test
    fun `access token comes from Play services for the signed-in account`() =
        runTest {
            store.email = ann.email
            auth.tokenResult = AuthResult.Granted("abc", null)
            assertEquals("abc", adapter().accessToken())
            assertEquals(listOf("token ann@example.com"), auth.calls)
        }

    @Test
    fun `access token failures map to sync failures`() =
        runTest {
            store.email = ann.email
            val adapter = adapter()

            suspend fun reason() = assertFailsWith<SyncUnavailableException> { adapter.accessToken() }.reason
            auth.tokenResult = AuthResult.NeedsConsent
            assertEquals(SyncFailure.SIGNED_OUT, reason())
            auth.tokenResult = AuthResult.Cancelled
            assertEquals(SyncFailure.SIGNED_OUT, reason())
            auth.tokenResult = AuthResult.Unavailable
            assertEquals(SyncFailure.SIGNED_OUT, reason())
            auth.tokenResult = AuthResult.Failed("no network")
            assertEquals(SyncFailure.OFFLINE, reason())
            // A revoked grant leaves the account in place, so Settings can offer "Sign in again".
            assertEquals(ann, adapter.account.first())
        }

    @Test
    fun `sign out forgets the account and revokes the grant`() =
        runTest {
            store.email = ann.email
            val adapter = adapter()
            adapter.signOut()
            assertNull(adapter.account.first())
            assertNull(store.email)
            assertEquals(listOf("revoke ann@example.com"), auth.calls)
        }

    @Test
    fun `sign out while signed out does nothing`() =
        runTest {
            adapter().signOut()
            assertTrue(auth.calls.isEmpty())
        }

    @Test
    fun `sign out forgets the account even when Google can't be reached`() =
        runTest {
            store.email = ann.email
            auth.revokeFailure = RuntimeException("offline")
            val adapter = adapter()
            adapter.signOut()
            assertNull(adapter.account.first())
            assertNull(store.email)
        }

    @Test
    fun `sign out does not swallow cancellation`() =
        runTest {
            store.email = ann.email
            auth.revokeFailure = CancellationException("cancelled")
            assertFailsWith<CancellationException> { adapter().signOut() }
        }
}
