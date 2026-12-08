package pianoanchor.engine.matcher

import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.produceIn
import kotlinx.coroutines.flow.transformWhile
import kotlinx.coroutines.withTimeoutOrNull
import pianoanchor.core.model.ChordIncomplete
import pianoanchor.core.model.MatchEvent
import pianoanchor.core.model.MidiEvent
import pianoanchor.core.model.MidiNote
import pianoanchor.core.model.NoteOn
import pianoanchor.core.model.Passage
import pianoanchor.core.model.PassageComplete
import pianoanchor.core.model.StepCorrect
import pianoanchor.core.model.WrongNote
import pianoanchor.core.model.tones
import pianoanchor.engine.Tunables
import kotlin.time.Duration.Companion.milliseconds

/**
 * Follows the learner through a [Passage] in wait mode: it moves on only when the current step's notes are all
 * pressed within [Tunables.CHORD_CLUSTER_MS], and reports wrong notes and incomplete chords. A pure reducer with no
 * clock: time comes only from event timestamps, so a chord window's expiry is noticed at the next NoteOn. Rules:
 * `docs/algorithms/wait-mode-matcher.md`.
 */
public object WaitModeMatcher {
    /** The state before the learner plays anything: first step, nothing pressed. */
    public fun start(passage: Passage): MatchState = MatchState(passage, 0, emptySet(), null, null, false)

    /** Applies [event] to [state]. Only [NoteOn] matters; other events, and any event once complete, change nothing. */
    public fun reduce(
        state: MatchState,
        event: MidiEvent,
    ): MatchStep {
        if (state.complete || event !is NoteOn) return MatchStep(state, emptyList())
        return if (state.finishing) reduceFinishing(state, event) else reduceOpen(state, event)
    }

    private fun reduceOpen(
        state: MatchState,
        event: NoteOn,
    ): MatchStep {
        val t = event.timestampNanos
        val events = ArrayList<MatchEvent>()
        var next =
            flushPending(
                if (state.startedAtNanos ==
                    null
                ) {
                    state.copy(startedAtNanos = t)
                } else {
                    state
                },
                t,
                events,
                false,
            )
        val stepNotes = next.passage.steps[next.stepIndex].pitches
        val windowStart = next.windowStartNanos
        if (windowStart != null && t - windowStart > CHORD_WINDOW_NANOS) {
            events += ChordIncomplete(t, next.stepIndex, stepNotes - next.pressed)
            next = next.copy(pressed = emptySet(), windowStartNanos = null)
        }
        val note = event.note
        val leftHand = next.passage.freeLeftHand && note.number < next.split
        // A note of the step that is already pressed is a re-strike inside the window: ignored.
        when {
            leftHand -> next = leftHandNote(next, event, events)
            note !in stepNotes -> events += WrongNote(t, next.stepIndex, note)
            note !in next.pressed -> next = press(next, stepNotes, event, events)
        }
        return MatchStep(next, events)
    }

    /**
     * A left-hand note of a free-left-hand passage. It may fit any chord sounding from the current melody step's onset
     * up to the next step's onset (a whole-note melody can sit over two chords), or, just after the last melody note
     * ([CHORD_WINDOW_NANOS]), the step that closed. Fitting spans are remembered and say nothing; a note fitting none
     * is a [WrongNote] with no progress change; with no chord sounding at all (before the first mark) it is neutral.
     */
    private fun leftHandNote(
        state: MatchState,
        event: NoteOn,
        events: MutableList<MatchEvent>,
    ): MatchState {
        val passage = state.passage
        val justClosed = state.advancedAtNanos?.let { event.timestampNanos - it <= CHORD_WINDOW_NANOS } == true
        val steps = listOfNotNull(state.stepIndex, (state.stepIndex - 1).takeIf { justClosed })
        val sounding =
            steps.flatMap {
                ChordFit.spansIn(
                    passage,
                    passage.steps[it].onsetTicks,
                    passage.steps.getOrNull(it + 1)?.onsetTicks,
                )
            }
        val fitting = sounding.filter { ChordFit.fitsSpan(passage, event.note.number, it) }
        if (sounding.isNotEmpty() &&
            fitting.isEmpty()
        ) {
            events += WrongNote(event.timestampNanos, state.stepIndex, event.note)
        }
        return state.copy(fitSpans = state.fitSpans + fitting)
    }

    /**
     * The chord spans that the step just played closes (every span from its onset to the next step's onset that does
     * not continue into the next step; all of them for the last step) and no left-hand note fitted: their
     * [ChordIncomplete]s are held back for the grace window (a bass note may still follow the melody), in span order.
     */
    private fun unfittedSpans(state: MatchState): List<Int> {
        val passage = state.passage
        if (!passage.freeLeftHand) return emptyList()
        val onset = passage.steps[state.stepIndex].onsetTicks
        val nextOnset = passage.steps.getOrNull(state.stepIndex + 1)?.onsetTicks
        val continuing = nextOnset?.let { ChordFit.spanAt(passage, it) }
        return ChordFit.spansIn(passage, onset, nextOnset).filter { it != continuing && it !in state.fitSpans }
    }

    /**
     * After the last melody step: only left-hand notes matter (they may fit the held spans). A NoteOn later than the
     * grace window ends it first and is then ignored.
     */
    private fun reduceFinishing(
        state: MatchState,
        event: NoteOn,
    ): MatchStep {
        val t = event.timestampNanos
        if (t - state.lastStepNanos > CHORD_WINDOW_NANOS) return finish(state, t)
        val events = ArrayList<MatchEvent>()
        val leftHand = event.note.number < state.split
        return MatchStep(if (leftHand) leftHandNote(state, event, events) else state, events)
    }

