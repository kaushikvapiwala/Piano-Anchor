package pianoanchor.engine.matcher

import pianoanchor.core.model.Band
import pianoanchor.core.model.BarRange
import pianoanchor.engine.Tunables
import kotlin.test.Test
import kotlin.test.assertEquals

class GuidedRepairTest {
    private val bars = BarRange(5, 6)

    @Test
    fun `a clean take ends the step`() =
        assertEquals(GuidedNext.Done, GuidedRepair.afterTake(TempoRung.P70, Band.CLEAN, bars))

    @Test
    fun `slips with a weak spot loop it one rung slower`() =
        assertEquals(GuidedNext.Loop(bars, TempoRung.P60), GuidedRepair.afterTake(TempoRung.P70, Band.GOOD, bars))

    @Test
    fun `slips with no weak spot prepare the same rung`() =
        assertEquals(GuidedNext.Again(TempoRung.P70), GuidedRepair.afterTake(TempoRung.P70, Band.KEEP_PRACTISING, null))

    @Test
    fun `a clean loop short of the target loops again`() =
        assertEquals(
            GuidedNext.Loop(bars, TempoRung.P60),
            GuidedRepair.afterLoop(TempoRung.P70, bars, TempoRung.P60, Band.CLEAN, 1, 0),
        )

    @Test
    fun `the loop's clean target brings the whole phrase back at the original rung`() =
        assertEquals(
            GuidedNext.Whole(TempoRung.P70),
            GuidedRepair.afterLoop(TempoRung.P70, bars, TempoRung.P60, Band.CLEAN, Tunables.SPOT_LOOP_CLEAN_TARGET, 0),
        )

    @Test
    fun `a failed loop under the limit loops again`() =
        assertEquals(
            GuidedNext.Loop(bars, TempoRung.P60),
            GuidedRepair.afterLoop(TempoRung.P70, bars, TempoRung.P60, Band.GOOD, 0, Tunables.GUIDED_REPAIR_TRIES - 1),
        )

    @Test
    fun `failing the loop too often offers a slower loop`() =
        assertEquals(
            GuidedNext.Stuck(TempoRung.WAIT),
            GuidedRepair.afterLoop(TempoRung.P70, bars, TempoRung.P60, Band.GOOD, 0, Tunables.GUIDED_REPAIR_TRIES),
        )

    @Test
    fun `stuck at Wait offers no slower loop`() =
        assertEquals(
            GuidedNext.Stuck(null),
            GuidedRepair.afterLoop(
                TempoRung.P60,
                bars,
                TempoRung.WAIT,
                Band.KEEP_PRACTISING,
                0,
                Tunables.GUIDED_REPAIR_TRIES,
            ),
        )
}
