package pianoanchor.engine.lesson

import pianoanchor.core.model.TryCheck
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TryStaccatoTest {
    private fun TryRun.press(
        note: Int,
        at: Long,
    ) = onNoteOn(note, 80, at)

    private val staccato = TryCheck.Staccato(listOf(60, 62, 64), bpm = 60)

    @Test
    fun `staccato presses on the clicks held 200 ms each pass`() {
        val run =
            TryRun(staccato)
                .press(60, at = 0)
                .onNoteOff(60, 200)
                .press(62, at = 1000)
                .onNoteOff(62, 1200)
                .press(64, at = 2000)
        assertFalse(run.progress.finished)
        assertTrue(run.onNoteOff(64, 2200).progress.finished)
    }

    @Test
    fun `staccato held 600 ms fails with too long`() {
        val run =
            TryRun(staccato)
                .press(60, at = 0)
                .onNoteOff(60, 200)
                .press(62, at = 1000)
                .onNoteOff(62, 1600)
        assertEquals(TryProgress(0, 3, 60, null, false, 1, TryTiming.LONG), run.progress)
    }

    @Test
    fun `staccato key still down at the next press fails and a first note press restarts`() {
        val again = TryCheck.Staccato(listOf(60, 62, 60), bpm = 60)
        val held = TryRun(staccato).press(60, at = 0).press(62, at = 1000)
        assertEquals(TryTiming.LONG, held.progress.timing)
        val restarted =
            TryRun(again)
                .press(60, at = 0)
                .onNoteOff(60, 100)
                .press(62, at = 1000)
                .press(60, at = 2000)
        assertEquals(1, restarted.progress.done)
        assertEquals(TryTiming.LONG, restarted.progress.timing)
    }

    @Test
    fun `staccato a wrong note or a late press fails as in an even sequence`() {
        val wrong = TryRun(staccato).press(60, at = 0).onNoteOff(60, 100).press(65, at = 1000)
        assertEquals(TryProgress(1, 3, 62, 65, false, 1), wrong.progress)
        val late = TryRun(staccato).press(60, at = 0).onNoteOff(60, 100).press(62, at = 1900)
        assertEquals(TryTiming.LATE, late.progress.timing)
        assertEquals(1, late.progress.wrongCount)
        // An unrelated key coming up changes nothing.
        val run = TryRun(staccato).press(60, at = 0)
        assertEquals(run.progress, run.onNoteOff(61, 50).progress)
    }

    @Test
    fun `staccato ignores a second release and a press after the last note`() {
        val up = TryRun(staccato).press(60, at = 0).onNoteOff(60, 100)
        assertEquals(up.progress, up.onNoteOff(60, 200).progress)
        val last = up.press(62, at = 1000).onNoteOff(62, 1100).press(64, at = 2000)
        val extra = last.press(65, at = 2100)
        assertEquals(1, extra.progress.wrongCount)
        assertFalse(extra.progress.finished)
    }

    @Test
    fun `staccato a early press while the key is still held under the limit is early not long`() {
        val run = TryRun(staccato).press(60, at = 0).press(62, at = 400)
        assertEquals(TryTiming.EARLY, run.progress.timing)
        assertEquals(1, run.progress.wrongCount)
    }
}
