package pianoanchor.engine.lesson

import pianoanchor.core.model.TimeSignature
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class RhythmCountTest {
    @Test
    fun `eighths are counted one and two and`() = assertEquals("1 & 2 & 3 & 4 &", rhythmCount(List(8) { 480 }))

    @Test
    fun `a pair among quarters skips the empty halves`() =
        assertEquals("1 2 3 & 4", rhythmCount(listOf(960, 960, 480, 480, 960)))

    @Test
    fun `a dotted quarter is held through the next beat`() =
        assertEquals("1 (2) & 3", rhythmCount(listOf(1440, 480, 1920)))

    @Test
    fun `the beat numbers start again after four`() = assertEquals("1 2 3 4 1", rhythmCount(List(5) { 960 }))

    @Test
    fun `no lengths cannot be counted`() {
        assertFailsWith<IllegalArgumentException> { rhythmCount(emptyList()) }
    }

    @Test
    fun `lengths shorter than an eighth cannot be counted`() {
        assertFailsWith<IllegalArgumentException> { rhythmCount(listOf(240, 240, 480)) }
    }

    @Test
    fun `a zero length cannot be counted`() {
        assertFailsWith<IllegalArgumentException> { rhythmCount(listOf(0, 480)) }
    }

    @Test
    fun `six-eight dotted quarters count every eighth`() =
        assertEquals(
            "1 (2) (3) 4 (5) (6) 1 (2) (3) 4",
            rhythmCount(List(4) { 1440 }, TimeSignature(6, 8)),
        )

    @Test
    fun `six-eight long-short`() =
        assertEquals(
            "1 (2) 3 4 (5) 6 1",
            rhythmCount(listOf(960, 480, 960, 480, 1440), TimeSignature(6, 8)),
        )

    @Test
    fun `three-four wraps after three`() = assertEquals("1 2 3 1", rhythmCount(List(4) { 960 }, TimeSignature(3, 4)))

    @Test
    fun `two-two counts half-note beats and quarter half-beats`() {
        assertEquals("1 2 & 1", rhythmCount(listOf(1920, 960, 960, 1920), TimeSignature(2, 2)))
        assertEquals("1 (2) & 1", rhythmCount(listOf(2880, 960, 1920), TimeSignature(2, 2)))
    }

    @Test
    fun `three-eight counts eighth-note beats and sixteenth half-beats`() {
        assertEquals("1 2 3", rhythmCount(List(3) { 480 }, TimeSignature(3, 8)))
        assertEquals("1 2 & 3", rhythmCount(listOf(480, 240, 240, 480), TimeSignature(3, 8)))
        assertEquals("1 (2) 3 1", rhythmCount(listOf(960, 480, 480), TimeSignature(3, 8)))
    }
}
