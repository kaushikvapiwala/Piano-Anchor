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

class TimingMissTest {
    // Quarter notes at 60 BPM: one second apart.
    private val passage = passageOf(setOf(MidiNote(60)), setOf(MidiNote(62)), setOf(MidiNote(64)))

    private fun note(
        pitch: Int,
        downMs: Long,
    ) = PlayedNote(MidiNote(pitch), 64, downMs * MS, (downMs + 100) * MS, (downMs + 100) * MS)

    private fun take(
        tempoBpm: Int?,
        vararg notes: PlayedNote,
        latencyOffsetNanos: Long? = null,
    ) = Attempt(
        id = "a",
        passageId = passage.id,
        deviceId = "d",
        startedAt = Instant.fromEpochSeconds(0),
        durationNanos = 1,
        stepCount = 3,
        wrongNotes = 0,
        incompleteChords = 0,
        accuracy = 1.0,
        band = Band.CLEAN,
        events = listOf(PassageComplete(0, 2)),
        tempoBpm = tempoBpm,
        playedNotes = notes.toList(),
        latencyOffsetNanos = latencyOffsetNanos,
    )

    @Test
    fun `wait mode take gives null`() {
        assertNull(TimingMiss.typicalMs(passage, take(null, note(60, 0), note(62, 900))))
        assertNull(TimingMiss.typicalMs(passage, take(null)))
    }

    @Test
    fun `no exact-pitch notes gives null`() {
        assertNull(TimingMiss.typicalMs(passage, take(60)))
        assertNull(TimingMiss.typicalMs(passage, take(60, note(61, 0), note(63, 1_000))))
    }

    @Test
    fun `median of odd count`() {
        // Deviations 0, 30 and 100 ms late (the first note is on time): the median is 30.
        assertEquals(30, TimingMiss.typicalMs(passage, take(60, note(60, 0), note(62, 1_030), note(64, 2_100))))
    }

    @Test
    fun `median of even count rounds half up`() {
        // Two notes, 0 and 25 ms off: middle two average 12.5, rounded up to 13.
        assertEquals(13, TimingMiss.typicalMs(passage, take(60, note(60, 0), note(62, 975))))
    }

    @Test
    fun `latency offset is removed before measuring`() {
        val offset = 40 * MS
        val corrected = take(60, note(60, 40), note(62, 1_040), note(64, 2_040), latencyOffsetNanos = offset)
        assertEquals(0, TimingMiss.typicalMs(passage, corrected))
    }
}
