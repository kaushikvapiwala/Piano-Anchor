package pianoanchor.engine.midi

import pianoanchor.engine.Tunables

/**
 * Counts sustain-pedal presses: CC 64 crossing `PEDAL_DOWN_VALUE` from up; it is up again below `PEDAL_UP_VALUE`.
 * Values between the two change nothing, so a half-pedal wobble counts once. The one counter for every reader of a run.
 */
public class PedalPresses {
    private var down = false

    /** The presses fed so far; 0 before any. */
    public var count: Int = 0
        private set

    /** Feeds one CC 64 [value] (0..127). */
    public fun onPedal(value: Int) {
        if (!down && value >= Tunables.PEDAL_DOWN_VALUE) {
            down = true
            count++
        } else if (down && value < Tunables.PEDAL_UP_VALUE) {
            down = false
        }
    }
}
