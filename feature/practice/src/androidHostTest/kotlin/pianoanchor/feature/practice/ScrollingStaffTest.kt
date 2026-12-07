package pianoanchor.feature.practice

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import pianoanchor.core.model.MidiNote
import pianoanchor.core.model.Passage
import pianoanchor.core.model.ScoreNote
import pianoanchor.core.model.Step
import pianoanchor.core.model.TICKS_PER_QUARTER
import pianoanchor.core.model.TimeSignature
import pianoanchor.engine.content.Passages
import pianoanchor.engine.matcher.RunTimebase
import pianoanchor.testing.TEST_RIGHTS
import pianoanchor.ui.shell.PianoAnchorTheme
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val STAFF_WIDTH_DP = 800f
private const val STAFF_HEIGHT_DP = 196f
private const val NANOS_PER_SECOND = 1_000_000_000L

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [SDK], qualifiers = "w915dp-h412dp-land-xxhdpi")
class ScrollingStaffTest {
    private val passage = Passages.CDE
    private val steps = PracticeState.start(passage).steps

    private fun show(
        run: ScrollRun,
        now: () -> Long = { 0L },
        reduceMotion: Boolean = false,
    ) = runComposeUiTest {
        setContent {
            PianoAnchorTheme {
                ScrollingStaff(passage, steps, run, bpm = 60, timed = true, nowNanos = now, reduceMotion = reduceMotion)
            }
        }
        onNodeWithContentDescription("Treble staff", substring = true).assertExists()
    }

    private fun ComposeUiTest.staffPixels(): IntArray {
        val bitmap = onNodeWithTag(SCROLLING_STAFF_TAG).captureToImage().asAndroidBitmap()
        return IntArray(bitmap.width * bitmap.height).also {
            bitmap.getPixels(it, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        }
    }

    /** Horizontal pixel columns that differ between two frames. */
    private fun changedColumns(
        before: IntArray,
        after: IntArray,
        width: Int,
        height: Int,
    ): Set<Int> =
        buildSet {
            for (y in 0 until height) {
                val row = y * width
                for (x in 0 until width) {
                    if (before[row + x] != after[row + x]) add(x)
                }
            }
        }

    @Test
    fun drawsATimedRunAtItsAnchor() =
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

    @Test
    fun fingersAboveNotesChangeTheStaffPixels() =
        runComposeUiTest {
            var fingers by mutableStateOf(emptyMap<Int, List<Int>>())
            setContent {
                PianoAnchorTheme {
                    Box(Modifier.size(STAFF_WIDTH_DP.dp, STAFF_HEIGHT_DP.dp)) {
                        ScrollingStaff(
                            passage,
                            steps,
                            ScrollRun.Wait(0),
                            bpm = 60,
                            timed = false,
                            fingers = fingers,
                            currentStep = 0,
                            nowNanos = { 0L },
                            reduceMotion = true,
                        )
                    }
                }
            }
            val before = staffPixels()
            fingers = mapOf(0 to listOf(1), 1 to listOf(2, 3))
            waitForIdle()
            assertFalse(before.contentEquals(staffPixels()))
        }

    @Test
    fun drawsStillModeReadyEndedAndWait() {
        show(ScrollRun.Ready, reduceMotion = true)
        show(ScrollRun.Ended(tick = 960.0), reduceMotion = true)
        show(ScrollRun.Wait(step = 1), reduceMotion = true)
    }

    @Test
    fun staffDoesNotScrollBetweenFramesUntilTheTurn() =
        runComposeUiTest {
            val longPassage =
                Passage(
                    id = "test:long",
                    title = "Long",
                    steps =
                        List(12) { i ->
                            Step(i * TICKS_PER_QUARTER, setOf(ScoreNote(MidiNote(60 + i % 5), TICKS_PER_QUARTER)))
                        },
                    timeSignature = TimeSignature(4, 4),
                    tempoBpm = 60,
                    rights = TEST_RIGHTS,
                )
            val longSteps = PracticeState.start(longPassage).steps
            val anchor = 4 * NANOS_PER_SECOND
            var now by mutableLongStateOf(anchor)
            setContent {
                PianoAnchorTheme {
                    Box(Modifier.size(STAFF_WIDTH_DP.dp, STAFF_HEIGHT_DP.dp)) {
                        ScrollingStaff(
                            longPassage,
                            longSteps,
                            ScrollRun.Timed(anchor, quarterBpm = 60),
                            bpm = 60,
                            timed = true,
                            nowNanos = { now },
                            reduceMotion = true,
                        )
                    }
                }
            }
            waitForIdle()
            val frame0 = staffPixels()
            val bitmap = onNodeWithTag(SCROLLING_STAFF_TAG).captureToImage().asAndroidBitmap()
            val width = bitmap.width
            val height = bitmap.height
            val layout = scrollStaffLayout(longPassage, quarterBpm = 60, viewWidthDp = STAFF_WIDTH_DP)
            val timebase = RunTimebase(longPassage.timeSignature, 60, anchor, countInBars = 0)

            // Advance 1 beat: marker moves right within the same page, so only a narrow band around the two marker
            // positions changes; the notes themselves stay still.
            now = anchor + NANOS_PER_SECOND
            waitForIdle()
            val frame1 = staffPixels()
            val changedBeforeTurn = changedColumns(frame0, frame1, width, height)
            assertFalse(changedBeforeTurn.isEmpty())
            val page0 = layout.stillStartDp(0.0)
            val marker0Px = ((layout.x(0.0) - page0) / STAFF_WIDTH_DP * width).toInt()
            val marker1Px = ((layout.x(timebase.tickAt(now)) - page0) / STAFF_WIDTH_DP * width).toInt()
            assertTrue(
                changedBeforeTurn.all { x ->
                    kotlin.math.abs(x - marker0Px) <= 12 || kotlin.math.abs(x - marker1Px) <= 12
                },
                "expected only the marker columns ($marker0Px, $marker1Px) to change, got $changedBeforeTurn",
            )

            // Advance past STILL_STAFF_TURN_FRACTION * viewWidthDp: the page turns and many columns across the staff
            // change.
            now = anchor + 3 * NANOS_PER_SECOND
            waitForIdle()
            val frameTurn = staffPixels()
            val changedOnTurn = changedColumns(frame1, frameTurn, width, height)
            assertTrue(changedOnTurn.size > 50, "expected a full page turn redraw, changed=${changedOnTurn.size}")
        }

    @Test
    fun markerFollowsWaitVerdicts() =
        runComposeUiTest {
            val base = PracticeState.start(passage)
            var state by mutableStateOf(base)
            setContent {
                PianoAnchorTheme {
                    Box(Modifier.size(STAFF_WIDTH_DP.dp, STAFF_HEIGHT_DP.dp)) {
                        ScrollingStaff(
                            state.passage,
                            state.shownSteps,
                            state.scrollRun(),
                            bpm = 60,
                            reduceMotion = true,
                        )
                    }
                }
            }
            waitForIdle()
            val atStep0 = staffPixels()

            state =
                base.copy(
                    currentStep = 1,
                    steps =
                        base.steps.mapIndexed { i, step ->
                            step.copy(status = listOf(StepStatus.DONE, StepStatus.WAITING, StepStatus.UPCOMING)[i])
                        },
                )
            waitForIdle()
            val atStep1 = staffPixels()
            assertFalse(atStep0.contentEquals(atStep1))
        }
}
