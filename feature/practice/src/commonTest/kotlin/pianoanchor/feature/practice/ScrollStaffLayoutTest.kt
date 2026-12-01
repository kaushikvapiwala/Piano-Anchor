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
    fun `a pickup uses the padded timebase and ends at the first bar line`() {
        val music = passage(3 * Q, 4 * Q, 5 * Q, 6 * Q, 7 * Q).copy(pickupTicks = Q)
        val layout = scrollStaffLayout(music, quarterBpm = 60, viewWidthDp = VIEW)
        val onset = 3.0 * Q

        assertTrue(layout.barLineX.single() in layout.noteX[0]..layout.noteX[1])
        assertNear(layout.noteX.first(), layout.x(onset))
        assertNear(layout.lineX, layout.noteX.first() - layout.scrollDp(StaffPosition.Timed(onset)))
    }

    @Test
    fun `x is linear in ticks from the start`() {
        val layout = scrollStaffLayout(passage(0, Q, 3 * Q), quarterBpm = 60, viewWidthDp = VIEW)

        assertEquals(0f, layout.noteX[0])
        assertNear(layout.noteX[1] * 3, layout.noteX[2])
        assertNear(layout.noteX[1] / Q, layout.dpPerTick)
        assertNear(layout.finalBarX, 4 * Q * layout.dpPerTick)
    }

    /** The end of the pinned clef and 4/4 time signature in C: nothing is left of it but the page colour. */
    private val pinned = CLEF_AREA_DP + TIME_SIGNATURE_AREA_DP

    @Test
    fun `the play line is a quarter of the way across the space right of the pinned signs`() {
        val layout = scrollStaffLayout(passage(0, 4 * Q), 60, VIEW)

        assertNear(pinned + 0.25f * (VIEW - pinned), layout.lineX)
    }

    @Test
    fun `three seconds of music fill the width right of the play line`() {
        // 60 BPM: three seconds are three beats.
        val layout = scrollStaffLayout(passage(0, 4 * Q, 8 * Q, time = TimeSignature(4, 4)), 60, VIEW)

        assertNear(VIEW - layout.lineX, 3 * Q * layout.dpPerTick)
    }

    @Test
    fun `rests count for the smallest gap`() {
        // A dotted quarter, an eighth rest, then a half note: only the rest makes an eighth's gap.
        val eighth = Q / 2
        val notes =
            Passage(
                "test",
                "Test",
                listOf(Step(0, setOf(ScoreNote(c4, 3 * eighth))), Step(2 * Q, setOf(ScoreNote(c4, 2 * Q)))),
                TimeSignature(4, 4),
                tempoBpm = 100,
                rights = TEST_RIGHTS,
            )
        val layout = scrollStaffLayout(notes, quarterBpm = 120, viewWidthDp = 200f)

        assertNear(MIN_GAP_DP / eighth, layout.dpPerTick)
    }

    @Test
    fun `a bar line where a rest starts sits before the rest`() {
        // One half note: bar 1 ends in a half rest, so the bar line at 4Q is where the rests start after the note.
        val notes = passage(0, 6 * Q, length = 2 * Q) // rests at 2Q (half) and 4Q (half), then the note at 6Q
        val layout = scrollStaffLayout(notes, quarterBpm = 60, viewWidthDp = VIEW)

        assertNear(4 * Q * layout.dpPerTick - MIN_GAP_DP / 2, layout.barLineX.first())
    }

    @Test
    fun `before a run arms the first note waits just inside the right edge`() {
        val layout = scrollStaffLayout(passage(0, 4 * Q), 60, VIEW)
        val scroll = layout.scrollDp(StaffPosition.Ready)

        val firstNoteOnScreen = layout.noteX[0] - scroll
        assertTrue(firstNoteOnScreen in VIEW - 24f..VIEW - 8f, "first note at $firstNoteOnScreen")
    }

    @Test
    fun `the count-in holds the staff still until the approach catches up, then note 1 meets the line on 1`() {
        val layout = scrollStaffLayout(passage(0, 4 * Q), 60, VIEW)
        val ready = layout.scrollDp(StaffPosition.Ready)

        fun at(tick: Double) = layout.scrollDp(StaffPosition.Timed(tick))

        assertEquals(ready, at(-9.0 * Q)) // arming: no jump
        assertEquals(ready, at(-7.0 * Q)) // still far off: the staff waits
        assertNear(-layout.lineX, at(0.0)) // the downbeat: note 1 on the line
        assertNear(-layout.lineX + Q * layout.dpPerTick, at(Q.toDouble())) // constant speed after
        assertTrue(at(-Q.toDouble()) > ready) // gliding in before the downbeat
    }

    @Test
    fun `a negative lead-in tick stays at ready scroll until the approach catches up`() {
        val layout = scrollStaffLayout(passage(0, 4 * Q), 60, VIEW)

        assertEquals(layout.readyScroll, layout.scrollDp(StaffPosition.Timed(-8.0 * Q)))
        assertTrue(layout.scrollDp(StaffPosition.Timed(-Q.toDouble())) > layout.readyScroll)
    }

    @Test
    fun `an ended run keeps its last position`() {
        val layout = scrollStaffLayout(passage(0, 4 * Q), 60, VIEW)

        assertNear(2 * Q * layout.dpPerTick - layout.lineX, layout.scrollDp(StaffPosition.Ended(2.0 * Q)))
    }

    @Test
    fun `wait mode uses the slide`() {
        val layout = scrollStaffLayout(passage(0, 4 * Q), 60, VIEW)

        assertEquals(42f, layout.scrollDp(StaffPosition.Wait(slidDp = 42f)))
    }

    @Test
    fun `only what is on screen is drawn`() {
        val layout = scrollStaffLayout(passage(*IntArray(64) { it * 4 * Q }), quarterBpm = 60, viewWidthDp = VIEW)
        val visible = layout.visibleRange(scrollDp = 0f)

        assertTrue(layout.noteX[0] in visible)
        assertTrue(layout.noteX[63] !in visible)
        assertTrue(VIEW in visible) // a margin past the right edge
    }

    @Test
    fun `a faster tempo shows the same seconds in the same width`() {
        val slow = scrollStaffLayout(passage(0, 4 * Q), quarterBpm = 60, viewWidthDp = VIEW)
        val fast = scrollStaffLayout(passage(0, 4 * Q), quarterBpm = 120, viewWidthDp = VIEW)

        assertNear(slow.dpPerTick / 2, fast.dpPerTick)
    }

    @Test
    fun `a dense passage is scaled up to the smallest gap`() {
        val eighth = Q / 2
        val layout =
            scrollStaffLayout(passage(0, eighth, 2 * eighth, length = eighth), quarterBpm = 120, viewWidthDp = 200f)

        assertNear(MIN_GAP_DP, layout.noteX[1] - layout.noteX[0])
        assertNear(MIN_GAP_DP, layout.noteX[2] - layout.noteX[1])
    }

    @Test
    fun `bar lines sit at the bar ticks, before the step that starts the bar`() {
        val layout =
            scrollStaffLayout(passage(0, 2 * Q, 4 * Q, 6 * Q, length = 2 * Q), quarterBpm = 60, viewWidthDp = VIEW)

        assertEquals(1, layout.barLineX.size)
        // The bar line at tick 4Q falls on the third step: it sits a half gap before it.
        assertNear(layout.noteX[2] - MIN_GAP_DP / 2, layout.barLineX[0])
        assertNear(8 * Q * layout.dpPerTick, layout.finalBarX)
    }

    @Test
    fun `a bar line inside a note is at its tick`() {
        val layout = scrollStaffLayout(passage(0, length = 6 * Q), quarterBpm = 60, viewWidthDp = VIEW)

        assertNear(4 * Q * layout.dpPerTick, layout.barLineX.single())
    }

    @Test
    fun `a long passage is not squeezed to the view`() {
        val layout = scrollStaffLayout(passage(*IntArray(64) { it * 4 * Q }), quarterBpm = 60, viewWidthDp = VIEW)

        assertTrue(layout.finalBarX > 10 * VIEW)
        assertEquals(64, layout.noteX.size)
    }

    @Test
    fun `the painter's layout carries the same x`() {
        val layout = scrollStaffLayout(passage(0, Q), quarterBpm = 60, viewWidthDp = VIEW)

        assertEquals(layout.noteX, layout.asStaffLayout().noteX)
        assertEquals(layout.x(2.0 * Q).toDouble(), 2.0 * Q * layout.dpPerTick, 0.01)
    }

    @Test
    fun `still start puts the marker on the line`() {
        val layout = scrollStaffLayout(passage(0, Q, 2 * Q), quarterBpm = 60, viewWidthDp = VIEW)
        val scroll = layout.stillStartDp(0.0)

        assertNear(layout.lineX, layout.x(0.0) - scroll)
    }

    @Test
    fun `no turn before the fraction`() {
        val layout = scrollStaffLayout(passage(0, 4 * Q), quarterBpm = 60, viewWidthDp = VIEW)
        val startScroll = layout.stillStartDp(0.0)
        // Pick a tick whose marker sits just before STILL_STAFF_TURN_FRACTION * VIEW.
        val limitX = 0.85f * VIEW + startScroll
        val tickBefore = ((limitX - 1f) / layout.dpPerTick).toDouble()

        assertEquals(startScroll, layout.stillScrollDp(startScroll, tickBefore))
    }

    @Test
    fun `a turn at the fraction brings the marker to lineX`() {
        val layout = scrollStaffLayout(passage(0, 4 * Q, 8 * Q), quarterBpm = 60, viewWidthDp = VIEW)
        val startScroll = layout.stillStartDp(0.0)
        val limitX = 0.85f * VIEW + startScroll
        val tickPast = ((limitX + 1f) / layout.dpPerTick).toDouble()

        val turned = layout.stillScrollDp(startScroll, tickPast)

        assertNear(layout.lineX, layout.x(tickPast) - turned)
    }

    @Test
    fun `a jump of two pages in one frame turns once to the marker`() {
        val layout = scrollStaffLayout(passage(0, 16 * Q), quarterBpm = 60, viewWidthDp = VIEW)
        val startScroll = layout.stillStartDp(0.0)
        val farTick = 12.0 * Q

        val turned = layout.stillScrollDp(startScroll, farTick)

        assertNear(layout.lineX, layout.x(farTick) - turned)
    }

    @Test
    fun `the lead-in marker reaches the first note at tick 0`() {
        val layout = scrollStaffLayout(passage(0, 4 * Q), quarterBpm = 60, viewWidthDp = VIEW)
        val leadInStart = -4.0 * Q
        var pageScroll = layout.stillStartDp(leadInStart)

        assertNear(layout.lineX, layout.x(leadInStart) - pageScroll)
        for (pulse in 1..4) {
            pageScroll = layout.stillScrollDp(pageScroll, leadInStart + pulse * Q)
        }
        val markerAtTickZero = layout.x(0.0) - pageScroll
        assertTrue(markerAtTickZero >= layout.lineX - TOLERANCE && markerAtTickZero <= 0.85f * VIEW + TOLERANCE)
        assertEquals(layout.noteX[0] - pageScroll, markerAtTickZero)
    }
}
