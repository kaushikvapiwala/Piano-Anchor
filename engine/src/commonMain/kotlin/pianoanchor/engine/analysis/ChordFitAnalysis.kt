package pianoanchor.engine.analysis

import pianoanchor.core.model.ErrorKind
import pianoanchor.core.model.Finding
import pianoanchor.core.model.Passage
import pianoanchor.core.model.PlayedNote
import pianoanchor.core.model.ScoreNoteRef
import pianoanchor.engine.matcher.ChordFit
import kotlin.math.roundToInt

/**
 * Adds the chord-fit findings of a timed take of a free-left-hand [passage] to the [melody] analysis: each left-hand
 * note not in the chord sounding then is a WRONG_NOTE finding with its own ref (the key played, at the step
 * sounding), and each chord span with no fitting onset one
 * INCOMPLETE_CHORD (`docs/algorithms/chord-fit.md`). A left-hand note is placed on the score between the matched melody
 * onsets around it (so a pause in the melody does not shift every later chord); with no matched note the run's start
 * from [tempo] is the only anchor. An untimed take, or one with nothing to anchor on, adds nothing. A note before the
 * first chord mark is neutral.
 */
internal fun withChordFit(
    passage: Passage,
    melody: PerformanceAnalysis,
    left: List<PlayedNote>,
    tempo: TempoReference,
): PerformanceAnalysis {
    val nanosPerTick =
        when (tempo) {
            is TempoReference.Target -> nanosPerTick(tempo.bpm)
            TempoReference.Fitted -> melody.fittedTempoBpm?.let { nanosPerTick(it) }
            TempoReference.Untimed -> null
        }
    val matched =
        melody.matches
            .mapNotNull { match -> match.played?.let { passage.steps[match.at.stepIndex].onsetTicks to it.downNanos } }
            .distinctBy { it.first }
            .sortedBy { it.second }
    val start = (tempo as? TempoReference.Target)?.startNanos
    val anchors = matched.ifEmpty { listOfNotNull(start?.let { 0 to it }) }
    if (nanosPerTick == null || anchors.isEmpty()) return melody
    val early = ChordFit.earlyTicks(nanosPerTick)
    val placed = left.map { it to tickOf(it.downNanos, anchors, nanosPerTick) }
    val misfits =
        placed
            .filter { (note, tick) ->
                ChordFit.chordNear(passage, tick, early) &&
                    ChordFit.fittingSpanNear(passage, note.pitch.number, tick, early) == null
            }.map { (note, tick) ->
                Finding(ErrorKind.WRONG_NOTE, ScoreNoteRef(stepAt(passage, tick), note.pitch), note)
            }
    val empty =
        ChordFit
            .emptySpans(passage, placed.map { (note, tick) -> note.pitch.number to tick }, early)
            .map { span ->
                Finding(ErrorKind.INCOMPLETE_CHORD, melodyRef(passage, passage.chords[span].onsetTicks), null)
            }
    val order =
        compareBy<Finding>({ it.at.stepIndex }, { it.at.pitch.number }, { it.played?.downNanos ?: Long.MIN_VALUE })
            .thenBy { it.kind }
    return melody.copy(findings = (melody.findings + misfits + empty).sortedWith(order))
}

/** The score tick at [nanos]: interpolated between the [anchors] (tick to time) around it, else extrapolated. */
private fun tickOf(
    nanos: Long,
    anchors: List<Pair<Int, Long>>,
    nanosPerTick: Double,
): Int {
    val before = anchors.lastOrNull { it.second <= nanos }
    val after = anchors.firstOrNull { it.second > nanos }
    if (before != null && after != null) {
        val share = (nanos - before.second).toDouble() / (after.second - before.second)
        return before.first + (share * (after.first - before.first)).roundToInt()
    }
    // Before the first anchor or after the last: the nearest one, at the run's tempo.
    val nearest = before ?: anchors.first()
    return nearest.first + ((nanos - nearest.second) / nanosPerTick).roundToInt()
}

/** The step sounding at [tick] (the first when before it). */
private fun stepAt(
    passage: Passage,
    tick: Int,
): Int = passage.steps.indexOfLast { it.onsetTicks <= tick }.coerceAtLeast(0)

/** The melody note a chord finding at [tick] hangs on: the first note of the step sounding then. */
private fun melodyRef(
    passage: Passage,
    tick: Int,
): ScoreNoteRef = stepAt(passage, tick).let { ScoreNoteRef(it, passage.steps[it].pitches.first()) }
