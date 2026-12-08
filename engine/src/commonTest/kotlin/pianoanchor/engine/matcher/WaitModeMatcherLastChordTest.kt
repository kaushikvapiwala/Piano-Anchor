package pianoanchor.engine.matcher

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import pianoanchor.core.model.ChordIncomplete
import pianoanchor.core.model.ChordMark
import pianoanchor.core.model.ChordQuality
import pianoanchor.core.model.ControlChange
import pianoanchor.core.model.MatchEvent
import pianoanchor.core.model.MidiEvent
import pianoanchor.core.model.MidiNote
import pianoanchor.core.model.NoteOn
import pianoanchor.core.model.Passage
import pianoanchor.core.model.PassageComplete
import pianoanchor.core.model.StepCorrect
import pianoanchor.core.model.TimeSignature
import pianoanchor.core.model.WrongNote
import pianoanchor.engine.content.NoteText
import pianoanchor.testing.TEST_RIGHTS
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val MS = 1_000_000L
private val TIME = TimeSignature(4, 4)

private fun at(
    ms: Long,
    note: Int,
): MidiEvent = NoteOn(ms * MS, 0, MidiNote(note), 80)

/** Wait mode on a lead sheet: chords that start mid-step, and the grace after the last melody note. */
@OptIn(ExperimentalCoroutinesApi::class)
class WaitModeMatcherLastChordTest {
    private val wholes =
        Passage(
            "test:wholes",
            "Wholes",
            NoteText.parse("C5w C5w", TIME),
            TIME,
            80,
            TEST_RIGHTS,
            chords =
                listOf(
                    ChordMark(0, 0, ChordQuality.MAJOR),
                    ChordMark(1920, 7, ChordQuality.MAJOR),
                    ChordMark(3840, 0, ChordQuality.MAJOR),
                ),
            freeLeftHand = true,
        )
    private val gSpan = setOf(MidiNote(55), MidiNote(59), MidiNote(50))

    private fun play(
        music: Passage,
        vararg played: MidiEvent,
    ): Pair<MatchState, List<MatchEvent>> {
        var state = WaitModeMatcher.start(music)
        val out = ArrayList<MatchEvent>()
        played.forEach {
            val step = WaitModeMatcher.reduce(state, it)
            state = step.state
            out += step.events
        }
        return state to out
    }

    private fun gReports(events: List<MatchEvent>) =
        events.filterIsInstance<ChordIncomplete>().filter {
            it.missing ==
                gSpan
        }

    @Test
    fun `a chord that starts mid-step is reported when it closes`() {
        val (_, events) = play(wholes, at(0, 48), at(0, 72), at(2000, 72))

        assertEquals(listOf(ChordIncomplete(2000 * MS, 0, gSpan)), gReports(events))
    }

    @Test
    fun `a fitting note under the mid-step chord silences it`() {
        val (_, events) = play(wholes, at(0, 48), at(1000, 43), at(1000, 72), at(2000, 72))

        assertTrue(gReports(events).isEmpty())
    }

    @Test
    fun `the last chord gets the grace`() {
        val (state, events) =
            play(
                leadSheet(),
                at(0, 48),
                at(1000, 64),
                at(2000, 67),
                at(3000, 69),
                at(4000, 72),
                at(4040, 53),
            )
        assertTrue(state.finishing)
        assertFalse(state.complete)

        val end = WaitModeMatcher.finish(state, 4090 * MS)
        assertTrue((events + end.events).none { it is ChordIncomplete })
        assertEquals(PassageComplete(4000 * MS, 3), end.events.single())
        assertTrue(end.state.complete)
    }

    @Test
    fun `the last chord is reported after the grace`() {
        val (state, events) = play(leadSheet(), at(0, 48), at(1000, 64), at(2000, 67), at(3000, 69), at(4000, 72))
        assertTrue(events.none { it is ChordIncomplete })

        val end = WaitModeMatcher.finish(state, 4090 * MS)
        assertEquals(
            listOf(
                ChordIncomplete(4090 * MS, 3, setOf(MidiNote(53), MidiNote(57), MidiNote(48))),
                PassageComplete(4000 * MS, 3),
            ),
            end.events,
        )
    }

