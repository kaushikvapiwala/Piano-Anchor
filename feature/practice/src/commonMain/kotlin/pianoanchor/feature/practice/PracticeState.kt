package pianoanchor.feature.practice

import pianoanchor.core.model.Attempt
import pianoanchor.core.model.Band
import pianoanchor.core.model.BarRange
import pianoanchor.core.model.HintLevel
import pianoanchor.core.model.MidiDevice
import pianoanchor.core.model.MidiNote
import pianoanchor.core.model.Passage
import pianoanchor.core.model.RunMode
import pianoanchor.core.model.ScoreNoteRef
import pianoanchor.engine.Tunables
import pianoanchor.engine.guidance.WrongKeyHint
import pianoanchor.engine.lesson.ChordChangeSlip
import pianoanchor.engine.lesson.LeftHandSlip
import pianoanchor.engine.lesson.NoteLabels
import pianoanchor.engine.lesson.RestEntry
import pianoanchor.engine.matcher.ClimbStep
import pianoanchor.engine.matcher.TempoRung
import pianoanchor.engine.matcher.pulseOf

/**
 * What the wait-mode practice screen shows. [passage] is the music practised (title, rhythm and time signature for
 * the staff); [steps] mirror its steps with each step's status; [currentStep] is the
 * step the app waits for (the last one once the passage is done); [keysDown] are the keys held right now, and
 * [wrongKeys] those of them that were wrong when pressed. [flash] is
 * the last pressed key for `Tunables.KEY_FLASH_MS`; [lastKey] is the same key until the next one is pressed (the
 * key strip's "last key" text). [finishedAttemptId] is set once the completed attempt is saved: the screen then
 * goes to Results. [saveFailed] is true while a completed attempt could not be saved (the screen offers Retry and
 * Discard). [steps] has one entry per step of [passage].
 *
 * Tempo mode: [rung] is the selected rung of the tempo ladder and [doneRungs] those already played clean. [phase] is
 * where a timed run is (always [RunPhase.READY] in wait mode); [beat] is the beat in the bar for the pulse (1-based, 0
 * before the first click and outside a run; a pulse of the meter, so 1..2 in 6/8); [countInLeft] is the lead-in pulses
 * still to sound, counting the one sounding now ([countInPulses] is how many the lead-in has in all); [anchorNanos]
 * is when the written tick 0 sounds and [positionTicks] the continuous score position at the last update (negative
 * in the lead-in) for the renderer, and the run's [quarterBpm] tempo, all null outside a timed run; [clickOn] is
 * whether the metronome clicks; [liveMarks] are the live judge's verdicts so far. In a timed run [currentStep] is the cursor and only that step is [StepStatus.WAITING].
 *
 * Key hints (`docs/algorithms/guidance.md`): [hintLevel] is the level the run started at and [hintVisible] whether the
 * amber band shows on the waiting step's keys right now (the screen keeps it false until the run's level is read).
 * [mode] is practice or perform; a perform take (always on a timed rung) shows no band, marks, tags or verdict text
 * ([showsVerdicts] is false) and lights pressed keys neutrally.
 * [spotLoop] is set while the screen loops a spot of the passage (`docs/algorithms/guidance.md`): [passage] is then
 * the slice.
 * A timed run never stops at a mistake: it ends one beat after the last note and the analyser grades the take.
 * [climb] is the goal strip's change message after a full run (`docs/algorithms/guidance.md`,
 * "Ladder climb"): "Clean! 1 of 3 clean passes", "Clean at 60%. Next: 70%." or the slips line before a spot loop; the
 * next run arms behind it. [paused] is true
 * after `Tunables.TEMPO_IDLE_TAKES_BEFORE_PAUSE` silent takes in a row: nothing arms until a key is played.
 * [finishedLadderDone] is set with [finishedAttemptId] when the top rung was clean enough times in a row.
 * [linkResumed] is true from the moment a timed run was restarted because the piano's link dropped and came back
 * (messages in the gap were lost) until the next note; the screen says why the run started over.
 *
 * Gentle feedback (`docs/algorithms/wrong-key-hint.md`): after a wrong key in wait mode [hint] says how to find the
 * expected key and [hintGlow] holds the keys that glow in the accent until played. [playNow] is true for the one beat
 * after the count-in, when the screen says "Play!". [canListen] is true when the passage can be played for the learner
 * ([PassagePlayer]); [listening] while it does, with [demoStep] the step sounding and [demoKeys] its keys.
 * A Unit 0 passage hides the staff ([staffHidden], set by the ViewModel) and glows every next key while a run is
 * under way. [played] is true once a key was pressed in the run (the Listen button then goes).
 * A [sightReading] exercise runs in wait mode from the staff alone: the screen hides the tempo chips, the perform
 * switch and the Hint button; so does a placement piece, and so does an [unaided] run (the Use step of a lesson), which
 * also glows no next key in Unit 0. [finishedBand] is the band of the attempt that set
 * [finishedAttemptId]. A passage with a chord line ([hasChords]) shows the "Chords + click" chip; [backingOn] is
 * whether its chords play with the click in a timed run (`docs/algorithms/play-along.md`). A [check] is the later-day
 * rest check: a stationary score, no key band, letters or tempo choice; its Hint button makes the take aided.
 * A Today guided step repairs its slips in place (`docs/algorithms/guidance.md`, "Guided repair"): [repair] is the
 * line shown while the next take is [RunPhase.PREPARED], and [stuck] the card offered after
 * `Tunables.GUIDED_REPAIR_TRIES` loop takes in a row without a clean one.
 * The goal strip (`GoalStrip.kt`) shows on a screen that climbs or loops ([stripEligible]); [climbedFrom] are the rungs
 * the climb left upward on this screen.
 * When the piano drops, [connection] is [PracticeConnection.RECOVERING] and [recovery] names the piano waited for: the
 * partial take is discarded and the screen prepares the same passage, mode and rung once that piano is Ready again.
 */
