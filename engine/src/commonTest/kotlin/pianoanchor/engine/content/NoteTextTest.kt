package pianoanchor.engine.content

import pianoanchor.core.model.MidiNote
import pianoanchor.core.model.Slur
import pianoanchor.core.model.TICKS_PER_QUARTER
import pianoanchor.core.model.TimeSignature
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

private const val Q = TICKS_PER_QUARTER

/** A sixteenth-note bar: any whole number of sixteenths fits, so tests of single events need no padding. */
private val ANY_LENGTH = TimeSignature(1, 16)

private val FOUR_FOUR = TimeSignature(4, 4)

class NoteTextTest {
    private fun pitches(text: String) = NoteText.parse(text, ANY_LENGTH).map { step -> step.pitches.map { it.number } }

    private fun message(
        text: String,
        time: TimeSignature = FOUR_FOUR,
    ) = assertFailsWith<IllegalArgumentException> { NoteText.parse(text, time) }.message.orEmpty()

    @Test
    fun `parses names, accidentals and octaves`() {
        assertEquals(
            listOf(listOf(60), listOf(66), listOf(58), listOf(0), listOf(127)),
            pitches("C4q F#4q Bb3q C-1q G9q"),
        )
    }

    @Test
    fun `lengths in ticks including dotted`() {
        val steps = NoteText.parse("C4w C4h C4q C4e C4s C4h. C4q.", ANY_LENGTH)
        assertEquals(
            listOf(4 * Q, 2 * Q, Q, Q / 2, Q / 4, 3 * Q, Q * 3 / 2),
            steps.map { it.notes.single().lengthTicks },
        )
        assertEquals(
            listOf(0, 4 * Q, 6 * Q, 7 * Q, 7 * Q + Q / 2, 7 * Q + Q * 3 / 4, 10 * Q + Q * 3 / 4),
            steps.map { it.onsetTicks },
        )
    }

    @Test
    fun `chord shares onset and length`() {
        val step = NoteText.parse("[C4 E4 G4]h rh", ANY_LENGTH).single()
        assertEquals(0, step.onsetTicks)
        assertEquals(setOf(MidiNote(60), MidiNote(64), MidiNote(67)), step.pitches)
        assertEquals(setOf(2 * Q), step.notes.map { it.lengthTicks }.toSet())
    }

    @Test
    fun `rest moves later onsets`() {
        assertEquals(listOf(0, 2 * Q), NoteText.parse("C4q rq D4h", FOUR_FOUR).map { it.onsetTicks })
        assertEquals(listOf(2 * Q), NoteText.parse("rh C4h", FOUR_FOUR).map { it.onsetTicks })
    }

    @Test
    fun `bar lines must fill the time signature`() {
        assertEquals(3, NoteText.parse("C4h D4h | E4w", FOUR_FOUR).size)
        assertEquals(6, NoteText.parse("C4q D4q E4q | F4q G4q A4q |", TimeSignature(3, 4)).size)
        assertEquals(
            "token 5 '|': bar has 2880 ticks, expected 3840 for TimeSignature(beats=4, beatUnit=4)",
            message("C4w | C4h D4q |"),
        )
        assertTrue(message("C4w | | C4w").startsWith("token 3 '|': bar has 0 ticks"))
        assertTrue(message("C4h D4h E4q").startsWith("the last bar has 960 ticks"))
    }

    @Test
    fun `a short first bar is a pickup whose onsets keep their written beats`() {
        val pickup = NoteText.parseWithPickup("G4q | C5w", FOUR_FOUR)

        assertEquals(Q, pickup.pickupTicks)
        assertEquals(listOf(3 * Q, 4 * Q), pickup.steps.map { it.onsetTicks })
    }

    @Test
    fun `a full first bar is not a pickup`() {
        val parsed = NoteText.parseWithPickup("G4w | C5w", FOUR_FOUR)

        assertEquals(0, parsed.pickupTicks)
        assertEquals(listOf(0, 4 * Q), parsed.steps.map { it.onsetTicks })
    }

