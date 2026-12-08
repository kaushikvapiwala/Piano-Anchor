package pianoanchor.engine.content

import pianoanchor.core.model.RightsStatus
import pianoanchor.core.model.Track
import pianoanchor.core.model.TryCheck
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class Unit8Test {
    private val unit8 get() = Curriculum.units.first { it.id == "unit-8" }

    @Test
    fun `unit 8 opens course 3 after unit 7 and before unit 9 with five core skills`() {
        val ids = Curriculum.units.map { it.id }
        assertEquals(ids.indexOf("unit-7") + 1, ids.indexOf("unit-8"))
        assertEquals(ids.indexOf("unit-9"), ids.indexOf("unit-8") + 1)
        assertEquals("Moving the hand", unit8.title)
        assertEquals(
            listOf("middle-c-position", "hand-shift", "high-ledger-notes", "low-ledger-notes", "shift-song"),
            unit8.skills,
        )
        unit8.skills.forEach { assertEquals(Track.CORE, Curriculum.graph.byId(it)!!.track, it) }
        assertEquals(
            mapOf(
                "middle-c-position" to setOf("lh-c-position", "scale-song"),
                "hand-shift" to setOf("rh-g-position", "middle-c-position"),
                "high-ledger-notes" to setOf("treble-clef", "hand-shift"),
                "low-ledger-notes" to setOf("bass-clef-whole-note", "high-ledger-notes"),
                "shift-song" to setOf("hand-shift", "melody-and-chords"),
            ),
            unit8.skills.associateWith { Curriculum.graph.byId(it)!!.prerequisites },
        )
    }

    @Test
    fun `unit 8 passages are the five of the spec and only Twinkle is a piece`() {
        assertEquals(
            listOf(
                "thumbs-on-middle-c",
                "step-up-a-position",
                "above-the-staff",
                "below-the-staff",
                "twinkle-twinkle",
            ),
            unit8.passages.map { it.id.removePrefix("builtin:") },
        )
        assertEquals(listOf(72, 72, 66, 66, 84), unit8.passages.map { it.tempoBpm })
        assertEquals(listOf(false, false, false, false, true), unit8.passages.map { it.piece })
        unit8.passages.dropLast(1).forEach { assertEquals(RightsStatus.ORIGINAL, it.rights.status, it.id) }
        assertEquals(
            listOf(
                setOf("middle-c-position"),
                setOf("hand-shift"),
                setOf("high-ledger-notes"),
                setOf("low-ledger-notes"),
                setOf("shift-song", "hand-shift"),
            ),
            unit8.passages.map { it.skills },
        )
    }

    @Test
    fun `twinkle is public domain with an arrangement note`() {
        val twinkle = Curriculum.passage("builtin:twinkle-twinkle")!!
        assertEquals(RightsStatus.PUBLIC_DOMAIN, twinkle.rights.status)
        assertTrue(twinkle.rights.origin.contains("1761"))
        assertTrue(twinkle.rights.basis.contains("our own arrangement"))
    }

    private val twinkleMelody
        get() =
            Curriculum.passage("builtin:twinkle-twinkle")!!.steps.mapNotNull { step ->
                step.notes.firstOrNull { it.pitch.number >= MIDDLE_C }
            }

    @Test
    fun `twinkle moves the hand an octave for the middle phrases`() {
        val pitches = twinkleMelody.map { it.pitch.number }
        val before = listOf(60, 60, 67, 67, 69, 69, 67, 65, 65, 64, 64, 62, 62, 60)
        val middleBefore = listOf(67, 67, 65, 65, 64, 64, 62, 67, 67, 65, 65, 64, 64, 62)
        assertEquals(before + middleBefore.map { it + OCTAVE } + before, pitches)
        assertTrue(pitches.max() - pitches.min() > OCTAVE)
    }

    @Test
    fun `twinkle carries fingers at each position change`() {
        val notes = twinkleMelody
        assertEquals(5, notes[MIDDLE_PHRASE_START].finger)
        assertEquals(1, notes[LAST_PHRASE_START].finger)
    }

    @Test
    fun `the ledger checks ask for C6 and C2 unlit`() {
        assertEquals(TryCheck.PlayKey(84, lit = false), Curriculum.tryCheck("high-ledger-notes"))
        assertEquals(TryCheck.PlayKey(36, lit = false), Curriculum.tryCheck("low-ledger-notes"))
        assertEquals(
            TryCheck.Sequence(listOf(53, 55, 57, 59, 60, 62, 64, 65, 67)),
            Curriculum.tryCheck("middle-c-position"),
        )
        assertEquals(TryCheck.Sequence(listOf(60, 64, 67, 67, 71, 74)), Curriculum.tryCheck("hand-shift"))
    }

    @Test
    fun `thumbs on middle C crosses from the bass to the treble staff`() {
        val pitches =
            Curriculum
                .passage("builtin:thumbs-on-middle-c")!!
                .steps
                .flatMap { s -> s.notes.map { it.pitch.number } }
        assertEquals(53, pitches.min())
        assertEquals(67, pitches.max())
    }
}

private const val MIDDLE_C = 60
private const val OCTAVE = 12
private const val MIDDLE_PHRASE_START = 14
private const val LAST_PHRASE_START = 28
