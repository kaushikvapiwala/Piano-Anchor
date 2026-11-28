package pianoanchor.feature.today

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import pianoanchor.core.model.LearnerProfile
import kotlin.test.assertEquals
import kotlin.time.Instant

/** The picker's large buttons and their taps, on Robolectric. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w915dp-h412dp-land-xxhdpi")
class ProfilePickerScreenTest {
    private fun learner(name: String) = LearnerProfile(name.lowercase(), name, Instant.fromEpochMilliseconds(0))

    @Test
    fun everyLearnerIsAButtonOfAtLeast48dpThatReportsItsId() =
        runComposeUiTest {
            val chosen = mutableListOf<String>()
            setContent {
                pianoanchor.ui.shell.PianoAnchorTheme {
                    ProfilePickerScreen(ProfilePickerState(listOf(learner("Ben"), learner("Ann"))), chosen::add)
                }
            }

            onNodeWithText("Who's practising?").assertIsDisplayed()
            onNodeWithText("Ann").assertHeightIsAtLeast(48.dp).performClick()
            onNodeWithText("Ben").assertHeightIsAtLeast(48.dp).performClick()

            assertEquals(listOf("ann", "ben"), chosen)
        }

    @Test
    fun anUnreadableStoreIsSaid() =
        runComposeUiTest {
            setContent {
                pianoanchor.ui.shell.PianoAnchorTheme {
                    ProfilePickerScreen(
                        ProfilePickerState(storageFailed = true),
                        {},
                    )
                }
            }
            onNodeWithText("Couldn't load the learners.").assertIsDisplayed()
        }
}
