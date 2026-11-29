package pianoanchor.feature.settings

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import pianoanchor.core.model.GoogleAccount
import pianoanchor.core.model.SignInResult
import pianoanchor.core.model.StorageUnavailableException
import pianoanchor.core.model.SyncFailure
import pianoanchor.engine.sync.SnapshotCodec
import pianoanchor.testing.FakeAccount
import pianoanchor.testing.FakeProfileRepository
import pianoanchor.testing.FakeSettingsRepository
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The Sync group of the settings: sign in, the "same learner?" dialog, pause line, sign out, delete in Drive. */
@OptIn(ExperimentalCoroutinesApi::class)
class SettingsSyncTest {
    private val dispatcher = StandardTestDispatcher()
    private val settings = FakeSettingsRepository()
    private val ann = learner("local-ann", "Ann")
    private val driveAnn = learner("drive-ann", "ann")
    private val driveBen = learner("drive-ben", "Ben")

    @BeforeTest
    fun setUp() = Dispatchers.setMain(dispatcher)

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.open(kit: SyncKit) = kit.viewModel(FakeProfileRepository()).also { runCurrent() }

    private fun kit(
        account: FakeAccount = FakeAccount(),
        vararg local: pianoanchor.core.model.LearnerProfile,
    ) = SyncKit(settings, account, local.toList())

    @Test
    fun `sync row disabled when unavailable`() =
        runTest(dispatcher) {
            val vm = open(kit(FakeAccount(available = false)))
            assertFalse(vm.state.value.sync.available)
            assertNull(vm.state.value.sync.account)
        }

    @Test
    fun `a signed out start shows the sign in row and never signs in`() =
        runTest(dispatcher) {
            val account = FakeAccount()
            val vm = open(kit(account))
            assertTrue(vm.state.value.sync.available)
            assertEquals(0, account.signInCalls)
        }

    @Test
    fun `sign in without learners to ask about syncs at once`() =
        runTest(dispatcher) {
            val kit = kit(FakeAccount(), ann)
            val vm = open(kit)
            vm.signIn()
            runCurrent()
            assertEquals(GoogleAccount("learner@example.com"), vm.state.value.sync.account)
            assertNull(vm.state.value.sync.matching)
            assertNotNull(kit.remote.stored)
            assertTrue(settings.settings.first().firstSyncDone)
        }

    @Test
    fun `sign in with learners not in Drive shows the match dialog`() =
        runTest(dispatcher) {
            val kit = kit(FakeAccount(), ann, learner("local-zed", "Zed"))
            kit.driveHolds(driveAnn, driveBen)
            val vm = open(kit)
            vm.signIn()
            runCurrent()
            val dialog = assertNotNull(vm.state.value.sync.matching)
            assertEquals(listOf("drive-ann", "drive-ben"), dialog.remote.map { it.id })
            assertEquals(listOf("local-ann", "local-zed"), dialog.rows.map { it.local.id })
            assertEquals(listOf("drive-ann", null), dialog.rows.map { it.remote?.id })
            assertEquals(0, kit.store.replaceCount)
        }

    @Test
    fun `choosing a Drive learner takes it from the row that had it`() =
        runTest(dispatcher) {
            val kit = kit(FakeAccount(), ann, learner("local-zed", "Zed"))
            kit.driveHolds(driveAnn, driveBen)
            val vm = open(kit)
            vm.signIn()
            runCurrent()
            vm.chooseMatch("local-zed", "drive-ann")
            assertEquals(
                listOf(null, "drive-ann"),
                vm.state.value.sync.matching
                    ?.rows
                    ?.map { it.remote?.id },
            )
            vm.chooseMatch("local-zed", null)
            vm.chooseMatch("local-ann", "drive-ben")
            vm.chooseMatch("local-ann", "nobody")
            assertEquals(
                listOf("drive-ben", null),
                vm.state.value.sync.matching
                    ?.rows
                    ?.map { it.remote?.id },
            )
        }

    @Test
    fun `continue re-keys the matched learner and syncs`() =
        runTest(dispatcher) {
            val kit = kit(FakeAccount(), ann)
            kit.driveHolds(driveAnn)
            val vm = open(kit)
            vm.signIn()
            runCurrent()
            vm.confirmMatches()
            runCurrent()
            assertNull(vm.state.value.sync.matching)
            assertEquals(
                listOf("drive-ann"),
                kit.store
                    .export()
                    .profiles
                    .map { it.profile.id },
            )
            assertTrue(settings.settings.first().firstSyncDone)
            assertEquals(
                listOf("drive-ann"),
                SnapshotCodec.decode(assertNotNull(kit.remote.stored)).profiles.map { it.profile.id },
            )
        }

