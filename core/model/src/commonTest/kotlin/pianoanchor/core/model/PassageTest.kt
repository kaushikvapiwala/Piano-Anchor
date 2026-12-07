package pianoanchor.core.model

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

private val rights = Rights(RightsStatus.ORIGINAL, "test", "test", LocalDate(2026, 1, 1))

class PassageTest {
    private val c4 = MidiNote(60)
    private val e4 = MidiNote(64)
    private val g4 = MidiNote(67)
    private val fourFour = TimeSignature(4, 4)

    @Test
    fun `a finger of 1 to 5 is kept and others are rejected`() {
        assertEquals(5, ScoreNote(c4, TICKS_PER_QUARTER, finger = 5).finger)
        for (bad in listOf(0, 6)) {
            assertFailsWith<IllegalArgumentException> { ScoreNote(c4, TICKS_PER_QUARTER, finger = bad) }
        }
    }

    private fun quarter(pitch: MidiNote) = ScoreNote(pitch, TICKS_PER_QUARTER)

    private fun step(
        onset: Int,
        vararg pitches: MidiNote,
    ) = Step(onset, pitches.map(::quarter).toSet())

    private fun passage(
        steps: List<Step> = listOf(step(0, c4)),
        id: String = "builtin:c",
        timeSignature: TimeSignature = fourFour,
        tempoBpm: Int = 80,
    ) = Passage(id, "C", steps, timeSignature, tempoBpm, rights)

    @Test
    fun pitchesListsTheStepsPitches() {
        assertEquals(setOf(c4, e4, g4), step(0, c4, e4, g4).pitches)
    }

    @Test
    fun stepKeepsOnsetAndNotes() {
        val half = ScoreNote(c4, 2 * TICKS_PER_QUARTER)
        val step = Step(TICKS_PER_QUARTER, setOf(half))
        assertEquals(TICKS_PER_QUARTER, step.onsetTicks)
        assertEquals(setOf(half), step.notes)
    }

    @Test
    fun rejectsNonPositiveLength() {
        listOf(0, -1).forEach { length ->
            val e = assertFailsWith<IllegalArgumentException> { ScoreNote(c4, length) }
            assertTrue("C4" in e.message.orEmpty())
        }
    }

    @Test
    fun rejectsNegativeOnset() {
        assertFailsWith<IllegalArgumentException> { step(-1, c4) }
    }

    @Test
    fun rejectsAnEmptyStep() {
        assertFailsWith<IllegalArgumentException> { Step(0, emptySet()) }
    }

    @Test
    fun rejectsDuplicatePitchInAStep() {
        val e =
            assertFailsWith<IllegalArgumentException> {
                Step(0, setOf(ScoreNote(c4, TICKS_PER_QUARTER), ScoreNote(c4, 2 * TICKS_PER_QUARTER)))
            }
        assertTrue("same pitch" in e.message.orEmpty())
    }

    @Test
    fun rejectsOnsetsThatDoNotIncrease() {
        listOf(TICKS_PER_QUARTER, 0).forEach { second ->
            val e =
                assertFailsWith<IllegalArgumentException> {
                    passage(listOf(step(TICKS_PER_QUARTER, c4), step(second, e4)))
                }
            assertTrue("builtin:c" in e.message.orEmpty())
        }
    }

    @Test
    fun aPickupMustBeShorterThanTheBar() {
        for (ticks in listOf(-1, fourFour.barTicks)) {
            assertFailsWith<IllegalArgumentException> { passage().copy(pickupTicks = ticks) }
        }
    }

    @Test
    fun everyNoteStartsAtOrAfterThePickup() {
        val pickup = TICKS_PER_QUARTER
        assertFailsWith<IllegalArgumentException> { passage().copy(pickupTicks = pickup) }
        val first = step(fourFour.barTicks - pickup, g4)
        assertEquals(pickup, passage(listOf(first)).copy(pickupTicks = pickup).pickupTicks)
    }

