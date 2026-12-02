package pianoanchor.engine.guidance

import pianoanchor.core.model.BarRange
import pianoanchor.core.model.Passage
import pianoanchor.core.model.Slur

/** The 1-based bar the step at [stepIndex] starts in. */
internal fun Passage.barOf(stepIndex: Int): Int = steps[stepIndex].onsetTicks / timeSignature.barTicks + 1

internal fun Passage.barCount(): Int = barOf(steps.lastIndex)

/**
 * The steps of this passage inside [range], rebased so the first bar starts at tick 0. The slice keeps the time
 * signature, tempo, rights, title and skills, and the chord line only when the passage is a lead sheet (rebased,
 * for judging only: the backing never plays over a loop). Its id gets a `#bars<first>-<last>` suffix to tell it
 * apart in memory (attempts are saved under the piece's id). Slurs wholly inside the range are kept, rebased; the
 * others are dropped. Throws [IllegalArgumentException] when no step is in [range].
 */
public fun Passage.slice(range: BarRange): Passage {
    val inside = steps.filterIndexed { i, _ -> barOf(i) in range.first..range.last }
    require(inside.isNotEmpty()) { "passage \"$id\" has no step in bars ${range.first}-${range.last}" }
    val offset = (range.first - 1) * timeSignature.barTicks
    val end = range.last * timeSignature.barTicks
    // Only a lead sheet keeps its chord line (the left hand is judged by it): the chord sounding at the start, then the
    // marks inside, rebased. Other slices have none. A slice with none left is still a free left hand: its
    // left-hand notes are neutral.
    val chords =
        if (freeLeftHand) {
            this.chords
                .filter { it.onsetTicks in (offset + 1) until end }
                .map {
                    it.copy(
                        onsetTicks =
                            it.onsetTicks - offset,
                    )
                }.let { inside ->
                    listOfNotNull(this.chords.lastOrNull { it.onsetTicks <= offset }?.copy(onsetTicks = 0)) +
                        inside
                }
        } else {
            emptyList()
        }
    return copy(
        id = "$id$BARS_MARKER${range.first}-${range.last}",
        steps =
            inside.map { it.copy(onsetTicks = it.onsetTicks - offset) },
        chords = chords,
        pickupTicks = if (offset == 0) pickupTicks else 0,
        slurs =
            slurs
                .filter { it.startTicks >= offset && it.endTicks < end }
                .map { Slur(it.startTicks - offset, it.endTicks - offset) },
    )
}

private const val BARS_MARKER = "#bars"
