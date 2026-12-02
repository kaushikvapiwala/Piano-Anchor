package pianoanchor.engine.notation

internal fun flagsOf(value: NoteValue): Int =
    when (value) {
        NoteValue.EIGHTH -> 1
        NoteValue.SIXTEENTH -> 2
        else -> 0
    }

/** Index runs (two or more) of consecutive eighths and sixteenths with no rest between them, inside one beam span. */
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

private fun NoteValue.beamable(): Boolean = this == NoteValue.EIGHTH || this == NoteValue.SIXTEENTH

/** The beat a tick falls in, as (bar, beat within the bar), so a beat never spans a bar line. */
private fun beatIn(
    tick: Int,
    barTicks: Int,
    beatTicks: Int,
): Pair<Int, Int> = tick / barTicks to tick % barTicks / beatTicks

/**
 * Whether the stub of the lone sixteenth at position [at] in beam [run] faces left: its left neighbour is in the same
 * beat. Every other beamed sixteenth (and any sixteenth beside another one) faces right.
 */
internal fun stubFacesLeft(
    written: List<Written>,
    run: List<Int>,
    at: Int,
    barTicks: Int,
    beatTicks: Int,
): Boolean {
    val chord = written[run[at]]
    val sixteenthAt = { position: Int -> run.getOrNull(position)?.let { written[it].value } == NoteValue.SIXTEENTH }
    val before = written[run[maxOf(at - 1, 0)]]
    val lone = chord.value == NoteValue.SIXTEENTH && !sixteenthAt(at - 1) && !sixteenthAt(at + 1)
    return lone && at > 0 &&
        beatIn(before.onsetTicks, barTicks, beatTicks) == beatIn(chord.onsetTicks, barTicks, beatTicks)
}
