package pianoanchor.engine.lesson

import pianoanchor.engine.content.Curriculum
import pianoanchor.engine.content.Skills
import kotlin.test.Test
import kotlin.test.assertEquals

class PedalGateTest {
    private val grace = checkNotNull(Curriculum.passage("builtin:amazing-grace"))

    @Test
    fun aPedalConceptOnAPassageWithMarksNeedsOnePressPerMark() =
        assertEquals(grace.pedal.size, PedalGate.minPresses(Curriculum, grace, Skills.PEDAL_SONG.id))

    @Test
    fun otherConceptsOfThePassageAreNotGated() {
        assertEquals(0, PedalGate.minPresses(Curriculum, grace, Skills.LEGATO_TOUCH.id))
        assertEquals(0, PedalGate.minPresses(Curriculum, grace, Skills.LEGATO_SONG.id))
    }

    @Test
    fun aPassageWithoutMarksIsNotGated() {
        val joined = checkNotNull(Curriculum.passage("builtin:joined-steps"))
        assertEquals(0, PedalGate.minPresses(Curriculum, joined, Skills.LEGATO_TOUCH.id))
    }
}
