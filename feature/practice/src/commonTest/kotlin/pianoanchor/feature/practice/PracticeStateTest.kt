package pianoanchor.feature.practice

import pianoanchor.engine.content.Passages
import kotlin.test.Test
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
}
