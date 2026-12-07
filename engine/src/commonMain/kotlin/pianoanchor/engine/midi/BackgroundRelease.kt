package pianoanchor.engine.midi

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import pianoanchor.engine.Tunables

/**
 * Decides when leaving the app lets the Bluetooth piano go: after `BACKGROUND_RELEASE_GRACE_MS` in the background,
 * never while an app-launched system screen is open. [start] and [release] are `PianoAutoConnect.start` and `stop`.
 * Call every method on the main thread; [start] and [release] never run at the same time.
 */
public class BackgroundRelease(
    private val scope: CoroutineScope,
    private val start: () -> Unit,
    private val release: suspend () -> Unit,
) {
    private val turn = Mutex()
    private var timer: Job? = null
    private var inBackground = false
    private var external = 0

    /** The app is in front (onStart): cancels a pending release and calls start() (after a running release ends). */
    public fun onForeground() {
        inBackground = false
        cancelTimer()
        scope.launch { turn.withLock { start() } }
    }

    /** The app left the front (onStop): schedules the release unless a system screen the app opened is showing. */
    public fun onBackground() {
        inBackground = true
        scheduleIfAway()
    }

    /** The app launched a system screen for a result (picker, permission). Nested calls are counted. */
    public fun beginExternal() {
        external++
        cancelTimer()
    }

    /** That screen returned (result, cancel or failed launch). The last one schedules the release if in background. */
    public fun endExternal() {
        if (external > 0) external--
        scheduleIfAway()
    }

    private fun scheduleIfAway() {
        cancelTimer()
        if (!inBackground || external > 0) return
        timer =
            scope.launch {
                delay(Tunables.BACKGROUND_RELEASE_GRACE_MS)
                timer = null
                // Its own job: coming back after the grace period must not cancel a release already running.
                scope.launch { turn.withLock { release() } }
            }
    }

    private fun cancelTimer() {
        timer?.cancel()
        timer = null
    }
}
