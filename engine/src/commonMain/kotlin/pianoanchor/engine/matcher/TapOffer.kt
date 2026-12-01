package pianoanchor.engine.matcher

import pianoanchor.core.model.Passage
import pianoanchor.core.model.Step
import pianoanchor.engine.session.PassageHistory

/** Whether Practice offers Tap before [passage]'s first timed take (`docs/algorithms/tempo-judge.md`, "Tap runs"). */
public object TapOffer {
    /** True when the phrase has a rest or unequal onset gaps and no timed attempt of it exists yet. */
    public fun wanted(
        passage: Passage,
        history: PassageHistory?,
    ): Boolean {
        if (history != null && history.cleanTempos.isNotEmpty()) return false
        return hasRest(passage) || hasUnequalOnsetGaps(passage)
    }

    private fun hasRest(passage: Passage): Boolean {
        var cursorTicks = 0
        for (step in passage.steps) {
            if (step.onsetTicks > cursorTicks) return true
            val stepEnd = step.onsetTicks + step.longestNoteTicks()
            cursorTicks = maxOf(cursorTicks, stepEnd)
        }
        return false
    }

    private fun hasUnequalOnsetGaps(passage: Passage): Boolean {
        val steps = passage.steps
        if (steps.size < MIN_STEPS_FOR_GAPS) return false
        val firstGap = steps[1].onsetTicks - steps[0].onsetTicks
        return (2 until steps.size).any { i -> steps[i].onsetTicks - steps[i - 1].onsetTicks != firstGap }
    }
}

private const val MIN_STEPS_FOR_GAPS = 3

private fun Step.longestNoteTicks(): Int = notes.fold(0) { longest, note -> maxOf(longest, note.lengthTicks) }
