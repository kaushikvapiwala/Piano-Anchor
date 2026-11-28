package pianoanchor.feature.settings

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.v2.runComposeUiTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import pianoanchor.core.model.LearnerProfile
import pianoanchor.core.model.PROFILE_NAME_MAX_LENGTH
import pianoanchor.ui.shell.PianoAnchorTheme
import kotlin.test.assertEquals
import kotlin.time.Instant

/** The Learners group of the settings: its rows, the rename dialog and the delete confirm, on Robolectric. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w915dp-h412dp-land-xxhdpi")
class SettingsLearnersScreenTest {
    private val calls = mutableListOf<String>()
    private val actions =
        SettingsActions(
            onRenameLearner = { calls += "rename $it" },
            onSwitchLearner = { calls += "switch" },
            onAddLearner = { calls += "add" },
            onDeleteLearner = { calls += "delete" },
            onConfirmDeleteLearner = { calls += "confirm" },
            onCancelDeleteLearner = { calls += "cancel" },
        )
    private val ann = LearnerProfile("ann", "Ann", Instant.fromEpochMilliseconds(0))

    @Test
    fun rowsReportTheirTaps() =
        runComposeUiTest {
            setContent {
                PianoAnchorTheme { SettingsScreen(SettingsState(learner = ann, learners = 2), actions) }
            }
            onNodeWithText("Practising as Ann").assertIsDisplayed()
            onNodeWithText("Switch learner").performScrollTo().performClick()
            onNodeWithText("Add a learner").performScrollTo().performClick()
            onNodeWithText("Delete this learner").performScrollTo().performClick()
            assertEquals(listOf("switch", "add", "delete"), calls)
        }

    @Test
    fun renameFormSavesTheNewNameAndBlankDisablesSave() =
        runComposeUiTest {
            setContent {
                PianoAnchorTheme { RenameDialogContent("Ann", { calls += "save $it" }, { calls += "cancel" }) }
            }
            onNodeWithText("Ann").performTextClearance()
            onNodeWithText("Save").assertIsNotEnabled()
            onNodeWithText("Name").performTextInput("Anna")
            onNodeWithText("Save").assertIsEnabled().performClick()
            onNodeWithText("Cancel").performClick()
            assertEquals(listOf("save Anna", "cancel"), calls)
        }

    @Test
    fun renameFormCapsTheName() =
        runComposeUiTest {
            setContent { PianoAnchorTheme { RenameDialogContent("", { calls += it }, {}) } }
            onNodeWithText("Name").performTextInput("x".repeat(PROFILE_NAME_MAX_LENGTH + 4))
            onNodeWithText("Save").performClick()
            assertEquals(listOf("x".repeat(PROFILE_NAME_MAX_LENGTH)), calls)
        }

    @Test
    fun deleteConfirmNamesTheLearner() =
        runComposeUiTest {
            setContent {
                PianoAnchorTheme {
                    SettingsScreen(SettingsState(learner = ann, learners = 2, confirmingDelete = true), actions)
                }
            }
            onNodeWithText("Delete Ann? Their progress on this phone is removed.").assertIsDisplayed()
            onNodeWithText("Cancel").performClick()
            onNodeWithText("Delete").performClick()
            assertEquals(listOf("cancel", "confirm"), calls)
        }

    @Test
    fun theLastLearnerCannotBeDeletedNorSwitched() =
        runComposeUiTest {
            setContent {
                PianoAnchorTheme { SettingsScreen(SettingsState(learner = ann, learners = 1), actions) }
            }
            onNodeWithText("Delete this learner").performScrollTo().assertIsNotEnabled()
            onNodeWithText("Switch learner").performScrollTo().assertIsNotEnabled()
            onNodeWithText("Add a learner").performScrollTo().assertIsEnabled()
        }
}
