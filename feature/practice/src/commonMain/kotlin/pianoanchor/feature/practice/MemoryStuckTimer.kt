package pianoanchor.feature.practice

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import pianoanchor.engine.Tunables

/**
 * The "stuck" timer of a memory run on the Wait rung: [restart] waits `Tunables.MEMORY_STUCK_MS` and then calls
 * [onStuck] and sets [fired], which stays set until [reset] (a fired run counts as not clean).
 */
internal class MemoryStuckTimer(
    private val scope: CoroutineScope,
    private val onStuck: () -> Unit,
) {
    var fired = false
        private set
    private var job: Job? = null

    /** Starts the wait again when [on], else just stops the one running. */
    fun restart(on: Boolean) {
        cancel()
        if (!on) return
        job =
            scope.launch {
                delay(Tunables.MEMORY_STUCK_MS)
                fired = true
                onStuck()
            }
    }

    fun cancel() {
        job?.cancel()
    }

    /** Stops the wait and forgets that it fired: a new run starts. */
    fun reset() {
        cancel()
        fired = false
    }
}
