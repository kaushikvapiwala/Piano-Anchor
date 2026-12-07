package pianoanchor.feature.practice

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import pianoanchor.core.model.HintLevel
import pianoanchor.engine.Tunables
import pianoanchor.engine.guidance.HintFading

/**
 * The key hints of the practice screen's runs: the level a run starts at, the Delayed-hint timer and whether any hint
 * showed. [noHints] runs (placement, sight-reading, unaided) show none.
 */
internal class PracticeHints(
    private val scope: CoroutineScope,
    private val state: MutableStateFlow<PracticeState>,
    private val history: HintHistory,
    private val noHints: () -> Boolean,
) {
    /** The key-hint level the passage starts at, saved with the attempt. */
    var level: HintLevel = HintLevel.FULL
        private set

    /** Whether any hint showed in the run in progress: FULL, a fired Delayed hint, the Hint button, the Unit 0 glow. */
    var shown: Boolean = true
        private set

    private var delayMillis = Tunables.HINT_DELAY_DEFAULT_MS

    /** The level the run in progress actually shows hints at: [level], or OFF in a perform take. */
    private var runLevel = HintLevel.FULL
    private var timer: Job? = null

    /** Shows the key band on the waiting step, for that step only (the Hint button). */
    fun show() {
        // A check shows no band by itself, but the Hint button stays: its take is then aided. Not during the lead-in,
        // where the band would be gone again at bar 1.
        val current = state.value
        if (current.check) {
            if (current.phase != RunPhase.PLAYING) return
        } else if (!current.showsVerdicts || noHints()) {
            return
        }
        shown = true
        state.update { it.copy(hintVisible = true) }
    }

    /** The Hint button: the key band and the next note's name, for the waiting step only. */
    fun showWithName() {
        show()
        state.update { if (it.hintVisible) it.copy(hintNameShown = true) else it }
    }

    /**
     * Works out the run's hint level and delay from the passage's stored attempts ([HintHistory]: a store that can't
     * be read gives the defaults for this start only).
     */
    suspend fun load() {
        if (noHints()) {
            level = HintLevel.OFF
        } else {
            val (read, millis) = history.read()
            level = read
            delayMillis = millis
        }
        // A perform run gets no hint at all, whatever the level the passage would start at.
        runLevel = if (state.value.showsVerdicts) HintFading.bandLevel(level, state.value.rung) else HintLevel.OFF
        val aided = runLevel == HintLevel.FULL
        // A Unit 0 run glows every next key at any level: that is a hint too, unless the run is unaided (no glow).
        val glows = state.value.let { it.staffHidden && it.showsVerdicts && !it.unaided }
        shown = aided || glows
        state.update { it.copy(hintLevel = level, hintVisible = aided) }
    }

    /**
     * A new step is waiting: its band shows at once when the run's level is FULL, otherwise not, and at DELAYED shows
     * after the delay unless a key press cancels the timer first. A timed step already [answered] (played early) gets
     * no timer.
     */
    fun startStep(answered: Boolean = false) {
        timer?.cancel()
        state.update { it.copy(hintVisible = runLevel == HintLevel.FULL, hintNameShown = false) }
        if (runLevel != HintLevel.DELAYED || answered) return
        timer =
            scope.launch {
                delay(delayMillis)
                show()
            }
    }

    /** Stops a pending Delayed hint. */
    fun cancel() {
        timer?.cancel()
    }

    /** Reads the history again on the next [load]: a saved whole-passage run or a failed save may have changed it. */
    fun clearHistory(): Unit = history.clear()
}
