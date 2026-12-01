package pianoanchor.engine.midi

import pianoanchor.core.model.LinkResumed
import pianoanchor.core.model.MidiNote
import pianoanchor.core.model.NoteOff
import pianoanchor.core.model.NoteOn
import pianoanchor.engine.Tunables
import pianoanchor.testing.passageOf
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class StartKeyTest {
    private val passage = passageOf(setOf(MidiNote(60)), setOf(MidiNote(64), MidiNote(67)), setOf(MidiNote(72)))
    private val ms = 1_000_000L

    private fun on(
        key: Int,
        atMs: Long,
    ) = NoteOn(atMs * ms, 0, MidiNote(key), 90)

    private fun off(
        key: Int,
        atMs: Long,
    ) = NoteOff(atMs * ms, 0, MidiNote(key), 0)

    @Test
    fun `a key well above the passage is safe`() = assertTrue(StartKey.safeFor(108, passage))

    @Test
    fun `a key well below the passage is safe`() = assertTrue(StartKey.safeFor(57, passage))

    @Test
    fun `a key inside the range is not safe`() = assertFalse(StartKey.safeFor(65, passage))

    @Test
    fun `a key just outside the margin is not safe`() =
        assertFalse(StartKey.safeFor(72 + Tunables.START_KEY_MARGIN_SEMITONES - 1, passage))

    @Test
    fun `a key exactly at the margin is safe`() =
        assertTrue(StartKey.safeFor(72 + Tunables.START_KEY_MARGIN_SEMITONES, passage))

    @Test
    fun `an any-key task is never safe`() = assertFalse(StartKey.safeFor(108, passage, anyKeyTask = true))

    @Test
    fun `a fresh tap starts`() {
        val tap = StartKeyTap(108)
        assertFalse(tap.onEvent(on(108, 0)))
        assertTrue(tap.onEvent(off(108, 200)))
    }

    @Test
    fun `a hold longer than the limit does not start`() {
        val tap = StartKeyTap(108)
        tap.onEvent(on(108, 0))
        assertFalse(tap.onEvent(off(108, Tunables.START_KEY_MAX_HOLD_MS + 1)))
    }

    @Test
    fun `a press already down at reset never counts`() {
        val tap = StartKeyTap(108)
        tap.onEvent(on(108, 0))
        tap.reset()
        assertFalse(tap.onEvent(off(108, 100)))
    }

    @Test
    fun `a repeated note on without a release starts once at most`() {
        val tap = StartKeyTap(108)
        tap.onEvent(on(108, 0))
        tap.onEvent(on(108, 50))
        assertTrue(tap.onEvent(off(108, 100)))
        assertFalse(tap.onEvent(off(108, 150)))
    }

    @Test
    fun `other keys are ignored`() {
        val tap = StartKeyTap(108)
        assertFalse(tap.onEvent(on(60, 0)))
        assertFalse(tap.onEvent(off(60, 100)))
    }

    @Test
    fun `a repeated press during a held key at reset needs a release first`() {
        val tap = StartKeyTap(108)
        tap.onEvent(on(108, 0))
        tap.reset()
        assertFalse(tap.onEvent(on(108, 50)))
        assertFalse(tap.onEvent(off(108, 100)))
        assertFalse(tap.onEvent(on(108, 150)))
        assertTrue(tap.onEvent(off(108, 200)))
    }

    @Test
    fun `a reconnect clears the held press`() {
        val tap = StartKeyTap(108)
        tap.onEvent(on(108, 0))
        assertFalse(tap.onEvent(LinkResumed(50 * ms)))
        assertFalse(tap.onEvent(off(108, 100)))
        tap.onEvent(on(108, 200))
        assertTrue(tap.onEvent(off(108, 250)))
    }

    @Test
    fun `a release with an earlier timestamp cannot start`() {
        val tap = StartKeyTap(108)
        tap.onEvent(on(108, 100))
        assertFalse(tap.onEvent(off(108, 50)))
    }
}
