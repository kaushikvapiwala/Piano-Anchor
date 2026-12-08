package pianoanchor.engine.matcher

import pianoanchor.core.model.ChordMark
import pianoanchor.core.model.Passage
import pianoanchor.core.model.tones
import pianoanchor.engine.NANOS_PER_MILLI
import pianoanchor.engine.Tunables

private const val SEMITONES = 12

/** Chord fit for a free left hand (`docs/algorithms/chord-fit.md`). Pure. */
public object ChordFit {
    /** The split: notes below it are left hand. One semitone under the lowest melody note. */
    public fun split(passage: Passage): Int =
        passage.steps.fold(
            Int.MAX_VALUE,
        ) { low, step -> step.pitches.fold(low) { l, pitch -> minOf(l, pitch.number) } } -
            1

    /** The chord sounding at [tick] (the last mark at or before it), or null before the first. */
    public fun chordAt(
        passage: Passage,
        tick: Int,
    ): ChordMark? = passage.chords.lastOrNull { it.onsetTicks <= tick }

    /** The index of the chord mark sounding at [tick] (its span), or null before the first mark. */
    public fun spanAt(
        passage: Passage,
        tick: Int,
    ): Int? = passage.chords.indexOfLast { it.onsetTicks <= tick }.takeIf { it >= 0 }

    /** The span (chord mark index) whose chord left-hand [pitch] fits at [tick], or null when it fits none. */
    public fun fittingSpan(
        passage: Passage,
        pitch: Int,
        tick: Int,
    ): Int? = spanAt(passage, tick)?.takeIf { fitsSpan(passage, pitch, it) }

    /**
     * The span left-hand [pitch] fits at [tick]; failing that, the span of the next chord mark when that mark is at
     * most [earlyTicks] after [tick] and [pitch] is in its chord (a bass note played just before the change). Null
     * otherwise.
     */
    public fun fittingSpanNear(
        passage: Passage,
        pitch: Int,
        tick: Int,
        earlyTicks: Int,
    ): Int? =
        fittingSpan(passage, pitch, tick)
            ?: nextMarkWithin(passage, tick, earlyTicks)?.takeIf { fitsSpan(passage, pitch, it) }

    /** Whether a chord sounds at [tick] or a chord mark comes at most [earlyTicks] after it. */
    public fun chordNear(
        passage: Passage,
        tick: Int,
        earlyTicks: Int,
    ): Boolean = chordAt(passage, tick) != null || nextMarkWithin(passage, tick, earlyTicks) != null

    /** [Tunables.CHORD_CLUSTER_MS] in ticks at [nanosPerTick] (rounded down). */
    public fun earlyTicks(nanosPerTick: Double): Int =
        (Tunables.CHORD_CLUSTER_MS * NANOS_PER_MILLI / nanosPerTick).toInt()

    /** The spans sounding from [fromTick] to [untilTick] (null: the end): the one at [fromTick], then marks inside. */
    public fun spansIn(
        passage: Passage,
        fromTick: Int,
        untilTick: Int?,
    ): List<Int> =
        listOfNotNull(spanAt(passage, fromTick)) +
            passage.chords.indices.filter { passage.chords[it].onsetTicks.isAfterBefore(fromTick, untilTick) }

    /** Whether left-hand [pitch] is in the chord of [span] (a chord mark index). */
    public fun fitsSpan(
        passage: Passage,
        pitch: Int,
        span: Int,
    ): Boolean = passage.chords[span].tones().contains(pitch % SEMITONES)

    /** Whether left-hand [pitch] fits the chord at [tick]: true for a pitch class of that chord. */
    public fun fits(
        passage: Passage,
        pitch: Int,
        tick: Int,
    ): Boolean = fittingSpan(passage, pitch, tick) != null

    /**
     * The spans (by chord mark index) with no fitting left-hand onset among [onsets] (pitch to tick); an onset up to
     * [earlyTicks] before a mark counts for it, also when it fits the chord sounding (a tone both chords share).
     */
    public fun emptySpans(
        passage: Passage,
        onsets: List<Pair<Int, Int>>,
        earlyTicks: Int = 0,
    ): List<Int> {
        val filled =
            onsets.flatMapTo(HashSet()) { (pitch, tick) ->
                listOfNotNull(
                    fittingSpanNear(passage, pitch, tick, earlyTicks),
                    nextMarkWithin(passage, tick, earlyTicks)?.takeIf { fitsSpan(passage, pitch, it) },
                )
            }
        return passage.chords.indices.filter { it !in filled }
    }
}

/** Whether this tick is after [from] and before [until] (null: no end). */
private fun Int.isAfterBefore(
    from: Int,
    until: Int?,
): Boolean = this > from && this < (until ?: Int.MAX_VALUE)

/** The index of the first chord mark after [tick], when it is at most [earlyTicks] later. */
private fun nextMarkWithin(
    passage: Passage,
    tick: Int,
    earlyTicks: Int,
): Int? =
    passage.chords
        .indexOfFirst { it.onsetTicks > tick }
        .takeIf { it >= 0 && passage.chords[it].onsetTicks - tick <= earlyTicks }