public data class PracticeState(
    val passage: Passage,
    val steps: List<StepView>,
    val currentStep: Int = 0,
    val keysDown: Set<MidiNote> = emptySet(),
    val wrongKeys: Set<MidiNote> = emptySet(),
    val flash: KeyFlash? = null,
    val lastKey: KeyFlash? = null,
    val connection: PracticeConnection = PracticeConnection.CONNECTED,
    val recovery: Recovery? = null,
    val finishedAttemptId: String? = null,
    val saveFailed: Boolean = false,
    val rung: TempoRung = TempoRung.WAIT,
    val doneRungs: Set<TempoRung> = emptySet(),
    val phase: RunPhase = RunPhase.READY,
    val beat: Int = 0,
    val countInLeft: Int = 0,
    val anchorNanos: Long? = null,
    val quarterBpm: Int? = null,
    val countInPulses: Int = 0,
    val positionTicks: Double? = null,
    val clickOn: Boolean = true,
    val liveMarks: Map<ScoreNoteRef, LiveMark> = emptyMap(),
    val hintLevel: HintLevel = HintLevel.FULL,
    val hintVisible: Boolean = true,
    val hintNameShown: Boolean = false,
    val mode: RunMode = RunMode.PRACTICE,
    val memoryOpen: Boolean = false,
    val memoryStuck: Boolean = false,
    val spotLoop: SpotLoopState? = null,
    val linkResumed: Boolean = false,
    val climb: ClimbBanner? = null,
    val paused: Boolean = false,
    val finishedLadderDone: Boolean = false,
    val hint: WrongKeyHint? = null,
    val hintGlow: Set<MidiNote> = emptySet(),
    val playNow: Boolean = false,
    val canListen: Boolean = false,
    val listening: Boolean = false,
    val demoStep: Int? = null,
    val demoKeys: Set<MidiNote> = emptySet(),
    val staffHidden: Boolean = false,
    val played: Boolean = false,
    val sightReading: Boolean = false,
    val unaided: Boolean = false,
    val finishedBand: Band? = null,
    val noteLabels: NoteLabels? = null,
    val backingOn: Boolean = false,
    val repair: RepairBanner? = null,
    val stuck: StuckCard? = null,
    val tap: TapPhase? = null,
    val preparedStartKey: Int? = null,
    val check: Boolean = false,
    val lessonTry: Boolean = false,
    val stripEligible: Boolean = false,
    val rungsLocked: Boolean = false,
    val climbedFrom: Set<TempoRung> = emptySet(),
    val stopSheet: StopSheet? = null,
) {
    init {
        require(steps.size == passage.steps.size) {
            "practice state has ${steps.size} step views for ${passage.steps.size} steps of \"${passage.id}\""
        }
    }

    /** Whether the passage has a chord line: the screen then offers the "Chords + click" chip. */
    val hasChords: Boolean get() = passage.chords.isNotEmpty() && spotLoop == null

    /** Whether the screen shows live verdicts (colours, timing tags, the last key's text) and the Hint button. */
    val showsVerdicts: Boolean get() = mode == RunMode.PRACTICE || mode == RunMode.TAP || mode == RunMode.TAP_HOLD

    /** Whether to hide the score and its cues until the learner recalls a note. */
    val memory: Boolean get() = mode == RunMode.MEMORY

    /**
     * Whether the Hint button shows: a manual hint is allowed (not in Perform or Memory, sight-reading, unaided or tap
     * runs) and tapping it adds a cue to a waiting step that is being played: not during the lead-in, not once the
     * key glows by itself (Unit 0) or the band and the note name already show. Faded to Off, it shows.
     */
    val showsHintButton: Boolean
        get() {
            val allowed = (mode == RunMode.PRACTICE || check) && !sightReading && !unaided && tap == null
            val cueMissing = !(glowsNextKey && underway) && !(hintVisible && hintNameShown)
            return allowed && underway && waitingNotes.isNotEmpty() && cueMissing
        }

    /** Whether a mode is selectable for this take. */
    internal fun allows(mode: RunMode): Boolean =
        when (mode) {
            RunMode.PRACTICE -> true
            RunMode.PERFORM -> rung.canPerform
            RunMode.MEMORY -> memoryOpen && !unaided && !staffHidden && !sightReading
            RunMode.TAP, RunMode.TAP_HOLD -> false
        }

    /** The keys of the waiting step, empty when no step waits. */
    val waitingNotes: Set<MidiNote>
        get() =
            if (tap != null) {
                emptySet()
            } else {
                steps
                    .getOrNull(currentStep)
                    ?.takeIf { it.status == StepStatus.WAITING }
                    ?.notes
                    .orEmpty()
            }

    /**
     * The finger of each waiting key while the hint shows (`docs/algorithms/guidance.md`): none once faded, in a
     * Perform or Memory take, in an unaided run, or for a note the passage gives no finger.
     */
    internal val visibleFingers: Map<MidiNote, Int>
        get() {
            if (!hintVisible || !fingersAllowed) return emptyMap()
            val step = passage.steps.getOrNull(currentStep) ?: return emptyMap()
            val waiting = waitingNotes
            return step.notes
                .filter { it.pitch in waiting }
                .mapNotNull { n -> n.finger?.let { n.pitch to it } }
                .toMap()
        }

    /**
     * The fingers drawn above the lane's blocks, by step, low key first: every step still to play at Full, only the
     * waiting step's once the hint shows at Delayed or Off. Same limits as [visibleFingers].
     */
    internal val laneFingers: Map<Int, List<Int>>
        get() {
            if (!hintVisible || !fingersAllowed) return emptyMap()
            val to = if (hintLevel == HintLevel.FULL) passage.steps.size else currentStep + 1
            return (currentStep until to)
                .filter { steps.getOrNull(it)?.status != StepStatus.DONE }
                .mapNotNull { i ->
                    val fingers =
                        passage.steps
                            .getOrNull(i)
                            ?.notes
                            ?.sortedBy { it.pitch.number }
                            ?.mapNotNull { it.finger }
                            .orEmpty()
                    fingers.takeIf { it.isNotEmpty() }?.let { i to it }
                }.toMap()
        }

    private val fingersAllowed: Boolean get() = showsVerdicts && !unaided && tap == null

    /** Keys that glow in the accent: those a wrong key points to and, in Unit 0, every next key at any hint level. */
    val glowKeys: Set<MidiNote> get() = if (glowsNextKey && underway) hintGlow + waitingNotes else hintGlow

    /** Unit 0 glows every next key, unless the run is [unaided] (a lesson's Use step) or shows no verdicts. */
    private val glowsNextKey: Boolean get() = staffHidden && showsVerdicts && !unaided

    /** Whether a run is reading the piano: wait mode when not listening, a timed run once the cursor moves. */
    private val underway: Boolean get() = !listening && (rung == TempoRung.WAIT || phase == RunPhase.PLAYING)

    /** The steps as the staff draws them: while the passage plays for the learner the cursor follows the sound. */
    val shownSteps: List<StepView>
        get() {
            val playing = demoStep ?: return steps
            return steps.mapIndexed { i, step ->
                step.copy(
                    status =
                        when {
                            i < playing -> StepStatus.DONE
                            i == playing -> StepStatus.WAITING
                            else -> StepStatus.UPCOMING
                        },
                )
            }
        }

    /**
     * Whether the prompt "Play each note as it reaches the plum line." shows: on a staff or note lane in a timed run
     * from before it arms until the first written onset (never in Wait, nor on the Tap cue or slips view).
     */
    val showsLinePrompt: Boolean
        get() =
            !memory && rung != TempoRung.WAIT && !listening &&
                tap !is TapPhase.Cue && tap !is TapPhase.Slips &&
                when (phase) {
                    RunPhase.READY, RunPhase.PREPARED, RunPhase.COUNT_IN -> true
                    RunPhase.PLAYING -> (positionTicks ?: 0.0) < passage.steps.first().onsetTicks
                    else -> false
                }

    /** The lead-in as the note lane shows it; null outside a timed lead-in of a run with no staff. */
    internal val countInView: CountInView?
        get() =
            if (staffHidden && phase == RunPhase.COUNT_IN && countInLeft > 0) {
                CountInView(
                    click = countInPulses - countInLeft + 1,
                    clicks = countInPulses,
                    beatsLeftInBar = (countInLeft - 1) % pulseOf(passage.timeSignature).perBar + 1,
                )
            } else {
                null
            }

    /** Whether the Listen button shows: the run has not started and nothing is playing. */
    val showsListen: Boolean
        get() =
            !memory && tap == null && canListen && !listening && !played && phase == RunPhase.READY &&
                currentStep == 0 && !saveFailed && finishedAttemptId == null &&
                connection == PracticeConnection.CONNECTED

    public companion object {
        /** The state before the first note of [passage]: its first step waiting, the rest upcoming. */
        public fun start(passage: Passage): PracticeState =
            PracticeState(
                passage = passage,
                steps =
                    passage.steps.mapIndexed { i, step ->
                        StepView(step.pitches, if (i == 0) StepStatus.WAITING else StepStatus.UPCOMING)
                    },
            )
    }
}

