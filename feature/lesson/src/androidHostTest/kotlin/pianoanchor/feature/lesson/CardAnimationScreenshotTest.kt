package pianoanchor.feature.lesson

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import pianoanchor.core.model.CardScene
import pianoanchor.core.model.SceneAction
import pianoanchor.core.model.SceneCue
import pianoanchor.core.model.SceneHand
import pianoanchor.core.model.SceneStaff
import pianoanchor.core.model.SceneStage
import pianoanchor.engine.content.Curriculum
import pianoanchor.engine.content.Skills
import pianoanchor.ui.shell.PianoAnchorTheme

/**
 * Golden screenshots of the Unit 0 to Unit 4 card scenes at their midpoint frame in light and dark, plus a left-hand
 * and a staff test scene. `./gradlew :feature:lesson:recordRoborazziAndroidHostTest` rewrites them under
 * `feature/lesson/screenshots/`; fastCheck verifies them.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [SDK], qualifiers = "w360dp-h640dp-xxhdpi")
class CardAnimationScreenshotTest {
    private fun capture(
        name: String,
        scene: CardScene,
        fontScale: Float = 1f,
    ) {
        for (dark in listOf(false, true)) {
            val theme = if (dark) "dark" else "light"
            captureRoboImage("screenshots/CardScene_${name}_$theme.png") {
                PianoAnchorTheme(darkTheme = dark) {
                    val density = LocalDensity.current
                    CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                        // Reduced motion holds the midpoint frame, and shows a still as it is.
                        CardAnimation(scene, Modifier.padding(8.dp), reduceMotion = true)
                    }
                }
            }
        }
    }

    private fun skill(id: String) = capture(id, checkNotNull(Curriculum.scene(id)))

    @Test
    fun handShape() = skill(Skills.HAND_SHAPE.id)

    @Test
    fun handShapeAtLargeFont() =
        capture("hand-shape_large_font", checkNotNull(Curriculum.scene(Skills.HAND_SHAPE.id)), fontScale = 2f)

    @Test
    fun middleC() = skill(Skills.MIDDLE_C.id)

    @Test
    fun blackKeyGroups() = skill(Skills.BLACK_KEY_GROUPS.id)

    @Test
    fun highAndLow() = skill(Skills.HIGH_AND_LOW.id)

    @Test
    fun steadyBeat() = skill(Skills.STEADY_BEAT.id)

    @Test
    fun quarterAndHalf() = skill(Skills.QUARTER_AND_HALF.id)

    @Test
    fun whiteKeyNames() = skill(Skills.WHITE_KEY_NAMES.id)

    @Test
    fun rightHandPosition() = skill(Skills.RH_C_POSITION.id)

    @Test
    fun stepsAndSkips() = skill(Skills.STEPS_AND_SKIPS.id)

    @Test
    fun fingerNumberTunes() = skill(Skills.FINGER_NUMBER_TUNES.id)

    @Test
    fun barsAndCounting() = skill(Skills.BARS_AND_COUNTING.id)

    @Test
    fun staffSteps() = skill(Skills.STAFF_STEPS.id)

    @Test
    fun trebleClef() = skill(Skills.TREBLE_CLEF.id)

    @Test
    fun softAndLoud() = skill(Skills.SOFT_AND_LOUD.id)

    @Test
    fun leftHandPosition() = skill(Skills.LH_C_POSITION.id)

    @Test
    fun bassClefWholeNote() = skill(Skills.BASS_CLEF_WHOLE_NOTE.id)

    @Test
    fun grandStaffTurnsRests() = skill(Skills.GRAND_STAFF_TURNS_RESTS.id)

    @Test
    fun threeFourTime() = skill(Skills.THREE_FOUR_TIME.id)

    @Test
    fun handsTogetherHeld() = skill(Skills.HANDS_TOGETHER_HELD.id)

    @Test
    fun cChord() = skill(Skills.C_CHORD.id)

    @Test
    fun gAndFChords() = skill(Skills.G_AND_F_CHORDS.id)

    @Test
    fun melodyAndChords() = skill(Skills.MELODY_AND_CHORDS.id)

    @Test
    fun sharpsAndFlats() = skill(Skills.SHARPS_AND_FLATS.id)

    @Test
    fun eighthNotes() = skill(Skills.EIGHTH_NOTES.id)

    @Test
    fun eighthPairs() = skill(Skills.EIGHTH_PAIRS.id)

    @Test
    fun dottedQuarter() = skill(Skills.DOTTED_QUARTER.id)

    @Test
    fun rhythmSong() = skill(Skills.RHYTHM_SONG.id)

    @Test
    fun rhGPosition() = skill(Skills.RH_G_POSITION.id)

    @Test
    fun lhGPosition() = skill(Skills.LH_G_POSITION.id)

    @Test
    fun keyOfG() = skill(Skills.KEY_OF_G.id)

    @Test
    fun gAndD7Chords() = skill(Skills.G_AND_D7_CHORDS.id)

    @Test
    fun melodyChordsInG() = skill(Skills.MELODY_CHORDS_IN_G.id)

    @Test
    fun leftHandMirrorsTheRight() {
        val cues =
            listOf(
                SceneCue(0, 750, SceneAction.HandPose(curved = false, overNote = 67)),
                SceneCue(600, 3400, SceneAction.HandPose(curved = true, overNote = 67)),
                SceneCue(800, 3000, SceneAction.Caption("Curved, like a ball")),
            ) + (1..5).map { SceneCue(850 + (it - 1) * 500, 500, SceneAction.ShowFinger(it)) }
        capture("test_left_hand", CardScene(SceneStage(60..67, hand = SceneHand.LEFT), cues, "A test scene."))
    }

    @Test
    fun aGrandStaffNote() =
        capture(
            "test_grand_staff",
            CardScene(
                SceneStage(48..72, staff = SceneStaff.GRAND),
                listOf(
                    SceneCue(200, 3600, SceneAction.StaffNote(60)),
                    SceneCue(200, 3600, SceneAction.LightKey(60)),
                    SceneCue(200, 3600, SceneAction.StaffNote(67, beats = 2)),
                    SceneCue(200, 3600, SceneAction.StaffNote(50)),
                    SceneCue(200, 3600, SceneAction.Caption("Middle C")),
                ),
                "A test scene.",
            ),
        )
}
