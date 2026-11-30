package pianoanchor.feature.practice

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import pianoanchor.core.model.Passage
import pianoanchor.core.model.StorageUnavailableException
import pianoanchor.core.ports.AttemptRepositoryPort

/** Plays the passage while the score cursor and key strip follow it. */
internal class PracticeDemo(
    private val scope: CoroutineScope,
    private val state: MutableStateFlow<PracticeState>,
    private val player: PassagePlayer?,
    private val attempts: AttemptRepositoryPort,
    private val pieceId: String,
    private var hearFirstPending: Boolean,
) {
    private var job: Job? = null

    fun listen() {
        if (state.value.showsListen) play()
    }

    fun cancel() {
        job?.cancel()
    }

    suspend fun close() {
        job?.cancelAndJoin()
    }

    /** Plays a passage with no history once per screen, before its first run. */
    suspend fun hearFirst() {
        if (!hearFirstPending || player == null || state.value.memory) return
        hearFirstPending = false
        val neverPlayed =
            try {
                attempts.lastPlayed(pieceId) == null
            } catch (_: StorageUnavailableException) {
                false
            }
        if (neverPlayed) play().join()
    }

    private fun play(): Job {
        val previous = job
        val passage = state.value.passage
        return scope
            .launch {
                previous?.cancelAndJoin()
                state.update { it.copy(listening = true) }
                try {
                    coroutineScope {
                        launch { follow(passage) }
                        checkNotNull(player).play(passage.tones())
                    }
                } finally {
                    state.update { it.copy(listening = false, demoStep = null, demoKeys = emptySet()) }
                }
            }.also { job = it }
    }

    private suspend fun follow(passage: Passage) {
        var at = 0L
        passage.steps.forEachIndexed { index, step ->
            val onset = step.onsetTicks.toMillis(passage.tempoBpm)
            delay(onset - at)
            at = onset
            state.update { it.copy(demoStep = index, demoKeys = step.pitches) }
        }
    }
}
