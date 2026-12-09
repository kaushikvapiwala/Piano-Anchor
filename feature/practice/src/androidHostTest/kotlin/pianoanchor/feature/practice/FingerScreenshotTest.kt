package pianoanchor.feature.practice

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import pianoanchor.core.model.BarRange
import pianoanchor.core.model.HintLevel
import pianoanchor.core.model.Passage
import pianoanchor.core.model.TimeSignature
import pianoanchor.engine.content.NoteText
import pianoanchor.engine.lesson.NoteLabels
import pianoanchor.engine.lesson.NoteNameStage
import pianoanchor.engine.matcher.TempoRung
import pianoanchor.testing.TEST_RIGHTS
import pianoanchor.ui.shell.PianoAnchorTheme

/** Golden screenshots of finger numbers on the lane, the staff and the key strip, on the mock's landscape phone. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [SDK], qualifiers = "w915dp-h412dp-land-xxhdpi")
class FingerScreenshotTest {
    private fun capture(
        name: String,
        state: PracticeState,
    ) {
        for (dark in listOf(false, true)) {
            captureRoboImage("screenshots/PracticeScreen_${name}_${if (dark) "dark" else "light"}.png") {
                PianoAnchorTheme(darkTheme = dark) { PracticeScreen(state, {}, {}, {}, {}, {}, onOpenPianos = {}) }
            }
        }
    }

    private fun fingered(text: String): Passage =
        Passage(
            id = "test:fingers",
            title = "Fingers",
            steps = NoteText.parse(text, TimeSignature(4, 4)),
            timeSignature = TimeSignature(4, 4),
            tempoBpm = 80,
            rights = TEST_RIGHTS,
        )

    private val singles = "C4/1q D4/2q E4/3q F4/4q | G4/5q F4/4q E4/3q D4/2q"
    private val chords = "[C4/1 E4/3 G4/5]q D4/2q [E4/1 G4/2 C5/5]q D4/2q | [C4/1 E4/3 G4/5]w"

    private fun fingerLane(text: String) =
        PracticeState
            .start(fingered(text))
            .copy(staffHidden = true, hintLevel = HintLevel.FULL, hintVisible = true, rung = TempoRung.P60)

    @Test
    fun fingersLane() = capture("fingers_lane", fingerLane(singles))

    @Test
    fun fingersLaneChord() = capture("fingers_lane_chord", fingerLane(chords))

    @Test
    fun fingersLaneLoop() =
        capture("fingers_lane_loop", fingerLane(chords).copy(spotLoop = SpotLoopState(BarRange(1, 2), TempoRung.P60)))

    @Test
    fun fingersStaff() =
        capture(
            "fingers_staff",
            PracticeState.start(fingered(singles)).copy(hintLevel = HintLevel.FULL, hintVisible = true),
        )

    @Test
    fun fingersStaffTwoHands() =
        capture(
            "fingers_staff_two_hands",
            PracticeState
                .start(fingered("[C3/5 E4/3]q [D3/4 F4/2]q [E3/3 G4/1]q [F3/2 A4/2]q"))
                .copy(hintLevel = HintLevel.FULL, hintVisible = true),
        )

    @Test
    fun fingersKeyWhite() =
        capture("fingers_key_white", PracticeState.start(fingered("C4/2q D4q E4q F4q")).copy(hintVisible = true))

    @Test
    fun fingersKeyBlackTwoLetters() =
        capture(
            "fingers_key_black_two_letters",
            PracticeState
                .start(fingered("Bb3/2q C4q D4q E4q"))
                .copy(
                    hintVisible = true,
                    noteLabels = NoteLabels(NoteNameStage.TARGET_ONLY, sharpsPassed = true, hints = true),
                ),
        )

    @Test
    fun fingersLargeFont() {
        val state =
            PracticeState
                .start(fingered("Bb3/2q C4q D4q E4q"))
                .copy(
                    hintVisible = true,
                    noteLabels = NoteLabels(NoteNameStage.TARGET_ONLY, sharpsPassed = true, hints = true),
                )
        captureRoboImage("screenshots/PracticeScreen_fingers_large_font_light.png") {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = FINGER_FONT_SCALE)) {
                PianoAnchorTheme { PracticeScreen(state, {}, {}, {}, {}, {}, onOpenPianos = {}) }
            }
        }
    }
}

/** The font scale of the large-font finger screenshot. */
private const val FINGER_FONT_SCALE = 1.3f
