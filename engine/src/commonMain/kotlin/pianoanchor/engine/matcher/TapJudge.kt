package pianoanchor.engine.matcher

import pianoanchor.core.model.Band
import pianoanchor.core.model.Passage
import pianoanchor.core.model.Step
import pianoanchor.core.model.Strictness
import pianoanchor.core.model.StrictnessProfile
import pianoanchor.core.model.TICKS_PER_QUARTER
import pianoanchor.engine.NANOS_PER_MILLI
import pianoanchor.engine.Tunables
import pianoanchor.engine.analysis.timingToleranceNanos
import pianoanchor.engine.profile
import kotlin.math.abs
import kotlin.math.roundToLong

private const val HALF = 2

/** One judged expected onset (or hold release) of a tap run (`docs/algorithms/tempo-judge.md`, "Tap runs"). */
public sealed interface TapMark {
    /** 0-based index of the [Passage.steps] entry this mark belongs to. */
    public val step: Int

    /** The tap landed within the early/late band; [deviationMs] is played minus expected (+ late, - early). */
    public data class OnTime(
        override val step: Int,
        val deviationMs: Long,
    ) : TapMark

    /** The tap landed before the early/late band; [deviationMs] is played minus expected (negative). */
    public data class Early(
        override val step: Int,
        val deviationMs: Long,
    ) : TapMark

    /** The tap landed after the early/late band; [deviationMs] is played minus expected (positive). */
    public data class Late(
        override val step: Int,
        val deviationMs: Long,
    ) : TapMark

    /** No tap matched this step before [TapJudge.finish]. */
    public data class Missed(
        override val step: Int,
    ) : TapMark

    /** Tap-and-hold only: the release against the written end; [deviationMs] is played minus written end. */
    public data class Release(
        override val step: Int,
        val deviationMs: Long,
        val ok: Boolean,
    ) : TapMark
}

/** A tap that matched no expected onset: during a rest, a second tap for one onset, or too far from any. */
public data class ExtraTap(
    val atNanos: Long,
    val inRest: Boolean,
)

/** The finished result of a tap or tap-and-hold run. */
public data class TapResult(
    val marks: List<TapMark>,
    val extras: List<ExtraTap>,
    val band: Band,
)

/**
 * Pitch-free judge for tap runs (`docs/algorithms/tempo-judge.md`, "Tap runs"). Pure.
 *
 * Reads the run's [timebase] and subtracts [latencyOffsetNanos] from every played timestamp. When [hold] is true,
 * the first NoteOff after a matched tap is judged against that step's written end within
 * [Tunables.HOLD_RELEASE_TOLERANCE_BEAT_FRACTION] of a quarter-note beat. [strictness] sets the onset timing band.
 */
