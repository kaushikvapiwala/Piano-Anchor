package pianoanchor.feature.practice

import pianoanchor.core.model.BarRange
import pianoanchor.core.model.RunMode
import pianoanchor.engine.Tunables
import pianoanchor.engine.content.Passages
import pianoanchor.engine.matcher.ClimbStep
import pianoanchor.engine.matcher.TempoRung
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GoalStripTest {
    private val base = PracticeState.start(Passages.CDE).copy(stripEligible = true)
    private val bars = BarRange(1, 2)

    private fun strip(state: PracticeState) = checkNotNull(goalStrip(state))

    @Test
    fun `the goal on Wait is every note right, in compact form`() {
        val view = strip(base)

        assertEquals(GoalMessage.Goal(TempoRung.WAIT), view.message)
        assertTrue(view.compact)
    }

    @Test
    fun `clean Wait run shows Up from Wait in full`() {
        val state =
            base.copy(
                rung = TempoRung.P60,
                climbedFrom = setOf(TempoRung.WAIT),
                climb = ClimbBanner(ClimbStep.Up(TempoRung.P60), 60),
            )

        val view = strip(state)

        assertEquals(GoalMessage.Up(TempoRung.WAIT, TempoRung.P60), view.message)
        assertEquals(false, view.compact)
    }

    @Test
    fun `compact goal after the first onset`() {
        val view = strip(base.copy(rung = TempoRung.P60, climb = null))

        assertEquals(GoalMessage.Goal(TempoRung.P60), view.message)
        assertTrue(view.compact)
    }

    @Test
    fun `Again shows 1 of 3`() {
        val state = base.copy(climb = ClimbBanner(ClimbStep.Again(TempoRung.WAIT, 1), null))

        assertEquals(GoalMessage.CleanAgain(TempoRung.WAIT, 1, Tunables.LADDER_CLEAN_RUNS), strip(state).message)
    }

    @Test
    fun `FixSpot at Wait counts loop passes 0 of 2 then 1 of 2`() {
        val loop = SpotLoopState(bars, TempoRung.P60)
        val banner = ClimbBanner(ClimbStep.FixSpot(bars, TempoRung.WAIT), null)
        val first = base.copy(spotLoop = loop, climb = banner)
        val second = base.copy(spotLoop = loop.copy(cleanLoops = 1), climb = null)

        val needed = Tunables.SPOT_LOOP_CLEAN_TARGET
        assertEquals(
            GoalMessage.Fix(bars, TempoRung.WAIT, 0, needed, TempoRung.P60, auto = false),
            strip(first).message,
        )
        assertEquals(
            GoalMessage.Fix(bars, TempoRung.WAIT, 1, needed, TempoRung.P60, auto = false),
            strip(second).message,
        )
        assertEquals(false, strip(first).compact)
        assertTrue(strip(second).compact)
    }

    @Test
    fun `an auto loop says the whole piece follows`() {
        val state = base.copy(spotLoop = SpotLoopState(bars, TempoRung.P60, auto = true))

        assertEquals(true, (strip(state).message as GoalMessage.Fix).auto)
    }

    @Test
    fun `whole again after a clean loop`() {
        val state =
            base.copy(
                rung = TempoRung.P60,
                spotLoop = SpotLoopState(bars, TempoRung.P60, cleanLoops = 2),
                climb = ClimbBanner(ClimbStep.FixSpot(bars, TempoRung.WAIT), 60, wholeAgain = bars),
            )

        assertEquals(GoalMessage.WholeAgain(bars, TempoRung.P60), strip(state).message)
    }

    @Test
    fun `an ended climb step leaves the goal`() {
        val state = base.copy(climb = ClimbBanner(ClimbStep.LadderDone, null))

        assertEquals(GoalMessage.Goal(TempoRung.WAIT), strip(state).message)
        assertTrue(strip(state).compact)
    }

    @Test
    fun `a slip banner without a loop leaves the goal`() {
        val state = base.copy(climb = ClimbBanner(ClimbStep.FixSpot(bars, TempoRung.WAIT), null))

        assertEquals(GoalMessage.Goal(TempoRung.WAIT), strip(state).message)
    }

    @Test
    fun `hidden in a check and in sight-reading`() {
        assertNull(goalStrip(base.copy(check = true)))
        assertNull(goalStrip(base.copy(sightReading = true)))
    }

    @Test
    fun `hidden when the screen does not climb, in a tap or unaided run and in Perform or Memory`() {
        assertNull(goalStrip(base.copy(stripEligible = false)))
        assertNull(goalStrip(base.copy(unaided = true)))
        assertNull(goalStrip(base.copy(tap = TapPhase.Cue(hold = false))))
        assertNull(goalStrip(base.copy(mode = RunMode.PERFORM)))
        assertNull(goalStrip(base.copy(mode = RunMode.MEMORY)))
    }

    @Test
    fun `path states for 70 percent current`() {
        val state = base.copy(rung = TempoRung.P70, climbedFrom = setOf(TempoRung.WAIT, TempoRung.P60))

        val states = strip(state).path.associate { it.rung to it.state }

        assertEquals(PathState.DONE, states[TempoRung.WAIT])
        assertEquals(PathState.DONE, states[TempoRung.P60])
        assertEquals(PathState.CURRENT, states[TempoRung.P70])
        assertEquals(PathState.AHEAD, states[TempoRung.P85])
        assertEquals(PathState.AHEAD, states[TempoRung.P100])
    }
}
