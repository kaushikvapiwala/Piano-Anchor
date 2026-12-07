package pianoanchor.feature.practice

import pianoanchor.core.model.MidiNote
import pianoanchor.engine.content.Curriculum
import pianoanchor.engine.content.Passages
import pianoanchor.engine.matcher.TempoRung
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NoteLaneTest {
    private val twos = checkNotNull(Curriculum.passage("builtin:twos-and-threes"))
    private val march = checkNotNull(Curriculum.passage("builtin:middle-c-march"))

    @Test
    fun `C4 in a one-octave passage reads C`() {
        val show = laneOctaveRule(march)

        assertEquals("C", laneLabel(listOf(MidiNote(60)), show))
    }

    @Test
    fun `A#5 in Twos and threes reads A♯5`() {
        val show = laneOctaveRule(twos)

        assertEquals("A♯5", laneLabel(listOf(MidiNote(82)), show))
        assertEquals("C♯", laneLabel(listOf(MidiNote(61)), show))
    }

    @Test
    fun `an octave passage names the octave of every C and nothing else inside C4 to B4`() {
        val show = laneOctaveRule(twos)

        assertTrue(show(MidiNote(72)))
        assertFalse(show(MidiNote(62)))
    }

    @Test
    fun `chord C E G reads C E G low to high`() {
        val show = laneOctaveRule(march)

        assertEquals("C E G", laneLabel(listOf(MidiNote(67), MidiNote(60), MidiNote(64)), show))
    }

    @Test
    fun `blocks are one per step and a long note in a wide block is held`() {
        val layout = scrollStaffLayout(Passages.CDE, 60, 360f)
        val blocks = laneBlocks(Passages.CDE, layout, laneOctaveRule(Passages.CDE))

        assertEquals(3, blocks.size)
        assertEquals(listOf("C", "D", "E"), blocks.map { it.label })
        assertTrue(blocks.last().held)
        assertFalse(blocks.first().held)
    }

    @Test
    fun `a rest of a quarter or more is a bar`() {
        val layout = scrollStaffLayout(twos, 60, 360f)

        assertEquals(1, laneRests(twos, layout).size)
        assertTrue(laneRests(march, scrollStaffLayout(march, 60, 360f)).isEmpty())
    }

    private fun lead(
        passage: pianoanchor.core.model.Passage,
        pulses: Int,
        left: Int,
    ) = PracticeState
        .start(passage)
        .copy(
            staffHidden = true,
            phase = RunPhase.COUNT_IN,
            rung = TempoRung.P60,
            countInPulses = pulses,
            countInLeft = left,
        ).countInView

    @Test
    fun `countInView counts 8 clicks at 36 BPM in 2 bars`() {
        val rings = (8 downTo 1).map { checkNotNull(lead(march, 8, it)) }

        assertEquals((1..8).toList(), rings.map { it.click })
        assertTrue(rings.all { it.clicks == 8 })
        assertEquals(listOf(4, 3, 2, 1, 4, 3, 2, 1), rings.map { it.beatsLeftInBar })
    }

    @Test
    fun `a 6 8 lead-in rings 2, 1`() {
        val sixEight = Curriculum.passages.first { it.timeSignature.beats == 6 && it.timeSignature.beatUnit == 8 }

        assertEquals(listOf(2, 1), (2 downTo 1).map { checkNotNull(lead(sixEight, 2, it)).beatsLeftInBar })
    }

    @Test
    fun `no count-in view outside a staffless lead-in`() {
        val state = PracticeState.start(march).copy(rung = TempoRung.P60, countInPulses = 4, countInLeft = 3)

        assertNull(state.countInView)
        assertNull(state.copy(staffHidden = true, phase = RunPhase.PLAYING).countInView)
    }

    @Test
    fun `line prompt shows on a staffHidden timed rung until the first onset`() {
        val state = PracticeState.start(march).copy(staffHidden = true, rung = TempoRung.P60, phase = RunPhase.COUNT_IN)

        assertTrue(state.showsLinePrompt)
        assertTrue(state.copy(phase = RunPhase.PLAYING, positionTicks = -10.0).showsLinePrompt)
        assertFalse(state.copy(phase = RunPhase.PLAYING, positionTicks = 10.0).showsLinePrompt)
    }

    @Test
    fun `a long block stays drawn while its start has scrolled out of view`() {
        val view = 300f..700f

        assertTrue(inView(x = 0f, width = 400f, visible = view))
        assertTrue(inView(x = 650f, width = 100f, visible = view))
        assertFalse(inView(x = 0f, width = 200f, visible = view))
        assertFalse(inView(x = 750f, width = 100f, visible = view))
    }
}
