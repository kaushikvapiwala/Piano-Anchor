package pianoanchor.app

import pianoanchor.core.model.MidiDevice
import pianoanchor.core.model.RunMode
import pianoanchor.engine.content.Passages
import pianoanchor.engine.matcher.TempoRung
import pianoanchor.feature.today.TodayTarget
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PracticeRoutingTest {
    private val practice =
        TodayTarget.Practice(
            MidiDevice("usb-1", "Piano"),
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
}
