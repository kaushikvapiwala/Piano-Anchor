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

    /** Whether the pedal counts as down now. */
    public val isDown: Boolean get() = down

    /** Sets whether the pedal is down without counting a press: a pedal already held when counting starts. */
    public fun seed(down: Boolean) {
        this.down = down
    }

    /** Follows one CC 64 [value] with the same hysteresis as [onPedal], but counts nothing (a count-in). */
    public fun follow(value: Int) {
        if (!down && value >= Tunables.PEDAL_DOWN_VALUE) {
            down = true
        } else if (down && value < Tunables.PEDAL_UP_VALUE) {
            down = false
        }
    }

    /** Counts one press when the pedal is already down as counting starts (pressed earlier and held). */
    public fun countHeld() {
        if (down) count++
    }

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
