package pianoanchor.core.model

import kotlin.time.Instant

/** How well a run went, from its accuracy (thresholds in the engine's `Tunables`). */
public enum class Band { CLEAN, GOOD, KEEP_PRACTISING }

/**
 * One completed run of a passage; abandoned runs are not saved. [id] is caller-generated (a random UUID) and, like
 * [passageId] and [deviceId] (the instrument's stable device id), not blank. [startedAt] is the wall clock at the first
 * note and [durationNanos] the time from the first NoteOn to `PassageComplete`. [stepCount] is the passage's step
 * count; [accuracy] is in 0.0–1.0. [events] are the run's match events in order, with timestamps relative to the first
 * NoteOn, so the first is not negative. [tempoBpm] is the tempo of a timed (tempo-mode) run in
 * [MIN_TEMPO_BPM]..[MAX_TEMPO_BPM], null for wait mode. [playedNotes] are the take's notes, rebased so 0 is the written
 * time of tick 0 for a timed run and the first NoteOn for wait mode (empty for attempts stored before they were kept).
 * [latencyOffsetNanos] is the piano's latency offset the run was judged with (positive: its notes arrive late), kept so
 * Results recompute the same verdicts; null for wait mode and for timed attempts stored before the link delay was measured automatically. [playedNotes]
 * stay as played: the offset is subtracted only when they are analysed. [hintLevel] is the key-hint level the run
 * started at and [hintShown] whether any hint was shown during it (see [HintLevel]); attempts stored before hints
 * faded are FULL and shown. [mode] is how the run was played (attempts stored before perform mode are PRACTICE). [spot]
 * is the bar range a spot-loop run played (of a passage sliced to it), null for a full run: a spot attempt is practice
 * only, never a cold check and never counted for hint fading or clean tempos. [pedalPresses] counts the run's
 * sustain-pedal presses (0 for attempts stored before they were counted, and for tap runs).
 */
public data class Attempt(
    val id: String,
    val passageId: String,
    val deviceId: String,
    val startedAt: Instant,
    val durationNanos: Long,
    val stepCount: Int,
    val wrongNotes: Int,
    val incompleteChords: Int,
    val accuracy: Double,
    val band: Band,
    val events: List<MatchEvent>,
    val tempoBpm: Int?,
    val playedNotes: List<PlayedNote>,
    val latencyOffsetNanos: Long? = null,
    val hintLevel: HintLevel = HintLevel.FULL,
    /** True when any hint was shown during the run: FULL level, a delayed hint that fired, or the Hint button. */
    val hintShown: Boolean = true,
    val mode: RunMode = RunMode.PRACTICE,
    val spot: BarRange? = null,
    /** Sustain-pedal presses during the run (CC 64 down transitions, with hysteresis); 0 with none or in a tap run. */
    val pedalPresses: Int = 0,
) {
    init {
        require(id.isNotBlank()) { "attempt id must not be blank" }
        require(passageId.isNotBlank()) { "attempt $id: passage id must not be blank" }
        require(deviceId.isNotBlank()) { "attempt $id: device id must not be blank" }
        require(pedalPresses >= 0) { "attempt $id: pedal presses ($pedalPresses) must not be negative" }
        require(durationNanos >= 0) { "attempt $id: duration ($durationNanos ns) must not be negative" }
        require(stepCount > 0) { "attempt $id: step count ($stepCount) must be positive" }
        require(wrongNotes >= 0) { "attempt $id: wrong notes ($wrongNotes) must not be negative" }
        require(incompleteChords >= 0) { "attempt $id: incomplete chords ($incompleteChords) must not be negative" }
        require(accuracy in 0.0..1.0) { "attempt $id: accuracy ($accuracy) must be in 0.0..1.0" }
        require(tempoBpm == null || tempoBpm in MIN_TEMPO_BPM..MAX_TEMPO_BPM) {
            "attempt $id: tempo ($tempoBpm BPM) must be in $MIN_TEMPO_BPM..$MAX_TEMPO_BPM"
        }
        require((events.firstOrNull()?.timestampNanos ?: 0) >= 0) {
            "attempt $id: the first event must not be before the first note"
        }
        require(events.zipWithNext().all { (a, b) -> a.timestampNanos <= b.timestampNanos }) {
            "attempt $id: events must be in time order"
        }
    }
}

/** A perform run with no hint: what the learner model calls unaided. */
public val Attempt.unaided: Boolean get() = mode == RunMode.PERFORM && !hintShown

/**
 * Whether this is a full run that covered every step: no spot loop, and its events end the passage
 * ([PassageComplete]). The one rule for "full run" in Kotlin; the storage adapter's SQL queries mirror it.
 */
public val Attempt.isFullRun: Boolean get() = spot == null && events.any { it is PassageComplete }
