package pianoanchor.engine.content

import pianoanchor.core.model.RightsStatus
import pianoanchor.core.model.TryCheck
import pianoanchor.engine.lesson.LessonDemo
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class SteadyLeftContentTest {
    private val check = assertIs<TryCheck.Passage>(Curriculum.tryCheck(Skills.HANDS_TOGETHER_HELD.id))

    @Test
    fun theTryAndUsePhrasesKeepBothHandsApart() {
        for (id in listOf(check.passageId, assertNotNull(check.usePassageId))) {
            val passage = assertNotNull(Curriculum.passage(id))
            val pitches = passage.steps.flatMap { it.pitches }.map { it.number }
            assertEquals(setOf(43, 48), pitches.filter { it < 60 }.toSet())
            assertTrue(pitches.filter { it >= 60 }.min() - 48 >= 7)
            assertEquals(RightsStatus.ORIGINAL, passage.rights.status)
        }
    }

    @Test
    fun theDemoAnswersTheLeftPulseOnBeatsTwoAndFour() {
        val demo = LessonDemo.of(check)
        assertEquals(60, demo.clickBpm)
        assertEquals(
            (0L..7_000L step 1_000).toList(),
            demo.tones.filter { it.note.number == 48 }.map {
                it.startMs -
                    demo.leadMs
            },
        )
        assertEquals(
            listOf(1_000L, 3_000L, 5_000L, 7_000L),
            demo.tones.filter { it.note.number >= 60 }.map { it.startMs - demo.leadMs },
        )
    }
}
