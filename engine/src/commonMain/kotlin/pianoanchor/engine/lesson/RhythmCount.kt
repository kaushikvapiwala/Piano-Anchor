package pianoanchor.engine.lesson

import pianoanchor.core.model.TICKS_PER_QUARTER
import pianoanchor.core.model.TimeSignature
import pianoanchor.engine.notation.isCompound

private val FOUR_FOUR = TimeSignature(beats = 4, beatUnit = 4)
private const val QUARTERS_PER_WHOLE = 4
private const val EIGHTH_TICKS = TICKS_PER_QUARTER / 2
private const val HALF = 2
private const val AND = "&"

/**
 * The count a rhythm of [lengths] (ticks) is played to in [timeSignature], as text. In a simple metre a tap on a beat
 * is its number, a tap halfway is "&" and a beat it is held through is its number in brackets, so eighths in 4/4 read
 * "1 & 2 &" and a dotted quarter with an eighth reads "1 (2) &". In a compound metre (6/8) every eighth of the bar is
 * numbered 1-6, in brackets when it is held through. The last tap's own length is not counted. Pure. Throws
 * [IllegalArgumentException] unless [lengths] is non-empty and every length is a whole number of half-beats (whole
 * eighths in compound metres).
 */
public fun rhythmCount(
    lengths: List<Int>,
    timeSignature: TimeSignature = FOUR_FOUR,
): String {
    val compound = isCompound(timeSignature)
    val stepTicks =
        if (compound) {
            EIGHTH_TICKS
        } else {
            QUARTERS_PER_WHOLE * TICKS_PER_QUARTER / timeSignature.beatUnit / HALF
        }
    require(lengths.isNotEmpty() && lengths.all { it > 0 && it % stepTicks == 0 }) {
        "a rhythm count needs whole half-beats: $lengths"
    }
    val taps =
        lengths
            .runningFold(0) { at, length -> at + length }
            .dropLast(1)
            .map { it / stepTicks }
            .toSet()
    return (0..taps.max())
        .mapNotNull { step ->
            val onBeat = compound || step % HALF == 0
            val number = if (compound) step else step / HALF
            val word = if (onBeat) (number % timeSignature.beats + 1).toString() else AND
            when {
                step in taps -> word
                onBeat -> "($word)"
                else -> null
            }
        }.joinToString(" ")
}
