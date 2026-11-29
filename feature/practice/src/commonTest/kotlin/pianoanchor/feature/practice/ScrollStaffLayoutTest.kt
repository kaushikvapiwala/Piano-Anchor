package pianoanchor.feature.practice

import pianoanchor.core.model.MidiNote
import pianoanchor.core.model.Passage
import pianoanchor.core.model.ScoreNote
import pianoanchor.core.model.Step
import pianoanchor.core.model.TICKS_PER_QUARTER
import pianoanchor.core.model.TimeSignature
import pianoanchor.testing.TEST_RIGHTS
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val Q = TICKS_PER_QUARTER
private const val VIEW = 800f
private const val TOLERANCE = 0.01f

class ScrollStaffLayoutTest {
    private val c4 = MidiNote(60)

    private fun passage(
        vararg onsets: Int,
        length: Int = Q,
        time: TimeSignature = TimeSignature(4, 4),
    ) = Passage(
        "test",
        "Test",
        onsets.map { Step(it, setOf(ScoreNote(c4, length))) },
        time,
        tempoBpm = 100,
        rights = TEST_RIGHTS,
    )

    private fun assertNear(
        expected: Float,
        actual: Float,
    ) = assertTrue(abs(expected - actual) < TOLERANCE, "expected $expected, was $actual")

    @Test
    fun `x is linear in ticks from the start`() {
        val layout = scrollStaffLayout(passage(0, Q, 3 * Q), bpm = 60, viewWidthDp = VIEW)

        assertEquals(0f, layout.noteX[0])
        assertNear(layout.noteX[1] * 3, layout.noteX[2])
        assertNear(layout.noteX[1] / Q, layout.dpPerTick)
        assertNear(layout.finalBarX, 4 * Q * layout.dpPerTick)
    }

    @Test
    fun `three seconds of music fill the width right of the play line`() {
        // 60 BPM: three seconds are three beats; the quarters are 3 apart in ticks of 3 * Q.
        val layout = scrollStaffLayout(passage(0, 4 * Q, 8 * Q, time = TimeSignature(4, 4)), 60, VIEW)

        assertNear(VIEW * 0.75f, 3 * Q * layout.dpPerTick)
    }

    @Test
    fun `a faster tempo shows the same seconds in the same width`() {
        val slow = scrollStaffLayout(passage(0, 4 * Q), bpm = 60, viewWidthDp = VIEW)
        val fast = scrollStaffLayout(passage(0, 4 * Q), bpm = 120, viewWidthDp = VIEW)

        assertNear(slow.dpPerTick / 2, fast.dpPerTick)
    }

    @Test
    fun `a dense passage is scaled up to the smallest gap`() {
        val eighth = Q / 2
        val layout = scrollStaffLayout(passage(0, eighth, 2 * eighth, length = eighth), bpm = 120, viewWidthDp = 200f)

        assertNear(MIN_GAP_DP, layout.noteX[1] - layout.noteX[0])
        assertNear(MIN_GAP_DP, layout.noteX[2] - layout.noteX[1])
    }

    @Test
    fun `bar lines sit at the bar ticks, before the step that starts the bar`() {
        val layout = scrollStaffLayout(passage(0, 2 * Q, 4 * Q, 6 * Q, length = 2 * Q), bpm = 60, viewWidthDp = VIEW)

        assertEquals(1, layout.barLineX.size)
        // The bar line at tick 4Q falls on the third step: it sits a half gap before it.
        assertNear(layout.noteX[2] - MIN_GAP_DP / 2, layout.barLineX[0])
        assertNear(8 * Q * layout.dpPerTick, layout.finalBarX)
    }

    @Test
    fun `a bar line inside a note is at its tick`() {
        val layout = scrollStaffLayout(passage(0, length = 6 * Q), bpm = 60, viewWidthDp = VIEW)

        assertNear(4 * Q * layout.dpPerTick, layout.barLineX.single())
    }

    @Test
    fun `a long passage is not squeezed to the view`() {
        val layout = scrollStaffLayout(passage(*IntArray(64) { it * 4 * Q }), bpm = 60, viewWidthDp = VIEW)

        assertTrue(layout.finalBarX > 10 * VIEW)
        assertEquals(64, layout.noteX.size)
    }

    @Test
    fun `the painter's layout carries the same x`() {
        val layout = scrollStaffLayout(passage(0, Q), bpm = 60, viewWidthDp = VIEW)

        assertEquals(layout.noteX, layout.asStaffLayout().noteX)
        assertEquals(layout.x(2.0 * Q).toDouble(), 2.0 * Q * layout.dpPerTick, 0.01)
    }
}
