package pianoanchor.engine.midi

import pianoanchor.core.model.ControlChange
import pianoanchor.core.model.InputOpened
import pianoanchor.core.model.LinkDropped
import pianoanchor.core.model.LinkResumed
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PedalListeningTest {
    @Test fun inputOpenedStartsListening() = assertTrue(pedalListening(false, InputOpened(1)))

    @Test fun linkDroppedStopsListening() = assertFalse(pedalListening(true, LinkDropped(1)))

    @Test fun linkResumedAloneDoesNotListenYet() = assertFalse(pedalListening(false, LinkResumed(1)))

    @Test fun aMessageKeepsTheState() {
        val tap = ControlChange(1, channel = 0, controller = 64, value = 127)
        assertTrue(pedalListening(true, tap))
        assertFalse(pedalListening(false, tap))
    }
}
