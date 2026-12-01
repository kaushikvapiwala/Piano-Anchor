package pianoanchor.engine.session

import kotlinx.datetime.LocalDate
import pianoanchor.core.model.DailyBudget
import pianoanchor.core.model.SkillGraph
import pianoanchor.core.model.Track
import pianoanchor.engine.content.Curriculum
import pianoanchor.engine.content.Skills
import pianoanchor.engine.learner.DailyPlan
import pianoanchor.engine.lesson.CourseProgress
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

class SessionComposerNoPedalTest {
    private val noQuizzes = SkillGraph(Curriculum.graph.skills.map { it.copy(track = Track.SONGS) })

    private val unaidedClean =
        PassageHistory(null, emptySet(), cleanWait = true, firstCleanUnaidedWait = Instant.fromEpochSeconds(1))

    private val history =
        CourseProgress
            .skills(Curriculum)
            .takeWhile { it != Skills.SUSTAIN_PEDAL }
            .associate { done -> Curriculum.passages.first { done.id in it.skills }.id to unaidedClean }

    private fun lesson(pedal: Boolean) =
        SessionComposer
            .compose(
                DailyPlan(emptyList(), emptyList()),
                Curriculum,
                DailyBudget.MIN_20,
                history,
                emptySet(),
                LocalDate(2026, 11, 15),
                noQuizzes,
                pedal = pedal,
            ).cards
            .filterIsInstance<Card.Lesson>()
            .single()

    @Test
    fun aNoPedalLessonIsTheLegatoSong() {
        val lesson = lesson(pedal = false)
        assertEquals(Skills.LEGATO_SONG, lesson.skill)
        assertEquals("builtin:evening-song", lesson.passage.id)
    }

    @Test
    fun aPedalLessonIsTheSustainPedal() = assertEquals(Skills.SUSTAIN_PEDAL, lesson(pedal = true).skill)
}
