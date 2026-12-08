package pianoanchor.feature.onboarding

import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import pianoanchor.core.model.MidiDevice
import pianoanchor.core.model.MidiNote
import pianoanchor.engine.Tunables
import pianoanchor.ui.shell.PianoAnchorTheme

/**
 * Golden screenshots of the onboarding steps in light and dark. `./gradlew
 * :feature:onboarding:recordRoborazziAndroidHostTest` rewrites them under `feature/onboarding/screenshots/`;
 * fastCheck verifies them.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [SDK], qualifiers = "w915dp-h412dp-land-xxhdpi")
class OnboardingScreenScreenshotTest {
    private val piano = MidiDevice("usb:Roland/FP-30X", "FP-30X")

    private fun capture(
        name: String,
        state: OnboardingState,
    ) {
        for (dark in listOf(false, true)) {
            val theme = if (dark) "dark" else "light"
            captureRoboImage("screenshots/OnboardingScreen_${name}_$theme.png") {
                PianoAnchorTheme(darkTheme = dark) { OnboardingScreen(state, OnboardingActions()) }
            }
        }
    }

    @Test
    fun nameBlank() = capture("name_blank", OnboardingState())

    @Test
    fun nameTyped() = capture("name_typed", OnboardingState(name = "Maya"))

    @Test
    fun connect() = capture("connect", OnboardingState(OnboardingStep.CONNECT))

    @Test
    fun connectNotFound() = capture("connect_not_found", OnboardingState(OnboardingStep.CONNECT, pianoListHint = true))

    @Test
    fun echo() =
        capture(
            "echo",
            OnboardingState(OnboardingStep.ECHO, piano, echo = EchoPhase.LISTENING, keysHighlighted = true),
        )

    @Test
    fun echoMissed() =
        capture(
            "echo_missed",
            OnboardingState(
                OnboardingStep.ECHO,
                piano,
                echo = EchoPhase.MISSED,
                misses = Tunables.ONBOARDING_MISSES_BEFORE_SKIP,
            ),
        )

    @Test
    fun echoFlashing() =
        capture(
            "echo_flashing",
            OnboardingState(
                OnboardingStep.ECHO,
                piano,
                echo = EchoPhase.LISTENING,
                echoAccepted = 1,
                flashing = mapOf(MidiNote(60) to KeyFlash.ACCEPTED, MidiNote(62) to KeyFlash.OTHER),
            ),
        )

    @Test
    fun echoWrongNote() =
        capture(
            "echo_wrong",
            OnboardingState(
                OnboardingStep.ECHO,
                piano,
                echo = EchoPhase.MISSED,
                misses = 1,
                echoWrong = MidiNote(69) to 7,
                flashing = mapOf(MidiNote(69) to KeyFlash.WRONG),
            ),
        )

    @Test
    fun success() =
        capture(
            "success",
            OnboardingState(
                OnboardingStep.ECHO,
                piano,
                echo = EchoPhase.PASSED,
                echoAccepted = 3,
                pedalListening = true,
            ),
        )

    @Test
    fun startPoint() = capture("start_point", OnboardingState(OnboardingStep.START_POINT, piano))

    @Test
    fun testPiece() =
        capture(
            "test_piece",
            OnboardingState(
                OnboardingStep.START_POINT,
                piano,
                piece = PlacementPiece(3, 4, "builtin:held-bass", "Hold and play"),
            ),
        )
}

/** Android API level the screenshots render with (the newest Robolectric supports). */
private const val SDK = 36
