package pianoanchor.engine.content

import pianoanchor.core.model.SceneAction
import pianoanchor.core.model.Skill
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class CourseFourScenesTest {
    @Test
    fun `every concept of Units 12 and 13 has a scene`() {
        Curriculum.units.filter { it.id in setOf("unit-12", "unit-13") }.flatMap { it.skills }.forEach {
            assertNotNull(Curriculum.scene(it), it)
        }
    }

    @Test
    fun `every concept of Units 14 to 16 has a scene`() {
        Curriculum.units.filter { it.id in setOf("unit-14", "unit-15", "unit-16") }.flatMap { it.skills }.forEach {
            assertNotNull(Curriculum.scene(it), it)
        }
    }

    @Test fun contraryMotion() = pairScene(Skills.CONTRARY_MOTION, listOf(60, 48), "Hands mirror outward")

    @Test fun parallelMotion() = pairScene(Skills.PARALLEL_MOTION, listOf(60, 36), "Hands move together")

    @Test fun gScaleHandsTogether() = pairScene(Skills.G_SCALE_HANDS_TOGETHER, listOf(67, 43), "G scale, both hands")

    @Test fun bothHandsSong() = pairScene(Skills.BOTH_HANDS_SONG, listOf(72, 48), "Joy to the World")

    @Test fun twoOctaveScale() = scene(Skills.TWO_OCTAVE_SCALE, 60, "Two octaves up")

    @Test fun cArpeggio() = scene(Skills.C_ARPEGGIO, 60, "C, E, G, C")

    @Test fun gAndFArpeggios() = scene(Skills.G_AND_F_ARPEGGIOS, 67, "Same shape, G and F")

    @Test fun arpeggioPiece() = pairScene(Skills.ARPEGGIO_PIECE, listOf(48, 60), "Rising Chords")

    @Test fun keyOfD() = pairScene(Skills.KEY_OF_D, listOf(66, 73), "F sharp and C sharp")

    @Test fun dScaleAndChords() = scene(Skills.D_SCALE_AND_CHORDS, 62, "D, G, A7", "D", "G", "A7")

    @Test fun keyOfBFlat() = pairScene(Skills.KEY_OF_B_FLAT, listOf(70, 75), "B flat and E flat")

    @Test fun bFlatScaleAndChords() =
        scene(Skills.B_FLAT_SCALE_AND_CHORDS, 70, "B\u266D, E\u266D, F", "B\u266D", "E\u266D", "F")

    @Test fun dSong() = scene(Skills.D_SONG, 62, "Oh! Susanna")

    @Test fun naturalMinor() = scene(Skills.NATURAL_MINOR, 64, "E minor")

    @Test
    fun harmonicMinor() {
        scene(Skills.HARMONIC_MINOR, 64, "Raised seventh")
        val lights = lightsOf(Skills.HARMONIC_MINOR)
        assertTrue(lights.first { it.note == 75 }.strong)
    }

    @Test
    fun dMinor() {
        scene(Skills.D_MINOR, 62, "D minor")
        val lights = lightsOf(Skills.D_MINOR)
        assertTrue(lights.first { it.note == 73 }.strong)
    }

    @Test
    fun minorSong() {
        scene(Skills.MINOR_SONG, 62, "Lantern Song")
        val lights = lightsOf(Skills.MINOR_SONG)
        assertTrue(lights.first { it.note == 61 }.strong)
    }

    @Test
    fun phrasing() {
        scene(Skills.PHRASING, 67, "Join, then lift")
        val lightCues =
            assertNotNull(Curriculum.scene(Skills.PHRASING.id))
                .cues
                .filter { it.action is SceneAction.LightKey }
                .sortedBy { it.atMs }
        assertEquals(5, lightCues.size)
        val fourthEnd = lightCues[3].atMs + lightCues[3].lengthMs
        assertEquals(500, lightCues[4].atMs - fourthEnd)
    }

    @Test
    fun staccato() {
        scene(Skills.STACCATO, 67, "Short and light")
        val cues = assertNotNull(Curriculum.scene(Skills.STACCATO.id)).cues
        val lightCues = cues.filter { it.action is SceneAction.LightKey }
        assertEquals(5, lightCues.size)
        assertTrue(lightCues.all { it.lengthMs == 150 })
        assertEquals(5, cues.count { it.action is SceneAction.Pulse })
    }

    @Test fun minuet() = scene(Skills.MINUET, 74, "Minuet in G")

    @Test fun furElise() = scene(Skills.FUR_ELISE, 76, "F\u00FCr Elise")

    private fun lightsOf(skill: Skill): List<SceneAction.LightKey> =
        assertNotNull(Curriculum.scene(skill.id))
            .cues
            .sortedBy { it.atMs }
            .mapNotNull { it.action as? SceneAction.LightKey }

    private fun scene(
        skill: Skill,
        firstKey: Int,
        vararg captions: String,
    ) {
        val cues = assertNotNull(Curriculum.scene(skill.id)).cues.sortedBy { it.atMs }
        assertEquals(firstKey, cues.mapNotNull { it.action as? SceneAction.LightKey }.first().note)
        assertEquals(captions.toList(), cues.mapNotNull { (it.action as? SceneAction.Caption)?.text })
    }

    private fun pairScene(
        skill: Skill,
        firstKeys: List<Int>,
        vararg captions: String,
    ) {
        val cues = assertNotNull(Curriculum.scene(skill.id)).cues.sortedBy { it.atMs }
        val firstAt = cues.first { it.action is SceneAction.LightKey }.atMs
        val firstNotes =
            cues
                .filter { it.atMs == firstAt }
                .mapNotNull { (it.action as? SceneAction.LightKey)?.note }
        assertEquals(firstKeys, firstNotes)
        assertEquals(captions.toList(), cues.mapNotNull { (it.action as? SceneAction.Caption)?.text })
    }
}
