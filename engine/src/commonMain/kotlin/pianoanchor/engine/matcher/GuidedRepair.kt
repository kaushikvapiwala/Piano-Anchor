package pianoanchor.engine.matcher

import pianoanchor.core.model.Band
import pianoanchor.core.model.BarRange
import pianoanchor.engine.Tunables

/** What a Today guided Practice step prepares next (`docs/algorithms/guidance.md`, "Guided repair"). */
public sealed interface GuidedNext {
    /** A clean timed take: the step ends on Results/Continue. */
    public data object Done : GuidedNext

    /** Slips but no weak spot: the same [rung] is prepared again. */
    public data class Again(
        val rung: TempoRung,
    ) : GuidedNext

    /** Loop [bars] at [loopRung]; the full phrase returns at the original rung afterwards. */
    public data class Loop(
        val bars: BarRange,
        val loopRung: TempoRung,
    ) : GuidedNext

    /** The loop is clean enough: the full phrase is prepared at [rung]. */
    public data class Whole(
        val rung: TempoRung,
    ) : GuidedNext

    /** The loop failed GUIDED_REPAIR_TRIES times: offer [slower] (null at WAIT) and Finish for now. */
    public data class Stuck(
        val slower: TempoRung?,
    ) : GuidedNext
}

/** The rules that choose the next take of a Today guided Practice step. Pure. */
public object GuidedRepair {
    /** After a full timed take at [rung] graded [band]; [spot] is its weak bars (`WeakSpot.of`, null when none). */
    public fun afterTake(
        rung: TempoRung,
        band: Band,
        spot: BarRange?,
    ): GuidedNext =
        when {
            band == Band.CLEAN -> GuidedNext.Done
            spot != null -> GuidedNext.Loop(spot, rung.below())
            else -> GuidedNext.Again(rung)
        }

    /**
     * After a loop take on [bars] at [loopRung] (returning to [rung]) graded [band]; [cleanInARow] clean loop takes in
     * a row and [failedInARow] loop takes in a row without a clean one, this take counted.
     */
    public fun afterLoop(
        rung: TempoRung,
        bars: BarRange,
        loopRung: TempoRung,
        band: Band,
        cleanInARow: Int,
        failedInARow: Int,
    ): GuidedNext =
        when {
            band == Band.CLEAN && cleanInARow >= Tunables.SPOT_LOOP_CLEAN_TARGET -> {
                GuidedNext.Whole(rung)
            }

            band != Band.CLEAN && failedInARow >= Tunables.GUIDED_REPAIR_TRIES -> {
                GuidedNext.Stuck(loopRung.below().takeIf { it != loopRung })
            }

            else -> {
                GuidedNext.Loop(bars, loopRung)
            }
        }
}