    @Test
    fun `an empty first bar cannot be a pickup`() {
        assertTrue(message("| C4w").startsWith("token 1 '|': bar has 0 ticks"))
    }

    @Test
    fun `two hands must write the same pickup length`() {
        val error =
            assertFailsWith<IllegalArgumentException> {
                chordPassage(
                    "pickup",
                    "Pickup",
                    "rh | C3w",
                    80,
                    emptySet(),
                    exerciseRights("test"),
                    right = "G4q | C5w",
                )
            }
        assertTrue("1920" in error.message.orEmpty())
        assertTrue("960" in error.message.orEmpty())
    }

    @Test
    fun `a hand may rest through the pickup and chords begin at the first full bar`() {
        val piece =
            chordPassage(
                "pickup",
                "Pickup",
                "rq | C3w",
                80,
                emptySet(),
                exerciseRights("test"),
                right = "G4q | C5w",
                chords = "C",
            )

        assertEquals(Q, piece.pickupTicks)
        assertEquals(listOf(3 * Q, 4 * Q), piece.steps.map { it.onsetTicks })
        assertEquals(4 * Q, piece.chords.single().onsetTicks)
    }

    @Test
    fun `after a bar line the last bar must be exactly one bar`() {
        assertEquals(2, NoteText.parse("C4w | D4w", FOUR_FOUR).size)
        assertTrue(message("C4w | D4w E4w").startsWith("the last bar has 7680 ticks"))
    }

    @Test
    fun `rejects text with only rests`() = assertEquals("note text has no notes, only rests", message("rw"))

    @Test
    fun `any whitespace separates tokens`() = assertEquals(listOf(listOf(60), listOf(62)), pitches("C4q\n\tD4q"))

    @Test
    fun `rejects unknown name`() {
        assertEquals("token 7 'H4q': unknown note name", message("C4h C4h | C4w | C4h H4q"))
        assertTrue(message("C4q Cq").contains("octave number"))
    }

    @Test
    fun `rejects octave out of range`() {
        assertTrue(message("C10q").contains("octave 10 out of range"))
        assertTrue(message("C99999999999q").startsWith("token 1 'C99999999999q': octave 99999999999 out of range"))
        assertTrue(message("G#9q").contains("outside MIDI"))
        assertTrue(message("C-2q").contains("octave -2 out of range"))
        assertTrue(message("Cb-1q").contains("pitch -1 is outside MIDI"))
    }

    @Test
    fun `rejects empty text`() {
        assertEquals("note text is empty", message("  "))
    }

    @Test
    fun `error names the token`() {
        assertTrue(message("C4q C4z").startsWith("token 2 'C4z': unknown length 'z'"))
        assertTrue(message("[C4 E4q]q").startsWith("token 1 '[C4 E4q]q'"))
        assertTrue(message("[]q").contains("empty chord"))
        assertTrue(message("[ C4]q").contains("unknown note name"))
        assertTrue(message("[C4 C4]q").contains("same pitch twice"))
        assertTrue(message("C4w [C4 E4").startsWith("token 2 '[C4 E4': chord is not closed"))
    }

    private fun parsed(text: String) = NoteText.parseWithPickup(text, FOUR_FOUR)

    @Test
    fun `a slur runs from its opening event to its closing event`() {
        assertEquals(listOf(Slur(0, 2 * Q)), parsed("(C4q D4q E4q) F4q").slurs)
        assertEquals(listOf(Slur(0, 4 * Q)), parsed("(C4q D4q E4q F4q | G4q) A4q B4q C5q").slurs)
        assertEquals(listOf(Slur(0, Q)), parsed("([E4 G4]q C5q) D5h").slurs)
    }

    @Test
    fun `a slur moves with the pickup`() {
        val parsed = NoteText.parseWithPickup("G4q (A4q | B4q C5q) D5h", FOUR_FOUR)
        assertEquals(listOf(Slur(3 * Q, 5 * Q)), parsed.slurs)
    }

