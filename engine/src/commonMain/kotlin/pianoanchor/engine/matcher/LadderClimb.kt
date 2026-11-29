package pianoanchor.engine.matcher

import pianoanchor.core.model.Band
import pianoanchor.core.model.BarRange
import pianoanchor.core.model.RunMode
import pianoanchor.engine.Tunables

/** What follows a finished full practice run at a rung (`docs/algorithms/guidance.md`, "Ladder climb"). */
public sealed interface ClimbStep {
    /** The run was clean but not clean enough times: the same [rung] arms again, [cleanInARow] clean runs so far. */
    public data class Again(
        val rung: TempoRung,
        val cleanInARow: Int,
    ) : ClimbStep

    /** The rung is clean enough times: the faster rung [to] arms. */
    public data class Up(
        val to: TempoRung,
    ) : ClimbStep

    /** The top rung is clean enough times: Results open with "Ladder done". */
    public data object LadderDone : ClimbStep

    /** A practice run with slips: loop the worst [bars] on [loopRung], one rung slower. */
    public data class FixSpot(
        val bars: BarRange,
        val loopRung: TempoRung,
    ) : ClimbStep

    /** Anything else: Results open. */
    public data object ShowResults : ClimbStep
}

/** The rules that climb the tempo ladder on the practice screen. Pure. */
public object LadderClimb {
    /**
     * What follows a finished full run at [rung] in [mode] graded [band], with [cleanInARow] clean runs in a row on
     * this rung (this one counted). [spot] is `WeakSpot.find` for the run (null for a perform, clean or sight-reading
     * run, or when no bars stand out).
     */
    public fun after(
        rung: TempoRung,
        mode: RunMode,
        band: Band,
        cleanInARow: Int,
        spot: BarRange?,
    ): ClimbStep =
        when {
            band == Band.CLEAN && cleanInARow < Tunables.LADDER_CLEAN_RUNS -> ClimbStep.Again(rung, cleanInARow)
            band == Band.CLEAN -> rung.above()?.let { ClimbStep.Up(it) } ?: ClimbStep.LadderDone
            mode == RunMode.PRACTICE && spot != null -> ClimbStep.FixSpot(spot, rung.below())
            else -> ClimbStep.ShowResults
        }
}
