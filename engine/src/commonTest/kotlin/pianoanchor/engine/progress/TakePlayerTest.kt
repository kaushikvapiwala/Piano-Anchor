package pianoanchor.engine.progress

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import pianoanchor.core.model.Attempt
import pianoanchor.core.model.Band
import pianoanchor.core.model.MidiNote
import pianoanchor.core.model.PassageComplete
import pianoanchor.core.model.PlayedNote
import pianoanchor.testing.FakeTone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

private const val MS = 1_000_000L

@OptIn(ExperimentalCoroutinesApi::class)
class TakePlayerTest {
    private val tone = FakeTone()

    /** A take of one note [pitch] that sounds for [lengthMs]. */
    private fun take(
        pitch: Int,
        lengthMs: Long,
    ) = Attempt(
        id = "a-$pitch",
        passageId = "p",
        deviceId = "d",
        startedAt = Instant.fromEpochSeconds(0),
        durationNanos = 1,
        stepCount = 1,
        wrongNotes = 0,
        incompleteChords = 0,
        accuracy = 1.0,
        band = Band.CLEAN,
        events = listOf(PassageComplete(0, 0)),
        tempoBpm = null,
        playedNotes = listOf(PlayedNote(MidiNote(pitch), 64, 0, lengthMs * MS, lengthMs * MS)),
    )

    private fun TestScope.player() = TakePlayer(tone, backgroundScope)

    @Test
    fun `play sounds the take and names it until it ends`() =
        runTest {
            val player = player()

            player.play("one", take(60, 500))
            runCurrent()

            assertEquals("one", player.playing.value)
            assertEquals(listOf(listOf(60)), tone.played.map { tones -> tones.map { it.note.number } })
            advanceTimeBy(600)
            runCurrent()
            assertNull(player.playing.value)
        }

    @Test
    fun `play replaces the take that sounds and its end leaves the new one alone`() =
        runTest {
            val player = player()
            player.play("one", take(60, 500))
            runCurrent()

            player.play("two", take(62, 2_000))
            runCurrent()
            advanceTimeBy(600)
            runCurrent()

            assertEquals("two", player.playing.value)
            assertTrue(tone.playing)
            advanceTimeBy(2_000)
            runCurrent()
            assertNull(player.playing.value)
            assertFalse(tone.playing)
        }

    @Test
    fun `stop silences the take and clears the key`() =
        runTest {
            val player = player()
            player.play("one", take(60, 500))
            runCurrent()

            player.stop()
            runCurrent()

            assertNull(player.playing.value)
            assertFalse(tone.playing)
        }

    @Test
    fun `stop with nothing playing does nothing`() =
        runTest {
            val player = player()

            player.stop()

            assertNull(player.playing.value)
        }
}
