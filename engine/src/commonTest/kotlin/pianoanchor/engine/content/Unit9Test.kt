package pianoanchor.engine.content

import pianoanchor.core.model.KeySignature
import pianoanchor.core.model.RightsStatus
import pianoanchor.core.model.Track
import pianoanchor.core.model.TryCheck
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class Unit9Test {
    private val unit9 get() = Curriculum.units.first { it.id == "unit-9" }

    @Test
    fun `unit 9 follows unit 8 and comes before More songs with four core skills`() {
        val ids = Curriculum.units.map { it.id }
        assertEquals(ids.indexOf("unit-8") + 1, ids.indexOf("unit-9"))
        assertEquals(ids.indexOf("unit-more-songs"), ids.indexOf("unit-9") + 1)
        assertEquals("Broken chords and inversions", unit9.title)
        assertEquals(listOf("inversions", "broken-chords", "waltz-bass", "waltz-song"), unit9.skills)
        unit9.skills.forEach { assertEquals(Track.CORE, Curriculum.graph.byId(it)!!.track, it) }
        assertEquals(
            mapOf(
                "inversions" to setOf("g-and-f-chords", "shift-song"),
                "broken-chords" to setOf("inversions"),
                "waltz-bass" to setOf("broken-chords", "three-four-time"),
                "waltz-song" to setOf("waltz-bass", "g-and-d7-chords"),
            ),
            unit9.skills.associateWith { Curriculum.graph.byId(it)!!.prerequisites },
        )
    }

    @Test
    fun `unit 9 passages are the four of the spec and only Daisy Bell is a piece`() {
        assertEquals(
            listOf("three-ways-to-stack-c", "broken-c-f-and-g", "waltz-in-the-bass", "daisy-bell"),
            unit9.passages.map { it.id.removePrefix("builtin:") },
        )
        assertEquals(listOf(60, 60, 72, 88), unit9.passages.map { it.tempoBpm })
        assertEquals(listOf(false, false, false, true), unit9.passages.map { it.piece })
        unit9.passages.dropLast(1).forEach { assertEquals(RightsStatus.ORIGINAL, it.rights.status, it.id) }
        assertEquals(
            listOf(
                setOf("inversions"),
                setOf("broken-chords"),
                setOf("waltz-bass"),
                setOf("waltz-song", "waltz-bass"),
            ),
            unit9.passages.map { it.skills },
        )
    }

    @Test
    fun `Daisy Bell is public domain in G and 3 4`() {
        val daisy = Curriculum.passage("builtin:daisy-bell")!!
        assertEquals(RightsStatus.PUBLIC_DOMAIN, daisy.rights.status)
        assertTrue(daisy.rights.origin.contains("Harry Dacre"))
        assertTrue(daisy.rights.basis.contains("our own arrangement"))
        assertEquals(KeySignature.G, daisy.keySignature)
        assertEquals(3, daisy.timeSignature.beats)
        assertEquals(4, daisy.timeSignature.beatUnit)
    }

    @Test
    fun `the inversion check is the first inversion and the broken check is low high middle high at 60`() {
        assertEquals(TryCheck.Chord(setOf(52, 55, 60)), Curriculum.tryCheck("inversions"))
        assertEquals(TryCheck.EvenSequence(listOf(48, 55, 52, 55), 60), Curriculum.tryCheck("broken-chords"))
        assertEquals(TryCheck.Passage("builtin:waltz-in-the-bass"), Curriculum.tryCheck("waltz-bass"))
        assertEquals(TryCheck.Passage("builtin:daisy-bell"), Curriculum.tryCheck("waltz-song"))
    }
}
