package pianoanchor.core.ports

import kotlinx.coroutines.flow.Flow
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import pianoanchor.core.model.Attempt
import pianoanchor.core.model.AttemptSummary
import pianoanchor.core.model.StorageUnavailableException
import kotlin.time.Instant

/**
 * Driven port: the learner's completed attempts, kept across app restarts and keyed by [Attempt.id].
 * Contract: `pianoanchor.testing.AttemptRepositoryPortContractTest`.
 */
@Suppress("TooManyFunctions") // One small read per question the screens ask of the attempt log.
public interface AttemptRepositoryPort {
    /**
     * Stores [attempt], with its events and played notes. Throws [IllegalArgumentException] when its id is already
     * stored. Throws [StorageUnavailableException] when the store can't be read or written.
     */
    public suspend fun save(attempt: Attempt)

    /**
     * The stored attempt with [id], or null if none is stored. Throws [StorageUnavailableException] when the store
     * can't be read or written.
     */
    public suspend fun get(id: String): Attempt?

    /**
     * The full-run attempts ([Attempt.spot] null) of [passageId], newest first by [Attempt.startedAt] (ties in any
     * order), at most [limit] of them. Emits the current list on collection and again after every save. Throws
     * [IllegalArgumentException] when [limit] is not positive. The flow fails with [StorageUnavailableException] when
     * the store can't be read.
     */
    public fun recent(
        passageId: String,
        limit: Int,
    ): Flow<List<Attempt>>

    /**
     * How many full-run attempts ([Attempt.spot] null) of [passageId] started strictly before [before]; 0 for an
     * unknown passage. Adapters that store [Attempt.startedAt] coarser compare at that precision. Throws
     * [StorageUnavailableException] when the store can't be read or written.
     */
    public suspend fun countStartedBefore(
        passageId: String,
        before: Instant,
    ): Int

    /**
     * Tempos (BPM) of [passageId]'s timed attempts whose band is CLEAN, spot-loop attempts ([Attempt.spot]) excluded;
     * empty when none. Throws [StorageUnavailableException] when the store can't be read or written.
     */
    public suspend fun cleanTempos(passageId: String): Set<Int>

    /**
     * Whether [passageId] has a wait-mode attempt (no tempo) whose band is CLEAN, spot-loop attempts excluded. Throws
     * [StorageUnavailableException] when the store can't be read or written.
     */
    public suspend fun hasCleanWaitRun(passageId: String): Boolean

    /**
     * When the earliest wait-mode attempt (no tempo) of [passageId] whose band is CLEAN and that showed no hint
     * ([pianoanchor.core.model.Attempt.hintShown] false) started, spot-loop attempts excluded; null when there is none.
     * Only attempts that recorded at least [minPedalPresses] sustain-pedal presses
     * ([pianoanchor.core.model.Attempt.pedalPresses]) count; 0 (the default) means any.
     * Adapters that store [pianoanchor.core.model.Attempt.startedAt] coarser answer at that precision. Throws
     * [StorageUnavailableException] when the store can't be read or written.
     */
    public suspend fun firstCleanUnaidedWaitRun(
        passageId: String,
        minPedalPresses: Int = 0,
    ): Instant?

    /**
     * When [passageId]'s earliest CLEAN full run outside Memory started, or null when none.
     * @throws StorageUnavailableException when the store can't be read.
     */
    public suspend fun firstCleanRun(passageId: String): Instant?

    /**
     * Start times of [passageId]'s CLEAN full Memory runs with no hint shown, oldest first.
     * @throws StorageUnavailableException when the store can't be read.
     */
    public suspend fun cleanMemoryRuns(passageId: String): List<Instant>

    /**
     * When [passageId] was last played from memory, including aided runs and runs with slips, or null when none.
     * @throws StorageUnavailableException when the store can't be read.
     */
    public suspend fun lastMemoryRun(passageId: String): Instant?

    /**
     * When [passageId] was last played: the latest [Attempt.startedAt] of its attempts, spot-loop ones included, or
     * null for a passage never played. Adapters that store [Attempt.startedAt] coarser answer at that precision. Throws
     * [StorageUnavailableException] when the store can't be read or written.
     */
    public suspend fun lastPlayed(passageId: String): Instant?

    /**
     * The calendar days, in [zone], from [from] on (inclusive) on which at least one attempt of any passage (spot
     * loops included) started; empty when none. Throws [StorageUnavailableException] when the store can't be read or
     * written.
     */
    public suspend fun practiceDays(
        from: LocalDate,
        zone: TimeZone,
    ): Set<LocalDate>

    /**
     * The oldest full-run attempt ([Attempt.spot] null) of [passageId] that covered every step (its events end the
     * passage with a [pianoanchor.core.model.PassageComplete]), by [Attempt.startedAt] (ties by id), or null when there
     * is none. Never pruned: any future pruning of old attempts must keep each passage's first full run, which "Day 1
     * vs today" replays. Throws [StorageUnavailableException] when the store can't be read.
     */
    public suspend fun firstFullRun(passageId: String): Attempt?

    /**
     * The newest full-run attempt ([Attempt.spot] null) of [passageId] that covered every step (as [firstFullRun]), by
     * [Attempt.startedAt] (ties by id), or null when there is none. Throws [StorageUnavailableException] when the store
     * can't be read.
     */
    public suspend fun latestFullRun(passageId: String): Attempt?

    /**
     * The ids of the passages that have at least one full run (as [firstFullRun]); empty when none has. Loads no
     * events: the Songs list asks it for every piece at once. Throws [StorageUnavailableException] when the store
     * can't be read.
     */
    public suspend fun passagesWithFullRun(): Set<String>

    /**
     * The full-run attempts ([Attempt.spot] null, every step covered as [firstFullRun]) of [passageId] that started in
     * [from] (inclusive) up to [until] (exclusive), oldest first by [Attempt.startedAt] (ties by id); empty when none.
     * Adapters that store [Attempt.startedAt] coarser compare at that precision. Throws [StorageUnavailableException]
     * when the store can't be read.
     */
    public suspend fun fullRunsBetween(
        passageId: String,
        from: Instant,
        until: Instant,
    ): List<Attempt>

    /**
     * Minutes played per calendar day in [zone] from [from] (inclusive): the durations of the attempts of any passage
     * (spot loops included) that started that day, summed and rounded half up to whole minutes. Days without attempts
     * are absent (a day of only a few seconds is present with 0). Throws [StorageUnavailableException] when the store
     * can't be read.
     */
    public suspend fun minutesByDay(
        from: LocalDate,
        zone: TimeZone,
    ): Map<LocalDate, Int>

    /**
     * Summaries of the attempts whose passage id starts with [prefix], oldest first by [AttemptSummary.startedAt],
     * ties by id; empty when none. Throws [IllegalArgumentException] for a blank prefix, [StorageUnavailableException]
     * when the store can't be read.
     */
    public suspend fun summariesWithPassagePrefix(prefix: String): List<AttemptSummary>
}
