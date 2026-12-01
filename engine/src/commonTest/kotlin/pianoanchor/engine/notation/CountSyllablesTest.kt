package pianoanchor.engine.notation

import pianoanchor.core.model.MidiNote
import pianoanchor.core.model.Passage
import pianoanchor.core.model.ScoreNote
import pianoanchor.core.model.Step
import pianoanchor.core.model.TICKS_PER_QUARTER
import pianoanchor.core.model.TimeSignature
import pianoanchor.engine.content.FOUR_FOUR
import pianoanchor.engine.content.NoteText
import pianoanchor.engine.content.THREE_FOUR
import pianoanchor.engine.content.exerciseRights
import kotlin.test.Test
import kotlin.test.assertEquals

private const val Q = TICKS_PER_QUARTER
private val SIX_EIGHT = TimeSignature(6, 8)
private val C4 = MidiNote(60)
private val D4 = MidiNote(62)

class CountSyllablesTest {
    private fun passage(
        text: String,
        time: TimeSignature = FOUR_FOUR,
    ): Passage = Passage("p", "P", NoteText.parse(text, time), time, 80, exerciseRights("test"))

    @Test
    fun `four four quarters count 1 2 3 4`() {
        val p = passage("C4q D4q E4q F4q")
        assertEquals(listOf(0 to "1", Q to "2", 2 * Q to "3", 3 * Q to "4"), CountSyllables.of(p))
    }

    @Test
    fun `four four eighths count 1 and 2 and`() {
        val p = passage("C4e D4e E4e F4e G4h")
        assertEquals(
            listOf(0 to "1", Q / 2 to "&", Q to "2", Q + Q / 2 to "&", 2 * Q to "3"),
            CountSyllables.of(p),
        )
    }

    @Test
    fun `three four dotted half counts 1`() {
        val p = passage("C4h.", THREE_FOUR)
        assertEquals(listOf(0 to "1"), CountSyllables.of(p))
    }

    @Test
    fun `six eight eighths count 1 2 3 4 5 6`() {
        val p = passage("C4e D4e E4e F4e G4e A4e", SIX_EIGHT)
        val e = Q / 2
        assertEquals(
            listOf(0 to "1", e to "2", 2 * e to "3", 3 * e to "4", 4 * e to "5", 5 * e to "6"),
            CountSyllables.of(p),
        )
    }

    @Test
    fun `quarter eighth in six eight counts 1 3`() {
        val p = passage("C4q D4e E4q F4e", SIX_EIGHT)
        val e = Q / 2
        assertEquals(listOf(0 to "1", 2 * e to "3", 3 * e to "4", 5 * e to "6"), CountSyllables.of(p))
    }

    @Test
    fun `a rest start gets its syllable`() {
        val p = passage("C4q rq E4h")
        assertEquals(listOf(0 to "1", Q to "2", 2 * Q to "3"), CountSyllables.of(p))
    }

    @Test
    fun `a one beat pickup in four four is 4`() {
        val parsed = NoteText.parseWithPickup("G4q | C5w", FOUR_FOUR)
        val p = Passage("p", "P", parsed.steps, FOUR_FOUR, 80, exerciseRights("test"), pickupTicks = parsed.pickupTicks)
        assertEquals(listOf(3 * Q to "4", 4 * Q to "1"), CountSyllables.of(p))
    }

    @Test
    fun `sixteenth positions get no syllable in simple or compound metre`() {
        val sixteenth = Q / 4
        val simple =
            Passage(
                id = "s",
                title = "S",
                steps =
                    listOf(
                        Step(0, setOf(ScoreNote(C4, sixteenth))),
                        Step(sixteenth, setOf(ScoreNote(D4, sixteenth))),
                        Step(Q / 2, setOf(ScoreNote(C4, Q / 2))),
                        Step(Q, setOf(ScoreNote(D4, 3 * Q))),
                    ),
                timeSignature = FOUR_FOUR,
                tempoBpm = 80,
                rights = exerciseRights("test"),
            )
        assertEquals(listOf(0 to "1", Q / 2 to "&", Q to "2"), CountSyllables.of(simple))

        val compound =
            Passage(
                id = "c",
                title = "C",
                steps =
                    listOf(
                        Step(0, setOf(ScoreNote(C4, sixteenth))),
                        Step(sixteenth, setOf(ScoreNote(D4, sixteenth))),
                        Step(Q / 2, setOf(ScoreNote(C4, 5 * (Q / 2)))),
                    ),
                timeSignature = SIX_EIGHT,
                tempoBpm = 80,
                rights = exerciseRights("test"),
            )
        assertEquals(listOf(0 to "1", Q / 2 to "2"), CountSyllables.of(compound))
    }
}
