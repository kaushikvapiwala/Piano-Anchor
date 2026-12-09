package pianoanchor.engine.matcher

import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.produceIn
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
import kotlin.time.Duration.Companion.nanoseconds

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
        val ends = state.graceEndsNanos
        return when {
            state.complete || event !is NoteOn -> MatchStep(state, emptyList())
            ends != null -> reduceFinishing(state, event, ends)
            else -> reduceNoteOn(state, event)
        }
    }

    private fun reduceNoteOn(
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
     * Ends the grace (its deadline passed, or the input ended): sends the held spans' [ChordIncomplete]s and
     * [PassageComplete], all stamped with the last melody note's time, and sets complete. Does nothing unless
     * finishing.
     */
    public fun finish(state: MatchState): MatchStep {
        val ends = state.graceEndsNanos ?: return MatchStep(state, emptyList())
        val at = ends - CHORD_WINDOW_NANOS // the last melody note's time
        val events = ArrayList<MatchEvent>()
        state.pendingSpans.forEach { events += incomplete(state, it.span, it.stepIndex, at) }
        events += PassageComplete(at, state.stepIndex)
        return MatchStep(
            state.copy(pendingSpans = emptyList(), complete = true, finishing = false, graceEndsNanos = null),
            events,
        )
    }

    /**
     * The grace after the last melody step: only a left-hand [NoteOn] up to the deadline may fit a held span (never an
     * earlier step's span); a late one ends the grace and is ignored; melody-range notes are ignored.
     */
    private fun reduceFinishing(
        state: MatchState,
        event: NoteOn,
        ends: Long,
    ): MatchStep =
        when {
            event.timestampNanos > ends -> finish(state)
            event.note.number >= state.split -> MatchStep(state, emptyList())
            else -> fitHeld(state, event, ends)
        }

    /**
     * A left-hand [event] in the grace fits the held spans it fits; one fitting only a last-step span already fitted
     * (the rest of a chord) is neutral; one fitting no last-step span is a [WrongNote]. The last held span completes.
     */
    private fun fitHeld(
        state: MatchState,
        event: NoteOn,
        ends: Long,
    ): MatchStep {
        val passage = state.passage
        val pitch = event.note.number
        val lastSpans = ChordFit.spansIn(passage, passage.steps[state.stepIndex].onsetTicks, null)
        if (lastSpans.none { ChordFit.fitsSpan(passage, pitch, it) }) {
            return MatchStep(state, listOf(WrongNote(event.timestampNanos, state.stepIndex, event.note)))
        }
        val fitted = state.pendingSpans.filter { ChordFit.fitsSpan(passage, pitch, it.span) }
        val held = state.pendingSpans - fitted.toSet()
        val next = state.copy(pendingSpans = held, fitSpans = state.fitSpans + fitted.map { it.span })
        return if (held.isNotEmpty()) {
            MatchStep(next, emptyList())
        } else {
            MatchStep(
                next.copy(complete = true, finishing = false, graceEndsNanos = null),
                listOf(PassageComplete(ends - CHORD_WINDOW_NANOS, state.stepIndex)),
            )
        }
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
     * The chord spans that the step just played closes, in span order, when no left-hand note fitted them: every span
     * in the step except one that goes on into the next step's onset (also chords starting inside a held melody note).
     * Their [ChordIncomplete]s are held back for the grace window (a bass note may still follow the melody), or sent at
     * once at the end of the passage.
     */
    private fun unfittedSpans(state: MatchState): List<Int> {
        val passage = state.passage
        if (!passage.freeLeftHand) return emptyList()
        val step = passage.steps[state.stepIndex]
        val next = passage.steps.getOrNull(state.stepIndex + 1)?.onsetTicks
        val continuing = next?.let { ChordFit.spanAt(passage, it) }
        return ChordFit.spansIn(passage, step.onsetTicks, next).filter { it != continuing && it !in state.fitSpans }
    }

    /**
     * Sends the held [ChordIncomplete]s whose span is still unfitted when the grace window has passed at [t] (or
     * [force]d); `missing` are the chord's notes in octave 3, for display. Returns the state without them.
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
        val unfitted = unfittedSpans(earlier)
        val last = state.stepIndex == state.passage.steps.lastIndex
        val holding = last && unfitted.isNotEmpty()
        if (last && !holding) events += PassageComplete(t, state.stepIndex)
        return earlier.copy(
            pendingSpans = if (last && !holding) emptyList() else unfitted.map { PendingSpan(it, state.stepIndex, t) },
            stepIndex = if (last) state.stepIndex else state.stepIndex + 1,
            pressed = emptySet(),
            windowStartNanos = null,
            complete = last && !holding,
            advancedAtNanos = t,
            finishing = holding,
            graceEndsNanos = if (holding) t + CHORD_WINDOW_NANOS else null,
        )
    }
}

/**
 * Runs [WaitModeMatcher] over [this] for [passage]; completes right after emitting [PassageComplete]. While the last
 * chord's grace is open it waits for the next event only until the grace deadline, then calls
 * [WaitModeMatcher.finish]; the input ending does the same. An upstream failure is rethrown.
 */
public fun Flow<MidiEvent>.matchWaitMode(passage: Passage): Flow<MatchEvent> {
    val upstream = this
    return flow {
        var state = WaitModeMatcher.start(passage)
        coroutineScope {
            val input = upstream.buffer(Channel.RENDEZVOUS).produceIn(this)
            var lastStamp = 0L
            while (!state.complete) {
                val ends = state.graceEndsNanos
                val received =
                    if (ends == null) {
                        input.receiveCatching()
                    } else {
                        withTimeoutOrNull((ends - lastStamp).nanoseconds) { input.receiveCatching() }
                    }
                val result =
                    when {
                        received == null -> {
                            WaitModeMatcher.finish(state)
                        }

                        received.isClosed -> {
                            // An upstream failure never gets here: it cancels this scope and is rethrown.
                            if (!state.finishing) break
                            WaitModeMatcher.finish(state)
                        }

                        else -> {
                            val event = received.getOrThrow()
                            lastStamp = event.timestampNanos
                            WaitModeMatcher.reduce(state, event)
                        }
                    }
                state = result.state
                result.events.forEach { emit(it) }
            }
            input.cancel()
        }
    }
}

/** MIDI note of C3, where a missing chord's notes are shown. */
private const val OCTAVE_3 = 48

private val CHORD_WINDOW_NANOS: Long = Tunables.CHORD_CLUSTER_MS.milliseconds.inWholeNanoseconds
