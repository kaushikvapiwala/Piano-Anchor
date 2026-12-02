package pianoanchor.feature.lesson

import pianoanchor.core.model.LessonStep
import pianoanchor.core.model.RhythmPrep
import pianoanchor.core.model.Skill
import pianoanchor.core.model.TryCheck
import pianoanchor.engine.content.Curriculum
import pianoanchor.engine.content.Skills
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LessonRhythmPrepTest {
    private fun stateOf(
        skill: Skill,
        check: TryCheck? = Curriculum.tryCheck(skill.id),
    ): LessonState =
        LessonState(
            skill = skill,
            card = checkNotNull(Curriculum.card(skill.id)),
            step = LessonStep.USE,
            tryProgress = null,
            playing = false,
            litKeys = emptySet(),
            recap = null,
            connection = LessonConnection.CONNECTED,
            check = check,
        )

    @Test
    fun lengthLessonsExposeHoldFirstRhythmPrepAndOthersExposeNone() {
        listOf(Skills.QUARTER_AND_HALF, Skills.BASS_CLEF_WHOLE_NOTE, Skills.DOTTED_QUARTER).forEach { skill ->
            val state = stateOf(skill)
            assertEquals(RhythmPrep.HOLD, state.rhythmPrep, skill.id)
            assertTrue(state.holdFirst, skill.id)
        }
        val rest = stateOf(Skills.GRAND_STAFF_TURNS_RESTS)
        assertEquals(RhythmPrep.TAP, rest.rhythmPrep)
        assertFalse(rest.holdFirst)
        val plain = stateOf(Skills.MIDDLE_C)
        assertEquals(RhythmPrep.NONE, plain.rhythmPrep)
        assertFalse(plain.holdFirst)
        assertEquals(RhythmPrep.NONE, stateOf(Skills.MIDDLE_C, check = null).rhythmPrep)
        assertFalse(stateOf(Skills.MIDDLE_C, check = null).holdFirst)
    }
}
