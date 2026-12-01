package pianoanchor.feature.practice

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import pianoanchor.core.model.MidiDevice
import pianoanchor.engine.content.Passages
import pianoanchor.engine.matcher.TempoRung
import pianoanchor.ui.shell.PianoAnchorTheme
import kotlin.test.assertEquals

/** The practice screen while its piano is away, and the prepared take once it is back, on Robolectric. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [SDK], qualifiers = "w915dp-h412dp-land")
class PracticeScreenReconnectTest {
    @Test
    fun aDroppedPianoShowsAPoliteReconnectingBannerAndOffersPianosLater() =
        runComposeUiTest {
            val piano = MidiDevice("usb:Roland/FP-30X", "FP-30X")
            var state by mutableStateOf(
                PracticeState.start(Passages.CDE).copy(
                    connection = PracticeConnection.RECOVERING,
                    recovery = Recovery(piano, offerPianos = false),
                ),
            )
            var opened = 0
            setContent {
                PianoAnchorTheme {
                    PracticeScreen(state, {}, {}, {}, {}, {}, onOpenPianos = { opened++ })
                }
            }

            onNode(
                SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite) and
                    hasAnyDescendant(hasText("Reconnecting to FP-30X…")),
            ).assertExists()
            onNodeWithText("Open Pianos").assertDoesNotExist()
            onNodeWithText("Piano disconnected").assertDoesNotExist()

            state = state.copy(recovery = Recovery(piano, offerPianos = true))
            onNodeWithText("Open Pianos").performClick()
            assertEquals(1, opened)
        }

    @Test
    fun withoutAWayToOpenPianosTheBannerOffersNone() =
        runComposeUiTest {
            val piano = MidiDevice("usb:Roland/FP-30X", "FP-30X")
            setContent {
                PianoAnchorTheme {
                    PracticeScreen(
                        PracticeState.start(Passages.CDE).copy(
                            connection = PracticeConnection.RECOVERING,
                            recovery = Recovery(piano, offerPianos = true),
                        ),
                        {},
                        {},
                        {},
                        {},
                        {},
                    )
                }
            }

            onNodeWithText("Reconnecting to FP-30X…").assertIsDisplayed()
            onNodeWithText("Open Pianos").assertDoesNotExist()
        }

    @Test
    fun aPreparedTakeAfterTheDropNamesThePianoThatIsBack() =
        runComposeUiTest {
            setContent {
                PianoAnchorTheme {
                    PracticeScreen(
                        PracticeState.start(Passages.CDE).copy(
                            rung = TempoRung.P60,
                            phase = RunPhase.PREPARED,
                            repair = RepairBanner.PianoBack("FP-30X", 60),
                        ),
                        {},
                        {},
                        {},
                        {},
                        {},
                    )
                }
            }

            onNodeWithText("FP-30X is back.").assertIsDisplayed()
        }
}
