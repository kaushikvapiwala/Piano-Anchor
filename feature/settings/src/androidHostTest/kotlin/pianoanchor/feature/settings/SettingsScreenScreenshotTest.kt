package pianoanchor.feature.settings

import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import pianoanchor.core.model.DailyBudget
import pianoanchor.core.model.GoogleAccount
import pianoanchor.core.model.LearnerProfile
import pianoanchor.core.model.Settings
import pianoanchor.core.model.Strictness
import pianoanchor.ui.shell.PianoAnchorTheme
import kotlin.time.Instant

/**
 * Golden screenshots of the settings in light and dark. `./gradlew :feature:settings:recordRoborazziAndroidHostTest`
 * rewrites them under `feature/settings/screenshots/`; fastCheck verifies them.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [SDK], qualifiers = "w915dp-h412dp-land-xxhdpi")
class SettingsScreenScreenshotTest {
    private fun capture(
        name: String,
        state: SettingsState,
    ) {
        for (dark in listOf(false, true)) {
            val theme = if (dark) "dark" else "light"
            captureRoboImage("screenshots/SettingsScreen_${name}_$theme.png") {
                PianoAnchorTheme(darkTheme = dark) { SettingsScreen(state, SettingsActions()) }
            }
        }
    }

    @Test
    fun defaults() = capture("defaults", SettingsState())

    @Test
    fun changed() =
        capture(
            "changed",
            SettingsState(
                Settings(
                    DailyBudget.MIN_30,
                    weeklyGoalDays = 7,
                    clickOn = false,
                    updateCheckOn = false,
                    strictness = Strictness.STRICT,
                ),
            ),
        )

    @Test
    fun learners() =
        capture(
            "learners",
            SettingsState(learner = LearnerProfile("ann", "Ann", Instant.fromEpochMilliseconds(0)), learners = 2),
        )

    @Test
    fun deleteConfirm() =
        capture(
            "delete_confirm",
            SettingsState(
                learner = LearnerProfile("ann", "Ann", Instant.fromEpochMilliseconds(0)),
                learners = 2,
                confirmingDelete = true,
            ),
        )

    @Test
    fun syncSignedInPaused() =
        capture(
            "sync_signed_in_paused",
            SettingsState(
                sync = SyncState(account = GoogleAccount("ann@example.com"), paused = SyncPause.DRIVE_FULL),
            ),
        )

    @Test
    fun syncUnavailable() = capture("sync_unavailable", SettingsState(sync = SyncState(available = false)))

    @Test
    fun storageError() = capture("storage_error", SettingsState(storageFailed = true))
}

/** Android API level the screenshots render with (the newest Robolectric supports). */
private const val SDK = 36
