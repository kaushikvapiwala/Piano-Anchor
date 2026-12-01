package pianoanchor.engine.lesson

import pianoanchor.core.model.TICKS_PER_QUARTER
import pianoanchor.core.model.TryCheck
import pianoanchor.engine.notation.beatTicks
import pianoanchor.engine.notation.isCompound

private const val BEATS_PER_BAR = 4
private const val EIGHTHS_PER_PULSE = 3

/** A Try's click: [bpm] clicks of the pulse a minute, accented every [beatsPerBar]. */
public data class TryPulse(
    val bpm: Int,
    val beatsPerBar: Int,
)

/** The click of [check], or null for a Try without one. Throws [IllegalArgumentException] if a pulse would drift. */
public fun tryPulseOf(check: TryCheck): TryPulse? =
    when (check) {
        is TryCheck.Repeat -> TryPulse(check.bpm, BEATS_PER_BAR)
        is TryCheck.Hold -> TryPulse(check.bpm, BEATS_PER_BAR)
        is TryCheck.StressBeatOne -> TryPulse(check.bpm, BEATS_PER_BAR)
        is TryCheck.EvenSequence -> TryPulse(check.bpm, BEATS_PER_BAR)
        is TryCheck.Rhythm -> rhythmPulse(check)
        else -> null
    }

/** The pulse of a Rhythm: a dotted quarter in compound metres, else a quarter. */
internal fun rhythmPulse(check: TryCheck.Rhythm): TryPulse {
    val time = check.timeSignature
    val pulseTicks = beatTicks(time)
    val quarterTicks = check.bpm * TICKS_PER_QUARTER
    require(quarterTicks % pulseTicks == 0) { "the click would drift from the judging: $check" }
    val perBar = if (isCompound(time)) time.beats / EIGHTHS_PER_PULSE else time.beats
    return TryPulse(quarterTicks / pulseTicks, perBar)
}
