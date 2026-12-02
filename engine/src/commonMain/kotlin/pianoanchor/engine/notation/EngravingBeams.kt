package pianoanchor.engine.notation

internal fun flagsOf(value: NoteValue): Int =
    when (value) {
        NoteValue.EIGHTH, NoteValue.DOTTED_EIGHTH -> 1
        NoteValue.SIXTEENTH -> 2
        else -> 0
    }

/**
 * Index runs (two or more) of consecutive eighths, dotted eighths and sixteenths with no rest between them, inside one
 * beam span.
 */
internal fun beamRuns(
    written: List<Written>,
    barTicks: Int,
    spanTicks: Int,
): List<List<Int>> {
    val runs = ArrayList<List<Int>>()
    var run = ArrayList<Int>()

    fun close() {
        if (run.size >= 2) runs += run
        run = ArrayList()
    }
    written.forEachIndexed { index, chord ->
        val previous = run.lastOrNull()?.let { written[it] }
        val continues =
            chord.value.beamable() &&
                previous != null &&
                previous.onsetTicks + previous.value.ticks == chord.onsetTicks &&
                beatIn(previous.onsetTicks, barTicks, spanTicks) == beatIn(chord.onsetTicks, barTicks, spanTicks)
        if (!continues) close()
        if (chord.value.beamable()) run += index
    }
    close()
    return runs
}

private fun NoteValue.beamable(): Boolean =
    this == NoteValue.EIGHTH || this == NoteValue.DOTTED_EIGHTH || this == NoteValue.SIXTEENTH

/** The beat a tick falls in, as (bar, beat within the bar), so a beat never spans a bar line. */
private fun beatIn(
    tick: Int,
    barTicks: Int,
    beatTicks: Int,
): Pair<Int, Int> = tick / barTicks to tick % barTicks / beatTicks

/**
 * Whether the stub of the lone sixteenth at position [at] in beam [run] faces left: every note of a run but the first
 * (a run never leaves its beat, or its 2/8 or 3/8 bar, so a neighbour is always in the same beat for the stub's
 * purpose). The first faces right. A sixteenth beside another sixteenth has no stub.
 */
internal fun stubFacesLeft(
    written: List<Written>,
    run: List<Int>,
    at: Int,
): Boolean {
    val sixteenthAt = { position: Int -> run.getOrNull(position)?.let { written[it].value } == NoteValue.SIXTEENTH }
    return written[run[at]].value == NoteValue.SIXTEENTH && at > 0 && !sixteenthAt(at - 1) && !sixteenthAt(at + 1)
}
