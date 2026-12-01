package pianoanchor.engine.content

import pianoanchor.core.model.RightsStatus
import pianoanchor.core.model.TimeSignature
import pianoanchor.core.model.Track
import pianoanchor.core.model.TryCheck
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class Unit10Test {
    private val unit10 get() = Curriculum.units.first { it.id == "unit-10" }

    @Test
    fun `unit 10 follows unit 9 and comes before More songs with four core skills`() {
        val ids = Curriculum.units.map { it.id }
        assertEquals(ids.indexOf("unit-9") + 1, ids.indexOf("unit-10"))
        assertEquals(ids.indexOf("unit-more-songs"), ids.indexOf("unit-10") + 1)
        assertEquals("Pickups and 6/8", unit10.title)
        assertEquals(listOf("pickup", "six-eight", "six-eight-swing", "six-eight-song"), unit10.skills)
        unit10.skills.forEach { assertEquals(Track.CORE, Curriculum.graph.byId(it)!!.track, it) }
        assertEquals(
            mapOf(
                "pickup" to setOf("bars-and-counting", "eighth-notes", "waltz-song"),
                "six-eight" to setOf("dotted-quarter", "pickup"),
                "six-eight-swing" to setOf("six-eight"),
                "six-eight-song" to setOf("six-eight-swing", "hand-shift"),
            ),
            unit10.skills.associateWith { Curriculum.graph.byId(it)!!.prerequisites },
        )
    }

    @Test
    fun `unit 10 passages are the four of the spec and only Silent Night is a piece`() {
        assertEquals(
            listOf("up-beat-start", "two-big-beats", "long-short-in-six", "silent-night"),
            unit10.passages.map { it.id.removePrefix("builtin:") },
        )
        assertEquals(listOf(false, false, false, true), unit10.passages.map { it.piece })
        assertEquals(listOf(72, 72, 72, 72), unit10.passages.map { it.tempoBpm })
        unit10.passages.dropLast(1).forEach { assertEquals(RightsStatus.ORIGINAL, it.rights.status, it.id) }
        assertEquals(
            listOf(
                setOf("pickup"),
                setOf("six-eight"),
                setOf("six-eight-swing"),
                setOf("six-eight-song", "six-eight"),
            ),
            unit10.passages.map { it.skills },
        )
    }

    @Test
    fun `up-beat start has a one-beat pickup`() {
        assertEquals(960, Curriculum.passage("builtin:up-beat-start")!!.pickupTicks)
    }

    @Test
    fun `Silent Night is public domain in 6 8 and 24 bars`() {
        val silent = Curriculum.passage("builtin:silent-night")!!
        assertEquals(RightsStatus.PUBLIC_DOMAIN, silent.rights.status)
        assertTrue(silent.rights.origin.contains("Gruber"))
        assertTrue(silent.rights.basis.contains("our own arrangement"))
        assertEquals(6, silent.timeSignature.beats)
        assertEquals(8, silent.timeSignature.beatUnit)
        val lastBar = silent.steps.maxOf { it.onsetTicks } / silent.timeSignature.barTicks
        assertEquals(23, lastBar)
    }

    @Test
    fun `the 6 8 checks are rhythms at 90 quarters a minute and the others are passages`() {
        assertEquals(TryCheck.Passage("builtin:up-beat-start"), Curriculum.tryCheck("pickup"))
        assertEquals(
            TryCheck.Rhythm(60, listOf(1440, 1440, 1440, 1440), 90, timeSignature = TimeSignature(6, 8)),
            Curriculum.tryCheck("six-eight"),
        )
        assertEquals(
            TryCheck.Rhythm(60, listOf(960, 480, 960, 480, 1440), 90, timeSignature = TimeSignature(6, 8)),
            Curriculum.tryCheck("six-eight-swing"),
        )
        assertEquals(TryCheck.Passage("builtin:silent-night"), Curriculum.tryCheck("six-eight-song"))
    }
}
