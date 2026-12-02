package pianoanchor.engine.content

import pianoanchor.core.model.KeySignature
import pianoanchor.core.model.RightsStatus
import pianoanchor.core.model.Track
import pianoanchor.core.model.TryCheck
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class Unit12Test {
    private val unit12 get() = Curriculum.units.first { it.id == "unit-12" }

    private val ids = listOf("mirror-scale", "side-by-side-scale", "g-scale-together", "joy-both-hands")

    @Test
    fun `unit 12 follows unit 11 and comes before More songs with four core skills`() {
        val unitIds = Curriculum.units.map { it.id }
        assertEquals(unitIds.indexOf("unit-11") + 1, unitIds.indexOf("unit-12"))
        assertEquals(unitIds.indexOf("unit-more-songs"), unitIds.indexOf("unit-12") + 1)
        assertEquals("Scales hands together", unit12.title)
        assertEquals(
            listOf("contrary-motion", "parallel-motion", "g-scale-hands-together", "both-hands-song"),
            unit12.skills,
        )
        unit12.skills.forEach { assertEquals(Track.CORE, Curriculum.graph.byId(it)!!.track, it) }
        assertEquals(
            mapOf(
                "contrary-motion" to setOf("c-major-scale", "lh-c-scale", "middle-c-position", "lead-sheet-song"),
                "parallel-motion" to setOf("contrary-motion"),
                "g-scale-hands-together" to setOf("parallel-motion", "g-major-scale"),
                "both-hands-song" to setOf("parallel-motion", "g-scale-hands-together"),
            ),
            unit12.skills.associateWith { Curriculum.graph.byId(it)!!.prerequisites },
        )
    }

    @Test
    fun `unit 12 passages are the four of the spec and only Joy to the World is a piece`() {
        assertEquals(ids, unit12.passages.map { it.id.removePrefix("builtin:") })
        assertEquals(listOf(false, false, false, true), unit12.passages.map { it.piece })
        assertEquals(listOf(60, 60, 60, 66), unit12.passages.map { it.tempoBpm })
        assertEquals(
            listOf(
                setOf("contrary-motion"),
                setOf("parallel-motion"),
                setOf("g-scale-hands-together"),
                setOf("both-hands-song", "parallel-motion"),
            ),
            unit12.passages.map { it.skills },
        )
    }

    @Test
    fun `every passage has a left hand below middle C and the lowest note is the bottom key of 61`() {
        val pitches = unit12.passages.map { p -> p.steps.flatMap { s -> s.pitches.map { it.number } } }
        pitches.forEach { assertTrue(it.any { n -> n < 60 }) }
        // The scale passages move both hands on every step, so each step holds a note below and one above 60.
        unit12.passages.take(3).forEach { p ->
            p.steps.forEach { step ->
                assertTrue(step.pitches.any { it.number < 60 } && step.pitches.any { it.number >= 60 }, p.id)
            }
        }
        assertEquals(36, pitches.flatten().min())
    }

    @Test
    fun `the G scale together is in G and the song is public domain with our own doubling`() {
        assertEquals(KeySignature.G, Curriculum.passage("builtin:g-scale-together")!!.keySignature)
        unit12.passages.dropLast(1).forEach { assertEquals(RightsStatus.ORIGINAL, it.rights.status, it.id) }
        val joy = Curriculum.passage("builtin:joy-both-hands")!!
        assertEquals(RightsStatus.PUBLIC_DOMAIN, joy.rights.status)
        assertTrue(joy.rights.basis.contains("left-hand doubling is our own"))
    }

    @Test
    fun `the four Try checks are passages`() {
        ids.zip(unit12.skills).forEach { (passage, skill) ->
            assertEquals(TryCheck.Passage("builtin:$passage"), Curriculum.tryCheck(skill), skill)
        }
    }
}
