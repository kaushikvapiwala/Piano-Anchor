package pianoanchor.engine.matcher

import pianoanchor.core.model.MidiNote
import pianoanchor.core.model.NoteOn
import pianoanchor.core.model.Passage
import pianoanchor.core.model.ScoreNote
import pianoanchor.core.model.ScoreNoteRef
import pianoanchor.core.model.Step
import pianoanchor.core.model.TICKS_PER_QUARTER
import pianoanchor.core.model.TimeSignature
import pianoanchor.testing.FakeClock
import pianoanchor.testing.passageOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

private const val Q = TICKS_PER_QUARTER
private const val MS = 1_000_000L
private const val FIRST = 5_000 * MS

class RunTimebaseTest {
    private val c4 = MidiNote(60)
    private val e4 = MidiNote(64)
    private val g4 = MidiNote(67)

    /** A passage in [time] at 120 quarter notes a minute with notes of [onsets] ticks. */
    private fun passageIn(
        time: TimeSignature,
        vararg onsets: Int,
    ): Passage =
        passageOf(setOf(c4)).copy(
            timeSignature = time,
            tempoBpm = 120,
            steps = onsets.map { Step(it, setOf(ScoreNote(c4, TICKS_PER_QUARTER))) },
        )

    @Test
    fun `the pulse is the beat unit in simple meters and the dotted quarter in compound ones`() {
        assertEquals(Pulse(Q, 4, 2), pulseOf(TimeSignature(4, 4)))
        assertEquals(Pulse(Q, 3, 2), pulseOf(TimeSignature(3, 4)))
        assertEquals(Pulse(Q * 3 / 2, 2, 3), pulseOf(TimeSignature(6, 8)))
        assertEquals(Pulse(Q * 3 / 2, 3, 3), pulseOf(TimeSignature(9, 8)))
        assertEquals(Pulse(Q * 3 / 2, 4, 3), pulseOf(TimeSignature(12, 8)))
        assertEquals(Pulse(Q / 2, 3, 2), pulseOf(TimeSignature(3, 8)))
        assertEquals(Pulse(2 * Q, 2, 2), pulseOf(TimeSignature(2, 2)))
    }

    @Test
    fun `the shown tempo is pulses a minute converted once from the stored quarter tempo`() {
        assertEquals(100, pulseBpm(TimeSignature(4, 4), 100))
        assertEquals(100, pulseBpm(TimeSignature(3, 4), 100))
        assertEquals(60, pulseBpm(TimeSignature(6, 8), 90))
        assertEquals(67, pulseBpm(TimeSignature(6, 8), 100)) // 66.67 rounds half up
        assertEquals(40, pulseBpm(TimeSignature(6, 8), 60))
    }

    @Test
    fun `the lead-in is two bars below sixty pulses a minute and one from sixty`() {
        assertEquals(2, leadInBars(59))
        assertEquals(1, leadInBars(60))
        assertEquals(1, leadInBars(120))
    }

    @Test
    fun `4-4 counts four pulses in one bar and starts a bar after the first click`() {
        val base = RunTimebase(TimeSignature(4, 4), 120, FIRST)
        assertEquals(500 * MS, base.pulseNanos)
        assertEquals(1, base.countInBars)
        assertEquals(FIRST + 2_000 * MS, base.startNanos)
        assertEquals(ClickSchedule(FIRST, 500 * MS, 4), base.click())
    }

    @Test
    fun `3-4 counts three pulses`() {
        val base = RunTimebase(TimeSignature(3, 4), 120, FIRST)
        assertEquals(FIRST + 1_500 * MS, base.startNanos)
        assertEquals(ClickSchedule(FIRST, 500 * MS, 3), base.click())
    }

    @Test
    fun `6-8 clicks two dotted quarters a bar and keeps the eighths as an option`() {
        // Quarter 120 is dotted quarter 80: a pulse is 750 ms.
        val base = RunTimebase(TimeSignature(6, 8), 120, FIRST)
        assertEquals(80, base.pulseBpm)
        assertEquals(750 * MS, base.pulseNanos)
        assertEquals(FIRST + 1_500 * MS, base.startNanos)
        assertEquals(ClickSchedule(FIRST, 750 * MS, 2), base.click())
        assertEquals(ClickSchedule(FIRST, 250 * MS, 6), base.click(subdivide = true))
        assertEquals(ClickSchedule(FIRST, 250 * MS, 8), RunTimebase(TimeSignature(4, 4), 120, FIRST).click(true))
    }