public class TapJudge(
    passage: Passage,
    timebase: RunTimebase,
    private val hold: Boolean,
    private val latencyOffsetNanos: Long = 0,
    strictness: StrictnessProfile = Strictness.STANDARD.profile(),
) {
    private val steps = passage.steps
    private val beatNanosDouble = beatNanos(timebase.quarterBpm).toDouble()
    private val onsetToleranceNanos = timingToleranceNanos(beatNanosDouble, strictness)
    private val holdToleranceNanos = Tunables.HOLD_RELEASE_TOLERANCE_BEAT_FRACTION * beatNanosDouble
    private val clusterWindowNanos = Tunables.CHORD_CLUSTER_MS * NANOS_PER_MILLI
    private val loneWindowNanos = (timebase.nanosPerTick * TICKS_PER_QUARTER).roundToLong()

    private val onsets = steps.map { timebase.nanosAt(it.onsetTicks) }
    private val writtenEndNanos =
        steps.map { step -> timebase.nanosAt(step.onsetTicks + step.longestNoteTicks()) }
    private val windows =
        steps.indices.map { s ->
            val before = onsets.getOrNull(s - 1)?.let { onsets[s] - it }
            val after = onsets.getOrNull(s + 1)?.let { it - onsets[s] }
            val low = before ?: after ?: loneWindowNanos
            val high = after ?: before ?: loneWindowNanos
            onsets[s] - low / HALF..onsets[s] + high / HALF
        }
    private val restSpans = computeRestSpans(passage, timebase)

    private val judgedSteps = HashSet<Int>()
    private val onsetMarks = arrayOfNulls<TapMark>(steps.size)
    private val releaseMarks = arrayOfNulls<TapMark.Release>(steps.size)
    private val pendingReleases = ArrayDeque<Int>()
    private val recordedExtras = ArrayList<ExtraTap>()
    private var lastMatchedAtNanos: Long? = null

    /** Extra taps seen so far, in arrival order. */
    public val extras: List<ExtraTap> get() = recordedExtras.toList()

    /**
     * Judges a NoteOn on any key at [atNanos]. Returns the [TapMark] when it matched an unjudged expected onset,
     * or null when it was absorbed into the active chord cluster or recorded as an [ExtraTap].
     */
    public fun onNoteOn(atNanos: Long): TapMark? {
        val t = atNanos - latencyOffsetNanos
        val clusterStart = lastMatchedAtNanos
        if (clusterStart != null && abs(t - clusterStart) <= clusterWindowNanos) return null

        val match =
            steps.indices
                .filter { s -> s !in judgedSteps && t in windows[s] }
                .minByOrNull { abs(t - onsets[it]) }

        return if (match == null) {
            recordedExtras += ExtraTap(atNanos = atNanos, inRest = isInRest(t))
            null
        } else {
            judgeMatchedOnset(match, t)
        }
    }

    private fun judgeMatchedOnset(
        step: Int,
        t: Long,
    ): TapMark {
        judgedSteps += step
        lastMatchedAtNanos = t
        if (hold) pendingReleases.addLast(step)

        val deviation = t - onsets[step]
        val deviationMs = (deviation / NANOS_PER_MILLI.toDouble()).roundToLong()
        val mark =
            when {
                abs(deviation) <= onsetToleranceNanos -> TapMark.OnTime(step, deviationMs)
                deviation < 0 -> TapMark.Early(step, deviationMs)
                else -> TapMark.Late(step, deviationMs)
            }
        onsetMarks[step] = mark
        return mark
    }

    /**
     * Judges a NoteOff at [atNanos] for hold runs (`hold = true`), pairing it with the earliest matched tap still
     * awaiting release. Returns null when `hold = false` or no matched tap is awaiting release.
     */
    public fun onNoteOff(atNanos: Long): TapMark.Release? {
        if (!hold || pendingReleases.isEmpty()) return null
        val step = pendingReleases.removeFirst()
        val t = atNanos - latencyOffsetNanos
        val deviation = t - writtenEndNanos[step]
        val deviationMs = (deviation / NANOS_PER_MILLI.toDouble()).roundToLong()
        val mark = TapMark.Release(step, deviationMs, ok = abs(deviation) <= holdToleranceNanos)
        releaseMarks[step] = mark
        return mark
    }

    /**
     * Finalises the run: any expected onset never matched becomes [TapMark.Missed], and computes the [TapResult.band].
     */
    public fun finish(): TapResult {
        val marks = ArrayList<TapMark>(steps.size * HALF)
        for (s in steps.indices) {
            val onsetMark = onsetMarks[s] ?: TapMark.Missed(s)
            marks += onsetMark
            releaseMarks[s]?.let { marks += it }
        }
        val onTimeCount = steps.indices.count { onsetMarks[it] is TapMark.OnTime }
        val missedCount = steps.indices.count { onsetMarks[it] == null }
        val allReleasesOk =
            !hold ||
                steps.indices.all { s ->
                    val release = releaseMarks[s]
                    release != null && release.ok
                }
        val allOnTime = onTimeCount == steps.size
        val band =
            when {
                allOnTime && recordedExtras.isEmpty() && allReleasesOk -> {
                    Band.CLEAN
                }

                missedCount == 0 &&
                    onTimeCount.toDouble() / steps.size >= Tunables.TAP_GOOD_ON_TIME_FRACTION &&
                    recordedExtras.size <= Tunables.TAP_GOOD_MAX_EXTRAS -> {
                    Band.GOOD
                }

                else -> {
                    Band.KEEP_PRACTISING
                }
            }
        return TapResult(marks, recordedExtras.toList(), band)
    }

    private fun isInRest(t: Long): Boolean = restSpans.any { t in it }
}

private fun computeRestSpans(
    passage: Passage,
    timebase: RunTimebase,
): List<LongRange> {
    val spans = ArrayList<LongRange>()
    var cursorTicks = 0
    for (step in passage.steps) {
        if (step.onsetTicks > cursorTicks) {
            spans += timebase.nanosAt(cursorTicks) until timebase.nanosAt(step.onsetTicks)
        }
        val stepEndTicks = step.onsetTicks + step.longestNoteTicks()
        cursorTicks = maxOf(cursorTicks, stepEndTicks)
    }
    val barTicks = passage.timeSignature.barTicks
    val passageEndTicks = (cursorTicks + barTicks - 1) / barTicks * barTicks
    if (passageEndTicks > cursorTicks) {
        spans += timebase.nanosAt(cursorTicks) until timebase.nanosAt(passageEndTicks)
    }
    return spans
}

private fun Step.longestNoteTicks(): Int = notes.fold(0) { longest, note -> maxOf(longest, note.lengthTicks) }
