package pianoanchor.ui.shell

import android.view.KeyEvent
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog
import kotlin.test.assertEquals

/** The piano-dropped dialog: texts, the Bluetooth and USB variants, the Pianos offer and Back. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SDK], qualifiers = "w915dp-h412dp-land-xxhdpi")
class PianoDroppedDialogTest {
    private fun androidx.compose.ui.test.ComposeUiTest.show(
        offerPianos: Boolean = false,
        usb: Boolean = false,
        reconnecting: Boolean = false,
        onReconnectNow: () -> Unit = {},
        onOpenPianos: (() -> Unit)? = {},
        onBack: () -> Unit = {},
    ) = setContent {
        PianoAnchorTheme {
            PianoDroppedDialog("FRP-NUVOLA EX", offerPianos, usb, reconnecting, onReconnectNow, onOpenPianos, onBack)
        }
    }

    @Test
    fun saysWhatHappenedAndThatThePlaceIsKept() =
        runComposeUiTest {
            show()

            onNodeWithText("Piano disconnected").assertExists()
            onNodeWithText("Reconnecting to FRP-NUVOLA EX…").assertExists()
            onNodeWithText("Your place is kept. Keep your hands ready.").assertExists()
        }

    @Test
    fun opensPianosAndTheTipOnlyAfterTheOffer() =
        runComposeUiTest {
            show(offerPianos = false)
            onNodeWithText("Open Pianos").assertDoesNotExist()
            onNodeWithText("Not coming back? Turn the piano off and on.").assertDoesNotExist()
        }

    @Test
    fun offersPianosWhenAsked() =
        runComposeUiTest {
            var opened = 0
            show(offerPianos = true, onOpenPianos = { opened++ })

            onNodeWithText("Not coming back? Turn the piano off and on.").assertExists()
            onNodeWithText("Open Pianos").performClick()

            assertEquals(1, opened)
        }

    @Test
    fun hidesOpenPianosWithoutACallback() =
        runComposeUiTest {
            show(offerPianos = true, onOpenPianos = null)

            onNodeWithText("Open Pianos").assertDoesNotExist()
        }

    @Test
    fun reconnectNowCallsBack() =
        runComposeUiTest {
            var taps = 0
            show(onReconnectNow = { taps++ })

            onNodeWithText("Reconnect now").assertIsEnabled().performClick()

            assertEquals(1, taps)
        }

    @Test
    fun reconnectNowIsDisabledWhileTrying() =
        runComposeUiTest {
            show(reconnecting = true)

            onNodeWithText("Reconnect now").assertIsNotEnabled()
        }

    @Test
    fun aUsbPianoShowsTheCableLineAndNoButton() =
        runComposeUiTest {
            show(usb = true)

            onNodeWithText("Plug the cable back in.").assertExists()
            onNodeWithText("Reconnect now").assertDoesNotExist()
        }

    @Test
    fun theBackButtonCallsOnBack() =
        runComposeUiTest {
            var backs = 0
            show(onBack = { backs++ })

            runOnUiThread {
                val dialog = ShadowDialog.getLatestDialog()
                dialog.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BACK))
                dialog.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BACK))
            }
            waitForIdle()

            assertEquals(1, backs)
        }
}

private const val SDK = 36
