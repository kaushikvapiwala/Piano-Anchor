package pianoanchor.engine.lesson

import pianoanchor.core.model.Passage
import pianoanchor.core.model.PlayedNote
import pianoanchor.core.model.TICKS_PER_QUARTER
import pianoanchor.core.model.TimeSignature
import pianoanchor.engine.analysis.PerformanceAnalyser
import pianoanchor.engine.analysis.TempoReference
import pianoanchor.engine.content.NoteText
import pianoanchor.testing.TEST_RIGHTS
import kotlin.math.roundToLong
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class RestEntriesTest {
    private val time = TimeSignature(4, 4)
    private val bpm = 66
    private val slip = 150_000_000L

    private fun passage(text: String) =
        Passage("rest", "Rest entry", NoteText.parse(text, time), time, bpm, TEST_RIGHTS)

    private fun analyse(
        music: Passage,
        shifts: Map<Int, Long>,
        missed: Set<Int>,
    ) = PerformanceAnalyser.analyse(
        music,
        music.steps.mapIndexedNotNull { index, step ->
            if (index in missed) return@mapIndexedNotNull null
            val at = (60_000_000_000.0 * step.onsetTicks / (bpm * TICKS_PER_QUARTER)).roundToLong()
            val down = at + shifts.getOrElse(index) { 0L } + slip
            PlayedNote(step.pitches.single(), 80, down, down + slip, down + slip)
        },
        TempoReference.Target(bpm, slip),
    )

    private fun entry(
        shifts: Map<Int, Long> = emptyMap(),
        missed: Set<Int> = emptySet(),
    ): RestEntry? {
        val music = passage("C4q E4q rq G4q | E4q rq C4h")
        return RestEntries.firstSlip(music, analyse(music, shifts, missed))
    }

    @Test fun onTimeEntriesHaveNoSlip() = assertNull(entry())

    @Test fun theFirstEntryWasEarly() = assertEquals(RestEntry(1, EntrySlip.EARLY), entry(mapOf(2 to -slip, 4 to slip)))

    @Test fun theSecondEntryWasLate() = assertEquals(RestEntry(2, EntrySlip.LATE), entry(mapOf(4 to slip)))

    @Test fun aMissingEntryIsReported() = assertEquals(RestEntry(1, EntrySlip.MISSED), entry(missed = setOf(2)))

    @Test fun aSlipAwayFromARestIsIgnored() = assertNull(entry(mapOf(1 to slip)))

    @Test fun aWholeBarRestDoesNotMakeTheNextDownbeatARestEntry() {
        val music = passage("rw | C4w")
        assertNull(RestEntries.firstSlip(music, analyse(music, mapOf(0 to slip), emptySet())))
    }

    @Test fun searchStopsWhenNoSeedContainsAnEntry() {
        val music = passage("C4w")
        val tried = mutableListOf<Long>()
        val result =
            firstRestPhrase(2L) {
                tried.add(it)
                music
            }
        assertNull(result)
        assertEquals(List(pianoanchor.engine.Tunables.SKILL_CHECK_SEED_TRIES) { 2L + it }, tried)
    }
}