    @Test
    fun `cancel in the dialog signs out`() =
        runTest(dispatcher) {
            val account = FakeAccount()
            val kit = kit(account, ann)
            kit.driveHolds(driveBen)
            val vm = open(kit)
            vm.signIn()
            runCurrent()
            vm.cancelMatches()
            runCurrent()
            assertNull(vm.state.value.sync.matching)
            assertNull(vm.state.value.sync.account)
            assertEquals(1, account.signOutCalls)
            assertEquals(0, kit.store.replaceCount)
            assertEquals(
                listOf("local-ann"),
                kit.store
                    .export()
                    .profiles
                    .map { it.profile.id },
            )
        }

    @Test
    fun `opening the screen signed in asks the unanswered question again`() =
        runTest(dispatcher) {
            val account = FakeAccount().apply { signedIn = GoogleAccount("a@example.com") }
            val kit = kit(account, ann)
            kit.driveHolds(driveBen)
            val vm = open(kit)
            assertNotNull(vm.state.value.sync.matching)
            assertEquals(0, kit.remote.writeCalls)
        }

    @Test
    fun `opening the screen signed in after the first sync does not sync`() =
        runTest(dispatcher) {
            settings.update { it.copy(firstSyncDone = true) }
            val account = FakeAccount().apply { signedIn = GoogleAccount("a@example.com") }
            val kit = kit(account, ann)
            val vm = open(kit)
            assertNull(vm.state.value.sync.matching)
            assertEquals(0, kit.remote.writeCalls)
        }

    @Test
    fun `an unreadable Drive during sign in stays silent`() =
        runTest(dispatcher) {
            val kit = kit(FakeAccount(), ann)
            kit.remote.failWith = SyncFailure.OFFLINE
            val vm = open(kit)
            vm.signIn()
            runCurrent()
            assertNull(vm.state.value.sync.matching)
            assertFalse(vm.state.value.storageFailed)
            assertNull(vm.state.value.sync.paused)
        }

    @Test
    fun `a storage failure while planning raises the error card`() =
        runTest(dispatcher) {
            val kit = kit(FakeAccount(), ann)
            kit.driveHolds(driveBen)
            val vm = open(kit)
            kit.store.failing = true
            vm.signIn()
            runCurrent()
            assertTrue(vm.state.value.storageFailed)
        }

    @Test
    fun `a storage failure while syncing after the dialog raises the error card`() =
        runTest(dispatcher) {
            val kit = kit(FakeAccount(), ann)
            kit.driveHolds(driveAnn)
            val vm = open(kit)
            vm.signIn()
            runCurrent()
            kit.store.failing = true
            vm.confirmMatches()
            runCurrent()
            assertTrue(vm.state.value.storageFailed)
        }

    @Test
    fun `cancelling the sign in leaves the row as it was`() =
        runTest(dispatcher) {
            val account = FakeAccount().apply { nextSignIn = SignInResult.Cancelled }
            val vm = open(kit(account))
            vm.signIn()
            runCurrent()
            assertEquals(SyncState(), vm.state.value.sync)
        }

    @Test
    fun `a failed sign in says so and a retry clears it`() =
        runTest(dispatcher) {
            val account = FakeAccount().apply { nextSignIn = SignInResult.Failed("boom") }
            val vm = open(kit(account))
            vm.signIn()
            runCurrent()
            assertTrue(vm.state.value.sync.signInFailed)
            account.nextSignIn = SignInResult.Signed(GoogleAccount("a@example.com"))
            vm.signIn()
            runCurrent()
            assertFalse(vm.state.value.sync.signInFailed)
        }

    @Test
    fun `a sign in that turns out unavailable disables the row`() =
        runTest(dispatcher) {
            val account = FakeAccount().apply { nextSignIn = SignInResult.Unavailable }
            val vm = open(kit(account))
            vm.signIn()
            runCurrent()
            assertFalse(vm.state.value.sync.available)
        }

