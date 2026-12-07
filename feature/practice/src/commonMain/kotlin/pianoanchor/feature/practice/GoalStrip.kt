package pianoanchor.feature.practice

import pianoanchor.core.model.BarRange
import pianoanchor.core.model.RunMode
import pianoanchor.engine.Tunables
import pianoanchor.engine.matcher.ClimbStep
import pianoanchor.engine.matcher.TempoRung

/** Where a rung stands on the path: left behind upward, the one being played, or still ahead. */
internal enum class PathState { DONE, CURRENT, AHEAD }

/** One chip of the strip's path. */
internal data class PathChip(
    val rung: TempoRung,
    val state: PathState,
)

/** The one sentence of the strip, as resource keys' arguments (the composable picks the strings). */
internal sealed interface GoalMessage {
    /** "Goal: every note right" on Wait, "Goal: clean at 70 % with the clicks" on a timed rung. */
    data class Goal(
        val rung: TempoRung,
    ) : GoalMessage

    /** [clean] of [needed] clean passes at [rung]; once more. */
    data class CleanAgain(
        val rung: TempoRung,
        val clean: Int,
        val needed: Int,
    ) : GoalMessage

    /** The climb went up from [from] to [to]. */
    data class Up(
        val from: TempoRung,
        val to: TempoRung,
    ) : GoalMessage

    /**
     * Slips in [bars]: loop them at [loopRung], [clean] of [needed] clean passes, then the whole at [fullRung] (only
     * when the loop is [auto]; a loop the learner opened with its bars ends on the "bars are clean" card instead).
     */
    data class Fix(
        val bars: BarRange,
        val loopRung: TempoRung,
        val clean: Int,
        val needed: Int,
        val fullRung: TempoRung,
        val auto: Boolean = true,
    ) : GoalMessage

    /** [bars] are clean: the whole piece plays again at [rung]. */
    data class WholeAgain(
        val bars: BarRange,
        val rung: TempoRung,
    ) : GoalMessage
}

/** What the strip shows: the [path], one [message] and whether it is [compact] (the goal) or in full (a change). */
internal data class GoalStripView(
    val path: List<PathChip>,
    val message: GoalMessage,
    val compact: Boolean,
)

/**
 * The strip for [state], or null where it hides: checks, sight-reading, tap-only runs, an unaided run (it never climbs)
 * and Perform or Memory takes.
 */
internal fun goalStrip(state: PracticeState): GoalStripView? {
    val shown = state.stripEligible && !state.check && !state.sightReading && !state.unaided && state.tap == null
    if (!shown || state.mode != RunMode.PRACTICE) return null
    val path =
        TempoRung.entries.map { rung ->
            val chipState =
                when {
                    rung == state.rung -> PathState.CURRENT
                    rung in state.climbedFrom -> PathState.DONE
                    else -> PathState.AHEAD
                }
            PathChip(rung, chipState)
        }
    val climb = state.climb
    val loop = state.spotLoop
    val change = climb?.let { changeMessage(it, state.rung, loop) }
    val message = change ?: loop?.let { goalOfLoop(it, state.rung) } ?: GoalMessage.Goal(state.rung)
    return GoalStripView(path, message, compact = change == null)
}

private fun changeMessage(
    climb: ClimbBanner,
    rung: TempoRung,
    loop: SpotLoopState?,
): GoalMessage? {
    val step = climb.step
    val whole = climb.wholeAgain
    return when {
        whole != null -> GoalMessage.WholeAgain(whole, rung)
        step is ClimbStep.Again -> GoalMessage.CleanAgain(rung, step.cleanInARow, Tunables.LADDER_CLEAN_RUNS)
        step is ClimbStep.Up -> GoalMessage.Up(step.to.below(), step.to)
        step is ClimbStep.FixSpot -> loop?.let { goalOfLoop(it, step.loopRung) }
        else -> null
    }
}

private fun goalOfLoop(
    loop: SpotLoopState,
    loopRung: TempoRung,
): GoalMessage =
    GoalMessage.Fix(loop.bars, loopRung, loop.cleanLoops, Tunables.SPOT_LOOP_CLEAN_TARGET, loop.fullRung, loop.auto)
