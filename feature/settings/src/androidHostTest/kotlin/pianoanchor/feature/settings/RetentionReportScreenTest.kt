package pianoanchor.feature.settings

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import pianoanchor.ui.shell.PianoAnchorTheme
import kotlin.test.assertEquals

/** The retention report screen's three states and the chart's TalkBack text, on Robolectric. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SDK], qualifiers = "w915dp-h412dp-land-xxhdpi")
class RetentionReportScreenTest {
    private val calls = mutableListOf<String>()

    private fun androidx.compose.ui.test.ComposeUiTest.show(state: RetentionReportState) =
        setContent {
            PianoAnchorTheme {
                RetentionReportScreen(state, onBack = { calls += "back" }, onRetry = { calls += "retry" })
            }
        }

    @Test
    fun notEnoughReviewsShowsTheCountAndNoChart() =
        runComposeUiTest {
            show(RetentionReportState(retentionSummaryOf(12)))

            onNodeWithText("Not enough reviews yet: 12 of 30.").assertExists()
            onNodeWithText("Hollow dots: fewer than 5 reviews.").assertDoesNotExist()
            onNodeWithContentDescription("Back").performClick()
            assertEquals(listOf("back"), calls)
        }

    @Test
    fun enoughReviewsShowTheSentenceAndTheChartAsAList() =
        runComposeUiTest {
            show(RetentionReportState(retentionSummaryOf(40)))

            onNodeWithText("The plan expected 88% recall; you recalled 85%.").assertExists()
            onNodeWithText("Hollow dots: fewer than 5 reviews.").assertExists()
            onNodeWithContentDescription(
                "Predicted 85%, recalled 82%, 14 reviews. Predicted 92%, recalled 90%, 1 review.",
            ).assertExists()
        }

    @Test
    fun aStorageErrorOffersRetry() =
        runComposeUiTest {
            show(RetentionReportState(storageFailed = true))

            onNodeWithText("Couldn't load your reviews.").assertExists()
            onNodeWithText("Retry").performClick()
            assertEquals(listOf("retry"), calls)
        }
}

/** Android API level the tests render with (the newest Robolectric supports). */
private const val SDK = 36
