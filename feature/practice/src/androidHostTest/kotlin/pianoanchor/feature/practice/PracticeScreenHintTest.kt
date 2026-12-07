package pianoanchor.feature.practice

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.v2.runComposeUiTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import pianoanchor.core.model.Step
import pianoanchor.engine.content.Passages
import pianoanchor.engine.matcher.TempoRung
import pianoanchor.ui.shell.PianoAnchorTheme

/** The Hint button and the note name it shows, on Robolectric. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SDK], qualifiers = "w915dp-h412dp-land")
class PracticeScreenHintTest {
    @Test
    fun theHintButtonGoesOnceTheBandAndTheNoteNameShow() =
        runComposeUiTest {
            setContent {
                PianoAnchorTheme {
                    PracticeScreen(
                        PracticeState
                            .start(Passages.CDE)
                            .copy(
                                rung = TempoRung.P70,
                                phase = RunPhase.PLAYING,
                                hintVisible = true,
                                hintNameShown = true,
                            ),
                        {},
                        {},
                        {},
                        {},
                        {},
                    )
                }
            }

            onNodeWithContentDescription("Show hint").assertDoesNotExist()
            onNodeWithText("C").assertExists() // the waiting key's own name, as the key letters spell it
        }

    @Test
    fun aLitKeyNamesItsFinger() =
        runComposeUiTest {
            val passage =
                Passages.CDE.let { p ->
                    p.copy(
                        steps =
                            p.steps.map {
                                Step(
                                    it.onsetTicks,
                                    it.notes
                                        .map { n ->
                                            n.copy(finger = 2)
                                        }.toSet(),
                                )
                            },
                    )
                }
            setContent {
                PianoAnchorTheme {
                    PracticeScreen(PracticeState.start(passage).copy(hintVisible = true), {}, {}, {}, {}, {})
                }
            }

            onNodeWithContentDescription("C4, finger 2").assertExists()
        }
}
