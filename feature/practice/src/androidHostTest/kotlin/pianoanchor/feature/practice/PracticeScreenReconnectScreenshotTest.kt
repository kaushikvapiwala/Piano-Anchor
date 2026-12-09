package pianoanchor.feature.practice

import android.provider.Settings
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog
import pianoanchor.core.model.MidiDevice
import pianoanchor.core.model.MidiTransport
import pianoanchor.engine.content.Passages
import pianoanchor.ui.shell.PianoAnchorTheme

/**
 * The practice screen while its piano is away: the quiet status line and the reconnect dialog. A class of its own so
 * `forkEvery` gives its dialog captures a fresh JVM (they once pushed `PracticeScreenScreenshotTest` out of memory).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [SDK], qualifiers = "w915dp-h412dp-land-xxhdpi")
class PracticeScreenReconnectScreenshotTest {
    /** Animations off, so the dialog's spinner is a still ring and every run draws the same pixels. */
    @Before
    fun animationsOff() {
        Settings.Global.putFloat(
            RuntimeEnvironment.getApplication().contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            0f,
        )
    }

    private val away = MidiDevice("ble:AA:BB", "FP-30X", MidiTransport.BLUETOOTH)

    private fun capture(
        name: String,
        recovery: Recovery,
        fontScale: Float = 1f,
    ) {
        val state =
            PracticeState.start(Passages.CDE).copy(connection = PracticeConnection.RECOVERING, recovery = recovery)
        for (dark in listOf(false, true)) {
            val theme = if (dark) "dark" else "light"
            captureRoboImage("screenshots/PracticeScreen_${name}_$theme.png") {
                PianoAnchorTheme(darkTheme = dark) {
                    val density = LocalDensity.current
                    CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                        PracticeScreen(state, {}, {}, {}, {}, {}, onOpenPianos = {})
                    }
                }
            }
            // A captured dialog stays in Robolectric's list of dialogs and would pile up in this JVM.
            ShadowDialog.reset()
        }
    }

    @Test
    fun reconnectingQuiet() = capture("reconnecting_quiet", Recovery(away, offerPianos = false))

    @Test
    fun reconnectingDialog() = capture("reconnecting_dialog", Recovery(away, offerPianos = false, dialog = true))

    @Test
    fun reconnectingDialogOffersPianos() =
        capture("reconnecting_dialog_pianos", Recovery(away, offerPianos = true, dialog = true))

    @Test
    fun reconnectingDialogLargeFont() =
        capture("reconnecting_dialog_large", Recovery(away, offerPianos = true, dialog = true), fontScale = 2f)
}
