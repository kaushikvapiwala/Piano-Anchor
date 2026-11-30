package pianoanchor.feature.practice

import kotlinx.datetime.TimeZone
import pianoanchor.core.model.Attempt
import pianoanchor.core.model.Passage
import pianoanchor.core.model.StorageUnavailableException
import pianoanchor.core.ports.AttemptRepositoryPort
import pianoanchor.engine.learner.LearnerModel
import pianoanchor.engine.learner.learnerDay
import pianoanchor.engine.matcher.TempoRung

/** What the practice screen reads and writes about a saved take: the cold check and the rungs already played clean. */
internal class PracticeRecords(
    private val attempts: AttemptRepositoryPort,
    private val learner: LearnerModel,
    private val zone: TimeZone,
    private val pieceId: String,
    private val placement: Boolean,
) {
    /**
     * Records the saved [attempt] of [passage] as a cold check (none for a placement piece). The run is already safe,
     * so a learner store that can't be written is skipped: a replay or the next cold check recovers
     * (`docs/algorithms/learner-model.md`).
     */
    suspend fun record(
        passage: Passage,
        attempt: Attempt,
    ) {
        if (placement) return
        try {
            learner.record(passage, attempt, learnerDay(attempt.startedAt, zone))
        } catch (_: StorageUnavailableException) {
            // Skipped on purpose, see above.
        }
    }

    /** Whether the learner has completed a clean take with the notes. */
    suspend fun hasCleanRun(): Boolean =
        try {
            attempts.firstCleanRun(pieceId) != null
        } catch (_: StorageUnavailableException) {
            false
        }

    /** The rungs of [passage] whose tempo has a clean timed attempt; null when the store can't be read. */
    suspend fun doneRungs(passage: Passage): Set<TempoRung>? {
        val tempos =
            try {
                attempts.cleanTempos(pieceId)
            } catch (_: StorageUnavailableException) {
                return null
            }
        return TempoRung.entries.filterTo(HashSet()) { rung -> rung.bpm(passage)?.let { it in tempos } == true }
    }
}