    @Test
    fun acceptsIncreasingOnsets() {
        val steps = listOf(step(0, c4), step(TICKS_PER_QUARTER, e4), step(3 * TICKS_PER_QUARTER, g4))
        assertEquals(steps, passage(steps).steps)
    }

    @Test
    fun barTicksIsOneBarOfTheTimeSignature() {
        assertEquals(4 * TICKS_PER_QUARTER, fourFour.barTicks)
        assertEquals(3 * TICKS_PER_QUARTER / 2, TimeSignature(3, 8).barTicks)
    }

    @Test
    fun rejectsTimeSignatureBeatsOutOf1To32() {
        listOf(0, 33).forEach { beats -> assertFailsWith<IllegalArgumentException> { TimeSignature(beats, 4) } }
        listOf(1, 32).forEach { beats -> assertEquals(beats, TimeSignature(beats, 4).beats) }
    }

    @Test
    fun rejectsBeatUnitNotAPowerOfTwoUpTo16() {
        listOf(0, 3, 6, 32).forEach { unit -> assertFailsWith<IllegalArgumentException> { TimeSignature(4, unit) } }
        listOf(1, 2, 4, 8, 16).forEach { unit -> assertEquals(unit, TimeSignature(4, unit).beatUnit) }
    }

    @Test
    fun rejectsTempoOutside20To300() {
        listOf(MIN_TEMPO_BPM - 1, MAX_TEMPO_BPM + 1).forEach { tempo ->
            val e = assertFailsWith<IllegalArgumentException> { passage(tempoBpm = tempo) }
            assertTrue("builtin:c" in e.message.orEmpty())
        }
    }

    @Test
    fun acceptsTheTempoBounds() {
        assertEquals(20, passage(tempoBpm = MIN_TEMPO_BPM).tempoBpm)
        assertEquals(300, passage(tempoBpm = MAX_TEMPO_BPM).tempoBpm)
    }

    @Test
    fun passageKeepsItsFields() {
        val steps = listOf(step(0, c4))
        val passage = Passage("builtin:c", "C", steps, TimeSignature(3, 4), 90, rights)
        assertEquals("builtin:c", passage.id)
        assertEquals("C", passage.title)
        assertEquals(steps, passage.steps)
        assertEquals(TimeSignature(3, 4), passage.timeSignature)
        assertEquals(90, passage.tempoBpm)
        assertEquals(rights, passage.rights)
    }

    @Test
    fun passageRejectsBlankId() {
        assertFailsWith<IllegalArgumentException> { passage(id = " ") }
    }

    @Test
    fun passageRejectsNoSteps() {
        assertFailsWith<IllegalArgumentException> { passage(steps = emptyList()) }
    }

    @Test
    fun passageHasNoChordsByDefault() {
        assertTrue(passage().chords.isEmpty())
    }

    @Test
    fun passageKeepsItsChordLine() {
        val chords = listOf(ChordMark(0, 0, ChordQuality.MAJOR), ChordMark(1920, 7, ChordQuality.DOMINANT_7))
        assertEquals(chords, passage().copy(chords = chords).chords)
    }

    @Test
    fun passageRejectsUnsortedChords() {
        val chords = listOf(ChordMark(1920, 0, ChordQuality.MAJOR), ChordMark(0, 7, ChordQuality.MAJOR))
        assertFailsWith<IllegalArgumentException> { passage().copy(chords = chords) }
    }

    @Test
    fun passageRejectsTwoChordsAtTheSameOnset() {
        val chords = listOf(ChordMark(0, 0, ChordQuality.MAJOR), ChordMark(0, 7, ChordQuality.MAJOR))
        assertFailsWith<IllegalArgumentException> { passage().copy(chords = chords) }
    }

