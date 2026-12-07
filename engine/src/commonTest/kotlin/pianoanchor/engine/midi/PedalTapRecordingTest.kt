package pianoanchor.engine.midi

import pianoanchor.engine.fixture.FixtureCodec
import pianoanchor.engine.fixture.PEDAL_TAPS_FRP_NUVOLA_BLE
import kotlin.test.Test
import kotlin.test.assertEquals

/** The owner's recorded pedal on a real piano: natural taps count, long holds do not. */
class PedalTapRecordingTest {
    @Test
    fun pedalFixtureYieldsFiveTapsAndNoHoldTaps() {
        val parser = MidiParser()
        val detector = PedalTapDetector()
        val taps =
            FixtureCodec
                .decode(PEDAL_TAPS_FRP_NUVOLA_BLE)
                .messages
                .flatMap { parser.feed(it.bytes, it.t) }
                .count { detector.onEvent(it) }

        assertEquals(5, taps)
    }
}
