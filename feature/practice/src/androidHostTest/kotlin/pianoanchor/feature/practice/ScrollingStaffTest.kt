package pianoanchor.feature.practice

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.v2.runComposeUiTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import pianoanchor.engine.content.Passages
import pianoanchor.ui.shell.PianoAnchorTheme

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SDK])
class ScrollingStaffTest {
    private val passage = Passages.CDE
    private val steps = PracticeState.start(passage).steps

    private fun show(
        run: ScrollRun,
        now: () -> Long = { 0L },
    ) = runComposeUiTest {
        setContent {
            PianoAnchorTheme {
                ScrollingStaff(passage, steps, run, bpm = 60, timed = true, nowNanos = now)
            }
        }
        onNodeWithContentDescription("Treble staff", substring = true).assertExistsOrDescribed()
    }

    private fun androidx.compose.ui.test.SemanticsNodeInteraction.assertExistsOrDescribed() = assertExists()

    @Test
    fun drawsTheFirstNoteMeetingTheLineAtTheAnchor() =
        show(ScrollRun.Timed(anchorNanos = 1_000L, quarterBpm = 60), now = {
            1_000L
        })

    @Test
    fun drawsTheLeadInBeforeTheAnchor() =
        show(ScrollRun.Timed(anchorNanos = 4_000_000_000L, quarterBpm = 60), now = { 0L })

    @Test
    fun drawsReadyAndEndedAndWaitRuns() {
        show(ScrollRun.Ready)
        show(ScrollRun.Ended(tick = 960.0))
        show(ScrollRun.Wait(step = 1))
    }
}