    @Test
    fun pedalSpansMayBeAdjacent() {
        val spans = listOf(PedalSpan(0, 3840), PedalSpan(3840, 7680))
        val steps = listOf(step(0, c4), step(5760, e4))
        assertEquals(spans, passage(steps).copy(pedal = spans).pedal)
        assertTrue(passage().pedal.isEmpty())
    }

    @Test
    fun pedalSpansMayNotOverlapOrBeUnsorted() {
        val steps = listOf(step(0, c4), step(5760, e4))
        assertFailsWith<IllegalArgumentException> {
            passage(steps).copy(pedal = listOf(PedalSpan(0, 3840), PedalSpan(3000, 7680)))
        }
        assertFailsWith<IllegalArgumentException> {
            passage(steps).copy(pedal = listOf(PedalSpan(3840, 7680), PedalSpan(0, 3840)))
        }
    }

    @Test
    fun pedalSpanNeedsStartBeforeEndAndNotNegative() {
        assertFailsWith<IllegalArgumentException> { PedalSpan(100, 100) }
        assertFailsWith<IllegalArgumentException> { PedalSpan(200, 100) }
        assertFailsWith<IllegalArgumentException> { PedalSpan(-1, 100) }
    }

    @Test
    fun pedalMustStayWithinThePassage() {
        assertFailsWith<IllegalArgumentException> { passage().copy(pedal = listOf(PedalSpan(0, 3841))) }
        assertEquals(1, passage().copy(pedal = listOf(PedalSpan(0, 3840))).pedal.size)
    }

    @Test
    fun aFreeLeftHandMayHaveNoChordLineOnALoop() {
        assertTrue(passage().copy(freeLeftHand = true).freeLeftHand)
        val chords = listOf(ChordMark(0, 0, ChordQuality.MAJOR))
        assertTrue(passage().copy(freeLeftHand = true, chords = chords).freeLeftHand)
    }

    private val fourQuarters = listOf(step(0, c4), step(960, e4), step(1920, g4), step(2880, e4))

    @Test
    fun `a slur must start and end on treble-staff steps`() {
        val low = listOf(step(0, MidiNote(48)), step(960, c4), step(1920, e4))
        assertFailsWith<IllegalArgumentException> { passage(low).copy(slurs = listOf(Slur(0, 1920))) }
        assertFailsWith<IllegalArgumentException> { passage(low).copy(slurs = listOf(Slur(960, 1500))) }
        assertEquals(listOf(Slur(960, 1920)), passage(low).copy(slurs = listOf(Slur(960, 1920))).slurs)
        assertTrue(passage().slurs.isEmpty())
    }

    @Test
    fun `slurs must not overlap`() {
        val e =
            assertFailsWith<IllegalArgumentException> {
                passage(fourQuarters).copy(slurs = listOf(Slur(0, 1920), Slur(960, 2880)))
            }
        assertTrue("builtin:c" in e.message.orEmpty())
        assertFailsWith<IllegalArgumentException> {
            passage(fourQuarters).copy(slurs = listOf(Slur(1920, 2880), Slur(0, 960)))
        }
        assertEquals(2, passage(fourQuarters).copy(slurs = listOf(Slur(0, 960), Slur(960, 1920))).slurs.size)
    }

    @Test
    fun `a slur past the end is refused`() {
        assertFailsWith<IllegalArgumentException> {
            passage(fourQuarters).copy(slurs = listOf(Slur(0, 7680)))
        }
    }

    @Test
    fun `a slur needs a start before its end`() {
        assertFailsWith<IllegalArgumentException> { Slur(-1, 5) }
        assertFailsWith<IllegalArgumentException> { Slur(5, 5) }
    }

    @Test
    fun `a staccato note keeps its pitch and length`() {
        val note = ScoreNote(c4, TICKS_PER_QUARTER, staccato = true)
        assertTrue(note.staccato)
        assertEquals(c4, note.pitch)
        assertEquals(TICKS_PER_QUARTER, note.lengthTicks)
        assertEquals(false, quarter(c4).staccato)
    }
}