    @Test
    fun `a slow pulse counts two bars in`() {
        val slow = RunTimebase(TimeSignature(6, 8), 80, FIRST) // dotted quarter 53
        assertEquals(2, slow.countInBars)
        assertEquals(4, slow.countInPulses)
        assertEquals(FIRST + 4 * slow.pulseNanos, slow.startNanos)
        val fourFour = RunTimebase(TimeSignature(4, 4), 59, FIRST)
        assertEquals(8, fourFour.countInPulses)
        assertEquals(1, RunTimebase(TimeSignature(4, 4), 60, FIRST).countInBars)
    }

    @Test
    fun `no lead-in starts at the first beat and a negative one is refused`() {
        assertEquals(FIRST, RunTimebase(TimeSignature(4, 4), 120, FIRST, countInBars = 0).startNanos)
        assertFailsWith<IllegalArgumentException> { RunTimebase(TimeSignature(4, 4), 120, FIRST, countInBars = -1) }
    }

    @Test
    fun `position runs continuously from negative lead-in ticks through zero to later ticks`() {
        val base = RunTimebase(TimeSignature(4, 4), 120, FIRST)
        assertEquals(-4.0 * TICKS_PER_QUARTER, base.tickAt(FIRST))
        assertEquals(0.0, base.tickAt(base.startNanos))
        assertEquals(TICKS_PER_QUARTER / 2.0, base.tickAt(base.startNanos + 250 * MS))
        assertEquals(base.startNanos + 500 * MS, base.nanosAt(TICKS_PER_QUARTER))
        assertEquals(FIRST, base.nanosAt(-4 * TICKS_PER_QUARTER))
    }

    @Test
    fun `the pulse in the bar and the lead-in pulses left follow the clock`() {
        val base = RunTimebase(TimeSignature(6, 8), 120, FIRST)
        assertEquals(0, base.pulseInBar(FIRST - 1))
        assertEquals(0, base.countInPulsesLeft(FIRST - 1))
        assertEquals(1, base.pulseInBar(FIRST))
        assertEquals(2, base.countInPulsesLeft(FIRST))
        assertEquals(2, base.pulseInBar(FIRST + 750 * MS))
        assertEquals(1, base.countInPulsesLeft(FIRST + 750 * MS))
        assertEquals(1, base.pulseInBar(base.startNanos))
        assertEquals(0, base.countInPulsesLeft(base.startNanos))
    }

    @Test
    fun `the judge, the scheduler and the written onset share one anchor for each note`() {
        val time = TimeSignature(4, 4)
        val passage = passageIn(time, 0, Q, 2 * Q)
        val base = RunTimebase(time, 120, FIRST)
        val judge = TempoJudge(passage, base)
        passage.steps.forEachIndexed { i, step ->
            assertEquals(base.nanosAt(step.onsetTicks), judge.onsetNanos(i))
            assertEquals(base.startNanos + i * 500 * MS, judge.onsetNanos(i))
        }
        // The first note is due exactly when the lead-in's last pulse ends, on the click grid.
        assertEquals(FIRST + 4 * base.click().intervalNanos, judge.onsetNanos(0))
        assertEquals(0.0, judge.tickAt(judge.onsetNanos(0)))
        assertEquals(2.0 * Q, judge.tickAt(judge.onsetNanos(2)))
    }

    @Test
    fun `an initial rest keeps its place in the notated bar`() {
        // The first note is on beat 3 of bar 1 (two quarters of rest): the lead-in is not shortened for it.
        val time = TimeSignature(4, 4)
        val passage = passageIn(time, 2 * Q, 3 * Q)
        val base = RunTimebase(time, 120, FIRST)
        val judge = TempoJudge(passage, base)
        assertEquals(base.startNanos + 1_000 * MS, judge.onsetNanos(0))
        assertEquals(2.0 * Q, judge.tickAt(judge.onsetNanos(0)))
        assertEquals(FIRST + 3_000 * MS, judge.onsetNanos(0))
    }

