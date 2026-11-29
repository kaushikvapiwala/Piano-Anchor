package pianoanchor.feature.practice

import kotlinx.coroutines.flow.first
import pianoanchor.core.model.Attempt
import pianoanchor.core.model.RunMode
import pianoanchor.core.model.StorageUnavailableException
import pianoanchor.core.ports.AttemptRepositoryPort
import pianoanchor.engine.Tunables
import pianoanchor.engine.matcher.TempoRung

/** Whether [pieceId] was never played; false when the store can't say (don't make a returning learner wait). */
internal suspend fun AttemptRepositoryPort.neverPlayed(pieceId: String): Boolean =
    try {
        lastPlayed(pieceId) == null
    } catch (_: StorageUnavailableException) {
        false
    }

/** The latest runs of [pieceId] for the hint level, newest first; null when the store can't be read. */
internal suspend fun AttemptRepositoryPort.hintHistory(pieceId: String): List<Attempt>? =
    try {
        recent(pieceId, Tunables.HINT_FADE_HISTORY).first()
    } catch (_: StorageUnavailableException) {
        null
    }

/** The tempos of [pieceId]'s clean timed runs and whether it has a clean wait-mode run; null when unreadable. */
internal suspend fun AttemptRepositoryPort.cleanRuns(pieceId: String): Pair<Set<Int>, Boolean>? =
    try {
        cleanTempos(pieceId) to hasCleanWaitRun(pieceId)
    } catch (_: StorageUnavailableException) {
        null
    }

/** The mode a run starts in: [requested], but practice when [practiceOnly], and not Perform on the Wait rung. */
internal fun startMode(
    requested: RunMode,
    rung: TempoRung,
    practiceOnly: Boolean,
): RunMode = if (practiceOnly || (requested == RunMode.PERFORM && !rung.canPerform)) RunMode.PRACTICE else requested
