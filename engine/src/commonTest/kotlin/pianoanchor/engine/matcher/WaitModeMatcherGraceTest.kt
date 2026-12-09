package pianoanchor.engine.matcher

import pianoanchor.core.model.ChordIncomplete
import pianoanchor.core.model.ChordMark
import pianoanchor.core.model.ChordQuality
import pianoanchor.core.model.MatchEvent
import pianoanchor.core.model.MidiNote
import pianoanchor.core.model.NoteOff
import pianoanchor.core.model.NoteOn
import pianoanchor.core.model.PassageComplete
import pianoanchor.core.model.WrongNote
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val MS = 1_000_000L
private const val F3 = 53
private const val E3 = 52
private const val FIRST_BAR_C3 = 48

/** The grace for the last chord of a lead sheet (E4 G4 A4 C5; C from bar 1, F from bar 2). */
class WaitModeMatcherGraceTest {
    private val lead = leadSheet()
    private val lastAt = 3_000L

    /** C3 under bar 1 and the melody, the last melody note at [lastAt] ms; returns the state and the events so far. */
    private fun playedToTheEnd(): Pair<MatchState, List<MatchEvent>> {
        var state = WaitModeMatcher.start(lead)
        val out = ArrayList<MatchEvent>()
        listOf(0L to FIRST_BAR_C3, 100L to 64, 1_000L to 67, 2_000L to 69, lastAt to 72).forEach { (ms, note) ->
            val step = WaitModeMatcher.reduce(state, NoteOn(ms * MS, 0, MidiNote(note), 80))
            state = step.state
            out += step.events
        }
        return state to out
    }

    private fun MatchState.on(
        ms: Long,
        note: Int,
    ) = WaitModeMatcher.reduce(this, NoteOn(ms * MS, 0, MidiNote(note), 80))

    @Test
    fun `the last step with a held span opens the grace`() {
        val (state, _) = playedToTheEnd()

        assertTrue(state.finishing)
        assertFalse(state.complete)
        assertEquals(lastAt * MS + 90 * MS, state.graceEndsNanos)
    }

    @Test
    fun `a bass note 40 ms after the last melody note fits the last chord`() {
        val (state, _) = playedToTheEnd()
        val step = state.on(lastAt + 40, F3)

        assertEquals(listOf(PassageComplete(lastAt * MS, 3)), step.events)
        assertTrue(step.state.complete)
        assertFalse(step.state.finishing)
        assertNull(step.state.graceEndsNanos)
    }

    @Test
    fun `finish after the deadline reports the last chord`() {
        val (state, _) = playedToTheEnd()
        val step = WaitModeMatcher.finish(state)

        assertEquals(
            listOf(
                ChordIncomplete(lastAt * MS, 3, setOf(F3, 57, 48).map(::MidiNote).toSet()),
                PassageComplete(lastAt * MS, 3),
            ),
            step.events,
        )
        assertTrue(step.state.complete)
    }

    @Test
    fun `a note after the deadline ends the grace and is ignored`() {
        val (state, _) = playedToTheEnd()
        val step = state.on(lastAt + 150, F3)

        assertEquals(listOf(ChordIncomplete::class, PassageComplete::class), step.events.map { it::class })
        assertEquals(setOf(lastAt * MS), step.events.map { it.timestampNanos }.toSet())
        assertTrue(step.state.complete)
        assertTrue(
            WaitModeMatcher.reduce(step.state, NoteOn((lastAt + 160) * MS, 0, MidiNote(F3), 80)).events.isEmpty(),
        )
    }

    @Test
    fun `while finishing the penultimate chord does not count`() {
        val (state, _) = playedToTheEnd()
        val step = state.on(lastAt + 30, E3)

        assertEquals(listOf(WrongNote((lastAt + 30) * MS, 3, MidiNote(E3))), step.events)
        assertTrue(step.state.finishing)
    }

    @Test
    fun `while finishing melody notes and other events are ignored`() {
        val (state, _) = playedToTheEnd()

        assertTrue(state.on(lastAt + 20, 72).events.isEmpty())
        assertTrue(state.on(lastAt + 20, 72).state.finishing)
        assertTrue(WaitModeMatcher.reduce(state, NoteOff((lastAt + 20) * MS, 0, MidiNote(72), 0)).events.isEmpty())
    }

    @Test
    fun `finish does nothing unless finishing`() {
        val state = WaitModeMatcher.start(lead)

        assertEquals(MatchStep(state, emptyList()), WaitModeMatcher.finish(state))
    }

    @Test
    fun `with nothing held the passage completes at once`() {
        var state = WaitModeMatcher.start(lead)
        val events = ArrayList<MatchEvent>()
        listOf(0L to 48, 100L to 64, 200L to 67, 300L to 69, 400L to 53, 500L to 72).forEach { (ms, note) ->
            val step = state.on(ms, note)
            state = step.state
            events += step.events
        }

        assertTrue(state.complete)
        assertFalse(state.finishing)
        assertEquals(PassageComplete(500 * MS, 3), events.last())
    }

    @Test
    fun `a note fitting one of two held spans leaves the other held`() {
        val marks =
            listOf(
                ChordMark(0, 0, ChordQuality.MAJOR),
                ChordMark(3_840, 5, ChordQuality.MAJOR),
                ChordMark(5_760, 7, ChordQuality.MAJOR),
                ChordMark(6_240, 0, ChordQuality.MAJOR),
            )
        var state = WaitModeMatcher.start(lead.copy(chords = marks))
        listOf(0L to 64, 100L to 67, 200L to 69, 300L to 72).forEach { (ms, note) -> state = state.on(ms, note).state }
        val held = state.pendingSpans.size
        val step = state.on(330, 47) // B2: fits the G span only

        assertEquals(held - 1, step.state.pendingSpans.size)
        assertTrue(step.state.finishing)
        assertTrue(step.events.isEmpty())
        val finished = WaitModeMatcher.finish(step.state).events
        assertEquals(held - 1, finished.count { it is ChordIncomplete })
    }

    @Test
    fun `while finishing the rest of an already fitted last chord is neutral`() {
        val marks =
            listOf(
                ChordMark(0, 0, ChordQuality.MAJOR),
                ChordMark(3_840, 5, ChordQuality.MAJOR),
                ChordMark(5_760, 7, ChordQuality.MAJOR),
                ChordMark(6_240, 0, ChordQuality.MAJOR),
            )
        var state = WaitModeMatcher.start(lead.copy(chords = marks))
        listOf(0L to 64, 100L to 67, 200L to 69, 300L to 72).forEach { (ms, note) -> state = state.on(ms, note).state }
        val afterB2 = state.on(330, 47).state // B2 fits the G span
        val step = afterB2.on(340, 50) // D3: in the G chord only, no held span left for it

        assertTrue(step.events.isEmpty())
        assertEquals(afterB2.pendingSpans, step.state.pendingSpans)
        assertTrue(step.state.finishing)
    }
}
