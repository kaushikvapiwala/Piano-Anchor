package pianoanchor.engine.matcher

import pianoanchor.core.model.ChordMark
import pianoanchor.core.model.ChordQuality
import pianoanchor.core.model.Passage
import pianoanchor.core.model.TimeSignature
import pianoanchor.core.model.tones
import pianoanchor.engine.content.NoteText
import pianoanchor.testing.TEST_RIGHTS
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private val TIME = TimeSignature(4, 4)

/** A lead sheet: melody E4 G4 | A4 C5, C major from tick 960 and F major from the second bar. */
internal fun leadSheet(free: Boolean = true) =
    Passage(
        "test:lead",
        "Lead sheet",
        NoteText.parse("E4h G4h A4h C5h", TIME),
        TIME,
        80,
        TEST_RIGHTS,
        chords = listOf(ChordMark(0, 0, ChordQuality.MAJOR), ChordMark(TIME.barTicks, 5, ChordQuality.MAJOR)),
        freeLeftHand = free,
    )

class ChordFitTest {
    private val lead = leadSheet()

    @Test
    fun `split is one under the lowest melody note`() = assertEquals(63, ChordFit.split(lead))

    @Test
    fun `C and E fit C, F does not`() {
        assertTrue(ChordFit.fits(lead, 48, 0))
        assertTrue(ChordFit.fits(lead, 52, 0))
        assertFalse(ChordFit.fits(lead, 53, 0))
        assertTrue(ChordFit.fits(lead, 53, TIME.barTicks))
    }

    @Test
    fun `A minor has C natural, E major has G sharp`() {
        assertEquals(setOf(9, 0, 4), ChordMark(0, 9, ChordQuality.MINOR).tones())
        assertEquals(setOf(4, 8, 11), ChordMark(0, 4, ChordQuality.MAJOR).tones())
        assertEquals(setOf(7, 11, 2, 5), ChordMark(0, 7, ChordQuality.DOMINANT_7).tones())
    }

    @Test
    fun `chordAt follows the marks`() {
        val late =
            lead.copy(
                chords = listOf(ChordMark(960, 0, ChordQuality.MAJOR), ChordMark(3840, 7, ChordQuality.MAJOR)),
            )
        assertNull(ChordFit.chordAt(late, 0))
        assertNull(ChordFit.spanAt(late, 0))
        assertFalse(ChordFit.fits(late, 48, 0))
        assertEquals(0, ChordFit.chordAt(late, 960)?.root)
        assertEquals(7, ChordFit.chordAt(late, 5000)?.root)
        assertEquals(1, ChordFit.spanAt(late, 3840))
    }

    @Test
    fun `a span with only misfits is empty`() {
        assertEquals(listOf(0), ChordFit.emptySpans(lead, listOf(49 to 0, 53 to TIME.barTicks)))
    }

    @Test
    fun `one fitting onset fills a span`() {
        assertEquals(listOf(1), ChordFit.emptySpans(lead, listOf(49 to 0, 52 to 100)))
        assertEquals(emptyList(), ChordFit.emptySpans(lead, listOf(48 to 0, 53 to TIME.barTicks)))
    }

    @Test
    fun `spansIn lists the span at the start and the marks inside the range`() {
        val bar = TIME.barTicks
        assertEquals(listOf(0), ChordFit.spansIn(lead, 0, bar))
        assertEquals(listOf(0, 1), ChordFit.spansIn(lead, 0, bar + 1))
        assertEquals(listOf(0, 1), ChordFit.spansIn(lead, 0, null))
        assertEquals(listOf(1), ChordFit.spansIn(lead, bar, null))
    }
}

class ChordFitNearTest {
    private val lead = leadSheet()

    @Test fun `an F just before the change counts for F`() =
        assertEquals(1, ChordFit.fittingSpanNear(lead, 53, 3840 - 50, earlyTicks = 115))

    @Test fun `without the allowance it is a misfit`() =
        assertNull(ChordFit.fittingSpanNear(lead, 53, 3840 - 50, earlyTicks = 0))

    @Test fun `too early is still a misfit`() =
        assertNull(
            ChordFit.fittingSpanNear(lead, 53, 3840 - 200, earlyTicks = 115),
        )

    @Test fun `a note in neither chord is a misfit even just before the change`() =
        assertNull(ChordFit.fittingSpanNear(lead, 49, 3840 - 50, earlyTicks = 115))

    @Test fun `a tone of the current chord keeps its span`() =
        assertEquals(0, ChordFit.fittingSpanNear(lead, 48, 3840 - 50, earlyTicks = 115))

    @Test fun `an early F fills the F span`() =
        assertEquals(listOf(0), ChordFit.emptySpans(lead, listOf(53 to 3790), earlyTicks = 115))

    @Test fun `a tone both chords share fills both spans just before the change`() =
        assertEquals(emptyList(), ChordFit.emptySpans(lead, listOf(48 to 3790), earlyTicks = 115))

    @Test fun `a misfit just before the change fills no span`() =
        assertEquals(listOf(0, 1), ChordFit.emptySpans(lead, listOf(49 to 3790), earlyTicks = 115))

    @Test fun `ninety milliseconds at 80 BPM is 115 ticks`() = assertEquals(115, ChordFit.earlyTicks(781_250.0))

    @Test fun `a chord is near when it sounds or a mark is close after`() {
        val late = lead.copy(chords = listOf(ChordMark(3840, 0, ChordQuality.MAJOR)))
        assertTrue(ChordFit.chordNear(late, 4000, 0))
        assertTrue(ChordFit.chordNear(late, 3790, 115))
        assertFalse(ChordFit.chordNear(late, 3790, 0))
        assertFalse(ChordFit.chordNear(late, 0, 115))
    }
}
