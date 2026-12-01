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
 * note not in its chord is a WRONG_NOTE and each chord span with no fitting onset one INCOMPLETE_CHORD
 * (`docs/algorithms/chord-fit.md`). Left-hand notes are placed on the score from the run's timebase: [tempo]'s start,
 * else the first matched melody note. An untimed take, or one with nothing to anchor on, adds nothing.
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
    val start = (tempo as? TempoReference.Target)?.startNanos
    val anchor =
        if (start != null) {
            0 to start
        } else {
            melody.matches.firstNotNullOfOrNull { match ->
                match.played?.let { passage.steps[match.at.stepIndex].onsetTicks to it.downNanos }
            }
        }
    if (nanosPerTick == null || anchor == null) return melody
    val (anchorTicks, anchorNanos) = anchor
    val placed = left.map { it to anchorTicks + ((it.downNanos - anchorNanos) / nanosPerTick).roundToInt() }
    val misfits =
        placed
            .filterNot { (note, tick) -> ChordFit.fits(passage, note.pitch.number, tick) }
            .map { (note, tick) -> Finding(ErrorKind.WRONG_NOTE, melodyRef(passage, tick), note) }
    val empty =
        ChordFit
            .emptySpans(passage, placed.map { (note, tick) -> note.pitch.number to tick })
            .map { span ->
                Finding(ErrorKind.INCOMPLETE_CHORD, melodyRef(passage, passage.chords[span].onsetTicks), null)
            }
    val order =
        compareBy<Finding>({ it.at.stepIndex }, { it.at.pitch.number }, { it.played?.downNanos ?: Long.MIN_VALUE })
            .thenBy { it.kind }
    return melody.copy(findings = (melody.findings + misfits + empty).sortedWith(order))
}

/** The melody note a chord finding at [tick] hangs on: the first note of the step sounding then. */
private fun melodyRef(
    passage: Passage,
    tick: Int,
): ScoreNoteRef {
    val step = passage.steps.indexOfLast { it.onsetTicks <= tick }.coerceAtLeast(0)
    return ScoreNoteRef(step, passage.steps[step].pitches.first())
}