    @Test
    fun `paused reason shown`() =
        runTest(dispatcher) {
            val account = FakeAccount().apply { signedIn = GoogleAccount("a@example.com") }
            val kit = kit(account, ann)
            settings.update { it.copy(firstSyncDone = true) }
            val vm = open(kit)
            for (
            (failure, pause) in
            listOf(
                SyncFailure.SIGNED_OUT to SyncPause.SIGN_IN_AGAIN,
                SyncFailure.REMOTE_FULL to SyncPause.DRIVE_FULL,
                SyncFailure.NEWER_FORMAT to SyncPause.UPDATE_APP,
            )
            ) {
                kit.remote.failWith = failure
                kit.useCase.sync()
                runCurrent()
                assertEquals(pause, vm.state.value.sync.paused, failure.name)
            }
            kit.remote.failWith = SyncFailure.OFFLINE
            kit.useCase.sync()
            runCurrent()
            assertNull(vm.state.value.sync.paused)
        }

    @Test
    fun `sign out confirm keeps data`() =
        runTest(dispatcher) {
            val account = FakeAccount().apply { signedIn = GoogleAccount("a@example.com") }
            settings.update { it.copy(firstSyncDone = true) }
            val kit = kit(account, ann)
            kit.driveHolds(driveAnn)
            val vm = open(kit)
            vm.requestSignOut()
            assertTrue(vm.state.value.sync.confirmingSignOut)
            vm.cancelSignOut()
            assertFalse(vm.state.value.sync.confirmingSignOut)
            vm.confirmSignOut()
            runCurrent()
            assertEquals(0, account.signOutCalls)
            vm.requestSignOut()
            vm.confirmSignOut()
            runCurrent()
            assertEquals(1, account.signOutCalls)
            assertNull(vm.state.value.sync.account)
            assertFalse(vm.state.value.sync.confirmingSignOut)
            assertEquals(
                listOf("local-ann"),
                kit.store
                    .export()
                    .profiles
                    .map { it.profile.id },
            )
            assertNotNull(kit.remote.stored)
        }

    @Test
    fun `delete in Drive confirm then signed out`() =
        runTest(dispatcher) {
            val account = FakeAccount().apply { signedIn = GoogleAccount("a@example.com") }
            settings.update { it.copy(firstSyncDone = true) }
            val kit = kit(account, ann)
            kit.driveHolds(driveAnn)
            val vm = open(kit)
            vm.confirmDeleteRemote()
            runCurrent()
            assertNotNull(kit.remote.stored)
            vm.requestDeleteRemote()
            assertTrue(vm.state.value.sync.confirmingDeleteRemote)
            vm.cancelDeleteRemote()
            assertFalse(vm.state.value.sync.confirmingDeleteRemote)
            vm.requestDeleteRemote()
            vm.confirmDeleteRemote()
            runCurrent()
            assertNull(kit.remote.stored)
            assertNull(vm.state.value.sync.account)
            assertFalse(vm.state.value.sync.confirmingDeleteRemote)
            assertEquals(
                listOf("local-ann"),
                kit.store
                    .export()
                    .profiles
                    .map { it.profile.id },
            )
        }

    @Test
    fun `delete offline shows connect message`() =
        runTest(dispatcher) {
            val account = FakeAccount().apply { signedIn = GoogleAccount("a@example.com") }
            settings.update { it.copy(firstSyncDone = true) }
            val kit = kit(account, ann)
            val vm = open(kit)
            kit.remote.failWith = SyncFailure.OFFLINE
            vm.requestDeleteRemote()
            vm.confirmDeleteRemote()
            runCurrent()
            assertTrue(vm.state.value.sync.deleteOffline)
            assertFalse(vm.state.value.sync.confirmingDeleteRemote)
            assertEquals(GoogleAccount("a@example.com"), vm.state.value.sync.account)
            assertEquals(0, account.signOutCalls)
            vm.requestDeleteRemote()
            assertFalse(vm.state.value.sync.deleteOffline)
        }

    @Test
    fun `matching and confirms do nothing while closed`() =
        runTest(dispatcher) {
            val kit = kit(FakeAccount(), ann)
            val vm = open(kit)
            vm.chooseMatch("local-ann", null)
            vm.confirmMatches()
            vm.confirmSignOut()
            runCurrent()
            assertEquals(SyncState(), vm.state.value.sync)
            assertEquals(0, kit.store.replaceCount)
            assertFalse(StorageUnavailableException("x").message.isNullOrEmpty())
        }
}
