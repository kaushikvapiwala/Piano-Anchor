package pianoanchor.feature.today

import pianoanchor.core.model.BarRange
import pianoanchor.core.model.Skill
import pianoanchor.engine.session.SessionStep

/**
 * What the session flow shows: the [steps] of the run, the index [current] of the one running (or just finished,
 * while [between] shows; -1 before step 0 when a song opens with an alternative), the card [between] steps, and the
 * [recap] once the last step is done. [lastResult] is what the step just finished achieved (null: nothing to say).
 * [pedalHint] is true while a pedal tap would go to the next step.
 */
public data class SessionFlowState(
    val steps: List<SessionStep>,
    val current: Int,
    val between: Between? = null,
    val recap: SessionRecap? = null,
    val lastResult: StepResult? = null,
    val pedalHint: Boolean = false,
)

/** What a finished step achieved, read from the stores when it ends. */
public sealed interface StepResult {
    /** Reviews recorded today for the step's skills; [recalled] rated GOOD or EASY. */
    public data class WarmUp(
        val reviews: Int,
        val recalled: Int,
    ) : StepResult

    /** The lesson's skill [skillTitle] and whether it is [passed]. */
    public data class Learn(
        val skillTitle: String,
        val passed: Boolean,
    ) : StepResult

    /** The piece played along. */
    public data class PlayAlong(
        val pieceTitle: String,
    ) : StepResult

    /** Ear skills with a review recorded today. */
    public data class Ear(
        val skills: Int,
    ) : StepResult
}

/** The strip between two steps: the [next] step, the [secondsLeft] of its countdown and whether it is [paused]. */
public data class Between(
    val next: SessionStep,
    val secondsLeft: Int,
    val paused: Boolean,
)

/**
 * The weakest spot of today's practice: the [bars] of the passage titled [passageTitle]. The screen builds the
 * sentence from its strings.
 */
public data class RecapTip(
    val passageTitle: String,
    val bars: BarRange,
)

/**
 * The recap after the last step: [minutes] played, [stepsDone], the skills [learned] today (at most three) and a [tip],
 * or null when nothing stood out. [results] are the finished steps' result lines, in step order.
 */
public data class SessionRecap(
    val minutes: Int,
    val stepsDone: Int,
    val learned: List<Skill>,
    val tip: RecapTip?,
    val results: List<StepResult> = emptyList(),
)
