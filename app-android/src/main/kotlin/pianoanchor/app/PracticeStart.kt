package pianoanchor.app

import pianoanchor.core.model.BarRange
import pianoanchor.core.model.RhythmPrep
import pianoanchor.core.model.RunMode
import pianoanchor.engine.matcher.TempoRung

/**
 * What a Practice opens with (one Koin parameter): its [rung], [mode] and the [spot] bars to loop (null: all);
 * [placement] marks a piece of the onboarding's placement test; [unaided] a lesson's Use step (no hints); [backing]
 * the session's play-along step (chords and click); [climbs] false for a step of the one-tap session, which ends on
 * Results (`docs/algorithms/guidance.md`, "Ladder climb"); [guidedStep] enables the clean Wait-to-tempo handoff;
 * [check] is the later-day rest check (an unaided perform run); [rhythmPrep] opens Tap or Tap-and-hold first.
 */
data class PracticeStart(
    val rung: TempoRung,
    val mode: RunMode,
    val spot: BarRange? = null,
    val placement: Boolean = false,
    val unaided: Boolean = false,
    val backing: Boolean = false,
    val climbs: Boolean = true,
    val guidedStep: Boolean = false,
    val check: Boolean = false,
    val rhythmPrep: RhythmPrep = RhythmPrep.NONE,
    val tapFirst: Boolean = false,
    val lessonTry: Boolean = false,
)

/** What Results open with (one Koin parameter): the saved run [attemptId], its [rung], and [ladderDone]. */
data class ResultsStart(
    val attemptId: String,
    val rung: TempoRung,
    val ladderDone: Boolean,
)
