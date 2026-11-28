package pianoanchor.feature.settings

import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import pianoanchor.ui.shell.PianoAnchorTheme

/**
 * Golden screenshots of the retention report. `./gradlew :feature:settings:recordRoborazziAndroidHostTest` rewrites
 * them under `feature/settings/screenshots/`; fastCheck verifies them.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [SDK], qualifiers = "w915dp-h412dp-land-xxhdpi")
class RetentionReportScreenshotTest {
    private fun capture(
        name: String,
        state: RetentionReportState,
        themes: List<Boolean> = listOf(false, true),
    ) {
        for (dark in themes) {
            val theme = if (dark) "dark" else "light"
            captureRoboImage("screenshots/RetentionReport_${name}_$theme.png") {
                PianoAnchorTheme(darkTheme = dark) { RetentionReportScreen(state, onBack = {}, onRetry = {}) }
            }
        }
    }

    @Test
    fun notEnough() = capture("not_enough", RetentionReportState(retentionSummaryOf(12)), listOf(false))

    @Test
    fun enough() = capture("enough", RetentionReportState(retentionSummaryOf(40)))

    @Test
    fun error() = capture("error", RetentionReportState(storageFailed = true), listOf(false))
}

/** Android API level the screenshots render with (the newest Robolectric supports). */
private const val SDK = 36
