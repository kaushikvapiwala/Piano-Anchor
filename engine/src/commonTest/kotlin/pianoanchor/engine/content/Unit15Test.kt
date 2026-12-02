package pianoanchor.engine.content

import pianoanchor.core.model.KeyMode
import pianoanchor.core.model.KeySignature
import pianoanchor.core.model.RightsStatus
import pianoanchor.core.model.Track
import pianoanchor.core.model.TryCheck
import kotlin.test.Test
import kotlin.test.assertEquals

class Unit15Test {
    private val unit15 get() = Curriculum.units.first { it.id == "unit-15" }

    @Test
    fun `unit 15 follows unit 14 and comes before More songs with four core skills`() {
        val ids = Curriculum.units.map { it.id }
        assertEquals(ids.indexOf("unit-14") + 1, ids.indexOf("unit-15"))
        assertEquals(ids.indexOf("unit-more-songs"), ids.indexOf("unit-15") + 1)
        assertEquals("Minor keys", unit15.title)
        assertEquals(listOf("natural-minor", "harmonic-minor", "d-minor", "minor-song"), unit15.skills)
        unit15.skills.forEach { assertEquals(Track.CORE, Curriculum.graph.byId(it)!!.track, it) }
        assertEquals(
            mapOf(
                "natural-minor" to setOf("a-minor", "key-of-g", "d-song"),
                "harmonic-minor" to setOf("natural-minor"),
                "d-minor" to setOf("harmonic-minor", "key-of-f"),
                "minor-song" to setOf("d-minor"),
            ),
            unit15.skills.associateWith { Curriculum.graph.byId(it)!!.prerequisites },
        )
    }

    @Test
    fun `unit 15 has four passages and only Lantern Song is a piece`() {
        assertEquals(
            listOf("e-minor-walk", "raised-seventh", "d-minor-steps", "lantern-song"),
            unit15.passages.map { it.id.removePrefix("builtin:") },
        )
        assertEquals(listOf(false, false, false, true), unit15.passages.map { it.piece })
        assertEquals(listOf(66, 66, 60, 72), unit15.passages.map { it.tempoBpm })
        val e = KeySignature(1, KeyMode.MINOR)
        val d = KeySignature(-1, KeyMode.MINOR)
        assertEquals(listOf(e, e, d, d), unit15.passages.map { it.keySignature })
        assertEquals(setOf("minor-song", "d-minor"), unit15.passages.last().skills)
        unit15.passages.forEach { assertEquals(RightsStatus.ORIGINAL, it.rights.status, it.id) }
    }

    @Test
    fun `the three scale checks are even sequences at 60 BPM and the song is a passage`() {
        val checks = unit15.skills.map { Curriculum.tryCheck(it) }
        assertEquals(
            TryCheck.EvenSequence(listOf(64, 66, 67, 69, 71, 72, 74, 76, 74, 72, 71, 69, 67, 66, 64), 60),
            checks[0],
        )
        assertEquals(
            TryCheck.EvenSequence(listOf(64, 66, 67, 69, 71, 72, 75, 76, 75, 72, 71, 69, 67, 66, 64), 60),
            checks[1],
        )
        assertEquals(
            TryCheck.EvenSequence(listOf(62, 64, 65, 67, 69, 70, 73, 74, 73, 70, 69, 67, 65, 64, 62), 60),
            checks[2],
        )
        assertEquals(TryCheck.Passage("builtin:lantern-song"), checks[3])
    }
}
