package pianoanchor.feature.practice

import pianoanchor.core.model.MidiNote
import pianoanchor.core.model.RunMode
import pianoanchor.engine.content.Passages
import pianoanchor.engine.matcher.TempoRung
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class PracticeStateTest {
    private val start = PracticeState.start(Passages.CDE) // 4/4 at 80 BPM
    private val c4 = MidiNote(60)

    @Test
    fun `step views must match the passage's steps`() {
        assertFailsWith<IllegalArgumentException> { start.copy(steps = start.steps.drop(1)) }
    }

    @Test
    fun `the count-in beat counts 1 to 4 over a 4 4 bar`() {
        val timed = start.copy(rung = TempoRung.P100, phase = RunPhase.COUNT_IN)

        assertEquals(listOf(1, 2, 3, 4), (1..4).map { timed.copy(beat = it).countInBeat })
        assertEquals(4, timed.countInBeats)
    }

    @Test
    fun `at 48 BPM the count-in is two bars, each counting from 1`() {
        val slow = start.copy(rung = TempoRung.P60) // 60 % of 80 BPM

        assertEquals(8, slow.countInBeats)
    }

    @Test
    fun `there is no count-in beat outside the count-in or before its first click`() {
        val timed = start.copy(rung = TempoRung.P100)

        assertNull(timed.copy(phase = RunPhase.COUNT_IN, beat = 0).countInBeat)
        assertNull(timed.copy(phase = RunPhase.PLAYING, beat = 2).countInBeat)
        assertNull(timed.copy(phase = RunPhase.READY, beat = 0).countInBeat)
        assertEquals(0, start.countInBeats) // wait mode has none
    }

    @Test
    fun `the first keys glow during the count-in only`() {
        val timed = start.copy(rung = TempoRung.P100)

        assertEquals(emptySet(), timed.glowKeys)
        assertEquals(setOf(c4), timed.copy(phase = RunPhase.COUNT_IN, beat = 1).glowKeys)
        assertEquals(setOf(c4), timed.copy(phase = RunPhase.COUNT_IN, beat = 4).glowKeys)
        assertEquals(emptySet(), timed.copy(phase = RunPhase.PLAYING, beat = 1).glowKeys)
    }

    @Test
    fun `the count-in glow shows even with the band off but not in an unaided, sight-reading or perform run`() {
        val counting = start.copy(rung = TempoRung.P100, phase = RunPhase.COUNT_IN, beat = 1, hintVisible = false)

        assertEquals(setOf(c4), counting.glowKeys)
        assertEquals(emptySet(), counting.copy(unaided = true).glowKeys)
        assertEquals(emptySet(), counting.copy(sightReading = true).glowKeys)
        assertEquals(emptySet(), counting.copy(mode = RunMode.PERFORM).glowKeys)
        assertEquals(emptySet(), counting.copy(mode = RunMode.MEMORY).glowKeys)
    }

    @Test
    fun `wait mode scrolls to the waiting step, and to the demo step while listening`() {
        assertEquals(StaffScroll.Wait(2), start.copy(currentStep = 2).scroll)
        assertEquals(StaffScroll.Wait(1), start.copy(listening = true, demoStep = 1).scroll)
    }

    @Test
    fun `a timed run waits ready until it arms and keeps its last position after it ends`() {
        val timed = start.copy(rung = TempoRung.P60)
        val clock = StaffScroll.Timed(anchorNanos = 1, startNanos = 2, beatNanos = 3)

        assertEquals(StaffScroll.Ready, timed.scroll)
        assertEquals(clock, timed.copy(runClock = clock).scroll)
        assertEquals(StaffScroll.Ended(12.5), timed.copy(runClock = StaffScroll.Ended(12.5)).scroll)
        assertEquals(StaffScroll.Wait(0), timed.copy(rung = TempoRung.WAIT, runClock = clock).scroll)
    }

    @Test
    fun `a memory run shows verdicts but no Hint button, no Listen button and no Unit 0 glow`() {
        val memory = start.copy(mode = RunMode.MEMORY, canListen = true, staffHidden = true)

        assertEquals(true, memory.memory)
        assertEquals(true, memory.showsVerdicts)
        assertEquals(false, memory.showsHintButton)
        assertEquals(false, memory.showsListen)
        assertEquals(emptySet(), memory.glowKeys)
        assertEquals(true, memory.copy(mode = RunMode.PRACTICE).showsListen)
        assertEquals(true, memory.copy(mode = RunMode.PRACTICE).showsHintButton)
        assertEquals(false, memory.copy(mode = RunMode.PERFORM).showsHintButton)
        assertEquals(false, memory.copy(mode = RunMode.PERFORM).showsVerdicts)
    }
}