    @Test
    fun `a fingered note keeps its finger`() {
        assertEquals(
            3,
            NoteText
                .parse("E4/3q rh rq", FOUR_FOUR)
                .single()
                .notes
                .single()
                .finger,
        )
    }

    @Test
    fun `a chord keeps each finger`() {
        val notes = NoteText.parse("[C4/1 E4/3 G4/5]w", FOUR_FOUR).single().notes
        assertEquals(mapOf(60 to 1, 64 to 3, 67 to 5), notes.associate { it.pitch.number to it.finger })
    }

    @Test
    fun `unfingered notes have no finger`() {
        assertEquals(
            null,
            NoteText
                .parse("C4w", FOUR_FOUR)
                .single()
                .notes
                .single()
                .finger,
        )
    }

    @Test
    fun `a finger outside 1 to 5 is rejected`() {
        for (text in listOf("E4/7w", "E4/0w", "E4/99999999999w")) {
            val e = assertFailsWith<IllegalArgumentException> { NoteText.parse(text, FOUR_FOUR) }
            assertTrue("finger must be 1-5" in e.message.orEmpty(), e.message)
        }
    }

    @Test
    fun `a finger mark without a number is rejected`() {
        val e = assertFailsWith<IllegalArgumentException> { NoteText.parse("E4/w", FOUR_FOUR) }
        assertTrue("expected a finger number" in e.message.orEmpty())
    }

    @Test
    fun `finger works with dots, staccato and slurs`() {
        val steps = NoteText.parse("F#3/2h. rq", FOUR_FOUR)
        assertEquals(
            2,
            steps
                .first()
                .notes
                .single()
                .finger,
        )
        val slurred = NoteText.parse("(G4/1q' A4/2q) B4h", FOUR_FOUR)
        assertEquals(listOf(1, 2, null), slurred.map { it.notes.single().finger })
        assertTrue(slurred[0].notes.single().staccato)
    }

    @Test
    fun `a dot after a note marks it staccato`() {
        val steps = NoteText.parse("C4q' D4q E4h", FOUR_FOUR)
        assertEquals(listOf(true, false, false), steps.map { step -> step.notes.single().staccato })
        assertEquals(Q, steps[0].notes.single().lengthTicks)
        val chord = NoteText.parse("[E4 G4]q.'", ANY_LENGTH).single()
        assertTrue(chord.notes.all { it.staccato && it.lengthTicks == Q + Q / 2 })
    }

    @Test
    fun `unbalanced or nested slurs are refused naming the token`() {
        assertTrue(message("(C4q (D4q) E4h)").startsWith("token 2 '(D4q)'"))
        assertTrue(message("C4q) D4q E4h").startsWith("token 1 'C4q)'"))
        assertTrue(message("(C4q D4q E4h").contains("never closed"))
        assertTrue(message("(C4q) D4q E4h").contains("at least two notes"))
        assertTrue(message("(C4q D4q(E4q E4h)").contains("slur mark belongs"))
    }

    @Test
    fun `a chord passage takes the right hand slurs and refuses left hand slurs`() {
        val rights = exerciseRights("test")
        val passage =
            chordPassage("s", "S", "C3h. ", 80, emptySet(), rights, right = "(C4q D4q) E4q", timeSignature = THREE_FOUR)
        assertEquals(listOf(Slur(0, Q)), passage.slurs)
        assertFailsWith<IllegalArgumentException> {
            chordPassage("s", "S", "(C4q D4q) E4q", 80, emptySet(), rights, timeSignature = THREE_FOUR)
        }
    }

    @Test
    fun `a slur mark on a rest is refused naming the token`() {
        assertTrue(message("(rq C4q D4q E4q)").startsWith("token 1 '(rq'"))
        assertTrue(message("(C4q D4q rq) E4q").contains("slur mark cannot sit on a rest"))
    }
}
