package pianoanchor.feature.practice

import pianoanchor.core.model.MidiNote
import pianoanchor.core.model.ScoreNoteRef
import pianoanchor.engine.content.Passages
import kotlin.test.Test
import kotlin.test.assertEquals

class RevealedStepsTest {
    private val start = PracticeState.start(Passages.CDE)

    @Test
    fun everyStepIsDrawnOutsideMemoryMode() {
        val revealed = revealedSteps(memory = false, start.steps, emptyMap())

        assertEquals(listOf(true, true, true), start.steps.indices.map(revealed))
    }

    @Test
    fun aMemoryRunDrawsOnlyDoneStepsAndStepsWithALiveMark() {
        val steps =
            start.steps.mapIndexed { i, step ->
                step.copy(status = if (i == 0) StepStatus.DONE else StepStatus.WAITING)
            }
        val marks = mapOf(ScoreNoteRef(2, MidiNote(64)) to LiveMark.Correct)
        val revealed = revealedSteps(memory = true, steps, marks)

        assertEquals(listOf(true, false, true), steps.indices.map(revealed))
    }
}