    /**
     * Ends the grace after the last melody step at [atNanos] (no further NoteOn came): sends the held ChordIncompletes
     * and PassageComplete. Does nothing unless the state is finishing.
     */
    public fun finish(
        state: MatchState,
        atNanos: Long,
    ): MatchStep {
        if (!state.finishing) return MatchStep(state, emptyList())
        val events = ArrayList<MatchEvent>()
        val flushed = flushPending(state, atNanos, events, true)
        events += PassageComplete(state.lastStepNanos, state.stepIndex)
        return MatchStep(flushed.copy(finishing = false, complete = true), events)
    }

    /**
     * Sends the held [ChordIncomplete]s of the spans still unfitted and the grace window has passed at [t] (or
     * [force]d); `missing` are the chord's notes in octave 3, for display. Returns the state without the held span.
     */
    private fun flushPending(
        state: MatchState,
        t: Long,
        events: MutableList<MatchEvent>,
        force: Boolean,
    ): MatchState {
        val pending = state.pendingSpans
        if (pending.isEmpty() || !(force || t - pending.first().atNanos > CHORD_WINDOW_NANOS)) return state
        pending.filter { it.span !in state.fitSpans }.forEach { events += incomplete(state, it.span, it.stepIndex, t) }
        return state.copy(pendingSpans = emptyList())
    }

    private fun incomplete(
        state: MatchState,
        span: Int,
        stepIndex: Int,
        t: Long,
    ) = ChordIncomplete(
        t,
        stepIndex,
        state.passage.chords[span]
            .tones()
            .mapTo(LinkedHashSet()) { MidiNote(OCTAVE_3 + it) },
    )

    /** Adds [event]'s note (in [stepNotes], not yet pressed) to [state]; on the step's last note, moves on. */
    private fun press(
        state: MatchState,
        stepNotes: Set<MidiNote>,
        event: NoteOn,
        events: MutableList<MatchEvent>,
    ): MatchState {
        val t = event.timestampNanos
        val pressed = state.pressed + event.note
        if (pressed != stepNotes) return state.copy(pressed = pressed, windowStartNanos = state.windowStartNanos ?: t)
        val earlier = flushPending(state, t, events, true)
        events += StepCorrect(t, state.stepIndex)
        val held = unfittedSpans(earlier).map { PendingSpan(it, state.stepIndex, t) }
        val last = state.stepIndex == state.passage.steps.lastIndex
        val done = last && held.isEmpty()
        if (done) events += PassageComplete(t, state.stepIndex)
        return earlier.copy(
            pendingSpans = held,
            stepIndex = if (last) state.stepIndex else state.stepIndex + 1,
            pressed = emptySet(),
            windowStartNanos = null,
            complete = done,
            finishing = last && !done,
            advancedAtNanos = t,
        )
    }
}

/**
 * Runs [WaitModeMatcher] over [this] for [passage]; completes right after emitting [PassageComplete]. After the last
 * melody step it waits [Tunables.CHORD_CLUSTER_MS] for a late bass note, then ends the grace by itself.
 */
public fun Flow<MidiEvent>.matchWaitMode(passage: Passage): Flow<MatchEvent> =
    if (passage.freeLeftHand) {
        withGrace(passage)
    } else {
        flow {
            var state = WaitModeMatcher.start(passage)
            emitAll(
                transformWhile { event ->
                    val result = WaitModeMatcher.reduce(state, event)
                    state = result.state
                    result.events.forEach { emit(it) }
                    !state.complete
                },
            )
        }
    }

/** [matchWaitMode] for a free-left-hand passage: it reads the input through a channel to time the grace out. */
private fun Flow<MidiEvent>.withGrace(passage: Passage): Flow<MatchEvent> =
    flow {
        coroutineScope {
            val input = produceIn(this)
            var state = WaitModeMatcher.start(passage)
            while (!state.complete) {
                val result = nextStep(state, input) ?: break
                state = result.state
                result.events.forEach { emit(it) }
            }
            input.cancel()
        }
    }

/** The step after the next event of [input]; while finishing, the grace's end when none comes; null when it ends. */
private suspend fun nextStep(
    state: MatchState,
    input: ReceiveChannel<MidiEvent>,
): MatchStep? {
    if (!state.finishing) {
        return input.receiveCatching().let {
            if (it.isClosed) null else WaitModeMatcher.reduce(state, it.getOrThrow())
        }
    }
    val received = withTimeoutOrNull(Tunables.CHORD_CLUSTER_MS.milliseconds) { input.receiveCatching() }
    return if (received == null || received.isClosed) {
        WaitModeMatcher.finish(state, state.lastStepNanos + CHORD_WINDOW_NANOS)
    } else {
        WaitModeMatcher.reduce(state, received.getOrThrow())
    }
}

/** MIDI note of C3, where a missing chord's notes are shown. */
private const val OCTAVE_3 = 48

private val CHORD_WINDOW_NANOS: Long = Tunables.CHORD_CLUSTER_MS.milliseconds.inWholeNanoseconds

/** When the last melody step was played, while finishing: its held spans all share that time. */
private val MatchState.lastStepNanos: Long get() = pendingSpans.first().atNanos
