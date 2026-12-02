package pianoanchor.engine.content

import pianoanchor.core.model.KeySignature
import pianoanchor.core.model.RightsStatus
import pianoanchor.core.model.Track
import pianoanchor.core.model.TryCheck
import kotlin.test.Test
import kotlin.test.assertEquals

class Unit14Test {
    private val unit14 get() = Curriculum.units.first { it.id == "unit-14" }

    @Test
    fun `unit 14 follows unit 13 and comes before unit 15 with five core skills`() {
        val ids = Curriculum.units.map { it.id }
        assertEquals(ids.indexOf("unit-13") + 1, ids.indexOf("unit-14"))
        assertEquals(ids.indexOf("unit-15"), ids.indexOf("unit-14") + 1)
        assertEquals("Keys of D and B-flat", unit14.title)
        assertEquals(
            listOf("key-of-d", "d-scale-and-chords", "key-of-b-flat", "b-flat-scale-and-chords", "d-song"),
            unit14.skills,
        )
        unit14.skills.forEach { assertEquals(Track.CORE, Curriculum.graph.byId(it)!!.track, it) }
        assertEquals(
            mapOf(
                "key-of-d" to setOf("key-of-g", "arpeggio-piece"),
                "d-scale-and-chords" to setOf("key-of-d", "g-major-scale"),
                "key-of-b-flat" to setOf("key-of-f", "d-scale-and-chords"),
                "b-flat-scale-and-chords" to setOf("key-of-b-flat"),
                "d-song" to setOf("d-scale-and-chords", "b-flat-scale-and-chords", "pickup"),
            ),
            unit14.skills.associateWith { Curriculum.graph.byId(it)!!.prerequisites },
        )
    }

    @Test
    fun `unit 14 has five passages and only Oh Susanna is a piece`() {
        assertEquals(
            listOf("two-sharps", "d-scale-chords", "two-flats", "b-flat-scale-chords", "oh-susanna"),
            unit14.passages.map { it.id.removePrefix("builtin:") },
        )
        assertEquals(listOf(false, false, false, false, true), unit14.passages.map { it.piece })
        assertEquals(listOf(66, 60, 66, 60, 72), unit14.passages.map { it.tempoBpm })
        assertEquals(
            listOf(KeySignature(2), KeySignature(2), KeySignature(-2), KeySignature(-2), KeySignature(2)),
            unit14.passages.map { it.keySignature },
        )
        assertEquals(setOf("d-song", "d-scale-and-chords"), unit14.passages.last().skills)
    }

    @Test
    fun `Oh Susanna has an two-eighth pickup and is public domain`() {
        val song = Curriculum.passage("builtin:oh-susanna")!!
        assertEquals(960, song.pickupTicks)
        assertEquals(RightsStatus.PUBLIC_DOMAIN, song.rights.status)
        assertEquals(
            RightsStatus.ORIGINAL,
            unit14.passages
                .first()
                .rights.status,
        )
    }

    @Test
    fun `the Try checks are the spec ones`() {
        val checks = unit14.skills.map { Curriculum.tryCheck(it) }
        val all = 21..108
        assertEquals(TryCheck.FindAll(1, all), checks[0])
        assertEquals(
            TryCheck.EvenSequence(listOf(62, 64, 66, 67, 69, 71, 73, 74, 73, 71, 69, 67, 66, 64, 62), 60),
            checks[1],
        )
        assertEquals(TryCheck.FindAll(3, all), checks[2])
        assertEquals(
            TryCheck.EvenSequence(listOf(70, 72, 74, 75, 77, 79, 81, 82, 81, 79, 77, 75, 74, 72, 70), 60),
            checks[3],
        )
        assertEquals(TryCheck.Passage("builtin:oh-susanna"), checks[4])
    }
}
