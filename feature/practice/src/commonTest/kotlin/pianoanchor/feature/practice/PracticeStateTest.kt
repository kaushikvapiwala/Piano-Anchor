package pianoanchor.feature.practice

import pianoanchor.core.model.HintLevel
import pianoanchor.core.model.RunMode
import pianoanchor.core.model.Step
import pianoanchor.engine.content.Passages
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PracticeStateTest {
    @Test
    fun `step views must match the passage's steps`() {
        val start = PracticeState.start(Passages.CDE)

        assertFailsWith<IllegalArgumentException> { start.copy(steps = start.steps.drop(1)) }
    }

    private val running get() =
        PracticeState.start(Passages.CDE).copy(listening = false)

    private val unfingered get() =
        Passages.CDE.let { p ->
            val steps = p.steps.map { Step(it.onsetTicks, it.notes.map { n -> n.copy(finger = null) }.toSet()) }
            PracticeState.start(p.copy(steps = steps)).copy(listening = false)
        }

    @Test
    fun `the bulb shows in a Wait run while the band or the name is missing`() {
        val state = running.copy(hintVisible = false)
        assertTrue(state.showsHintButton)
        assertTrue(state.copy(hintVisible = true).showsHintButton) // the name is still missing
    }

    @Test
    fun `the bulb is hidden once the band and the name show`() {
        val state = running.copy(hintVisible = true, hintNameShown = true)
        assertFalse(state.showsHintButton)
    }

    @Test
    fun `the bulb is hidden in the lead-in`() {
        assertFalse(running.copy(listening = true).showsHintButton)
    }

    @Test
    fun `the bulb is hidden in a Unit 0 Wait run once the next key glows`() {
        assertFalse(running.copy(staffHidden = true).showsHintButton)
    }

    @Test
    fun `the bulb is hidden in a Perform take and in an unaided one`() {
        assertFalse(running.copy(mode = pianoanchor.core.model.RunMode.PERFORM).showsHintButton)
        assertFalse(running.copy(unaided = true).showsHintButton)
    }

    @Test
    fun `the bulb is shown when the hint level faded to Off`() {
        assertTrue(running.copy(hintLevel = pianoanchor.core.model.HintLevel.OFF, hintVisible = false).showsHintButton)
    }

    private val fingered get() =
        Passages.CDE.let { p ->
            val steps = p.steps.map { Step(it.onsetTicks, it.notes.map { n -> n.copy(finger = 3) }.toSet()) }
            PracticeState.start(p.copy(steps = steps)).copy(listening = false)
        }

    private val firstKey get() = fingered.waitingNotes.single()

    @Test
    fun `the waiting step's fingers show while the hint shows`() {
        assertEquals(mapOf(firstKey to 3), fingered.copy(hintVisible = true).visibleFingers)
    }

    @Test
    fun `no finger shows while the hint is faded`() {
        assertEquals(emptyMap(), fingered.copy(hintLevel = HintLevel.DELAYED, hintVisible = false).visibleFingers)
    }

    @Test
    fun `no finger shows in a Perform or Memory take or an unaided run`() {
        assertEquals(emptyMap(), fingered.copy(mode = RunMode.PERFORM, hintVisible = true).visibleFingers)
        assertEquals(emptyMap(), fingered.copy(mode = RunMode.MEMORY, hintVisible = true).visibleFingers)
        assertEquals(emptyMap(), fingered.copy(unaided = true, hintVisible = true).visibleFingers)
    }

    @Test
    fun `an unfingered note shows nothing`() {
        assertEquals(emptyMap(), unfingered.copy(hintVisible = true).visibleFingers)
    }

    @Test
    fun `Full shows the fingers of every step still to play`() {
        assertEquals(mapOf(0 to listOf(3), 1 to listOf(3), 2 to listOf(3)), fingered.laneFingers)
        val firstDone = fingered.steps.mapIndexed { i, v -> if (i == 0) v.copy(status = StepStatus.DONE) else v }
        val played = fingered.copy(steps = firstDone)
        assertEquals(setOf(1, 2), played.copy(currentStep = 1).laneFingers.keys)
    }

    @Test
    fun `Delayed and Off show only the waiting step's finger once the hint shows`() {
        assertEquals(emptyMap(), fingered.copy(hintLevel = HintLevel.DELAYED, hintVisible = false).laneFingers)
        assertEquals(
            mapOf(0 to listOf(3)),
            fingered.copy(hintLevel = HintLevel.DELAYED, hintVisible = true).laneFingers,
        )
        assertEquals(mapOf(0 to listOf(3)), fingered.copy(hintLevel = HintLevel.OFF, hintVisible = true).laneFingers)
    }

    @Test
    fun `no lane finger shows in a Perform take, an unaided run or for an unfingered note`() {
        assertEquals(emptyMap(), fingered.copy(mode = RunMode.PERFORM).laneFingers)
        assertEquals(emptyMap(), fingered.copy(unaided = true).laneFingers)
        assertEquals(emptyMap(), unfingered.laneFingers)
    }
}
