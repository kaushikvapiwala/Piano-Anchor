package pianoanchor.engine.progress

import pianoanchor.core.model.Attempt
import pianoanchor.core.model.ErrorKind
import pianoanchor.core.model.Passage
import pianoanchor.core.model.Strictness
import pianoanchor.engine.guidance.WeakSpot
import pianoanchor.engine.profile

private const val PERCENT = 100
private val PITCH_ERRORS = setOf(ErrorKind.WRONG_NOTE, ErrorKind.MISSED_NOTE, ErrorKind.INCOMPLETE_CHORD)

/** The piece score of the Progress highlights (`docs/algorithms/week-highlights.md`). Pure. */
public object PieceScore {
    /**
     * Percent (0..100, rounded half up) of [passage]'s score notes with no pitch finding (wrong, missed, incomplete
     * chord) in [attempt], latency-corrected under standard strictness; timing, length and extra-note findings don't
     * count. Null when the attempt has no analysis (an older wait-mode run with no played notes).
     */
    public fun percent(
        passage: Passage,
        attempt: Attempt,
    ): Int? {
        val analysis = WeakSpot.analyse(passage, attempt, Strictness.STANDARD.profile()) ?: return null
        val total = analysis.matches.size
        val wrong =
            analysis.findings
                .filter { it.kind in PITCH_ERRORS }
                .mapTo(HashSet()) { it.at }
                .size
        return ((total - wrong) * PERCENT * 2 + total) / (total * 2)
    }
}
