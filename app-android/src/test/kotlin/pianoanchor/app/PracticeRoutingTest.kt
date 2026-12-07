package pianoanchor.app

import pianoanchor.core.model.LessonStep
import pianoanchor.core.model.MidiDevice
import pianoanchor.core.model.RhythmPrep
import pianoanchor.core.model.RunMode
import pianoanchor.core.model.TryCheck
import pianoanchor.engine.content.Curriculum
import pianoanchor.engine.content.Passages
import pianoanchor.engine.content.Skills
import pianoanchor.engine.matcher.TempoRung
import pianoanchor.feature.practice.StopExit
import pianoanchor.feature.today.TodayTarget
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PracticeRoutingTest {
    private val device = MidiDevice("usb-1", "Piano")
    private val practice =
        TodayTarget.Practice(
            device,
            Passages.CDE.id,
            TempoRung.WAIT,
            guidedStep = true,
        )

    @Test
    fun `a Today Practise step carries guided readiness through timed Results`() {
        val destination = practice.sessionDestination()

        assertTrue(destination.flowStep)
        assertTrue(destination.guidedStep)
        assertEquals(practice.passageId, destination.passageId)
        assertEquals(practice.device, destination.device)
        assertEquals(TempoRung.WAIT, destination.rung)

        val retry = Destination.Results("take-1", TempoRung.P60, destination).practiceOn()
        assertTrue(retry.flowStep)
        assertEquals(TempoRung.P60, retry.rung)
    }

    @Test
    fun `Today performance and play-along steps keep their own flow`() {
        assertFalse(practice.copy(mode = RunMode.PERFORM, guidedStep = false).sessionDestination().guidedStep)
        assertFalse(
            practice.copy(rung = TempoRung.P60, backing = true, guidedStep = false).sessionDestination().guidedStep,
        )
    }

    @Test
    fun `a lesson Use step carries rhythmPrep and opens timed when set`() {
        val hold =
            lessonPracticeDestination(device, Skills.QUARTER_AND_HALF.id, "builtin:half-and-quarter", RhythmPrep.HOLD)
        assertEquals(TempoRung.P60, hold.rung)
        assertEquals(RhythmPrep.HOLD, hold.rhythmPrep)
        assertEquals(Skills.QUARTER_AND_HALF.id, hold.fromLesson)
        assertEquals(Destination.Lesson(device, Skills.QUARTER_AND_HALF.id, LessonStep.USE), hold.from)

        val plain = lessonPracticeDestination(device, Skills.MIDDLE_C.id, Passages.CDE.id, RhythmPrep.NONE)
        assertEquals(TempoRung.WAIT, plain.rung)
        assertEquals(RhythmPrep.NONE, plain.rhythmPrep)
    }

    @Test
    fun `a guided lesson Try carries rhythmPrep and opens timed when TAP`() {
        val restCheck = Curriculum.tryCheck(Skills.GRAND_STAFF_TURNS_RESTS.id) as TryCheck.Passage
        val rest = guidedTryDestination(Destination.Lesson(device, Skills.GRAND_STAFF_TURNS_RESTS.id), restCheck)
        assertEquals(TempoRung.P70, rest.rung)
        assertEquals(RhythmPrep.TAP, rest.rhythmPrep)
        assertTrue(rest.guidedStep)
        assertEquals(Destination.Lesson(device, Skills.GRAND_STAFF_TURNS_RESTS.id, LessonStep.TRY), rest.tryLesson)

        val steadyCheck = Curriculum.tryCheck(Skills.HANDS_TOGETHER_HELD.id) as TryCheck.Passage
        val steady = guidedTryDestination(Destination.Lesson(device, Skills.HANDS_TOGETHER_HELD.id), steadyCheck)
        assertEquals(TempoRung.WAIT, steady.rung)
        assertEquals(RhythmPrep.NONE, steady.rhythmPrep)
        assertTrue(steady.guidedStep)
    }

    @Test
    fun `the Stop sheet's way back follows where practice was opened from`() {
        val songs = Destination.Practice(device, from = Destination.Songs)
        val lesson = lessonPracticeDestination(device, "unit-1", Passages.CDE.id, RhythmPrep.NONE)

        assertEquals(StopExit.LESSON, lesson.stopExit())
        assertEquals(StopExit.TODAY, practice.sessionDestination().stopExit())
        assertEquals(StopExit.SONGS, songs.stopExit())
        assertEquals(StopExit.BACK, songs.copy(from = Destination.Today).stopExit())
        assertEquals(null, songs.copy(placement = true).stopExit())
    }
}
