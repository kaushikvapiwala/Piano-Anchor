package pianoanchor.engine.matcher

import pianoanchor.core.model.Band
import pianoanchor.core.model.BarRange
import pianoanchor.core.model.RunMode
import kotlin.test.Test
import kotlin.test.assertEquals

class LadderClimbTest {
    private val spot = BarRange(5, 6)

    @Test
    fun `a clean run short of the target arms the same rung again`() {
        val step = LadderClimb.after(TempoRung.P60, RunMode.PRACTICE, Band.CLEAN, 1, null)
        assertEquals(ClimbStep.Again(TempoRung.P60, 1), step)
    }

    @Test
    fun `the third clean run climbs to the next rung`() {
        val step = LadderClimb.after(TempoRung.P60, RunMode.PRACTICE, Band.CLEAN, 3, null)
        assertEquals(ClimbStep.Up(TempoRung.P70), step)
    }

    @Test
    fun `wait climbs to the slowest timed rung`() {
        val step = LadderClimb.after(TempoRung.WAIT, RunMode.PRACTICE, Band.CLEAN, 3, null)
        assertEquals(ClimbStep.Up(TempoRung.P60), step)
    }

    @Test
    fun `the top rung clean enough times is done`() {
        val step = LadderClimb.after(TempoRung.P100, RunMode.PERFORM, Band.CLEAN, 3, null)
        assertEquals(ClimbStep.LadderDone, step)
    }

    @Test
    fun `a practice run with slips loops the spot one rung slower`() {
        val step = LadderClimb.after(TempoRung.P70, RunMode.PRACTICE, Band.GOOD, 0, spot)
        assertEquals(ClimbStep.FixSpot(spot, TempoRung.P60), step)
    }

    @Test
    fun `a spot loop at wait stays at wait`() {
        val step = LadderClimb.after(TempoRung.WAIT, RunMode.PRACTICE, Band.KEEP_PRACTISING, 0, spot)
        assertEquals(ClimbStep.FixSpot(spot, TempoRung.WAIT), step)
    }

    @Test
    fun `a perform run with slips shows results`() {
        assertEquals(ClimbStep.ShowResults, LadderClimb.after(TempoRung.P70, RunMode.PERFORM, Band.GOOD, 0, null))
        assertEquals(ClimbStep.ShowResults, LadderClimb.after(TempoRung.P70, RunMode.PERFORM, Band.GOOD, 0, spot))
    }

    @Test
    fun `a practice run with slips but no bars to loop shows results`() {
        val step = LadderClimb.after(TempoRung.P70, RunMode.PRACTICE, Band.GOOD, 0, null)
        assertEquals(ClimbStep.ShowResults, step)
    }
}
