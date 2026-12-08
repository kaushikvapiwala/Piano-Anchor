package pianoanchor.engine.analysis

import pianoanchor.core.model.Band
import pianoanchor.core.model.ChordMark
import pianoanchor.core.model.ChordQuality
import pianoanchor.core.model.ErrorKind
import pianoanchor.core.model.MidiNote
import pianoanchor.core.model.PlayedNote
import pianoanchor.engine.grading.Grader
import pianoanchor.engine.grading.ResultsSummary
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
    fun `an early bass note at a chord change is no wrong note and fills the new span`() {
        val findings = analyse(at(48, 0), at(53, 3840 - 90)).findings

        assertTrue(findings.none { it.kind == ErrorKind.WRONG_NOTE || it.kind == ErrorKind.INCOMPLETE_CHORD })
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

    private fun later(
        note: PlayedNote,
        nanos: Long,
    ) = note.copy(
        downNanos = note.downNanos + nanos,
        upNanos = note.upNanos + nanos,
        soundingEndNanos =
            note.soundingEndNanos + nanos,
    )

    @Test
    fun `a pause in the melody does not shift the chords placed after it`() {
        val pause = 3_000_000_000L
        val slow = listOf(melody[0], melody[1], later(melody[2], pause), later(melody[3], pause))
        // F under the second bar is played with the late melody note, which a global clock would call bar 1's C chord.
        val findings =
            PerformanceAnalyser
                .analyse(
                    lead,
                    slow + at(48, 0) + later(at(53, 3840), pause),
                    TempoReference.Target(bpm, startNanos = 0),
                ).findings

        assertTrue(findings.none { it.kind == ErrorKind.WRONG_NOTE && it.played?.pitch == MidiNote(53) })
    }

    @Test
    fun `a left-hand note before the first chord mark is neutral and one after the melody is judged`() {
        val earlyChords = lead.copy(chords = listOf(ChordMark(960, 0, ChordQuality.MAJOR)))
        val before =
            PerformanceAnalyser.analyse(
                earlyChords,
                melody + at(49, 0),
                TempoReference.Target(bpm, startNanos = 0),
            )
        assertTrue(before.findings.none { it.kind == ErrorKind.WRONG_NOTE })

        val after = analyse(at(48, 0), at(53, 3840), at(49, 9000)).findings
        assertEquals(ErrorKind.WRONG_NOTE, after.single().kind)
    }

    @Test
    fun `each misfit counts as its own wrong note and spoils no melody note`() {
        val attempt =
            Grader.timedAttempt(
                "m",
                lead,
                "usb",
                Instant.fromEpochSeconds(1),
                bpm,
                melody + at(48, 0) + at(53, 3840) + at(49, 100) + at(49, 200),
            )

        assertEquals(2, attempt.wrongNotes)
        assertEquals(4.0 / 6.0, attempt.accuracy, 1e-9)
        val summary =
            ResultsSummary.of(
                lead,
                attempt,
                PerformanceAnalyser.analyse(lead, attempt.playedNotes, TempoReference.Target(bpm, 0)),
            )
        assertEquals(2, summary.wrongNotes)
        assertEquals(4, summary.correctPitches)
    }

    @Test
    fun `a note before the first melody note is placed back from it, before the first chord, so neutral`() {
        val start = 2_000_000_000L
        val shifted = melody.map { later(it, start) }
        val early =
            PerformanceAnalyser.analyse(
                lead,
                shifted + at(53, 0),
                TempoReference.Target(bpm, startNanos = start),
            )

        assertEquals(listOf(ErrorKind.INCOMPLETE_CHORD, ErrorKind.INCOMPLETE_CHORD), early.findings.map { it.kind })
    }

    @Test
    fun `with no matched melody note the run start anchors the left hand`() {
        val silent =
            PerformanceAnalyser.analyse(
                lead,
                listOf(at(48, 0), at(49, 3840)),
                TempoReference.Target(bpm, startNanos = 0),
            )

        assertEquals(
            listOf(ErrorKind.MISSED_NOTE),
            silent.findings.map { it.kind }.distinct().filter {
                it ==
                    ErrorKind.MISSED_NOTE
            },
        )
        assertTrue(silent.findings.any { it.kind == ErrorKind.WRONG_NOTE && it.played?.pitch == MidiNote(49) })
    }
}
