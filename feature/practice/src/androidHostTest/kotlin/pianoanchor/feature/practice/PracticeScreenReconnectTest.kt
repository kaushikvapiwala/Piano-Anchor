package pianoanchor.feature.practice

import android.view.KeyEvent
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
import org.robolectric.shadows.ShadowDialog
import pianoanchor.core.model.MidiDevice
import pianoanchor.core.model.MidiTransport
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
    private val piano = MidiDevice("ble:AA", "FP-30X", MidiTransport.BLUETOOTH)

    private fun recovering(recovery: Recovery) =
        PracticeState.start(Passages.CDE).copy(connection = PracticeConnection.RECOVERING, recovery = recovery)

    @Test
    fun aDropShowsTheStatusLineAndNoDialogBeforeTheDelay() =
        runComposeUiTest {
            setContent {
                PianoAnchorTheme {
                    PracticeScreen(
                        recovering(Recovery(piano, offerPianos = false)),
                        {},
                        {},
                        {},
                        {},
                        {},
                    )
                }
            }

            onNode(
                SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite) and
                    hasAnyDescendant(hasText("Reconnecting…")),
            ).assertExists()
            onNodeWithText("Piano disconnected").assertDoesNotExist()
        }

    @Test
    fun theDialogShowsAfterTheDelayAndOffersPianosLater() =
        runComposeUiTest {
            var state by mutableStateOf(recovering(Recovery(piano, offerPianos = false, dialog = true)))
            var opened = 0
            var reconnected = 0
            setContent {
                PianoAnchorTheme {
                    PracticeScreen(
                        state,
                        {},
                        {},
                        {},
                        {},
                        {},
                        onOpenPianos = { opened++ },
                        onReconnectNow = { reconnected++ },
                    )
                }
            }

            onNodeWithText("Piano disconnected").assertIsDisplayed()
            onNodeWithText("Plug the cable back in.").assertDoesNotExist()
            onNodeWithText("Open Pianos").assertDoesNotExist()
            onNodeWithText("Reconnect now").performClick()
            assertEquals(1, reconnected)

            state = state.copy(recovery = Recovery(piano, offerPianos = true, dialog = true))
            onNodeWithText("Open Pianos").performClick()
            assertEquals(1, opened)
        }

    @Test
    fun aUsbPianoGetsTheCableLine() =
        runComposeUiTest {
            val usb = MidiDevice("usb:Roland/FP-30X", "FP-30X", MidiTransport.USB)
            setContent {
                PianoAnchorTheme {
                    PracticeScreen(recovering(Recovery(usb, offerPianos = false, dialog = true)), {}, {}, {}, {}, {})
                }
            }

            onNodeWithText("Plug the cable back in.").assertIsDisplayed()
            onNodeWithText("Reconnect now").assertDoesNotExist()
        }

    @Test
    fun withoutAWayToOpenPianosTheDialogOffersNone() =
        runComposeUiTest {
            setContent {
                PianoAnchorTheme {
                    PracticeScreen(recovering(Recovery(piano, offerPianos = true, dialog = true)), {}, {}, {}, {}, {})
                }
            }

            onNodeWithText("Piano disconnected").assertIsDisplayed()
            onNodeWithText("Open Pianos").assertDoesNotExist()
        }

    @Test
    fun backOnTheDialogHidesItAndCallsOnRecoveryBack() =
        runComposeUiTest {
            var backs = 0
            setContent {
                PianoAnchorTheme {
                    PracticeScreen(
                        recovering(Recovery(piano, offerPianos = false, dialog = true)),
                        {},
                        {},
                        {},
                        {},
                        {},
                        onRecoveryBack = { backs++ },
                    )
                }
            }

            runOnUiThread {
                val dialog = ShadowDialog.getLatestDialog()
                dialog.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BACK))
                dialog.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BACK))
            }
            waitForIdle()

            assertEquals(1, backs)
            onNodeWithText("Piano disconnected").assertDoesNotExist()
            onNodeWithText("Reconnecting…").assertIsDisplayed()
        }

    @Test
    fun thePianoComingBackClosesTheDialogAndAnnouncesItOnce() =
        runComposeUiTest {
            var state by mutableStateOf(recovering(Recovery(piano, offerPianos = false, dialog = true)))
            setContent { PianoAnchorTheme { PracticeScreen(state, {}, {}, {}, {}, {}) } }
            onNodeWithText("Piano disconnected").assertIsDisplayed()

            state = state.copy(connection = PracticeConnection.CONNECTED, recovery = null)

            onNodeWithText("Piano disconnected").assertDoesNotExist()
            onNode(
                SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite) and
                    SemanticsMatcher.expectValue(SemanticsProperties.ContentDescription, listOf("Piano reconnected.")),
            ).assertExists()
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
