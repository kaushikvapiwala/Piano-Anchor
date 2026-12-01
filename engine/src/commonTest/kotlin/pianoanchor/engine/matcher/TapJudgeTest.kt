package pianoanchor.engine.matcher

import pianoanchor.core.model.Band
import pianoanchor.core.model.MidiNote
import pianoanchor.core.model.Passage
import pianoanchor.core.model.ScoreNote
import pianoanchor.core.model.Step
import pianoanchor.core.model.Strictness
import pianoanchor.core.model.TICKS_PER_QUARTER
import pianoanchor.core.model.TimeSignature
import pianoanchor.engine.NANOS_PER_MILLI
import pianoanchor.engine.content.NoteText
import pianoanchor.engine.profile
import pianoanchor.testing.TEST_RIGHTS
import pianoanchor.testing.passageOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TapJudgeTest {
    private val c4 = MidiNote(60)
    private val d4 = MidiNote(62)
    private val e4 = MidiNote(64)
    private val g4 = MidiNote(67)
    private val ms = NANOS_PER_MILLI
    private val timeSig = TimeSignature(4, 4)

    // 60 BPM: 1 beat = 1000 ms; Standard tolerance = max(60 ms, 125 ms) = 125 ms; hold tolerance = 250 ms.
    private val start = 10_000L * ms
    private val base = RunTimebase(timeSig, quarterBpm = 60, firstBeatNanos = start, countInBars = 0)

    private fun atMs(offsetMs: Long): Long = base.startNanos + offsetMs * ms

    private fun passageFromText(
        text: String,
        bpm: Int = 60,
    ): Passage =
        Passage(
            id = "test:tap",
            title = "Tap test",
            steps = NoteText.parse(text, timeSig),
            timeSignature = timeSig,
            tempoBpm = bpm,
            rights = TEST_RIGHTS,
        )

    @Test
    fun `any pitch counts for an onset`() {
        val passage = passageOf(setOf(c4), setOf(d4), setOf(e4))
        val judge = TapJudge(passage, base, hold = false)

        // Play completely different keys (e.g. G4) and verify they all match in order.
        assertEquals(TapMark.OnTime(0, 0), judge.onNoteOn(atMs(0)))
        assertEquals(TapMark.OnTime(1, 20), judge.onNoteOn(atMs(1_020)))
        assertEquals(TapMark.OnTime(2, -15), judge.onNoteOn(atMs(1_985)))

        val result = judge.finish()
        assertEquals(Band.CLEAN, result.band)
        assertTrue(result.extras.isEmpty())
    }

    @Test
    fun `one tap judges a chord step`() {
        val chordPassage = passageOf(setOf(c4, e4, g4), setOf(d4))
        val judge = TapJudge(chordPassage, base, hold = false)

        assertEquals(TapMark.OnTime(0, 0), judge.onNoteOn(atMs(0)))
        assertEquals(TapMark.OnTime(1, 0), judge.onNoteOn(atMs(1_000)))

        val result = judge.finish()
        assertEquals(Band.CLEAN, result.band)
        assertEquals(listOf(TapMark.OnTime(0, 0), TapMark.OnTime(1, 0)), result.marks)
    }

    @Test
    fun `two keys within the chord cluster count as one tap`() {
        val passage = passageOf(setOf(c4, e4), setOf(d4))
        val judge = TapJudge(passage, base, hold = false)

        // Second key 90 ms (CHORD_CLUSTER_MS) after first is absorbed as the same tap, not an extra.
        assertEquals(TapMark.OnTime(0, 0), judge.onNoteOn(atMs(0)))
        assertNull(judge.onNoteOn(atMs(90)))
        // Key 91 ms after is outside the cluster, and outside step 1's window (500..1500), so it is an extra.
        assertNull(judge.onNoteOn(atMs(91)))

        assertEquals(TapMark.OnTime(1, 0), judge.onNoteOn(atMs(1_000)))
        val result = judge.finish()
        assertEquals(1, result.extras.size)
        assertEquals(ExtraTap(atMs(91), inRest = false), result.extras.single())
    }

    @Test
    fun `a tap during a rest is an extra with inRest true`() {
        // Bar 1: C4 quarter (0..960), quarter rest (960..1920), E4 half (1920..3840).
        // Trailing rest test too: Bar 1 C4 quarter (0..960), half rest + quarter rest (960..3840).
        val passage = passageFromText("C4q rq E4h | C4q rq rh")
        val judge = TapJudge(passage, base, hold = false)

        assertEquals(TapMark.OnTime(0, 0), judge.onNoteOn(atMs(0)))
        // Rest 960..1920 ticks = 1000..2000 ms; step 0 window is -1000..1000, step 1 window is 1000..3000.
        // Wait: step 1 at 2000 ms has half-gap before = (2000-0)/2 = 1000 ms, so 1000..3000 ms!
        // To fall outside step windows AND inside a rest, use a half rest (or quarter note + whole rest):
        // Step 0 at 0 ms (ends 1000 ms), rest 1000..4000 ms, Step 1 at 4000 ms: step 0 window ends at 2000 ms,
        // wait - mid-gap between 0 and 4000 is 2000 ms, so a tap during a rest could match if within window!
        // Let's also test a rest after the last note (4000 + 1000 = 5000..8000 ms, step 2 window ends at 4000 + 2000?):
        // In "C4q rq E4h | C4q rq rh", step 2 is at 4000 ms (bar 2 beat 1, ends at 5000 ms).
        // Step 2's window is 4000 - (4000-2000)/2 = 3000 .. 4000 + (4000-2000)/2 = 5000 ms.
        // At 5500 ms, we are in the trailing rest (5000..8000 ms) AND outside step 2's window!
        assertEquals(TapMark.OnTime(1, 0), judge.onNoteOn(atMs(2_000)))
        assertEquals(TapMark.OnTime(2, 0), judge.onNoteOn(atMs(4_000)))
        assertNull(judge.onNoteOn(atMs(5_500)))
        // Also tap inside an initial rest!
        val leadRestPassage = passageFromText("rh C4h")
        val leadJudge = TapJudge(leadRestPassage, base, hold = false)
        // Step 0 is at 2000 ms; lone window is 1 beat (1000 ms) -> 1000..3000 ms.
        // Tapping at 500 ms falls in initial rest (0..2000 ms) and outside window!
        assertNull(leadJudge.onNoteOn(atMs(500)))
        assertEquals(listOf(ExtraTap(atMs(500), inRest = true)), leadJudge.extras)

        val result = judge.finish()
        assertEquals(listOf(ExtraTap(atMs(5_500), inRest = true)), result.extras)
    }

    @Test
    fun `a tap during a middle rest outside step windows has inRest true`() {
        // Step 0 at 0 (ends 1000 ms), rest 1000..4000 ms, Step 1 at 4000 ms.
        // If Step 0 is already judged, wait: Step 1 window starts at 2000 ms.
        // At 1500 ms, Step 0 is already judged (at 0 ms), Step 1 window hasn't opened yet (starts 2000 ms),
        // and 1500 ms is inside the rest [1000..4000)!
        val passage = passageFromText("C4q rq rh | C4w")
        val judge = TapJudge(passage, base, hold = false)

        assertEquals(TapMark.OnTime(0, 0), judge.onNoteOn(atMs(0)))
        assertNull(judge.onNoteOn(atMs(1_500)))
        assertEquals(TapMark.OnTime(1, 0), judge.onNoteOn(atMs(4_000)))

        val result = judge.finish()
        assertEquals(listOf(ExtraTap(atMs(1_500), inRest = true)), result.extras)
    }

    @Test
    fun `early late and on time at the band edges`() {
        val passage = passageOf(setOf(c4), setOf(d4), setOf(e4), setOf(g4))
        // Step 0 at 0 ms, Step 1 at 1000 ms, Step 2 at 2000 ms, Step 3 at 3000 ms.
        // Band is +/- 125 ms.
        val judge = TapJudge(passage, base, hold = false)

        assertEquals(TapMark.Early(0, -126), judge.onNoteOn(atMs(-126)))
        assertEquals(TapMark.OnTime(1, -125), judge.onNoteOn(atMs(875)))
        assertEquals(TapMark.OnTime(2, 125), judge.onNoteOn(atMs(2_125)))
        assertEquals(TapMark.Late(3, 126), judge.onNoteOn(atMs(3_126)))

        // Strictness preset changes the band: at 60 BPM, Strict is 83 ms, Gentle is 187.5 ms.
        val strict = TapJudge(passage, base, hold = false, strictness = Strictness.STRICT.profile())
        assertEquals(TapMark.Late(0, 100), strict.onNoteOn(atMs(100)))
        val gentle = TapJudge(passage, base, hold = false, strictness = Strictness.GENTLE.profile())
        assertEquals(TapMark.OnTime(0, 100), gentle.onNoteOn(atMs(100)))
    }

    @Test
    fun `a missed onset becomes Missed on finish`() {
        val passage = passageOf(setOf(c4), setOf(d4))
        val judge = TapJudge(passage, base, hold = false)

        assertEquals(TapMark.OnTime(0, 0), judge.onNoteOn(atMs(0)))
        val result = judge.finish()
        assertEquals(listOf(TapMark.OnTime(0, 0), TapMark.Missed(1)), result.marks)
        assertEquals(Band.KEEP_PRACTISING, result.band)
    }

    @Test
    fun `a duplicate tap for a judged onset is an extra`() {
        val passage = passageOf(setOf(c4), setOf(d4))
        val judge = TapJudge(passage, base, hold = false)

        assertEquals(TapMark.OnTime(0, 0), judge.onNoteOn(atMs(0)))
        // Second tap at 200 ms: past CHORD_CLUSTER_MS (90 ms), step 0 already judged, outside step 1 window.
        assertNull(judge.onNoteOn(atMs(200)))
        assertEquals(TapMark.OnTime(1, 0), judge.onNoteOn(atMs(1_000)))

        val result = judge.finish()
        assertEquals(listOf(ExtraTap(atMs(200), inRest = false)), result.extras)
        assertEquals(Band.GOOD, result.band)
    }

    @Test
    fun `hold release ok short and long`() {
        // Half note (2000 ms) starting at 0, quarter note (1000 ms) at 2000, quarter note (1000 ms) at 3000.
        // Hold tolerance = 0.25 * 1000 ms = 250 ms.
        val passage = passageFromText("C4h D4q E4q")
        val judge = TapJudge(passage, base, hold = true)

        // NoteOff with nothing pending returns null.
        assertNull(judge.onNoteOff(atMs(0)))

        // Step 0: written end 2000 ms; release at 1750 ms (-250 ms) is ok.
        assertEquals(TapMark.OnTime(0, 0), judge.onNoteOn(atMs(0)))
        assertEquals(TapMark.Release(0, -250, ok = true), judge.onNoteOff(atMs(1_750)))

        // Step 1: written end 3000 ms; release at 2749 ms (-251 ms) is short (ok = false).
        assertEquals(TapMark.OnTime(1, 0), judge.onNoteOn(atMs(2_000)))
        val shortRelease = judge.onNoteOff(atMs(2_749))
        assertEquals(TapMark.Release(1, -251, ok = false), shortRelease)
        assertFalse(shortRelease!!.ok)

        // Step 2: written end 4000 ms; release at 4251 ms (+251 ms) is long (ok = false).
        assertEquals(TapMark.OnTime(2, 0), judge.onNoteOn(atMs(3_000)))
        val longRelease = judge.onNoteOff(atMs(4_251))
        assertEquals(TapMark.Release(2, 251, ok = false), longRelease)
        assertFalse(longRelease!!.ok)

        val result = judge.finish()
        // All onsets were on time and no extras, but releases failed -> GOOD (>= 85% on time, 0 missed, <= 2 extras).
        assertEquals(Band.GOOD, result.band)
        assertEquals(6, result.marks.size)
    }

    @Test
    fun `hold release ignored when hold is false and missing release blocks CLEAN`() {
        val passage = passageOf(setOf(c4))
        val nonHold = TapJudge(passage, base, hold = false)
        assertEquals(TapMark.OnTime(0, 0), nonHold.onNoteOn(atMs(0)))
        assertNull(nonHold.onNoteOff(atMs(900)))
        assertEquals(Band.CLEAN, nonHold.finish().band)

        val holdNoRelease = TapJudge(passage, base, hold = true)
        assertEquals(TapMark.OnTime(0, 0), holdNoRelease.onNoteOn(atMs(0)))
        // Never released -> allReleasesOk is false, so not CLEAN (falls to GOOD: 100% on time, 0 missed/extras).
        assertEquals(Band.GOOD, holdNoRelease.finish().band)

        val holdClean = TapJudge(passage, base, hold = true)
        assertEquals(TapMark.OnTime(0, 0), holdClean.onNoteOn(atMs(0)))
        assertEquals(TapMark.Release(0, 250, ok = true), holdClean.onNoteOff(atMs(1_250)))
        assertEquals(Band.CLEAN, holdClean.finish().band)
    }

    @Test
    fun `CLEAN GOOD and KEEP_PRACTISING boundaries`() {
        // 7 steps -> 6/7 = 0.857 >= 0.85 (GOOD), 5/7 = 0.714 < 0.85 (KEEP_PRACTISING).
        // 20 steps -> 17/20 = 0.85 exact (GOOD), 16/20 = 0.80 < 0.85 (KEEP_PRACTISING).
        val twentySteps =
            Passage(
                id = "test:twenty",
                title = "Twenty",
                steps =
                    List(20) { i ->
                        Step(i * TICKS_PER_QUARTER, setOf(ScoreNote(c4, TICKS_PER_QUARTER)))
                    },
                timeSignature = timeSig,
                tempoBpm = 60,
                rights = TEST_RIGHTS,
            )

        // 20 on-time, 0 extras -> CLEAN
        val clean = TapJudge(twentySteps, base, hold = false)
        repeat(20) { i -> clean.onNoteOn(atMs(i * 1_000L)) }
        assertEquals(Band.CLEAN, clean.finish().band)

        // 20 on-time, 1 extra -> GOOD (not CLEAN because extras > 0)
        val extraButAllOnTime = TapJudge(twentySteps, base, hold = false)
        repeat(20) { i -> extraButAllOnTime.onNoteOn(atMs(i * 1_000L)) }
        extraButAllOnTime.onNoteOn(atMs(20_600L))
        assertEquals(Band.GOOD, extraButAllOnTime.finish().band)

        // 17 on-time + 3 late (85.0% exact) + 2 extras (== TAP_GOOD_MAX_EXTRAS) -> GOOD
        val goodBoundary = TapJudge(twentySteps, base, hold = false)
        repeat(20) { i ->
            val offset = if (i < 3) 200L else 0L
            goodBoundary.onNoteOn(atMs(i * 1_000L + offset))
        }
        goodBoundary.onNoteOn(atMs(20_600L))
        goodBoundary.onNoteOn(atMs(21_600L))
        assertEquals(Band.GOOD, goodBoundary.finish().band)

        // 17 on-time + 3 late + 3 extras (> TAP_GOOD_MAX_EXTRAS) -> KEEP_PRACTISING
        val tooManyExtras = TapJudge(twentySteps, base, hold = false)
        repeat(20) { i ->
            val offset = if (i < 3) 200L else 0L
            tooManyExtras.onNoteOn(atMs(i * 1_000L + offset))
        }
        tooManyExtras.onNoteOn(atMs(20_600L))
        tooManyExtras.onNoteOn(atMs(21_600L))
        tooManyExtras.onNoteOn(atMs(22_600L))
        assertEquals(Band.KEEP_PRACTISING, tooManyExtras.finish().band)

        // 16 on-time + 4 late (80% < 85%) -> KEEP_PRACTISING
        val tooFewOnTime = TapJudge(twentySteps, base, hold = false)
        repeat(20) { i ->
            val offset = if (i < 4) 200L else 0L
            tooFewOnTime.onNoteOn(atMs(i * 1_000L + offset))
        }
        assertEquals(Band.KEEP_PRACTISING, tooFewOnTime.finish().band)

        // 19 on-time + 1 missed -> KEEP_PRACTISING (any missed onset disqualifies GOOD)
        val oneMissed = TapJudge(twentySteps, base, hold = false)
        repeat(19) { i -> oneMissed.onNoteOn(atMs(i * 1_000L)) }
        assertEquals(Band.KEEP_PRACTISING, oneMissed.finish().band)
    }

    @Test
    fun `latency offset is subtracted from onset and release times`() {
        val passage = passageOf(setOf(c4), setOf(d4))
        val judge = TapJudge(passage, base, hold = true, latencyOffsetNanos = 200 * ms)

        // Wire timestamp +200 ms -> corrected to 0 ms (OnTime, deviation 0).
        assertEquals(TapMark.OnTime(0, 0), judge.onNoteOn(atMs(200)))
        // Release wire timestamp +1200 ms -> corrected to 1000 ms (written end of quarter note at 0 ms).
        assertEquals(TapMark.Release(0, 0, ok = true), judge.onNoteOff(atMs(1_200)))

        assertEquals(TapMark.OnTime(1, 0), judge.onNoteOn(atMs(1_200)))
        assertEquals(TapMark.Release(1, 0, ok = true), judge.onNoteOff(atMs(2_200)))

        assertEquals(Band.CLEAN, judge.finish().band)
    }

    @Test
    fun `lone passage step uses one beat window either side`() {
        val lone = passageOf(setOf(c4))
        val judge = TapJudge(lone, base, hold = false)

        // Past the upper bound (-1000..1000) while step 0 is still unjudged -> extra.
        assertNull(judge.onNoteOn(atMs(1_001)))
        assertEquals(TapMark.Early(0, -400), judge.onNoteOn(atMs(-400)))
        assertNull(judge.onNoteOn(atMs(1_100)))
        assertEquals(2, judge.extras.size)
    }

    @Test
    fun `a note starting in the last bar ends on the bar boundary with no trailing rest`() {
        val fullBar = passageFromText("C4w")
        val judge = TapJudge(fullBar, base, hold = false)

        assertEquals(TapMark.OnTime(0, 0), judge.onNoteOn(atMs(0)))
        // Outside lone window (after 1000 ms) and past bar 1 end (4000 ms): not in rest.
        assertNull(judge.onNoteOn(atMs(4_500)))
        assertEquals(listOf(ExtraTap(atMs(4_500), inRest = false)), judge.extras)
    }
}
