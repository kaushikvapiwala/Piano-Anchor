package pianoanchor.engine.guidance

import pianoanchor.core.model.BarRange
import pianoanchor.core.model.ChordMark
import pianoanchor.core.model.ChordQuality
import pianoanchor.core.model.MidiNote
import pianoanchor.core.model.Slur
import pianoanchor.core.model.TICKS_PER_QUARTER
import pianoanchor.core.model.TimeSignature
import pianoanchor.testing.passageOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class PassageSliceTest {
    // 12 quarter notes in 4/4 = 3 bars; the pitch of each step is 60 + its index.
    private val passage = passageOf(*Array(12) { setOf(MidiNote(60 + it)) }, id = "test:p")

    @Test
    fun `slice keeps only the steps inside the range, rebased to tick 0`() {
        val slice = passage.slice(BarRange(2, 3))
        assertEquals((64..71).map { setOf(MidiNote(it)) }, slice.steps.map { it.pitches })
        assertEquals(List(8) { it * TICKS_PER_QUARTER }, slice.steps.map { it.onsetTicks })
    }

    @Test
    fun `slice of the first bar starts where it did`() {
        val slice = passage.slice(BarRange(1, 1))
        assertEquals(listOf(0, 960, 1920, 2880), slice.steps.map { it.onsetTicks })
    }

    @Test
    fun `only a slice including the pickup retains its length`() {
        val pickup = passage.copy(steps = passage.steps.drop(3), pickupTicks = TICKS_PER_QUARTER)
        val opening = pickup.slice(BarRange(1, 2))
        assertEquals(TICKS_PER_QUARTER, opening.pickupTicks)
        assertEquals(3 * TICKS_PER_QUARTER, opening.steps.first().onsetTicks)

        val later = pickup.slice(BarRange(2, 3))
        assertEquals(0, later.pickupTicks)
        assertEquals(0, later.steps.first().onsetTicks)
    }

    @Test
    fun `slice keeps the time signature, tempo, rights and skills and suffixes the id`() {
        val slice = passage.slice(BarRange(2, 3))
        assertEquals(TimeSignature(4, 4), slice.timeSignature)
        assertEquals(passage.tempoBpm, slice.tempoBpm)
        assertEquals(passage.rights, slice.rights)
        assertEquals(passage.skills, slice.skills)
        assertEquals("test:p#bars2-3", slice.id)
    }

    @Test
    fun `slice drops the chord line`() {
        val chorded = passage.copy(chords = listOf(ChordMark(0, 0, ChordQuality.MAJOR)))
        assertEquals(emptyList(), chorded.slice(BarRange(2, 3)).chords)
    }

    @Test
    fun `a lead sheet slice keeps its chords in range, rebased, and stays a lead sheet`() {
        val bar = TimeSignature(4, 4).barTicks
        val lead =
            passage.copy(
                freeLeftHand = true,
                chords =
                    listOf(
                        ChordMark(0, 0, ChordQuality.MAJOR),
                        ChordMark(bar + 1920, 5, ChordQuality.MAJOR),
                        ChordMark(2 * bar, 7, ChordQuality.MAJOR),
                    ),
            )

        val slice = lead.slice(BarRange(2, 2))

        assertEquals(listOf(ChordMark(0, 0, ChordQuality.MAJOR), ChordMark(1920, 5, ChordQuality.MAJOR)), slice.chords)
        assertEquals(true, slice.freeLeftHand)
    }

    @Test
    fun `a lead sheet slice with no chord left is still a free left hand`() {
        val lead = passage.copy(freeLeftHand = true, chords = listOf(ChordMark(3 * 3840, 0, ChordQuality.MAJOR)))

        val slice = lead.slice(BarRange(1, 2))

        assertEquals(emptyList(), slice.chords)
        assertEquals(true, slice.freeLeftHand)
    }

    @Test
    fun `slice outside the passage is rejected`() {
        assertFailsWith<IllegalArgumentException> { passage.slice(BarRange(4, 5)) }
    }

    private val slurred =
        passageOf(*Array(8) { setOf(MidiNote(60 + it)) }, id = "test:s").let {
            it.copy(slurs = listOf(Slur(4 * TICKS_PER_QUARTER, 7 * TICKS_PER_QUARTER)))
        }

    @Test
    fun `a slice keeps a slur inside it, rebased, and drops one outside`() {
        assertEquals(listOf(Slur(0, 3 * TICKS_PER_QUARTER)), slurred.slice(BarRange(2, 2)).slurs)
        assertEquals(emptyList(), slurred.slice(BarRange(1, 1)).slurs)
        val partial = slurred.copy(slurs = listOf(Slur(2 * TICKS_PER_QUARTER, 6 * TICKS_PER_QUARTER)))
        assertEquals(emptyList(), partial.slice(BarRange(2, 2)).slurs)
    }
}
