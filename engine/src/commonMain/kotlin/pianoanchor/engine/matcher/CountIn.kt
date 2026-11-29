package pianoanchor.engine.matcher

import pianoanchor.engine.Tunables

/** Bars of count-in for a run at [bpm]: 2 below `Tunables.COUNT_IN_TWO_BARS_BELOW_BPM`, else 1. */
public fun countInBars(bpm: Int): Int = if (bpm < Tunables.COUNT_IN_TWO_BARS_BELOW_BPM) 2 else 1