/**
 * A spot loop of [bars]: [cleanLoops] CLEAN loops in a row so far, the [lastLoop] result (null before the first loop
 * ends) and, once the target is reached, [offerFull] (the card that offers the whole piece). [fullRung] is the rung
 * the run that started the loop was on: "Play it" plays the full passage there. An [auto] loop is one the screen
 * started itself after a practice run with slips: on reaching the target it plays the whole piece again by itself
 * (a banner, then the run) instead of offering the card.
 */
public data class SpotLoopState(
    val bars: BarRange,
    val fullRung: TempoRung,
    val cleanLoops: Int = 0,
    val lastLoop: LoopResult? = null,
    val offerFull: Boolean = false,
    val auto: Boolean = false,
)

/** Whether the clean streak has reached the target that ends a loop. */
internal val SpotLoopState.reachedTarget: Boolean get() = cleanLoops >= Tunables.SPOT_LOOP_CLEAN_TARGET

/** Counts the saved loop [attempt] in the clean streak; [offerFull] shows the "bars are clean" card at the target. */
internal fun PracticeState.withLoopCounted(
    attempt: Attempt,
    offerFull: Boolean,
): PracticeState {
    val loop = checkNotNull(spotLoop)
    val clean = attempt.band == Band.CLEAN
    val counted = loop.copy(cleanLoops = if (clean) loop.cleanLoops + 1 else 0)
    val result = LoopResult(clean, attempt.wrongNotes, attempt.incompleteChords)
    return copy(
        saveFailed = false,
        spotLoop = counted.copy(lastLoop = result, offerFull = counted.reachedTarget && offerFull),
    )
}

