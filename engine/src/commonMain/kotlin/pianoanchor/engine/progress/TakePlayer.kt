package pianoanchor.engine.progress

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import pianoanchor.core.model.Attempt
import pianoanchor.core.ports.TonePort

/**
 * Sounds one saved take at a time on [tone], on [scope] (a ViewModel's): starting one stops the one playing
 * (`docs/algorithms/take-replay.md`). Progress and the Songs takes sheet share it. [playing] is the key of the take
 * that sounds, null when none does; a take that ends by itself clears it.
 */
public class TakePlayer(
    private val tone: TonePort,
    private val scope: CoroutineScope,
) {
    private val mutablePlaying = MutableStateFlow<String?>(null)
    public val playing: StateFlow<String?> = mutablePlaying.asStateFlow()

    private var playback: Job? = null

    /** Plays [attempt] as the take [key], stopping the one that sounds. */
    public fun play(
        key: String,
        attempt: Attempt,
    ) {
        playback?.cancel()
        mutablePlaying.value = key
        val job = scope.launch { tone.play(TakeReplay.tones(attempt)) }
        playback = job
        job.invokeOnCompletion {
            // A take that was replaced by another leaves the new one's state alone.
            if (playback === job) {
                playback = null
                mutablePlaying.value = null
            }
        }
    }

    /** Stops the take that sounds, if any. */
    public fun stop() {
        playback?.cancel()
        playback = null
        mutablePlaying.value = null
    }
}
