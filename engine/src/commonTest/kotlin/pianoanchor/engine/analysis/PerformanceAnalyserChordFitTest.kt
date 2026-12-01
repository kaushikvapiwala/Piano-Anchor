package pianoanchor.engine.analysis

import pianoanchor.core.model.Band
import pianoanchor.core.model.ErrorKind
import pianoanchor.core.model.MidiNote
import pianoanchor.core.model.PlayedNote
import pianoanchor.engine.grading.Grader
import pianoanchor.engine.matcher.leadSheet
import kotlin.math.roundToLong
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import kotlin.time.Instant

/** A timed take of a lead sheet: the left hand is judged by chord fit, not as extra notes. */
class PerformanceAnalyserChordFitTest {
    private val lead = leadSheet()
    private val bpm = 80
    private val nanosPerTick = 60_000_000_000.0 / bpm / 960

    private fun at(
        pitch: Int,
        tick: Int,
        ticksHeld: Int = 1500,
    ): PlayedNote {
        val down = (tick * nanosPerTick).roundToLong()
        val up = down + (ticksHeld * nanosPerTick).roundToLong()
        return PlayedNote(MidiNote(pitch), 80, down, up, up)
    }

    private val melody = listOf(at(64, 0), at(67, 1920), at(69, 3840), at(72, 5760))

    private fun analyse(vararg left: PlayedNote) =
        PerformanceAnalyser.analyse(lead, melody + left, TempoReference.Target(bpm, startNanos = 0))

    @Test
    fun `left-hand notes in a free-left-hand passage are judged by chord fit, not as extra notes`() {
        val findings = analyse(at(48, 0), at(55, 1000), at(53, 3840), at(49, 5000)).findings

        assertEquals(listOf(ErrorKind.WRONG_NOTE), findings.map { it.kind })
        assertEquals(MidiNote(49), findings.single().played?.pitch)
        assertEquals(2, findings.single().at.stepIndex)
    }

    @Test
    fun `a clean melody with both spans played has no findings`() {
        assertTrue(analyse(at(48, 0), at(53, 3840)).findings.isEmpty())
    }

    @Test
    fun `a span with no fitting left hand is one incomplete chord`() {
        val findings = analyse(at(48, 0)).findings

        val incomplete = findings.single()
        assertEquals(ErrorKind.INCOMPLETE_CHORD, incomplete.kind)
        assertEquals(2, incomplete.at.stepIndex)
    }

    @Test
    fun `a take with no timebase to anchor on adds nothing`() {
        val untimed = PerformanceAnalyser.analyse(lead, melody + at(49, 0), TempoReference.Untimed)
        assertTrue(untimed.findings.isEmpty())
        val unanchored = PerformanceAnalyser.analyse(lead, listOf(at(49, 0)), TempoReference.Target(bpm))
        assertEquals(setOf(ErrorKind.MISSED_NOTE), unanchored.findings.map { it.kind }.toSet())
    }

    @Test
    fun `a fitted take with one note has no tempo to place the left hand`() {
        val findings = PerformanceAnalyser.analyse(lead, listOf(at(64, 0), at(49, 0)), TempoReference.Fitted).findings
        assertTrue(findings.none { it.kind == ErrorKind.WRONG_NOTE && it.played?.pitch == MidiNote(49) })
    }

    @Test
    fun `a fitted take anchors on its first melody note`() {
        val findings = PerformanceAnalyser.analyse(lead, melody + at(49, 0), TempoReference.Fitted).findings
        assertEquals(ErrorKind.WRONG_NOTE, findings.first { it.played?.pitch == MidiNote(49) }.kind)
    }

    @Test
    fun `a clean melody with one empty span is not CLEAN`() {
        val clean =
            Grader.timedAttempt(
                "a",
                lead,
                "usb",
                Instant.fromEpochSeconds(1),
                bpm,
                melody + at(48, 0) + at(53, 3840),
            )
        val empty = Grader.timedAttempt("b", lead, "usb", Instant.fromEpochSeconds(1), bpm, melody + at(48, 0))

        assertEquals(Band.CLEAN, clean.band)
        assertNotEquals(Band.CLEAN, empty.band)
        assertEquals(1, empty.incompleteChords)
    }
}