/** How a finished spot loop went: [clean], else its [wrongNotes] and [incompleteChords]. */
public data class LoopResult(
    val clean: Boolean,
    val wrongNotes: Int,
    val incompleteChords: Int,
)

/** One step of the passage on the staff: its [notes] and where the learner is relative to it. */
public data class StepView(
    val notes: Set<MidiNote>,
    val status: StepStatus,
)

/** A step's place in the run. */
public enum class StepStatus {
    /** Played correctly. */
    DONE,

    /** The step the app waits for. */
    WAITING,

    /** Still to come. */
    UPCOMING,
}

/**
 * A pressed [note] and whether it was [correct] (part of the step the app waited for; in a timed run the right note,
 * early or late). [deviationMs] is how far off time a correct timed note was (+ late, - early), null when on time or
 * in wait mode.
 */
public data class KeyFlash(
    val note: MidiNote,
    val correct: Boolean,
    val deviationMs: Int? = null,
)

/** Clears feedback from the previous take and keeps controls and practice context. */
internal fun PracticeState.resetForRun(
    passage: Passage,
    rung: TempoRung,
    mode: RunMode = this.mode,
    canListen: Boolean = this.canListen,
    unaided: Boolean = this.unaided,
    climb: ClimbBanner? = null,
): PracticeState =
    PracticeState.start(passage).copy(
        rung = rung,
        mode = mode,
        doneRungs = doneRungs,
        memoryOpen = memoryOpen || mode == RunMode.MEMORY,
        clickOn = clickOn,
        backingOn = backingOn,
        spotLoop = spotLoop,
        canListen = canListen,
        sightReading = sightReading,
        lessonTry = lessonTry,
        unaided = unaided,
        staffHidden = staffHidden,
        // Hidden until loadHints reads the previous takes, so a slow store can't flash the band.
        hintVisible = false,
        climb = climb,
        noteLabels = noteLabels,
        check = check,
        stripEligible = stripEligible,
        rungsLocked = rungsLocked,
        climbedFrom = climbedFrom,
    )

