package pianoanchor.engine.lesson

import pianoanchor.core.model.TimeSignature
import pianoanchor.core.model.TryCheck
import pianoanchor.engine.matcher.pulseBpm
import pianoanchor.engine.matcher.pulseOf

private const val BEATS_PER_BAR = 4

/** A Try's click: [bpm] clicks of the pulse a minute, accented every [beatsPerBar]. */
public data class TryPulse(
    val bpm: Int,
    val beatsPerBar: Int,
)

/** The click of [check], or null for a Try without one. */
public fun tryPulseOf(check: TryCheck): TryPulse? =
    when (check) {
        is TryCheck.Repeat -> TryPulse(check.bpm, BEATS_PER_BAR)
        is TryCheck.Hold -> TryPulse(check.bpm, BEATS_PER_BAR)
        is TryCheck.StressBeatOne -> TryPulse(check.bpm, BEATS_PER_BAR)
        is TryCheck.EvenSequence -> TryPulse(check.bpm, BEATS_PER_BAR)
        is TryCheck.Staccato -> TryPulse(check.bpm, BEATS_PER_BAR)
        is TryCheck.Rhythm -> rhythmPulse(check)
        else -> null
    }

/**
 * The click for music in [time] at [quarterBpm]: the metre's pulse (`pulseOf`, a dotted quarter in compound metres)
 * and its tempo (`pulseBpm`), as the practice run's count-in uses.
 */
internal fun pulseFor(
    time: TimeSignature,
    quarterBpm: Int,
): TryPulse = TryPulse(pulseBpm(time, quarterBpm), pulseOf(time).perBar)

/** The pulse of a Rhythm: its metre's pulse. */
internal fun rhythmPulse(check: TryCheck.Rhythm): TryPulse = pulseFor(check.timeSignature, check.bpm)
