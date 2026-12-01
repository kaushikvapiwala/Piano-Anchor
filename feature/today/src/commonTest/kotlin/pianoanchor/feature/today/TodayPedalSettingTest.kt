package pianoanchor.feature.today

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import pianoanchor.core.model.Band
import pianoanchor.core.model.Instrument
import pianoanchor.engine.content.Curriculum
import pianoanchor.engine.content.Skills
import pianoanchor.engine.lesson.CourseProgress
import pianoanchor.engine.session.Card
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.time.Instant

/** Today's lesson follows the pedal setting of the piano in use. */
@OptIn(ExperimentalCoroutinesApi::class)
class TodayPedalSettingTest : TodayViewModelFixture() {
    private val earlier = Instant.parse("2026-11-10T09:00:00Z")
    private val later = Instant.parse("2026-11-17T09:00:00Z")

    private suspend fun taughtUpToThePedal() {
        CourseProgress
            .skills(Curriculum)
            .takeWhile { it != Skills.SUSTAIN_PEDAL }
            .forEach {
                playedOn(
                    "2026-11-17",
                    band = Band.CLEAN,
                    id = "a-${it.id}",
                    passageId = Curriculum.passages.first { p -> it.id in p.skills }.id,
                )
            }
    }

    private fun TodayViewModel.lessonSkill() =
        assertIs<Card.Lesson>(assertNotNull(state.value.session).cards.first { it is Card.Lesson }).skill

    private suspend fun givenPianos() {
        instruments.upsert(Instrument(piano.device.id, "FP-30X", null, earlier, earlier))
        instruments.setSustainPedal(piano.device.id, false, earlier)
        instruments.upsert(Instrument("other", "Other", null, later, later))
    }

    @Test
    fun aPianoWithoutAPedalGetsTheLegatoSongAsItsLesson() =
        runTest(dispatcher) {
            taughtUpToThePedal()
            givenPianos()

            assertEquals(Skills.LEGATO_SONG, viewModel().lessonSkill())
        }

    @Test
    fun switchingToAPianoWithAPedalBringsThePedalLessonBack() =
        runTest(dispatcher) {
            taughtUpToThePedal()
            givenPianos()
            val vm = viewModel()
            assertEquals(Skills.LEGATO_SONG, vm.lessonSkill())

            piano.unplug() // none Ready: the piano seen last ("other", with a pedal) decides
            runCurrent()
            assertEquals(Skills.SUSTAIN_PEDAL, vm.lessonSkill())

            piano.plugIn()
            runCurrent()
            assertEquals(Skills.LEGATO_SONG, vm.lessonSkill())
        }
}