/** Where the "Back to ..." button of the Stop sheet goes: the origin of the practice screen. */
public enum class StopExit { LESSON, TODAY, SONGS, BACK }

/** The sheet after Stop: where Back goes and whether a skip is offered. */
public data class StopSheet(
    val exit: StopExit,
    val canSkip: Boolean,
)

/** Where a timed run is. Wait mode stays [READY]. */
public enum class RunPhase {
    /** Arming: the run counts in by itself shortly. */
    READY,

    /** A guided take was saved; the next timed take waits for an explicit start input (pedal or Start). */
    PREPARED,

    /** The one-bar count-in; [PracticeState.beat] counts it. */
    COUNT_IN,

    /** The cursor moves with the clock. */
    PLAYING,

    /** The run is over (graded, saved or waiting for a retry). */
    FINISHED,
}

/**
 * The banner over the staff for [step] (an [ClimbStep.Again], [ClimbStep.Up] or [ClimbStep.FixSpot]); [bpm] is the
 * tempo it names (the next rung's, the same rung's or the loop's), null on the Wait rung. With [wholeAgain] (the
 * loop's bars) the banner
 * says those bars are clean and the whole piece plays again; a tap keeps looping.
 */
public data class ClimbBanner(
    val step: ClimbStep,
    val bpm: Int?,
    val wholeAgain: BarRange? = null,
)

/** The line of a prepared guided repair take; [percent] is the rung the take is at. */
public sealed interface RepairBanner {
    public val percent: Int

    /** "Slips in bars 5–6. Loop them at 60 %." */
    public data class Slips(
        val bars: BarRange,
        override val percent: Int,
        val rest: RestEntry? = null,
        val left: LeftHandSlip? = null,
        val chord: ChordChangeSlip? = null,
    ) : RepairBanner

    /** The left-hand loop is clean. Rejoin both hands on the same bars. */
    public data class BothHands(
        override val percent: Int,
    ) : RepairBanner

    /** "Bars 5–6 clean. The whole piece again at 70 %." */
    public data class WholePiece(
        val bars: BarRange,
        override val percent: Int,
    ) : RepairBanner

