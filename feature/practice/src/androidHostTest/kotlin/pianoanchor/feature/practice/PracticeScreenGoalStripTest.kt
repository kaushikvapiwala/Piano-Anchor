package pianoanchor.feature.practice

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import pianoanchor.core.model.BarRange
import pianoanchor.engine.content.Passages
import pianoanchor.engine.matcher.ClimbStep
import pianoanchor.engine.matcher.TempoRung
import pianoanchor.ui.shell.PianoAnchorTheme
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** The goal strip on the practice screen, on Robolectric. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [SDK], qualifiers = "w915dp-h412dp-land")
class PracticeScreenGoalStripTest {
    private fun ComposeUiTest.show(
        state: PracticeState,
        onSelectRung: (TempoRung) -> Unit = {},
        onToggleClick: () -> Unit = {},
        onKeepLooping: () -> Unit = {},
    ) = setContent {
        PianoAnchorTheme {
            PracticeScreen(
                state,
                {},
                onSelectRung,
                onToggleClick,
                {},
                {},
                onKeepLooping = onKeepLooping,
            )
        }
    }

    private val stripped = PracticeState.start(Passages.CDE).copy(rung = TempoRung.P60, stripEligible = true)

    @Test
    fun theGoalStripReadsAsSentences() =
        runComposeUiTest {
            var state by mutableStateOf(stripped)
            setContent { PianoAnchorTheme { PracticeScreen(state, {}, {}, {}, {}, {}) } }
            val loop = SpotLoopState(BarRange(5, 6), TempoRung.P85, auto = true)
            val fix = { bars: BarRange, rung: TempoRung -> ClimbBanner(ClimbStep.FixSpot(bars, rung), null) }
            val cases =
                listOf(
                    stripped to "Goal: clean at 60% with the clicks.",
                    stripped.copy(climb = ClimbBanner(ClimbStep.Again(TempoRung.P60, 1), 48)) to
                        "Clean! 1 of 3 clean passes at 60%. Once more.",
                    stripped.copy(climb = ClimbBanner(ClimbStep.Up(TempoRung.P70), 56)) to "Clean at 60%. Next: 70%.",
                    stripped.copy(rung = TempoRung.WAIT, climb = ClimbBanner(ClimbStep.Up(TempoRung.P60), 48)) to
                        "All notes right. Next: play with the clicks at 60%.",
                    stripped.copy(spotLoop = loop, climb = fix(loop.bars, TempoRung.P60)) to
                        "Slips in bars 5–6. Loop them at 60%: 0 of 2 clean passes, then the whole piece at 85%.",
                    stripped.copy(spotLoop = loop, climb = fix(loop.bars, TempoRung.WAIT)) to
                        "Slips in bars 5–6. Practise just those bars without clicks: 0 of 2 clean passes, " +
                        "then the whole piece at 85%.",
                    stripped.copy(
                        spotLoop = loop.copy(bars = BarRange(5, 5)),
                        climb = fix(BarRange(5, 5), TempoRung.P60),
                    ) to "Slip in bar 5. Loop it at 60%: 0 of 2 clean passes, then the whole piece at 85%.",
                    stripped.copy(spotLoop = loop.copy(auto = false)) to
                        "Slips in bars 5–6. Loop them at 60%: 0 of 2 clean passes.",
                )
            for ((next, text) in cases) {
                state = next
                onNodeWithText(text).assertExists()
            }
        }

    @Test
    fun theStripSpeaksItsChipStates() =
        runComposeUiTest {
            show(stripped.copy(climbedFrom = setOf(TempoRung.WAIT)))

            onNodeWithContentDescription("Notes").assert(stateIs("done"))
            onNodeWithContentDescription("60 percent").assert(stateIs("current"))
            onNodeWithContentDescription("70 percent").assert(stateIs("not yet"))
            onAllNodesWithText("›").assertCountEquals(0) // separators are not spoken
        }

    @Test
    fun aStripChipSelectsItsRungAndTheHeaderKeepsNoTempoChips() =
        runComposeUiTest {
            var picked: TempoRung? = null
            show(stripped, onSelectRung = { picked = it })

            onAllNodesWithText("70%").assertCountEquals(1)
            onNodeWithContentDescription("70 percent").performClick()
            assertEquals(TempoRung.P70, picked)
        }

    private fun stateIs(description: String) =
        SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, description)

    @Test
    fun stripChipsAreDisplayOnlyInALessonTry() =
        runComposeUiTest {
            var picked: TempoRung? = null
            show(stripped.copy(lessonTry = true, rungsLocked = true), onSelectRung = { picked = it })

            onNodeWithContentDescription("70 percent").assertExists().performClick()
            assertNull(picked)
        }

    @Test
    fun noStripOutsideClimbingRuns() =
        runComposeUiTest {
            show(PracticeState.start(Passages.CDE).copy(rung = TempoRung.P60))

            onNodeWithContentDescription("Practice path").assertDoesNotExist()
        }

    @Test
    fun anAutoLoopThatIsCleanSaysTheWholePieceFollowsAndATapKeepsLooping() =
        runComposeUiTest {
            var kept = 0
            val banner = ClimbBanner(ClimbStep.FixSpot(BarRange(5, 6), TempoRung.P60), 48, wholeAgain = BarRange(5, 6))
            show(stripped.copy(rung = TempoRung.P70, climb = banner), onKeepLooping = { kept++ })

            onNodeWithText("Bars 5–6 clean. Now the whole piece at 70%.")
                .assertHasClickAction()
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
                .performClick()
            assertEquals(1, kept)
            onNodeWithText("Play it").assertDoesNotExist()
        }

    @Test
    fun aOneBarAutoLoopNamesTheBar() =
        runComposeUiTest {
            val banner = ClimbBanner(ClimbStep.FixSpot(BarRange(5, 5), TempoRung.P60), 48, wholeAgain = BarRange(5, 5))
            show(stripped.copy(rung = TempoRung.WAIT, climb = banner))

            onNodeWithText("Bar 5 clean. Now the whole piece, at your own pace.").assertExists()
        }

    @Test
    fun aPreparedRepairLineShowsInTheStripOnly() =
        runComposeUiTest {
            show(
                stripped.copy(
                    phase = RunPhase.PREPARED,
                    repair = RepairBanner.Slips(BarRange(5, 6), 60),
                ),
            )

            onAllNodesWithText("Slips in bars 5–6. Loop them at 60 %.").assertCountEquals(1)
        }
}
