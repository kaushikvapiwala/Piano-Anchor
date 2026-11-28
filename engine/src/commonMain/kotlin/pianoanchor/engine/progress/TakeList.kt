package pianoanchor.engine.progress

import pianoanchor.core.model.Attempt
import pianoanchor.core.model.isFullRun

/** The takes the Songs "Takes" sheet lists (`docs/algorithms/take-replay.md`). Pure. */
public object TakeList {
    /**
     * The takes to list: [day1] (the piece's first full run) pinned first, then the full runs among [recent] (newest
     * first, as the repository gives them), without [day1] again when it is one of them. Runs of [recent] that did not
     * finish the passage or are spot loops are left out, so the list may be shorter than [recent]. Index 0 of the
     * result is always [day1], so a caller marks the Day 1 take by its position.
     */
    public fun of(
        day1: Attempt,
        recent: List<Attempt>,
    ): List<Attempt> = listOf(day1) + recent.filter { it.id != day1.id && it.isFullRun }
}
