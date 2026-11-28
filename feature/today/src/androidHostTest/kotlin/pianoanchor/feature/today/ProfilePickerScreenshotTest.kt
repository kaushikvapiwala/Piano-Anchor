package pianoanchor.feature.today

import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import pianoanchor.core.model.LearnerProfile
import pianoanchor.ui.shell.PianoAnchorTheme
import kotlin.time.Instant

/**
 * Golden screenshots of "Who's practising?" in light and dark. `./gradlew
 * :feature:today:recordRoborazziAndroidHostTest`
 * rewrites them under `feature/today/screenshots/`; fastCheck verifies them.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w915dp-h412dp-land-xxhdpi")
class ProfilePickerScreenshotTest {
    @Test
    fun threeLearners() {
        val learners = listOf("Maya", "Dad", "Sam").map { LearnerProfile(it, it, Instant.fromEpochMilliseconds(0)) }
        for (dark in listOf(false, true)) {
            val theme = if (dark) "dark" else "light"
            captureRoboImage("screenshots/ProfilePicker_three_$theme.png") {
                PianoAnchorTheme(darkTheme = dark) { ProfilePickerScreen(ProfilePickerState(learners), {}) }
            }
        }
    }
}
