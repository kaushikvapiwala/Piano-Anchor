package pianoanchor.engine.lesson

import pianoanchor.core.model.MidiNote
import pianoanchor.core.model.PlayedNote
import pianoanchor.core.model.Slur
import pianoanchor.core.model.TICKS_PER_QUARTER
import pianoanchor.engine.analysis.PerformanceAnalyser
import pianoanchor.engine.analysis.TempoReference
import pianoanchor.engine.content.Curriculum
import pianoanchor.testing.passageOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LeftHandPulseTest {
    private val music = checkNotNull(Curriculum.passage("builtin:steady-left"))
    private val beat = 1_000_000_000L
    private val anchor = beat
    private val shift = 150_000_000L

    private fun slip(
        offset: Long = 0,
        pitch: Int = 48,
        bar: Int = 1,
        beatInBar: Int = 0,
        missed: Boolean = false,
        short: Boolean = false,
    ): LeftHandSlip? {
        val notes =
            music.steps.flatMap { step ->
                step.notes.mapNotNull { note ->
                    val selected =
                        note.pitch.number == pitch && step.onsetTicks ==
                            bar * music.timeSignature.barTicks + beatInBar * TICKS_PER_QUARTER
                    if (selected && missed) return@mapNotNull null
                    val down = anchor + step.onsetTicks * beat / TICKS_PER_QUARTER + if (selected) offset else 0
                    val length = if (selected && short) shift else note.lengthTicks * beat / TICKS_PER_QUARTER
                    val up = down + length
                    PlayedNote(note.pitch, 80, down, up, up)
                }
            }
        return LeftHandPulse.firstSlip(
            music,
            PerformanceAnalyser.analyse(music, notes, TempoReference.Target(music.tempoBpm, anchor)),
        )
    }

    @Test fun onTimeHasNoSlip() = assertNull(slip())

    @Test fun earlyLeftHandNamesTheBar() = assertEquals(LeftHandSlip(2, EntrySlip.EARLY), slip(-shift))

    @Test fun lateLeftHandNamesTheBar() = assertEquals(LeftHandSlip(2, EntrySlip.LATE), slip(shift))

    @Test fun missedLeftHandNamesTheBar() = assertEquals(LeftHandSlip(2, EntrySlip.MISSED), slip(missed = true))

    @Test fun shortBassWithoutAnOnsetSlipIsIgnored() = assertNull(slip(short = true))

    @Test
    fun missingUnaccompaniedBassNamesTheBar() =
        assertEquals(LeftHandSlip(1, EntrySlip.MISSED), slip(bar = 0, beatInBar = 1, missed = true))

    @Test fun rightHandOnlySlipIsIgnored() = assertNull(slip(-shift, pitch = 67))

    @Test
    fun isolateDropsUnaccompaniedRightHandAndKeepsWrittenOnsets() {
        val example = checkNotNull(Curriculum.passage("builtin:quiet-turns"))
        val left = LeftHandPulse.isolate(example)
        assertTrue(left.steps.all { step -> step.notes.all { it.pitch.number < 60 } })
        assertTrue(left.steps.size < example.steps.size)
        assertEquals(example.steps.first { step -> step.notes.any { it.pitch.number < 60 } }, left.steps.first())
    }

    @Test
    fun isolatingTheBassDropsTheSlurs() {
        val both = passageOf(setOf(MidiNote(60), MidiNote(48)), setOf(MidiNote(62), MidiNote(50)))
        val slurred = both.copy(slurs = listOf(Slur(0, TICKS_PER_QUARTER)))
        assertTrue(LeftHandPulse.isolate(slurred).slurs.isEmpty())
    }
}
