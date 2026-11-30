package pianoanchor.feature.practice

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import pianoanchor.core.model.RunMode
import pianoanchor.engine.content.Passages
import pianoanchor.engine.matcher.TempoRung
import pianoanchor.ui.shell.PianoAnchorTheme
import kotlin.test.assertEquals

/** The Memory mode switch, score description and return to Practice. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [SDK], qualifiers = "w915dp-h412dp-land")
class PracticeScreenMemoryTest {
    private fun ComposeUiTest.show(state: PracticeState) =
        setContent {
            PianoAnchorTheme { PracticeScreen(state, {}, {}, {}, {}, {}) }
        }

    @Test
    fun memoryIsDisabledUntilAPieceHasACleanRunAndSaysWhy() =
        runComposeUiTest {
            show(PracticeState.start(Passages.CDE).copy(rung = TempoRung.P70))

            onNodeWithContentDescription("Play it with the notes first").assertIsNotEnabled()
        }

    @Test
    fun memoryIsOpenAndSelectedWhenTheStateSaysSo() =
        runComposeUiTest {
            val picked = mutableListOf<RunMode>()
            val open = PracticeState.start(Passages.CDE).copy(memoryOpen = true)
            setContent {
                PianoAnchorTheme { PracticeScreen(open, {}, {}, {}, {}, {}, onSelectMode = { picked += it }) }
            }

            onNodeWithContentDescription("Memory").performClick()

            assertEquals(listOf(RunMode.MEMORY), picked)
        }

    @Test
    fun aMemoryRunHasNoHintButtonAndItsStaffNamesNoNote() =
        runComposeUiTest {
            show(PracticeState.start(Passages.CDE).copy(mode = RunMode.MEMORY, memoryOpen = true))

            onNodeWithContentDescription("Show hint").assertDoesNotExist()
            onNodeWithContentDescription("Memory").assertIsSelected()
            onNodeWithText("Memory · wait mode").assertExists()
            onNodeWithContentDescription("Treble staff, 4/4. Play it from memory.").assertExists()
        }

    @Test
    fun aTimedMemoryRunNamesItsTempo() =
        runComposeUiTest {
            show(PracticeState.start(Passages.CDE).copy(mode = RunMode.MEMORY, rung = TempoRung.P60))

            onNodeWithText("Memory · 48 BPM").assertExists()
        }

    @Test
    fun theStuckLineOffersPractice() =
        runComposeUiTest {
            val picked = mutableListOf<RunMode>()
            val stuck =
                PracticeState
                    .start(
                        Passages.CDE,
                    ).copy(mode = RunMode.MEMORY, memoryOpen = true, memoryStuck = true)
            setContent {
                PianoAnchorTheme { PracticeScreen(stuck, {}, {}, {}, {}, {}, onSelectMode = { picked += it }) }
            }

            onNodeWithText("Stuck? Back to Practice to see the notes.").assertExists()
            onNodeWithText("Back to Practice").performClick()

            assertEquals(listOf(RunMode.PRACTICE), picked)
        }

    @Test
    fun noStuckLineUnlessStuck() =
        runComposeUiTest {
            show(PracticeState.start(Passages.CDE).copy(mode = RunMode.MEMORY, memoryOpen = true))

            onNodeWithText("Stuck? Back to Practice to see the notes.").assertDoesNotExist()
        }
}