    /** "One more at 70 %." */
    public data class OneMore(
        override val percent: Int,
    ) : RepairBanner

    /** "FP-30X is back." The piano dropped and returned: the same take is prepared for a fresh start. */
    public data class PianoBack(
        val name: String,
        override val percent: Int,
    ) : RepairBanner
}

/**
 * The card after too many failed loop takes: a loop one rung [slower] (null at Wait) or Finish for now, which ends the
 * step on the last loop take ([attemptId], graded [band]).
 */
public data class StuckCard(
    val slower: TempoRung?,
    val attemptId: String,
    val band: Band,
)

/** Release outcome of a tap-and-hold step. */
public enum class ReleaseKind { HELD, SHORT, LONG }

/** What the live judge made of one score note. */
public sealed interface LiveMark {
    /** On time: drawn blue. */
    public data object Correct : LiveMark

    /** Right note, [deviationMs] off its time (+ late, - early): drawn hollow orange with a tag. */
    public data class TimingOff(
        val deviationMs: Int,
    ) : LiveMark

    /** Hold-run release verdict ([kind]): tagged "Held" (blue), "Short" or "Long" (orange). */
    public data class Release(
        val kind: ReleaseKind,
        val onsetOff: Boolean = false,
    ) : LiveMark
}

/** A live tag above a score notehead: [text] and whether it marks an [ok] release ("Held"). */
internal data class LiveTag(
    val text: String,
    val ok: Boolean,
)

/** The link to the piano during the run. */
public enum class PracticeConnection {
    /** The piano's notes arrive. */
    CONNECTED,

    /** The piano dropped mid-run: the take is discarded and the screen waits for the same piano ([Recovery]). */
    RECOVERING,

    /** The piano's stream ended or failed and the screen cannot recover (it opened with no Ready piano). */
    DISCONNECTED,
}

/**
 * While [PracticeConnection.RECOVERING]: the [device] waited for, whether the banner offers "Open Pianos" yet and
 * whether the wait has lasted long enough for the reconnect [dialog] (`Tunables.RECONNECT_DIALOG_DELAY_MS`).
 */
public data class Recovery(
    val device: MidiDevice,
    val offerPianos: Boolean,
    val dialog: Boolean = false,
    /** A "Reconnect now" attempt is running: the dialog's button is disabled. */
    val reconnecting: Boolean = false,
)

/**
 * Where the listen-and-tap step stands before the first timed take (`docs/algorithms/tempo-judge.md`, "Tap runs").
 */
public sealed interface TapPhase {
    /** Offered before the count-in starts: "Tap the rhythm on any key" (or "Tap and hold each note" when [hold]). */
    public data class Cue(
        val hold: Boolean = false,
    ) : TapPhase

    /** Playing the phrase's rhythm once on a single pitch with the click before counting in. */
    public data object Listening : TapPhase

    /**
     * Counting in or tapping on any key ([hold] is true for tap-and-hold; [extraInRest] flags an extra tap
     * during a rest).
     */
    public data class Tapping(
        val hold: Boolean = false,
        val extraInRest: Boolean = false,
    ) : TapPhase

    /**
     * The tap take had slips: [firstTimingOff] is the first early or late onset, [missed] the count of missed onsets,
     * [extrasInRest] the count of extra taps during rests, [firstReleaseOff] the first short or long release in a
     * [hold] run.
     */
    public data class Slips(
        val firstTimingOff: TapTimingOff? = null,
        val missed: Int = 0,
        val extrasInRest: Int = 0,
        val firstReleaseOff: TapReleaseOff? = null,
        val hold: Boolean = false,
    ) : TapPhase
}

/** The first early or late onset in a tap run: [step] is 0-based and [deviationMs] is played minus expected. */
public data class TapTimingOff(
    val step: Int,
    val deviationMs: Long,
)

/** The first short or long release in a tap-and-hold run: [step] is 0-based and [short] is true when early. */
public data class TapReleaseOff(
    val step: Int,
    val short: Boolean,
)

/** The lead-in as the lane shows it: [click] of [clicks] has sounded; [beatsLeftInBar] is the ring's number. */
internal data class CountInView(
    val click: Int,
    val clicks: Int,
    val beatsLeftInBar: Int,
)
