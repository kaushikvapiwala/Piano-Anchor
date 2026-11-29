package pianoanchor.testing

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import pianoanchor.core.model.GoogleAccount
import pianoanchor.core.model.SignInResult
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

class FakeAccountTest {
    @Test
    fun `counts the calls and keeps the account only after a successful sign-in`() =
        runTest {
            val account = FakeAccount(available = false)
            assertFalse(account.available)
            account.nextSignIn = SignInResult.Failed("boom")
            assertEquals(SignInResult.Failed("boom"), account.signIn())
            assertNull(account.account.first())
            account.signedIn = GoogleAccount("a@example.com")
            assertEquals("token", account.accessToken())
            account.signOut()
            assertEquals(1, account.signInCalls)
            assertEquals(1, account.signOutCalls)
            assertNull(account.signedIn)
        }
}
