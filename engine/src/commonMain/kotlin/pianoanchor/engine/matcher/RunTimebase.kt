package pianoanchor.engine.matcher

import pianoanchor.core.model.TICKS_PER_QUARTER
import pianoanchor.core.model.TimeSignature
import pianoanchor.engine.Tunables
import pianoanchor.engine.notation.isCompound
import kotlin.math.roundToLong

/** Eighth notes in a compound pulse: a dotted quarter is three of them. */
private const val EIGHTHS_PER_COMPOUND_PULSE = 3

/** Subdivision clicks per simple pulse: a quarter splits into two eighths. */
private const val SUBDIVISIONS_PER_SIMPLE_PULSE = 2

/**
 * The felt beat of a meter: [ticks] long, [perBar] to a bar. A quarter note in 4/4 and 3/4, a dotted quarter in the
 * compound 6/8, 9/8 and 12/8 (two, three and four pulses a bar); otherwise the written beat unit (3/8 pulses on
 * eighths, 2/2 on halves).
 */
public data class Pulse(
    val ticks: Int,
    val perBar: Int,
    val subdivisions: Int,
)

/** The [Pulse] the metronome and the count-in sound for [time]. */
public fun pulseOf(time: TimeSignature): Pulse =
    if (isCompound(time)) {
        Pulse(
            ticks = EIGHTHS_PER_COMPOUND_PULSE * time.barTicks / time.beats,
            perBar = time.beats / EIGHTHS_PER_COMPOUND_PULSE,
            subdivisions = EIGHTHS_PER_COMPOUND_PULSE,
        )
    } else {
        Pulse(ticks = time.barTicks / time.beats, perBar = time.beats, subdivisions = SUBDIVISIONS_PER_SIMPLE_PULSE)
    }

/**
 * The tempo the learner sees: [quarterBpm] (the stored tempo, quarter notes a minute) in pulses a minute for [time],
 * rounded half up. Equal to [quarterBpm] in 4/4 and 3/4; two thirds of it in 6/8 (dotted quarters a minute). The one
 * place the quarter-note tempo becomes a pulse tempo: stored data keeps its quarter-note meaning.
 */
public fun pulseBpm(
    time: TimeSignature,
    quarterBpm: Int,
): Int {
    val pulse = pulseOf(time).ticks
    return (quarterBpm * TICKS_PER_QUARTER + pulse / 2) / pulse
}

/** Bars of lead-in for a run at [pulseBpm]: 2 below `Tunables.COUNT_IN_TWO_BARS_BELOW_PULSE_BPM`, else 1. */
public fun leadInBars(pulseBpm: Int): Int = if (pulseBpm < Tunables.COUNT_IN_TWO_BARS_BELOW_PULSE_BPM) 2 else 1

/** A click pattern as the [pianoanchor.core.ports.MetronomePort] takes it. */
public data class ClickSchedule(
    val firstBeatNanos: Long,
    val intervalNanos: Long,
    val clicksPerBar: Int,
)

/**
 * The one musical timebase of a timed run (`docs/algorithms/tempo-judge.md`): the count-in clicks, the backing, the
 * written note onsets, the judge's windows and the position the screen draws all read it, so they cannot disagree.
 *
 * The run is anchored at [firstBeatNanos], the first lead-in click (a [ClockPort][pianoanchor.core.ports.ClockPort]
 * time). Tick 0 of the passage, bar 1 beat 1, sounds [countInBars] whole bars later at [startNanos]; an initial rest or
 * a pickup is just a first note with an onset after tick 0, so it keeps its place in the notated bar. [quarterBpm] is
 * the stored quarter-note tempo; a tick lasts [nanosPerTick] whatever the meter, and only the click spacing follows
 * the [pulse]. [countInBars] defaults to the owner rule of [leadInBars] for the pulse tempo; 0 is a run with no
 * lead-in.
 */
public class RunTimebase(
    time: TimeSignature,
    public val quarterBpm: Int,
    public val firstBeatNanos: Long,
    public val countInBars: Int = leadInBars(pulseBpm(time, quarterBpm)),
) {
    init {
        require(countInBars >= 0) { "count-in bars must not be negative, was $countInBars" }
    }

    /** The felt beat of the meter. */
    public val pulse: Pulse = pulseOf(time)

    /** The length of one tick in nanoseconds. */
    public val nanosPerTick: Double = beatNanos(quarterBpm).toDouble() / TICKS_PER_QUARTER

    /** One pulse in nanoseconds: the spacing of the audible beat. */
    public val pulseNanos: Long = (pulse.ticks * nanosPerTick).roundToLong()

    /** The tempo shown to the learner, in pulses a minute. */
    public val pulseBpm: Int = pulseBpm(time, quarterBpm)

    /** Pulses of lead-in before tick 0. */
    public val countInPulses: Int = countInBars * pulse.perBar

    /** When tick 0 (bar 1 beat 1) sounds: the lead-in's last pulse is over. */
    public val startNanos: Long = firstBeatNanos + countInPulses * pulseNanos

    /** When written [tick] is due; negative ticks are the lead-in. */
    public fun nanosAt(tick: Int): Long = startNanos + (tick * nanosPerTick).roundToLong()

    /** The score position in ticks at [nanos]: negative in the lead-in, zero at the start, fractional between ticks. */
    public fun tickAt(nanos: Long): Double = (nanos - startNanos) / nanosPerTick

    /** The pulse in the bar (1-based) at [nanos], 0 before the first click; it counts through the lead-in and piece. */
    public fun pulseInBar(nanos: Long): Int {
        val since = nanos - firstBeatNanos
        return if (since < 0) 0 else (since / pulseNanos % pulse.perBar).toInt() + 1
    }

    /** Lead-in pulses left at [nanos], counting the one sounding now; 0 before the first and from the start. */
    public fun countInPulsesLeft(nanos: Long): Int =
        if (nanos < firstBeatNanos || nanos >= startNanos) {
            0
        } else {
            countInPulses - ((nanos - firstBeatNanos) / pulseNanos).toInt()
        }

    /**
     * The clicks of the whole run: one a pulse, bar 1 of the lead-in accented, or one a subdivision (eighths) when
     * [subdivide] is on (off by default); the first click of each bar is the accent either way.
     */
    public fun click(subdivide: Boolean = false): ClickSchedule {
        val perPulse = if (subdivide) pulse.subdivisions else 1
        return ClickSchedule(firstBeatNanos, pulseNanos / perPulse, pulse.perBar * perPulse)
    }
}