    @Test
    fun `a late note ends the grace before counting`() {
        val (state, _) = play(leadSheet(), at(0, 48), at(1000, 64), at(2000, 67), at(3000, 69), at(4000, 72))

        val late = WaitModeMatcher.reduce(state, at(4150, 53))
        assertEquals(listOf(ChordIncomplete::class, PassageComplete::class), late.events.map { it::class })
        assertTrue(late.state.complete)
        assertEquals(state.fitSpans, late.state.fitSpans)
    }

    @Test
    fun `while finishing only left-hand notes count`() {
        val (state, _) = play(leadSheet(), at(0, 48), at(1000, 64), at(2000, 67), at(3000, 69), at(4000, 72))

        assertEquals(state, WaitModeMatcher.reduce(state, at(4010, 72)).state)
        assertEquals(state, WaitModeMatcher.reduce(state, ControlChange(4_011 * MS, 0, 64, 127)).state)
        val wrong = WaitModeMatcher.reduce(state, at(4020, 49))
        assertEquals(listOf(WrongNote(4020 * MS, 3, MidiNote(49))), wrong.events)
    }

    @Test
    fun `with nothing held the passage completes at once`() {
        val (state, events) =
            play(
                leadSheet(),
                at(0, 48),
                at(1000, 64),
                at(2000, 67),
                at(2500, 53),
                at(3000, 69),
                at(4000, 72),
            )

        assertTrue(state.complete)
        assertEquals(PassageComplete(4000 * MS, 3), events.last())
        assertEquals(StepCorrect(4000 * MS, 3), events[events.size - 2])
        assertEquals(state, WaitModeMatcher.finish(state, 4090 * MS).state)
    }

    @Test
    fun `matchWaitMode completes 90 ms after the last note with no input`() =
        runTest {
            val upstream =
                flow<MidiEvent> {
                    listOf(at(0, 48), at(1000, 64), at(2000, 67), at(3000, 69), at(4000, 72)).forEach { emit(it) }
                    kotlinx.coroutines.awaitCancellation()
                }

            val events = upstream.matchWaitMode(leadSheet()).toList()

            assertEquals(90, currentTime)
            assertEquals(listOf(ChordIncomplete::class, PassageComplete::class), events.takeLast(2).map { it::class })
        }

    @Test
    fun `matchWaitMode ends the grace when the input ends`() =
        runTest {
            val upstream =
                flow<MidiEvent> {
                    listOf(at(0, 48), at(1000, 64), at(2000, 67), at(3000, 69), at(4000, 72)).forEach { emit(it) }
                }

            val events = upstream.matchWaitMode(leadSheet()).toList()

            assertEquals(PassageComplete(4000 * MS, 3), events.last())
        }

    @Test
    fun `matchWaitMode of a lead sheet stops when the input ends early`() =
        runTest {
            val upstream = flow<MidiEvent> { emit(at(0, 64)) }

            assertEquals(listOf(StepCorrect(0, 0)), upstream.matchWaitMode(leadSheet()).toList())
        }

    @Test
    fun `matchWaitMode counts a bass note inside the grace`() =
        runTest {
            val upstream =
                flow<MidiEvent> {
                    listOf(
                        at(0, 48),
                        at(1000, 64),
                        at(2000, 67),
                        at(3000, 69),
                        at(4000, 72),
                        at(4040, 53),
                    ).forEach { emit(it) }
                    kotlinx.coroutines.awaitCancellation()
                }

            val events = upstream.matchWaitMode(leadSheet()).toList()

            assertTrue(events.none { it is ChordIncomplete })
            assertEquals(PassageComplete(4000 * MS, 3), events.last())
        }
}
