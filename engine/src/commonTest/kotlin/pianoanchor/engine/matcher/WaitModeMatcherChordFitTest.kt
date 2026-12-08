package pianoanchor.engine.matcher

import pianoanchor.core.model.ChordIncomplete
import pianoanchor.core.model.ChordMark
import pianoanchor.core.model.ChordQuality
import pianoanchor.core.model.MatchEvent
import pianoanchor.core.model.MidiEvent
import pianoanchor.core.model.MidiNote
import pianoanchor.core.model.NoteOn
import pianoanchor.core.model.Passage
import pianoanchor.core.model.PassageComplete
import pianoanchor.core.model.StepCorrect
import pianoanchor.core.model.WrongNote
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Wait mode on a lead sheet: the left hand is judged by chord fit, the melody advances. */
private const val TIME_BAR = 3840

class WaitModeMatcherChordFitTest {
    private val lead = leadSheet()
    private var clock = 0L

    private fun on(note: Int): MidiEvent = NoteOn(++clock * 1_000_000_000L, 0, MidiNote(note), 80)

    private fun run(
        vararg notes: Int,
        music: Passage = lead,
    ): Pair<MatchState, List<MatchEvent>> {
        var state = WaitModeMatcher.start(music)
        val out = ArrayList<MatchEvent>()
        notes.forEach {
            val step = WaitModeMatcher.reduce(state, on(it))
            state = step.state
            out += step.events
        }
        return state to out
    }

    @Test
    fun `a left-hand chord tone is silent, a non-chord tone is WrongNote`() {
        val (state, events) = run(48, 49)

        assertEquals(1, events.size)
        assertEquals(MidiNote(49), assertTrue(events[0] is WrongNote).let { (events[0] as WrongNote).note })
        assertEquals(0, state.stepIndex)
        assertEquals(setOf(0), state.fitSpans)
    }

    @Test
    fun `a span passed with no left hand gives one ChordIncomplete`() {
        // The check waits out the grace window: it is sent at the next note after it, before that note's own step.
        val (state, events) = run(64, 67, 69)

        val incomplete = events.filterIsInstance<ChordIncomplete>().single()
        assertEquals(setOf(MidiNote(48), MidiNote(52), MidiNote(55)), incomplete.missing)
        assertEquals(1, incomplete.stepIndex)
        assertEquals(
            listOf(StepCorrect::class, StepCorrect::class, ChordIncomplete::class, StepCorrect::class),
            events.map { it::class },
        )
        assertEquals(emptyList(), state.pendingSpans)
        assertTrue(run(64, 67).second.none { it is ChordIncomplete })
    }

    @Test
    fun `melody steps alone advance and a played span is not incomplete`() {
        val (state, events) = run(48, 64, 67, 69, 72)

        assertTrue(state.complete)
        // Only the second span (F) was left with no left hand; it is reported after the last step, before the end.
        assertEquals(
            listOf(
                StepCorrect::class,
                StepCorrect::class,
                StepCorrect::class,
                StepCorrect::class,
                ChordIncomplete::class,
                PassageComplete::class,
            ),
            events.map { it::class },
        )
        assertEquals(
            setOf(MidiNote(53), MidiNote(57), MidiNote(48)),
            events.filterIsInstance<ChordIncomplete>().single().missing,
        )
    }

    @Test
    fun `steps before the first chord mark have no span to complete`() {
        val late = lead.copy(chords = listOf(ChordMark(TIME_BAR, 0, ChordQuality.MAJOR)))
        val (_, events) = run(64, 67, music = late)

        assertTrue(events.none { it is ChordIncomplete })
    }

    @Test
    fun `a passage with written hands still treats low notes as wrong`() {
        var state = WaitModeMatcher.start(leadSheet(free = false).copy(chords = emptyList()))
        val step = WaitModeMatcher.reduce(state, on(48))
        state = step.state
        assertTrue(step.events.single() is WrongNote)
    }

    @Test
    fun `a left-hand note just after the last melody note of a span is judged against that span`() {
        // G4 closes the first span; C3 right after it still belongs to C, not to F, which now sounds.
        var state = WaitModeMatcher.start(lead)
        val events = ArrayList<MatchEvent>()
        listOf(0L to 64, 1_000L to 67, 1_050L to 52).forEach { (ms, note) ->
            val step = WaitModeMatcher.reduce(state, NoteOn(ms * 1_000_000L, 0, MidiNote(note), 80))
            state = step.state
            events += step.events
        }

        assertTrue(events.none { it is WrongNote })
        assertTrue(0 in state.fitSpans)
        // The on-time chord gets no incomplete even when the melody goes on.
        val after = WaitModeMatcher.reduce(state, NoteOn(2_000L * 1_000_000L, 0, MidiNote(69), 80))
        assertTrue(after.events.none { it is ChordIncomplete })
    }

