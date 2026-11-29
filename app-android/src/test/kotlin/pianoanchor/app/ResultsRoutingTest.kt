package pianoanchor.app

import pianoanchor.core.model.BarRange
import pianoanchor.core.model.MidiDevice
import pianoanchor.core.model.RunMode
import pianoanchor.engine.matcher.TempoRung
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** "Try again", "Slower" and "Next" open the practice of the rung just played, not the one the screen started on. */
class ResultsRoutingTest {
    private val device = MidiDevice("usb-1", "Piano")
    private val entry =
        Destination.Practice(device, rung = TempoRung.WAIT, from = Destination.Today, flowStep = true, backing = false)
    private val results = Destination.Results("a-1", TempoRung.P70, entry)

    @Test
    fun `try again plays the rung just played, not the entry rung`() {
        assertEquals(TempoRung.P70, results.practiceOn().rung)
    }

    @Test
    fun `next and slower play the rung they name, in the run's mode`() {
        val next = results.practiceOn(TempoRung.P85, RunMode.PERFORM)

        assertEquals(TempoRung.P85, next.rung)
        assertEquals(RunMode.PERFORM, next.mode)
    }

    @Test
    fun `everything else of the entry stays, and a spot loop does not`() {
        val loop = entry.copy(spot = BarRange(2, 3), fromLesson = "unit-1")
        val again = Destination.Results("a-1", TempoRung.P60, loop).practiceOn()

        assertNull(again.spot)
        assertEquals("unit-1", again.fromLesson)
        assertEquals(device, again.device)
        assertEquals(true, again.flowStep)
    }
}
