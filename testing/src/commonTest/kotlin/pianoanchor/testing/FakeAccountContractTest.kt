package pianoanchor.testing

import pianoanchor.core.model.GoogleAccount
import pianoanchor.core.model.SignInResult
import pianoanchor.core.ports.AccountPort

class FakeAccountContractTest : AccountPortContractTest() {
    override fun createSigningIn(account: GoogleAccount): AccountPort =
        FakeAccount().apply { nextSignIn = SignInResult.Signed(account) }

    override fun createCancelling(): AccountPort = FakeAccount().apply { nextSignIn = SignInResult.Cancelled }
}
