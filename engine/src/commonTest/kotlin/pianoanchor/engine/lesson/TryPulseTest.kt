package pianoanchor.engine.lesson

import pianoanchor.core.model.TimeSignature
import pianoanchor.core.model.TryCheck
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class TryPulseTest {
    private fun rhythm(
        bpm: Int,
        time: TimeSignature,
    ) = TryCheck.Rhythm(60, listOf(480, 480), bpm, timeSignature = time)

    @Test
    fun `four-four rhythm clicks quarters`() =
        assertEquals(TryPulse(90, 4), tryPulseOf(rhythm(90, TimeSignature(4, 4))))

    @Test
    fun `six-eight rhythm clicks dotted quarters twice a bar`() =
        assertEquals(TryPulse(60, 2), tryPulseOf(rhythm(90, TimeSignature(6, 8))))

    @Test
    fun `three-four rhythm clicks quarters three a bar`() =
        assertEquals(TryPulse(80, 3), tryPulseOf(rhythm(80, TimeSignature(3, 4))))

    @Test
    fun `a compound pulse tempo is rounded to the nearest whole bpm`() =
        assertEquals(TryPulse(67, 2), tryPulseOf(rhythm(100, TimeSignature(6, 8))))

    @Test
    fun `other clicked checks pulse in quarters of four`() {
        assertEquals(TryPulse(70, 4), tryPulseOf(TryCheck.Repeat(60, 4, 70)))
        assertEquals(TryPulse(70, 4), tryPulseOf(TryCheck.Hold(60, 2, 70)))
        assertEquals(TryPulse(70, 4), tryPulseOf(TryCheck.StressBeatOne(60, 2, 70)))
        assertEquals(TryPulse(70, 4), tryPulseOf(TryCheck.EvenSequence(listOf(60, 62), 70)))
    }

    @Test
    fun `a check without a click has no pulse`() = assertNull(tryPulseOf(TryCheck.Chord(setOf(60, 64))))

    @Test
    fun `a staccato check clicks at its tempo`() {
        assertEquals(TryPulse(72, 4), tryPulseOf(TryCheck.Staccato(listOf(60, 62), 72)))
    }
}
