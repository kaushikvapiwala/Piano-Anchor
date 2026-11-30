package pianoanchor.feature.practice

import pianoanchor.engine.content.Passages
import pianoanchor.engine.matcher.RunTimebase
import pianoanchor.engine.matcher.TempoRung
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val VIEW = 800f
private const val ANCHOR = 5_000_000_000L
private const val BPM = 60

class ScrollRunTest {
    private val passage = Passages.CDE
    private val start = PracticeState.start(passage)
    private val timed = start.copy(rung = TempoRung.P60, anchorNanos = ANCHOR, quarterBpm = BPM)

    @Test
    fun `the first note meets the play line at the run's start on the shared timebase`() {
        val run = ScrollRun.Timed(ANCHOR, BPM)
        val timebase = RunTimebase(passage.timeSignature, BPM, ANCHOR, countInBars = 0)
        val layout = scrollStaffLayout(passage, BPM, VIEW)

        val scroll = layout.scrollDp(run.position(0f, timebase) { ANCHOR })

        val firstNoteOnScreen = layout.noteX[0] - scroll
        assertTrue(abs(firstNoteOnScreen - layout.lineX) < 0.01f, "first note at $firstNoteOnScreen")
    }

    @Test
    fun `wait mode puts the waiting step on the line, so it slides only when the matcher moves on`() {
        assertEquals(ScrollRun.Wait(0), start.scrollRun())
        assertEquals(ScrollRun.Wait(2), start.copy(currentStep = 2).scrollRun())
    }

    @Test
    fun `a timed run scrolls on the clock in the lead-in and the run, and stops where it ended`() {
        assertEquals(ScrollRun.Ready, timed.scrollRun())
        assertEquals(ScrollRun.Ready, timed.copy(phase = RunPhase.PREPARED).scrollRun())
        assertEquals(ScrollRun.Timed(ANCHOR, BPM), timed.copy(phase = RunPhase.COUNT_IN).scrollRun())
        assertEquals(ScrollRun.Timed(ANCHOR, BPM), timed.copy(phase = RunPhase.PLAYING).scrollRun())
        assertEquals(ScrollRun.Ended(480.0), timed.copy(phase = RunPhase.FINISHED, positionTicks = 480.0).scrollRun())
        assertEquals(ScrollRun.Ended(0.0), timed.copy(phase = RunPhase.FINISHED).scrollRun())
        assertEquals(ScrollRun.Ready, timed.copy(phase = RunPhase.PLAYING, anchorNanos = null).scrollRun())
    }
}
