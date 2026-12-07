package pianoanchor.feature.practice

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.v2.runComposeUiTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import pianoanchor.core.model.RunMode
import pianoanchor.engine.content.Passages
import pianoanchor.engine.matcher.TempoRung
import pianoanchor.ui.shell.PianoAnchorTheme

/** The practice screen of a later-day rest check, on Robolectric. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SDK], qualifiers = "w915dp-h412dp-land")
class PracticeScreenCheckTest {
    @Test
    fun aCheckKeepsTheHintButtonButNoTempoChipsOrModeSwitch() =
        runComposeUiTest {
            setContent {
                PianoAnchorTheme {
                    PracticeScreen(
                        PracticeState
                            .start(
                                Passages.CDE,
                            ).copy(
                                rung = TempoRung.P70,
                                mode = RunMode.PERFORM,
                                check = true,
                                phase = RunPhase.PLAYING,
                            ),
                        {},
                        {},
                        {},
                        {},
                        {},
                    )
                }
            }

            onNodeWithContentDescription("Show hint").assertExists()
            onNodeWithContentDescription("85%").assertDoesNotExist()
            onNodeWithContentDescription("Perform").assertDoesNotExist()
        }
}
