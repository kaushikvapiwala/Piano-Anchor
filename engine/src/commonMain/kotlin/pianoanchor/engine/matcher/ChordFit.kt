package pianoanchor.engine.matcher

import pianoanchor.core.model.ChordMark
import pianoanchor.core.model.Passage
import pianoanchor.core.model.tones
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

    /** The spans (by chord mark index) with no fitting left-hand onset among [onsets] (pitch to tick). */
    public fun emptySpans(
        passage: Passage,
        onsets: List<Pair<Int, Int>>,
    ): List<Int> =
        passage.chords.indices.filter { span ->
            onsets.none { (pitch, tick) -> fittingSpan(passage, pitch, tick) == span }
        }
}

/** Whether this tick is after [from] and before [until] (null: no end). */
private fun Int.isAfterBefore(
    from: Int,
    until: Int?,
): Boolean = this > from && this < (until ?: Int.MAX_VALUE)
