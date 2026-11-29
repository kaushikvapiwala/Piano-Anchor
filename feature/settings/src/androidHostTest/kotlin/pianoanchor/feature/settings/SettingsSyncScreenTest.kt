package pianoanchor.feature.settings

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.filterToOne
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runComposeUiTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import pianoanchor.core.model.GoogleAccount
import pianoanchor.core.model.LearnerProfile
import pianoanchor.engine.sync.MatchProposal
import pianoanchor.ui.shell.PianoAnchorTheme
import kotlin.test.assertEquals
import kotlin.time.Instant

/** The Sync group of the settings: its rows, the pause line, the confirms and the match dialog, on Robolectric. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w915dp-h412dp-land-xxhdpi")
class SettingsSyncScreenTest {
    private val calls = mutableListOf<String>()
    private val actions =
        SettingsActions(
            onSignIn = { calls += "sign in" },
            onSignOut = { calls += "sign out" },
            onConfirmSignOut = { calls += "confirm sign out" },
            onCancelSignOut = { calls += "cancel sign out" },
            onDeleteRemote = { calls += "delete remote" },
            onConfirmDeleteRemote = { calls += "confirm delete remote" },
            onCancelDeleteRemote = { calls += "cancel delete remote" },
            onChooseMatch = { local, remote -> calls += "choose $local $remote" },
            onConfirmMatches = { calls += "continue" },
            onCancelMatches = { calls += "cancel matches" },
        )
    private val signedIn = SyncState(account = GoogleAccount("ann@example.com"))

    private fun learner(
        id: String,
        name: String,
    ) = LearnerProfile(id, name, Instant.fromEpochMilliseconds(0))

    private fun show(
        state: SettingsState,
        test: androidx.compose.ui.test.ComposeUiTest.() -> Unit,
    ) = runComposeUiTest {
        setContent { PianoAnchorTheme { SettingsScreen(state, actions) } }
        test()
    }

    @Test
    fun signedOutOffersSignInWithWhatItKeeps() =
        show(SettingsState()) {
            onNodeWithText("Sign in with Google").performScrollTo().performClick()
            onNodeWithText(
                "Keeps every learner's progress in a hidden folder of your Google Drive. Only this app can see it.",
            ).assertIsDisplayed()
            assertEquals(listOf("sign in"), calls)
        }

    @Test
    fun unavailableDisablesTheRowAndSaysWhy() =
        show(SettingsState(sync = SyncState(available = false))) {
            onNodeWithText("Sign in with Google").performScrollTo().assertIsNotEnabled()
            onNodeWithText("Sign-in isn't available on this phone or in this build").assertIsDisplayed()
        }

    @Test
    fun aFailedSignInIsSaid() =
        show(SettingsState(sync = SyncState(signInFailed = true))) {
            onNodeWithText("Sign-in didn't work. Try again.").performScrollTo().assertIsDisplayed()
        }

    @Test
    fun signedInShowsTheAccountAndTheTwoRows() =
        show(SettingsState(sync = signedIn)) {
            onNodeWithText("Signed in as ann@example.com").performScrollTo().assertIsDisplayed()
            onNodeWithText("Sign out").performScrollTo().performClick()
            onNodeWithText("Delete my data in Drive").performScrollTo().performClick()
            assertEquals(listOf("sign out", "delete remote"), calls)
        }

    @Test
    fun pausedReasonsShowAsOneLine() =
        SyncPause.entries.forEach { pause ->
            val reason =
                when (pause) {
                    SyncPause.SIGN_IN_AGAIN -> "Sign in again"
                    SyncPause.DRIVE_FULL -> "Your Google Drive is full"
                    SyncPause.UPDATE_APP -> "Update the app to sync"
                }
            show(SettingsState(sync = signedIn.copy(paused = pause))) {
                onNodeWithText("Sync paused: $reason").performScrollTo().assertIsDisplayed()
            }
        }

    @Test
    fun signInAgainButtonAppearsOnlyForARevokedGrant() =
        show(SettingsState(sync = signedIn.copy(paused = SyncPause.SIGN_IN_AGAIN))) {
            onNodeWithText("Sign in again").performScrollTo().performClick()
            assertEquals(listOf("sign in"), calls)
        }

    @Test
    fun deleteOfflineSaysToConnect() =
        show(SettingsState(sync = signedIn.copy(deleteOffline = true))) {
            onNodeWithText("Connect to the internet to delete").performScrollTo().assertIsDisplayed()
        }

    @Test
    fun signOutConfirmKeepsDataAndReportsItsButtons() =
        show(SettingsState(sync = signedIn.copy(confirmingSignOut = true))) {
            onNodeWithText("Sign out? Progress stays on this phone and in Drive.").assertIsDisplayed()
            onNodeWithText("Cancel").performClick()
            onAllNodesWithText("Sign out").filterToOne(hasClickAction() and hasAnyAncestor(isDialog())).performClick()
            assertEquals(listOf("cancel sign out", "confirm sign out"), calls)
        }

    @Test
    fun deleteConfirmNamesWhatHappens() =
        show(SettingsState(sync = signedIn.copy(confirmingDeleteRemote = true))) {
            onNodeWithText(
                "Delete every learner's progress from Google Drive? It stays on this phone. " +
                    "Other phones signed in with this account will upload theirs again at their next sync.",
            ).assertIsDisplayed()
            onNodeWithText("Cancel").performClick()
            onNodeWithText("Delete").performClick()
            assertEquals(listOf("cancel delete remote", "confirm delete remote"), calls)
        }

    @Test
    fun learnerDeleteConfirmMentionsDriveWhenSignedIn() =
        show(
            SettingsState(
                learner = learner("ann", "Ann"),
                learners = 2,
                confirmingDelete = true,
                sync = signedIn,
            ),
        ) {
            onNodeWithText(
                "Delete Ann? Their progress on this phone and in Google Drive is removed.",
            ).assertIsDisplayed()
        }

    @Test
    fun matchDialogListsEachLocalLearnerWithTheDriveChoices() =
        runComposeUiTest {
            val dialog =
                MatchDialog(
                    remote = listOf(learner("d1", "Ann"), learner("d2", "Ben")),
                    rows =
                        listOf(
                            MatchProposal(learner("l1", "Annie"), learner("d1", "Ann")),
                            MatchProposal(learner("l2", "Zed"), null),
                        ),
                )
            setContent { PianoAnchorTheme { MatchDialogContent(dialog, actions) } }
            onNodeWithText("Same learner?").assertIsDisplayed()
            onNodeWithText("Annie on this phone is…").assertIsDisplayed()
            onNodeWithText("Zed on this phone is…").assertIsDisplayed()
            onAllNodesWithText("Ann")[0].assertIsSelected()
            onAllNodesWithText("A new learner")[1].assertIsSelected()
            onAllNodesWithText("Ben")[1].performClick()
            onAllNodesWithText("A new learner")[0].performClick()
            onNodeWithText("Cancel").performClick()
            onNodeWithText("Continue").performClick()
            assertEquals(listOf("choose l2 d2", "choose l1 null", "cancel matches", "continue"), calls)
        }

    @Test
    fun theMatchDialogOpensFromState() =
        show(
            SettingsState(
                sync =
                    signedIn.copy(
                        matching =
                            MatchDialog(
                                listOf(learner("d1", "Ann")),
                                listOf(MatchProposal(learner("l1", "Zed"), null)),
                            ),
                    ),
            ),
        ) {
            onNodeWithText("Same learner?").assertIsDisplayed()
        }
}
