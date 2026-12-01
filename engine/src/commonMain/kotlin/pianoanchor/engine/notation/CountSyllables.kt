package pianoanchor.engine.notation

import pianoanchor.core.model.Passage
import pianoanchor.core.model.TICKS_PER_QUARTER
import pianoanchor.core.model.TimeSignature

private const val QUARTERS_PER_WHOLE = 4
private const val HALF = 2
private const val EIGHTH_TICKS = TICKS_PER_QUARTER / HALF

/** The count syllable under each onset and rest start (`docs/algorithms/engraving.md`, "Count syllables"). Pure. */
public object CountSyllables {
    /**
     * Pairs of `(tick, syllable)` for [passage]: beat numbers on beats and `"&"` on eighth offbeats in simple metres;
     * in 6/8 (and other compound metres) each eighth position counts `1`–`6`.
     */
    public fun of(passage: Passage): List<Pair<Int, String>> {
        val time = passage.timeSignature
        val engraved = Engraving.engrave(passage)
        val ticks = (passage.steps.map { it.onsetTicks } + engraved.rests.map { it.onsetTicks }).distinct().sorted()
        return ticks.mapNotNull { tick -> syllable(tick, time)?.let { tick to it } }
    }
}

private fun syllable(
    tick: Int,
    time: TimeSignature,
): String? {
    val offset = tick % time.barTicks
    if (isCompound(time)) {
        return if (offset % EIGHTH_TICKS == 0) (offset / EIGHTH_TICKS + 1).toString() else null
    }
    val beatTicks = QUARTERS_PER_WHOLE * TICKS_PER_QUARTER / time.beatUnit
    val halfBeatTicks = beatTicks / HALF
    return when {
        offset % beatTicks == 0 -> (offset / beatTicks + 1).toString()
        offset % halfBeatTicks == 0 -> "&"
        else -> null
    }
}
