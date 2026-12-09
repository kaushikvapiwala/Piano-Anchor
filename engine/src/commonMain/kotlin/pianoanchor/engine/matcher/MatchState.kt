package pianoanchor.engine.matcher

import pianoanchor.core.model.MatchEvent
import pianoanchor.core.model.MidiNote
import pianoanchor.core.model.Passage

/**
 * Where the learner is in [passage] (`docs/algorithms/wait-mode-matcher.md`).
 *
 * [stepIndex] is the step being played; [pressed] holds its notes already pressed in the open chord window, which
 * opened at [windowStartNanos] (null when nothing is pressed). [startedAtNanos] is the first NoteOn of the attempt
 * (null before it); [complete] is true once the last step was played. [fitSpans] are the chord spans (by chord mark
 * index) of a free-left-hand passage that have had a left-hand note fitting their chord; [advancedAtNanos] is when the
 * last melody step was played, [split] the passage's hand split (computed once) and [pendingSpans] the closed chord
 * spans with no left-hand note yet, whose [ChordIncomplete]s wait out the grace window for a late bass note.
 * While [finishing] the grace for the last chord is open (see below) and [pendingSpans] are the last chord's held
 * spans.
 */
public data class MatchState(
    val passage: Passage,
    val stepIndex: Int,
    val pressed: Set<MidiNote>,
    val windowStartNanos: Long?,
    val startedAtNanos: Long?,
    val complete: Boolean,
    val fitSpans: Set<Int> = emptySet(),
    val advancedAtNanos: Long? = null,
    val split: Int = ChordFit.split(passage),
    val pendingSpans: List<PendingSpan> = emptyList(),
    /** The last melody step is played and last-chord spans are held: the grace is open until [graceEndsNanos]. */
    val finishing: Boolean = false,
    /** When the grace ends (event clock): the last melody note's stamp + CHORD_CLUSTER_MS; null unless finishing. */
    val graceEndsNanos: Long? = null,
)

/** One [WaitModeMatcher.reduce] result: the next [state] and the [events] the input caused, in order. */
public data class MatchStep(
    val state: MatchState,
    val events: List<MatchEvent>,
)

/** A chord span closed at [atNanos] (after melody step [stepIndex]) that no left-hand note has fitted yet. */
public data class PendingSpan(
    val span: Int,
    val stepIndex: Int,
    val atNanos: Long,
)