    @Test
    fun `a left-hand note long after the span closed is judged against the new chord`() {
        var state = WaitModeMatcher.start(lead)
        val notes = listOf(64L to 64, 67L to 67)
        notes.forEach { (second, note) ->
            state = WaitModeMatcher.reduce(state, NoteOn(second * 1_000_000_000L, 0, MidiNote(note), 80)).state
        }
        val late = WaitModeMatcher.reduce(state, NoteOn(100 * 1_000_000_000L, 0, MidiNote(52), 80))

        assertTrue(late.events.any { it is WrongNote })
    }

    @Test
    fun `a left-hand note fitting any chord under one melody step is accepted`() {
        val whole =
            lead.copy(
                steps =
                    pianoanchor.engine.content.NoteText
                        .parse("E4w", pianoanchor.core.model.TimeSignature(4, 4)),
                chords = listOf(ChordMark(0, 0, ChordQuality.MAJOR), ChordMark(1920, 5, ChordQuality.MAJOR)),
            )
        val (state, events) = run(48, 53, music = whole)

        assertTrue(events.isEmpty())
        assertEquals(setOf(0, 1), state.fitSpans)
    }

    @Test
    fun `a left-hand note before the first chord mark is neutral`() {
        val late = lead.copy(chords = listOf(ChordMark(TIME_BAR, 0, ChordQuality.MAJOR)))
        val (state, events) = run(49, music = late)

        assertTrue(events.isEmpty())
        assertTrue(state.fitSpans.isEmpty())
    }

    @Test
    fun `a chord change inside a melody step is also accepted`() {
        val inside =
            lead.copy(
                chords = listOf(ChordMark(0, 0, ChordQuality.MAJOR), ChordMark(960, 5, ChordQuality.MAJOR)),
            )
        val (state, events) = run(57, music = inside)

        assertTrue(events.isEmpty())
        assertEquals(setOf(1), state.fitSpans)
    }

    @Test
    fun `a loop with no chord line makes left-hand notes neutral`() {
        val loop = lead.copy(chords = emptyList())
        val (state, events) = run(49, 64, 67, music = loop)

        assertTrue(events.none { it is WrongNote || it is ChordIncomplete })
        assertTrue(state.fitSpans.isEmpty())
    }

    @Test
    fun `a melody note inside the grace window sends the held incomplete chord first`() {
        var state = WaitModeMatcher.start(lead)
        val events = ArrayList<MatchEvent>()
        listOf(0L to 64, 1_000L to 67, 1_010L to 69).forEach { (ms, note) ->
            val step = WaitModeMatcher.reduce(state, NoteOn(ms * 1_000_000L, 0, MidiNote(note), 80))
            state = step.state
            events += step.events
        }

        assertEquals(
            listOf(StepCorrect::class, StepCorrect::class, ChordIncomplete::class, StepCorrect::class),
            events.map { it::class },
        )
    }

    /** Three whole-note C5 steps over [chords] (root at tick, all major). */
    private fun wholeNotes(vararg chords: Pair<Int, Int>): Passage =
        lead.copy(
            steps =
                pianoanchor.engine.content.NoteText
                    .parse("C5w C5w C5w", pianoanchor.core.model.TimeSignature(4, 4)),
            chords = chords.map { (tick, root) -> ChordMark(tick, root, ChordQuality.MAJOR) },
        )

    /** The C, F and G major chords in octave 3, as `ChordIncomplete.missing` gives them. */
    private val cfg =
        listOf(setOf(48, 52, 55), setOf(53, 57, 48), setOf(55, 59, 50)).map {
            it.mapTo(HashSet(), ::MidiNote)
        }

    private val midStep = wholeNotes(0 to 0, 1920 to 7, TIME_BAR to 0)

    @Test
    fun `a chord that starts mid-step is reported when its step is played`() {
        val (_, events) = run(48, 72, 72, music = midStep)

        val incomplete = events.filterIsInstance<ChordIncomplete>().single()
        assertEquals(setOf(MidiNote(55), MidiNote(59), MidiNote(50)), incomplete.missing)
        assertEquals(0, incomplete.stepIndex)
    }

    @Test
    fun `a fitting note under the mid-step chord silences it`() {
        val (_, events) = run(48, 43, 72, 72, music = midStep)

        assertTrue(events.none { it is ChordIncomplete })
    }

    @Test
    fun `two unfitted spans in one step give reports in span order`() {
        val (_, events) = run(72, 72, music = wholeNotes(0 to 0, 960 to 5, 1920 to 7, TIME_BAR to 0))

        val incomplete = events.filterIsInstance<ChordIncomplete>()
        assertEquals(cfg, incomplete.map { it.missing })
        assertEquals(listOf(0, 0, 0), incomplete.map { it.stepIndex })
    }

    @Test
    fun `the last step still reports its unfitted spans at once`() {
        val (state, events) = run(72, 72, 72, music = wholeNotes(0 to 0, 8640 to 5, 9600 to 7))

        assertEquals(
            listOf(StepCorrect::class, StepCorrect::class, StepCorrect::class) +
                listOf(ChordIncomplete::class, ChordIncomplete::class, ChordIncomplete::class, PassageComplete::class),
            events.map { it::class },
        )
        assertEquals(cfg, events.filterIsInstance<ChordIncomplete>().map { it.missing })
        assertTrue(state.pendingSpans.isEmpty())
    }
}
