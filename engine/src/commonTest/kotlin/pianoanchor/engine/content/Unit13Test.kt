package pianoanchor.engine.content

import pianoanchor.core.model.RightsStatus
import pianoanchor.core.model.Track
import pianoanchor.core.model.TryCheck
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class Unit13Test {
    private val unit13 get() = Curriculum.units.first { it.id == "unit-13" }

    @Test
    fun `unit 13 follows unit 12 and comes before More songs with four core skills`() {
        val ids = Curriculum.units.map { it.id }
        assertEquals(ids.indexOf("unit-12") + 1, ids.indexOf("unit-13"))
        assertEquals(ids.indexOf("unit-more-songs"), ids.indexOf("unit-13") + 1)
        assertEquals("Two octaves and arpeggios", unit13.title)
        assertEquals(
            listOf("two-octave-scale", "c-arpeggio", "g-and-f-arpeggios", "arpeggio-piece"),
            unit13.skills,
        )
        unit13.skills.forEach { assertEquals(Track.CORE, Curriculum.graph.byId(it)!!.track, it) }
        assertEquals(
            mapOf(
                "two-octave-scale" to setOf("both-hands-song"),
                "c-arpeggio" to setOf("two-octave-scale", "broken-chords"),
                "g-and-f-arpeggios" to setOf("c-arpeggio"),
                "arpeggio-piece" to setOf("g-and-f-arpeggios"),
            ),
            unit13.skills.associateWith { Curriculum.graph.byId(it)!!.prerequisites },
        )
    }

    @Test
    fun `unit 13 passages are the four of the spec and only Rising Chords is a piece`() {
        assertEquals(
            listOf("two-octaves-up", "arpeggio-steps", "g-and-f-shapes", "rising-chords"),
            unit13.passages.map { it.id.removePrefix("builtin:") },
        )
        assertEquals(listOf(false, false, false, true), unit13.passages.map { it.piece })
        assertEquals(listOf(60, 60, 60, 66), unit13.passages.map { it.tempoBpm })
        assertEquals(
            listOf(
                setOf("two-octave-scale"),
                setOf("c-arpeggio"),
                setOf("g-and-f-arpeggios"),
                setOf("arpeggio-piece", "c-arpeggio"),
            ),
            unit13.passages.map { it.skills },
        )
        unit13.passages.forEach { assertEquals(RightsStatus.ORIGINAL, it.rights.status, it.id) }
        assertTrue(
            Curriculum
                .passage("builtin:rising-chords")!!
                .rights.basis
                .contains("original piece"),
        )
    }

    @Test
    fun `the left hand stays below middle C and two octaves up has none`() {
        val steps = unit13.passages.map { p -> p.steps.map { s -> s.pitches.map { it.number } } }
        assertTrue(steps[0].all { step -> step.all { it >= 60 } })
        steps.drop(1).forEach { passage -> assertTrue(passage.any { step -> step.any { it < 60 } }) }
        val lowest = steps.drop(1).map { p -> p.flatten().min() }
        assertEquals(listOf(48, 41, 41), lowest)
    }

    @Test
    fun `Rising Chords is eight bars of 4 4`() {
        val rising = Curriculum.passage("builtin:rising-chords")!!
        assertEquals(4, rising.timeSignature.beats)
        assertEquals(7, rising.steps.maxOf { it.onsetTicks } / rising.timeSignature.barTicks)
        val rootOfBar =
            List(8) { bar ->
                rising.steps
                    .first { it.onsetTicks == bar * rising.timeSignature.barTicks }
                    .pitches
                    .minOf { it.number }
            }
        assertEquals(listOf(48, 45, 41, 43, 48, 41, 43, 48), rootOfBar)
    }

    @Test
    fun `the check pitches reach G6 and the two scale checks are even sequences at 60 BPM`() {
        val checks = unit13.skills.map { Curriculum.tryCheck(it) }
        val two = checks[0] as TryCheck.EvenSequence
        assertEquals(29, two.notes.size)
        assertEquals(60, two.bpm)
        assertEquals(
            listOf(60, 64, 67, 72, 76, 79, 84, 79, 76, 72, 67, 64, 60),
            (checks[1] as TryCheck.EvenSequence).notes,
        )
        val g = checks[2] as TryCheck.EvenSequence
        assertEquals(91, g.notes.max())
        assertEquals(TryCheck.Passage("builtin:rising-chords"), checks[3])
    }
}
