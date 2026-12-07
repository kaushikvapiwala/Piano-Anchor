package pianoanchor.engine.midi

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import pianoanchor.engine.Tunables
import kotlin.concurrent.Volatile

/**
 * Decides when leaving the app lets the Bluetooth piano go: after `BACKGROUND_RELEASE_GRACE_MS` in the background,
 * never while an app-launched system screen is open. [start] and [release] are `PianoAutoConnect.start` and `stop`.
 * Call every method on the main thread; [start] and [release] never run at the same time. [scope] may run on other
 * threads, so a release that was already due when the app came back checks again under the lock and is skipped.
 */
public class BackgroundRelease(
    private val scope: CoroutineScope,
    private val start: () -> Unit,
    private val release: suspend () -> Unit,
) {
    private val turn = Mutex()
    private var timer: Job? = null

    @Volatile private var inBackground = false

    @Volatile private var external = 0

    /** The app is in front (onStart): cancels a pending release and calls start() (after a running release ends). */
    public fun onForeground() {
        inBackground = false
        // Results are delivered only once the app is started again: a screen still counted here never returned
        // (its task was swiped away), and must not hold the piano for the rest of the process.
        external = 0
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
                // Its own job: coming back after the grace period must not cancel a release already running. The app
                // may have come back since the delay ended (another thread): then the release is skipped.
                scope.launch { turn.withLock { if (inBackground && external == 0) release() } }
            }
    }

    private fun cancelTimer() {
        timer?.cancel()
        timer = null
    }
}
