package pianoanchor.feature.practice

import kotlinx.coroutines.flow.first
import pianoanchor.core.model.HintLevel
import pianoanchor.core.model.StorageUnavailableException
import pianoanchor.core.ports.AttemptRepositoryPort
import pianoanchor.engine.Tunables
import pianoanchor.engine.guidance.HintDelay
import pianoanchor.engine.guidance.HintFading

/**
 * The hint level and Delayed-hint delay of a piece, worked out from its stored attempts. A store that can't be read
 * gives the defaults (FULL) for this read only; a successful read is kept, since the history can't change within the
 * screen except by a saved whole-passage run or a failed save, which [clear] it.
 */
internal class HintHistory(
    private val attempts: AttemptRepositoryPort,
    private val pieceId: String,
) {
    private var cache: Pair<HintLevel, Long>? = null

    fun clear() {
        cache = null
    }

    suspend fun read(): Pair<HintLevel, Long> {
        cache?.let { return it }
        val history =
            try {
                attempts.recent(pieceId, Tunables.HINT_FADE_HISTORY).first()
            } catch (_: StorageUnavailableException) {
                null
            }
        val runs = history.orEmpty()
        val read = HintFading.level(runs.asReversed()) to HintDelay.millis(runs)
        if (history != null) cache = read
        return read
    }
}
