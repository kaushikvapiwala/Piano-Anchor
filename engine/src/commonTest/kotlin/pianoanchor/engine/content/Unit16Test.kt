package pianoanchor.engine.content

import pianoanchor.core.model.KeyMode
import pianoanchor.core.model.KeySignature
import pianoanchor.core.model.RightsStatus
import pianoanchor.core.model.TICKS_PER_QUARTER
import pianoanchor.core.model.TimeSignature
import pianoanchor.core.model.Track
import pianoanchor.core.model.TryCheck
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class Unit16Test {
    private val unit16 get() = Curriculum.units.first { it.id == "unit-16" }

    private fun passage(id: String) = unit16.passages.first { it.id == "builtin:$id" }

    @Test
    fun `unit 16 follows unit 15 and comes before More songs with four core skills`() {
        val ids = Curriculum.units.map { it.id }
        assertEquals(ids.indexOf("unit-15") + 1, ids.indexOf("unit-16"))
        assertEquals(ids.indexOf("unit-more-songs"), ids.indexOf("unit-16") + 1)
        assertEquals("Classical pieces", unit16.title)
        assertEquals(listOf("phrasing", "staccato", "minuet", "fur-elise"), unit16.skills)
        unit16.skills.forEach { assertEquals(Track.CORE, Curriculum.graph.byId(it)!!.track, it) }
        assertEquals(
            mapOf(
                "phrasing" to setOf("legato-touch", "minor-song"),
                "staccato" to setOf("phrasing"),
                "minuet" to setOf("phrasing", "staccato", "g-scale-hands-together"),
                "fur-elise" to setOf("minuet"),
            ),
            unit16.skills.associateWith { Curriculum.graph.byId(it)!!.prerequisites },
        )
    }

    @Test
    fun `unit 16 has four passages and the minuet and Für Elise are the pieces`() {
        assertEquals(
            listOf("slur-and-lift", "short-and-light", "minuet-in-g", "fur-elise"),
            unit16.passages.map { it.id.removePrefix("builtin:") },
        )
        assertEquals(listOf(false, false, true, true), unit16.passages.map { it.piece })
        assertEquals(listOf(66, 72, 84, 60), unit16.passages.map { it.tempoBpm })
        assertEquals(
            listOf(
                RightsStatus.ORIGINAL,
                RightsStatus.ORIGINAL,
                RightsStatus.PUBLIC_DOMAIN,
                RightsStatus.PUBLIC_DOMAIN,
            ),
            unit16.passages.map { it.rights.status },
        )
        assertEquals(setOf("phrasing"), passage("slur-and-lift").skills)
        assertEquals(setOf("staccato"), passage("short-and-light").skills)
        assertEquals(setOf("minuet", "phrasing", "staccato"), passage("minuet-in-g").skills)
        assertEquals(setOf("fur-elise"), passage("fur-elise").skills)
    }

    @Test
    fun `the exercises carry their slurs and staccato marks`() {
        val slurs = passage("slur-and-lift")
        assertEquals(
            listOf(0 to 3, 8 to 11),
            slurs.slurs.map {
                it.startTicks / TICKS_PER_QUARTER to
                    it.endTicks / TICKS_PER_QUARTER
            },
        )
        val short = passage("short-and-light")
        assertTrue(short.slurs.isEmpty())
        assertEquals(
            List(4) { true } + List(2) { false } + List(4) { true } + List(2) { false },
            short.steps.map { step -> step.notes.single().staccato },
        )
    }

    @Test
    fun `the minuet is sixteen bars of 3-4 with five slurs a half and staccato on the repeated Gs`() {
        val minuet = passage("minuet-in-g")
        val bar = minuet.timeSignature.barTicks
        assertEquals(TimeSignature(3, 4), minuet.timeSignature)
        assertEquals(KeySignature.G, minuet.keySignature)
        assertEquals(16 * bar, minuet.steps.last().onsetTicks / bar * bar + bar)
        assertEquals(10, minuet.slurs.size)
        assertEquals(5, minuet.slurs.count { it.endTicks < 8 * bar })
        assertEquals(8, minuet.steps.flatMap { it.notes }.count { it.staccato })
        assertTrue(
            minuet.steps
                .flatMap { it.notes }
                .filter { it.staccato }
                .all { it.pitch.number == 67 },
        )
    }

    @Test
    fun `Für Elise is 3-8 in A minor with a two-sixteenth pickup and is public domain`() {
        val elise = passage("fur-elise")
        assertEquals(TimeSignature(3, 8), elise.timeSignature)
        assertEquals(KeySignature(0, KeyMode.MINOR), elise.keySignature)
        assertEquals(480, elise.pickupTicks)
        assertEquals(2, elise.slurs.size)
        assertEquals(RightsStatus.PUBLIC_DOMAIN, elise.rights.status)
    }

    @Test
    fun `the Try checks are a legato phrase, a staccato run and the two pieces`() {
        val checks = unit16.skills.map { Curriculum.tryCheck(it) }
        assertEquals(TryCheck.Legato(listOf(67, 69, 71, 72, 74)), checks[0])
        assertEquals(TryCheck.Staccato(listOf(67, 67, 69, 69, 71), 72), checks[1])
        assertEquals(TryCheck.Passage("builtin:minuet-in-g"), checks[2])
        assertEquals(TryCheck.Passage("builtin:fur-elise"), checks[3])
    }
}
