package pianoanchor.core.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class GoogleAccountTest {
    @Test
    fun `accounts with the same email are equal`() {
        assertEquals(GoogleAccount("a@example.com"), GoogleAccount("a@example.com"))
        assertNotEquals(GoogleAccount("a@example.com"), GoogleAccount("b@example.com"))
    }

    @Test
    fun `sign-in results compare by content`() {
        val account = GoogleAccount("a@example.com")
        assertEquals(SignInResult.Signed(account), SignInResult.Signed(account))
        assertEquals(SignInResult.Failed("boom"), SignInResult.Failed("boom"))
        assertNotEquals<SignInResult>(SignInResult.Cancelled, SignInResult.Unavailable)
    }
}
