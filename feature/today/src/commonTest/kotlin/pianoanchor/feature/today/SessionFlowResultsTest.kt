package pianoanchor.feature.today

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import pianoanchor.engine.Tunables
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull

private const val MILLIS = 1_000L

@OptIn(ExperimentalCoroutinesApi::class)
class SessionFlowResultsTest : SessionFlowFixture() {
    private fun TestScope.leaves(vm: SessionFlowViewModel): MutableList<Unit> {
        val seen = mutableListOf<Unit>()
        val source: Flow<Unit> = vm.leaveResults
        backgroundScope.launch(dispatcher) { source.collect { seen += it } }
        runCurrent()
        return seen
    }

    @Test
    fun `results shown starts the countdown and its end leaves Results`() =
        runTest(dispatcher) {
            val vm = flow()
            val targets = opened(vm)
            val leaves = leaves(vm)
            started(vm)

            vm.resultsShown()
            runCurrent()

            assertEquals(Tunables.SESSION_NEXT_COUNTDOWN_S, assertNotNull(vm.state.value.between).secondsLeft)
            advanceTimeBy(Tunables.SESSION_NEXT_COUNTDOWN_S * MILLIS + 1)
            runCurrent()
            assertEquals(1, leaves.size)
            assertEquals(1, targets.size)

            vm.stepFinished()
            runCurrent()
            assertEquals(2, targets.size)
            assertIs<TodayTarget.Practice>(targets.last())
            assertNull(vm.state.value.between)
            vm.exit()
            runCurrent()
        }

    @Test
    fun `continue now on Results leaves at once`() =
        runTest(dispatcher) {
            val vm = flow()
            val leaves = leaves(vm)
            started(vm)
            vm.resultsShown()
            runCurrent()

            vm.goNow()
            runCurrent()

            assertEquals(1, leaves.size)
            vm.exit()
            runCurrent()
        }

    @Test
    fun `pausing after a retry stops the countdown and Results returning restarts it`() =
        runTest(dispatcher) {
            val vm = flow()
            val leaves = leaves(vm)
            started(vm)
            vm.resultsShown()
            runCurrent()
            advanceTimeBy(3 * MILLIS)

            vm.pauseCountdown()
            advanceTimeBy(Tunables.SESSION_NEXT_COUNTDOWN_S * MILLIS)
            runCurrent()
            assertEquals(0, leaves.size)

            vm.resultsShown()
            runCurrent()
            val between = assertNotNull(vm.state.value.between)
            assertEquals(Tunables.SESSION_NEXT_COUNTDOWN_S, between.secondsLeft)
            assertEquals(false, between.paused)
            vm.exit()
            runCurrent()
        }

    @Test
    fun `the strip shows as soon as Results does, so a retry right away pauses it`() =
        runTest(dispatcher) {
            val vm = flow()
            started(vm)

            vm.resultsShown()
            vm.pauseCountdown()

            assertEquals(true, assertNotNull(vm.state.value.between).paused)
            vm.exit()
            runCurrent()
        }

    @Test
    fun `a leave sent while no Results listens is not kept for a later one`() =
        runTest(dispatcher) {
            val vm = flow()
            started(vm)
            vm.resultsShown()
            runCurrent()
            vm.goNow()
            runCurrent()

            val leaves = leaves(vm)

            assertEquals(0, leaves.size)
            vm.exit()
            runCurrent()
        }

    @Test
    fun `skip on Results skips the step after next`() =
        runTest(dispatcher) {
            val vm = flow()
            started(vm)
            vm.resultsShown()
            runCurrent()

            vm.skipStep()
            runCurrent()

            assertEquals(2, vm.state.value.steps.size)
            vm.exit()
            runCurrent()
        }

    @Test
    fun `results shown after the last step does nothing and the recap follows`() =
        runTest(dispatcher) {
            val vm = flow()
            started(vm, skipped = setOf(1, 2))
            vm.resultsShown()
            runCurrent()
            assertNull(vm.state.value.between)

            vm.stepFinished()
            runCurrent()
            assertNotNull(vm.state.value.recap)
            vm.exit()
            runCurrent()
        }

    @Test
    fun `results shown with no step running does nothing`() =
        runTest(dispatcher) {
            val vm = flow()
            vm.resultsShown()
            runCurrent()
            assertNull(vm.state.value.between)
        }
}
