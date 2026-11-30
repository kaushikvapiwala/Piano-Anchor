package pianoanchor.feature.practice

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import pianoanchor.core.model.ScoreNoteRef
import pianoanchor.engine.Tunables

/** Reveals each matching key in Wait and offers Practice if the learner pauses after the first key. */
internal class PracticeMemory(
    private val scope: CoroutineScope,
    private val state: MutableStateFlow<PracticeState>,
) {
    private var timer: Job? = null

    /** Remember help for the grade even if the learner continued afterwards. */
    var wasStuck: Boolean = false
        private set

    fun waitKey(
        note: ScoreNoteRef,
        correct: Boolean,
        first: Boolean,
        complete: Boolean,
    ) {
        if (!state.value.memory) return
        if (correct) {
            state.update { it.copy(liveMarks = it.liveMarks + (note to LiveMark.Correct), memoryStuck = false) }
        }
        if (complete || correct || first) timer?.cancel()
        if (!complete && (correct || first)) {
            timer =
                scope.launch {
                    delay(Tunables.MEMORY_STUCK_MS)
                    wasStuck = true
                    state.update { it.copy(memoryStuck = true) }
                }
        }
    }

    /** Stop when the MIDI link closes, the take ends or the screen leaves. */
    fun stopWaiting() {
        timer?.cancel()
        state.update { if (it.memoryStuck) it.copy(memoryStuck = false) else it }
    }

    fun reset() {
        stopWaiting()
        wasStuck = false
    }
}
