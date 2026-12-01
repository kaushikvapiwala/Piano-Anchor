package pianoanchor.engine.content

import pianoanchor.core.model.ChordMark
import pianoanchor.core.model.ChordQuality
import pianoanchor.core.model.KeySignature
import pianoanchor.core.model.RightsStatus
import pianoanchor.core.model.TimeSignature
import pianoanchor.core.model.Track
import pianoanchor.core.model.TryCheck
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class Unit11Test {
    private val unit11 get() = Curriculum.units.first { it.id == "unit-11" }

    @Test
    fun `unit 11 follows unit 10 and comes before More songs with five core skills`() {
        val ids = Curriculum.units.map { it.id }
        assertEquals(ids.indexOf("unit-10") + 1, ids.indexOf("unit-11"))
        assertEquals(ids.indexOf("unit-more-songs"), ids.indexOf("unit-11") + 1)
        assertEquals("Lead sheets", unit11.title)
        assertEquals(
            listOf("chord-symbols", "alternating-bass", "key-of-f", "a-minor", "lead-sheet-song"),
            unit11.skills,
        )
        unit11.skills.forEach { assertEquals(Track.CORE, Curriculum.graph.byId(it)!!.track, it) }
        assertEquals(
            mapOf(
                "chord-symbols" to setOf("g-and-f-chords", "six-eight-song"),
                "alternating-bass" to setOf("chord-symbols", "middle-c-position"),
                "key-of-f" to setOf("sharps-and-flats", "key-of-g", "alternating-bass"),
                "a-minor" to setOf("key-of-f", "chord-symbols"),
                "lead-sheet-song" to setOf("a-minor", "alternating-bass", "pickup"),
            ),
            unit11.skills.associateWith { Curriculum.graph.byId(it)!!.prerequisites },
        )
    }

    @Test
    fun `unit 11 passages are the five of the spec and only Greensleeves is a piece`() {
        assertEquals(
            listOf("chords-by-name", "root-and-fifth", "f-and-its-b-flat", "a-minor-walk", "greensleeves"),
            unit11.passages.map { it.id.removePrefix("builtin:") },
        )
        assertEquals(listOf(false, false, false, false, true), unit11.passages.map { it.piece })
        assertEquals(listOf(66, 72, 72, 66, 76), unit11.passages.map { it.tempoBpm })
        assertEquals(
            listOf(KeySignature.C, KeySignature.C, KeySignature.F, KeySignature.C, KeySignature.C),
            unit11.passages.map { it.keySignature },
        )
        unit11.passages.dropLast(1).forEach { assertEquals(RightsStatus.ORIGINAL, it.rights.status, it.id) }
        assertEquals(
            listOf(
                setOf("chord-symbols"),
                setOf("alternating-bass"),
                setOf("key-of-f"),
                setOf("a-minor"),
                setOf("lead-sheet-song", "chord-symbols"),
            ),
            unit11.passages.map { it.skills },
        )
    }

    @Test
    fun `the two lead sheets have freeLeftHand and a chord line while the others do not`() {
        val chordsByName = Curriculum.passage("builtin:chords-by-name")!!
        assertTrue(chordsByName.freeLeftHand)
        assertEquals(4, chordsByName.chords.size)
        listOf("root-and-fifth", "f-and-its-b-flat", "a-minor-walk").forEach { id ->
            val passage = Curriculum.passage("builtin:$id")!!
            assertFalse(passage.freeLeftHand, id)
            assertTrue(passage.chords.isEmpty(), id)
        }
    }

    @Test
    fun `Greensleeves has a one-beat pickup, 16 chord marks and is public domain`() {
        val greensleeves = Curriculum.passage("builtin:greensleeves")!!
        assertEquals(RightsStatus.PUBLIC_DOMAIN, greensleeves.rights.status)
        assertTrue(greensleeves.rights.origin.contains("Greensleeves"))
        assertTrue(greensleeves.rights.basis.contains("our own arrangement"))
        assertEquals(TimeSignature(3, 4), greensleeves.timeSignature)
        assertEquals(960, greensleeves.pickupTicks)
        assertTrue(greensleeves.freeLeftHand)
        assertEquals(16, greensleeves.chords.size)
        val bar = greensleeves.timeSignature.barTicks
        assertEquals(ChordMark(bar, 9, ChordQuality.MINOR), greensleeves.chords.first())
        assertEquals(ChordMark(6 * bar, 4, ChordQuality.MAJOR), greensleeves.chords[5])
        assertEquals(ChordMark(16 * bar, 9, ChordQuality.MINOR), greensleeves.chords.last())
    }

    @Test
    fun `unit 11 Try checks match the spec`() {
        assertEquals(TryCheck.Chord(setOf(43, 47, 50)), Curriculum.tryCheck("chord-symbols"))
        assertEquals(TryCheck.EvenSequence(listOf(48, 55, 48, 55), 60), Curriculum.tryCheck("alternating-bass"))
        assertEquals(TryCheck.FindAll(10, 21..108), Curriculum.tryCheck("key-of-f"))
        assertEquals(TryCheck.Chord(setOf(40, 44, 47)), Curriculum.tryCheck("a-minor"))
        assertEquals(TryCheck.Passage("builtin:greensleeves"), Curriculum.tryCheck("lead-sheet-song"))
    }
}
