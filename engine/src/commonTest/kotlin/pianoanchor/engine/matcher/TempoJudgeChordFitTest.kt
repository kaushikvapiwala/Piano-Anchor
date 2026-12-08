package pianoanchor.engine.matcher

import pianoanchor.core.model.ChordMark
import pianoanchor.core.model.ChordQuality
import pianoanchor.core.model.MidiNote
import pianoanchor.core.model.NoteOn
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class TempoJudgeChordFitTest {
    private fun on(
        ms: Long,
        pitch: Int,
    ) = NoteOn(ms * 1_000_000, 0, MidiNote(pitch), 80)

    @Test fun `a chord tone under the melody is a ChordTone`() {
        val judge = TempoJudge(leadSheet(), bpm = 80, startNanos = 0)
        assertEquals(LiveVerdict.ChordTone(MidiNote(48)), judge.onNoteOn(on(0, 48)))
    }

    @Test fun `a misfit is Wrong`() {
        val judge = TempoJudge(leadSheet(), bpm = 80, startNanos = 0)
        assertEquals(LiveVerdict.Wrong(MidiNote(49)), judge.onNoteOn(on(0, 49)))
    }

    @Test fun `an F 60 ms before the change is a ChordTone`() {
        val judge = TempoJudge(leadSheet(), bpm = 80, startNanos = 0)
        assertEquals(LiveVerdict.ChordTone(MidiNote(53)), judge.onNoteOn(on(3_000 - 60, 53)))
    }

    @Test fun `before the first chord mark a left-hand note is Neutral`() {
        val late = leadSheet().copy(chords = listOf(ChordMark(3840, 0, ChordQuality.MAJOR)))
        val judge = TempoJudge(late, bpm = 80, startNanos = 0)
        assertEquals(LiveVerdict.Neutral(MidiNote(48)), judge.onNoteOn(on(0, 48)))
    }

    @Test fun `the melody is still judged as before`() {
        val judge = TempoJudge(leadSheet(), bpm = 80, startNanos = 0)
        assertIs<LiveVerdict.Correct>(judge.onNoteOn(on(0, 64)))
    }

    @Test fun `a passage without a free left hand calls a low note Wrong`() {
        val judge = TempoJudge(leadSheet(free = false), bpm = 80, startNanos = 0)
        assertEquals(LiveVerdict.Wrong(MidiNote(48)), judge.onNoteOn(on(0, 48)))
    }
}
