package pianoanchor.engine.lesson

import pianoanchor.core.model.TICKS_PER_QUARTER
import pianoanchor.core.model.TimeSignature
import pianoanchor.engine.notation.isCompound

private val FOUR_FOUR = TimeSignature(beats = 4, beatUnit = 4)
private const val EIGHTH_TICKS = TICKS_PER_QUARTER / 2
private const val EIGHTHS_PER_BEAT = 2
private const val AND = "&"

/**
 * The count a rhythm of [lengths] (ticks) is played to in [timeSignature], as text. In a simple metre a tap on a beat
 * is its number, a tap halfway is "&" and a beat it is held through is its number in brackets, so eighths read
 * "1 & 2 &" and a dotted quarter with an eighth reads "1 (2) &". In a compound metre (6/8) every eighth of the bar is
 * numbered 1-6, in brackets when it is held through. The last tap's own length is not counted. Pure. Throws
 * [IllegalArgumentException] unless [lengths] is non-empty and every length is a whole number of eighths.
 */
public fun rhythmCount(
    lengths: List<Int>,
    timeSignature: TimeSignature = FOUR_FOUR,
): String {
    require(lengths.isNotEmpty() && lengths.all { it > 0 && it % EIGHTH_TICKS == 0 }) {
        "a rhythm count needs whole eighths: $lengths"
    }
    val taps =
        lengths
            .runningFold(0) { at, length -> at + length }
            .dropLast(1)
            .map { it / EIGHTH_TICKS }
            .toSet()
    val compound = isCompound(timeSignature)
    return (0..taps.max())
        .mapNotNull { eighth ->
            val onBeat = compound || eighth % EIGHTHS_PER_BEAT == 0
            val number = if (compound) eighth else eighth / EIGHTHS_PER_BEAT
            val word = if (onBeat) (number % timeSignature.beats + 1).toString() else AND
            when {
                eighth in taps -> word
                onBeat -> "($word)"
                else -> null
            }
        }.joinToString(" ")
}
