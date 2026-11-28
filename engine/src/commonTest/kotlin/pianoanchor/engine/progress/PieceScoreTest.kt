package pianoanchor.engine.progress

import pianoanchor.core.model.Attempt
import pianoanchor.core.model.Band
import pianoanchor.core.model.MidiNote
import pianoanchor.core.model.PassageComplete
import pianoanchor.core.model.PlayedNote
import pianoanchor.testing.passageOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Instant

private const val MS = 1_000_000L

class PieceScoreTest {
    // Quarter notes at 60 BPM, one second apart; the last step is a chord.
    private val passage =
        passageOf(setOf(MidiNote(60)), setOf(MidiNote(62)), setOf(MidiNote(64)), setOf(MidiNote(65), MidiNote(69)))

    private fun note(
        pitch: Int,
        downMs: Long,
    ) = PlayedNote(MidiNote(pitch), 64, downMs * MS, (downMs + 100) * MS, (downMs + 100) * MS)

    private fun take(
        vararg notes: PlayedNote,
        tempoBpm: Int? = 60,
        latencyOffsetNanos: Long? = null,
    ) = Attempt(
        id = "a",
        passageId = passage.id,
        deviceId = "d",
        startedAt = Instant.fromEpochSeconds(0),
        durationNanos = 1,
        stepCount = 4,
        wrongNotes = 0,
        incompleteChords = 0,
        accuracy = 1.0,
        band = Band.CLEAN,
        events = listOf(PassageComplete(0, 3)),
        tempoBpm = tempoBpm,
        playedNotes = notes.toList(),
        latencyOffsetNanos = latencyOffsetNanos,
    )

    private val right = arrayOf(note(60, 0), note(62, 1_000), note(64, 2_000), note(65, 3_000), note(69, 3_000))

    @Test
    fun `all right is 100`() {
        assertEquals(100, PieceScore.percent(passage, take(*right)))
    }

    @Test
    fun `one wrong of five is 80`() {
        // A note 5 semitones away (not a mistouch) in place of the second.
        val notes = arrayOf(right[0], note(67, 1_000), right[2], right[3], right[4])
        assertEquals(80, PieceScore.percent(passage, take(*notes)))
    }

    @Test
    fun `one wrong of four is 75`() {
        val four = passageOf(setOf(MidiNote(60)), setOf(MidiNote(62)), setOf(MidiNote(64)), setOf(MidiNote(65)))
        val notes = arrayOf(note(60, 0), note(67, 1_000), note(64, 2_000), note(65, 3_000))
        assertEquals(75, PieceScore.percent(four, take(*notes).copy(passageId = four.id)))
    }

    @Test
    fun `missed and incomplete chord count as not right`() {
        // Step 1 missed, the chord has only its upper note: 3 of 5 notes right, so 60.
        val notes = arrayOf(right[0], right[2], right[4])
        assertEquals(60, PieceScore.percent(passage, take(*notes)))
    }

    @Test
    fun `timing slips do not lower the score`() {
        val late = arrayOf(note(60, 0), note(62, 1_400), note(64, 2_700), note(65, 3_900), note(69, 3_900))
        assertEquals(100, PieceScore.percent(passage, take(*late)))
    }

    @Test
    fun `latency offset is removed before scoring`() {
        val delayed = right.map { it.copy(downNanos = it.downNanos + 40 * MS) }.toTypedArray()
        assertEquals(100, PieceScore.percent(passage, take(*delayed, latencyOffsetNanos = 40 * MS)))
    }

    @Test
    fun `rounds half up`() {
        // One wrong of eight is 87.5, shown as 88.
        val eight = passageOf(*Array(8) { setOf(MidiNote(60 + it)) })
        val notes = Array(8) { note(if (it == 3) 40 else 60 + it, it * 1_000L) }
        assertEquals(88, PieceScore.percent(eight, take(*notes).copy(passageId = eight.id)))
    }

    @Test
    fun `no analysis gives null`() {
        assertNull(PieceScore.percent(passage, take(tempoBpm = null)))
    }
}
