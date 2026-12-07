package pianoanchor.feature.practice

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.test.espresso.Espresso
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import pianoanchor.engine.content.Passages
import pianoanchor.ui.shell.PianoAnchorTheme
import kotlin.test.assertEquals

/** The Stop button and its "What next?" sheet, on Robolectric. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [SDK], qualifiers = "w915dp-h412dp-land")
class PracticeScreenStopSheetTest {
    private val start = PracticeState.start(Passages.CDE)

    @Test
    fun theHeaderButtonSaysStopAndCallsOnStop() =
        runComposeUiTest {
            val calls = mutableListOf<String>()
            setContent {
                PianoAnchorTheme {
                    PracticeScreen(
                        start,
                        onBack = { calls += "back" },
                        onSelectRung = {},
                        onToggleClick = {},
                        onRetrySave = {},
                        onDiscard = {},
                        onStop = { calls += "stop" },
                    )
                }
            }

            onNodeWithText("Stop").performClick()

            assertEquals(listOf("stop"), calls)
        }

    @Test
    fun theSheetOffersTryAgainBackAndSkipAndEachCallsBack() =
        runComposeUiTest {
            val calls = mutableListOf<String>()
            setContent {
                PianoAnchorTheme {
                    PracticeScreen(
                        start.copy(stopSheet = StopSheet(StopExit.LESSON, canSkip = true)),
                        onBack = {},
                        onSelectRung = {},
                        onToggleClick = {},
                        onRetrySave = {},
                        onDiscard = {},
                        onTryAgain = { calls += "again" },
                        onStopBack = { calls += "back" },
                        onStopSkip = { calls += "skip" },
                    )
                }
            }

            onNodeWithText("Stopped. What next?").assertIsDisplayed()
            onNodeWithText("This take isn't saved.").assertIsDisplayed()
            onNodeWithText("Try again").performClick()
            onNodeWithText("Back to lesson").performClick()
            onNodeWithText("Skip this step").performClick()

            assertEquals(listOf("again", "back", "skip"), calls)
        }

    @Test
    fun withoutASkipTheSheetHasTwoButtonsAndTheOriginNamesTheWayBack() =
        runComposeUiTest {
            setContent {
                PianoAnchorTheme {
                    PracticeScreen(
                        start.copy(stopSheet = StopSheet(StopExit.SONGS, canSkip = false)),
                        onBack = {},
                        onSelectRung = {},
                        onToggleClick = {},
                        onRetrySave = {},
                        onDiscard = {},
                    )
                }
            }

            onNodeWithText("Back to Songs").assertIsDisplayed()
            onNodeWithText("Skip this step").assertDoesNotExist()
        }

    @Test
    fun todayAndPlainBackAreWordedByTheirExit() =
        runComposeUiTest {
            var exit by mutableStateOf(StopExit.TODAY)
            setContent {
                PianoAnchorTheme {
                    PracticeScreen(
                        start.copy(stopSheet = StopSheet(exit, canSkip = false)),
                        onBack = {},
                        onSelectRung = {},
                        onToggleClick = {},
                        onRetrySave = {},
                        onDiscard = {},
                    )
                }
            }

            onNodeWithText("Back to Today").assertIsDisplayed()
            exit = StopExit.BACK
            waitForIdle()
            onNodeWithText("Back").assertIsDisplayed()
        }

    @Test
    fun systemBackTakesTheWayBackAndTheSheetComesBackIfTheScreenStays() =
        runComposeUiTest {
            val calls = mutableListOf<String>()
            setContent {
                PianoAnchorTheme {
                    PracticeScreen(
                        start.copy(stopSheet = StopSheet(StopExit.TODAY, canSkip = false)),
                        onBack = {},
                        onSelectRung = {},
                        onToggleClick = {},
                        onRetrySave = {},
                        onDiscard = {},
                        onStopBack = { calls += "back" },
                    )
                }
            }
            onNodeWithText("Back to Today").assertIsDisplayed()

            Espresso.pressBack()
            waitForIdle()

            assertEquals(listOf("back"), calls)
            onNodeWithText("Back to Today").assertIsDisplayed()
        }
}