    @Test
    fun `a pickup note in the last beat of the notated bar keeps its offset from the bar line`() {
        // A first step after tick 0 inside bar 1 (an anacrusis written as rests then a note on beat 4).
        val time = TimeSignature(4, 4)
        val passage = passageIn(time, 3 * Q, 4 * Q)
        val judge = TempoJudge(passage, RunTimebase(time, 120, FIRST))
        assertEquals(FIRST + 3_500 * MS, judge.onsetNanos(0))
        assertEquals(FIRST + 4_000 * MS, judge.onsetNanos(1))
    }

    @Test
    fun `6-8 notes fall on the same tick grid as the pulse`() {
        val time = TimeSignature(6, 8)
        val passage = passageIn(time, 0, Q / 2, Q * 3 / 2)
        val base = RunTimebase(time, 120, FIRST)
        val judge = TempoJudge(passage, base)
        assertEquals(base.startNanos + 250 * MS, judge.onsetNanos(1))
        // The second dotted-quarter pulse of the piece lands on the click one pulse after the start.
        assertEquals(base.startNanos + base.pulseNanos, judge.onsetNanos(2))
    }

    @Test
    fun `a chord is judged note by note at one written instant`() {
        val time = TimeSignature(4, 4)
        val chord = Step(0, setOf(ScoreNote(c4, Q), ScoreNote(e4, Q), ScoreNote(g4, Q)))
        val passage = passageIn(time, 0).copy(steps = listOf(chord))
        val base = RunTimebase(time, 120, FIRST)
        val judge = TempoJudge(passage, base)
        listOf(c4, e4, g4).forEach { note ->
            val verdict = judge.onNoteOn(NoteOn(base.startNanos + 10 * MS, 0, note, 80))
            assertEquals(LiveVerdict.Correct(ScoreNoteRef(0, note)), verdict)
        }
        assertEquals(LiveVerdict.Wrong(c4), judge.onNoteOn(NoteOn(base.startNanos + 20 * MS, 0, c4, 80)))
    }

    @Test
    fun `the first window opens in the lead-in and the last one closes half a gap after the last onset`() {
        val time = TimeSignature(4, 4)
        val passage = passageIn(time, 0, Q, 2 * Q)
        val base = RunTimebase(time, 120, FIRST)
        val judge = TempoJudge(passage, base)
        assertEquals(base.startNanos - 250 * MS..base.startNanos + 250 * MS, judge.window(0))
        assertEquals(base.nanosAt(2 * Q) - 250 * MS..base.nanosAt(2 * Q) + 250 * MS, judge.window(2))
        assertTrue(judge.beforeFirstWindow(base.startNanos - 251 * MS))
        assertTrue(!judge.beforeFirstWindow(base.startNanos - 250 * MS))
        // A key in the last window still counts; after it is the wrong note.
        assertEquals(
            LiveVerdict.TimingOff(ScoreNoteRef(2, c4), 250),
            judge.onNoteOn(NoteOn(base.nanosAt(2 * Q) + 250 * MS, 0, c4, 80)),
        )
        assertEquals(
            LiveVerdict.Wrong(c4),
            TempoJudge(passage, base).onNoteOn(NoteOn(base.nanosAt(2 * Q) + 251 * MS, 0, c4, 80)),
        )
    }

    @Test
    fun `a fake clock reading drives the position and the cursor from one anchor`() {
        val time = TimeSignature(3, 4)
        val passage = passageIn(time, 0, Q)
        val clock = FakeClock(FIRST)
        val base = RunTimebase(time, 120, clock.nowNanos())
        val judge = TempoJudge(passage, base)
        assertEquals(3, base.countInPulsesLeft(clock.nowNanos()))
        assertEquals(0, judge.cursorStep(clock.nowNanos()))
        clock.advanceNanos(1_500 * MS + 500 * MS)
        assertEquals(1, judge.cursorStep(clock.nowNanos()))
        assertEquals(1.0 * Q, base.tickAt(clock.nowNanos()))
        assertEquals(base.nanosAt(3 * Q), judge.endNanos)
    }
}
