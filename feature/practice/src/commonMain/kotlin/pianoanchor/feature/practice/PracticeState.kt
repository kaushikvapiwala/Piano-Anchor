package pianoanchor.feature.practice

import pianoanchor.core.model.Band
import pianoanchor.core.model.BarRange
import pianoanchor.core.model.HintLevel
import pianoanchor.core.model.MidiNote
import pianoanchor.core.model.Passage
import pianoanchor.core.model.RunMode
import pianoanchor.core.model.ScoreNoteRef
import pianoanchor.core.model.TICKS_PER_QUARTER
import pianoanchor.engine.guidance.HintFading
import pianoanchor.engine.guidance.WrongKeyHint
import pianoanchor.engine.lesson.NoteLabels
import pianoanchor.engine.matcher.ClimbStep
import pianoanchor.engine.matcher.TempoRung
import pianoanchor.engine.matcher.countInBars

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
 * before the first click and outside a run); [clickOn] is whether the metronome clicks; [liveMarks] are the live
 * judge's verdicts so far. In a timed run [currentStep] is the cursor and only that step is [StepStatus.WAITING].
 *
 * Key hints (`docs/algorithms/guidance.md`): [hintLevel] is the level the run started at and [hintVisible] whether the
 * amber band shows on the waiting step's keys right now (the screen keeps it false until the run's level is read).
 * [mode] is practice or perform; a perform take (always on a timed rung) shows no band, marks, tags or verdict text
 * ([showsVerdicts] is false) and lights pressed keys neutrally.
 * [spotLoop] is set while the screen loops a spot of the passage (`docs/algorithms/guidance.md`): [passage] is then
 * the slice.
 * A timed run never stops at a mistake: it ends one beat after the last note and the analyser grades the take.
 * [climb] is the banner over the staff after a full run (`docs/algorithms/guidance.md`, "Ladder climb"): "Clean · 1 of
 * 3", "3 clean! Next: 70 %" or the slips line before a spot loop; the next run arms behind it. [paused] is true
 * after `Tunables.TEMPO_IDLE_TAKES_BEFORE_PAUSE` silent takes in a row: nothing arms until a key is played.
 * [finishedLadderDone] is set with [finishedAttemptId] when the top rung was clean enough times in a row.
 * [linkResumed] is true from the moment a timed run was restarted because the piano's link dropped and came back
 * (messages in the gap were lost) until the next note; the screen says why the run started over.
 *
 * Gentle feedback (`docs/algorithms/wrong-key-hint.md`): after a wrong key in wait mode [hint] says how to find the
 * expected key and [hintGlow] holds the keys that glow in the accent until played. [canListen] is true when the passage
 * can be played for the learner ([PassagePlayer]); [listening] while it does, with [demoStep] the step sounding and
 * [demoKeys] its keys. A Unit 0 passage hides the staff ([staffHidden], set by the ViewModel) and glows every next key
 * while a run is under way. [played] is true once a key was pressed in the run (the Listen button then goes). A
 * [sightReading] exercise runs in wait mode from the staff alone: the screen hides the tempo chips, the perform switch
 * and the Hint button; so does a placement piece, and so does an [unaided] run (the Use step of a lesson), which also
 * glows no next key in Unit 0. [finishedBand] is the band of the attempt that set [finishedAttemptId]. A passage with a
 * chord line ([hasChords]) shows the "Chords + click" chip; [backingOn] is whether its chords play with the click in a
 * timed run (`docs/algorithms/play-along.md`).
 *
 * The scrolling staff ([scroll]): a timed run publishes its clock anchors as [runClock] once it arms and, when it
 * ends, where it stopped (until the next run arms); [countInBeat] and [countInBeats] count the count-in up, and
 * [countInElapsedBeat] is the beat since its first click, 1-based, 0 outside it (`docs/ui/living-studio.md`).
 *
 * Memory mode ([memory], `docs/algorithms/guidance.md`): the staff shows no notes ahead of the play line, a note judged
 * correct appears where it belongs, and nothing gives the answer away (no band, letters, Hint button, first-key glow,
 * landmark line or demo). [memoryOpen] is whether the switch offers it: the piece has a clean run. [stuck] is true
 * when a Wait-rung memory run found no correct key for `Tunables.MEMORY_STUCK_MS`: the screen offers Practice.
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
    val finishedAttemptId: String? = null,
    val saveFailed: Boolean = false,
    val rung: TempoRung = TempoRung.WAIT,
    val doneRungs: Set<TempoRung> = emptySet(),
    val phase: RunPhase = RunPhase.READY,
    val beat: Int = 0,
    val clickOn: Boolean = true,
    val liveMarks: Map<ScoreNoteRef, LiveMark> = emptyMap(),
    val hintLevel: HintLevel = HintLevel.FULL,
    val hintVisible: Boolean = true,
    val mode: RunMode = RunMode.PRACTICE,
    val spotLoop: SpotLoopState? = null,
    val linkResumed: Boolean = false,
    val climb: ClimbBanner? = null,
    val paused: Boolean = false,
    val finishedLadderDone: Boolean = false,
    val hint: WrongKeyHint? = null,
    val hintGlow: Set<MidiNote> = emptySet(),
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
    val runClock: StaffScroll? = null,
    val countInElapsedBeat: Int = 0,
    val memoryOpen: Boolean = false,
    val stuck: Boolean = false,
) {
    init {
        require(steps.size == passage.steps.size) {
            "practice state has ${steps.size} step views for ${passage.steps.size} steps of \"${passage.id}\""
        }
    }

    /** Whether the passage has a chord line: the screen then offers the "Chords + click" chip. */
    val hasChords: Boolean get() = passage.chords.isNotEmpty()

    /** Whether the screen shows live verdicts (colours, timing tags, the last key's text): all but a perform take. */
    val showsVerdicts: Boolean get() = mode != RunMode.PERFORM

    /** Whether the mode switch can go to [target] now: Perform needs a timed rung, Memory a clean run of the piece. */
    public fun allows(target: RunMode): Boolean =
        when (target) {
            RunMode.PRACTICE -> true
            RunMode.PERFORM -> rung.canPerform
            RunMode.MEMORY -> memoryOpen
        }

    /** The level the key band shows at in this run: practice follows [level] on the Wait rung only, else off. */
    public fun bandLevel(level: HintLevel): HintLevel =
        if (mode == RunMode.PRACTICE) HintFading.bandLevel(level, rung) else HintLevel.OFF

    /** Whether this is a memory run: the staff hides the notes ahead and every aid is off. */
    val memory: Boolean get() = mode == RunMode.MEMORY

    /** Whether the Hint button shows: only a practice run on a passage with a staff to read, not a lesson's. */
    val showsHintButton: Boolean get() = mode == RunMode.PRACTICE && !sightReading && !unaided

    /** The keys of the waiting step, empty when no step waits. */
    val waitingNotes: Set<MidiNote>
        get() =
            steps
                .getOrNull(currentStep)
                ?.takeIf { it.status == StepStatus.WAITING }
                ?.notes
                .orEmpty()

    /**
     * Keys that glow in the accent: those a wrong key points to, in Unit 0 every next key at any hint level, and the
     * first step's keys during the count-in (at any hint level, but not in a sight-reading, unaided, perform or memory
     * run, which give no aids).
     */
    val glowKeys: Set<MidiNote>
        get() {
            val first =
                if (countInBeat != null && givesAids) {
                    passage.steps.first().pitches
                } else {
                    emptySet()
                }
            return (if (glowsNextKey && underway) hintGlow + waitingNotes else hintGlow) + first
        }

    /** Whether the run gives aids: a practice run that is not a sight-reading exercise or an unaided run. */
    private val givesAids: Boolean get() = mode == RunMode.PRACTICE && !sightReading && !unaided

    /** Unit 0 glows every next key, unless the run is [unaided] (a lesson's Use step) or shows no aids. */
    public val glowsNextKey: Boolean get() = staffHidden && mode == RunMode.PRACTICE && !unaided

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

    /** The 1-based beat of the count-in bar now (both bars of a two-bar count-in count from 1), null outside it. */
    val countInBeat: Int? get() = beat.takeIf { phase == RunPhase.COUNT_IN && it > 0 }

    /** Beats the count-in lasts at the rung's tempo ([countInBars] bars); 0 in wait mode, which has none. */
    val countInBeats: Int
        get() = rung.bpm(passage)?.let { countInBars(it) * passage.timeSignature.beats } ?: 0

    /**
     * Where the scrolling staff is: sliding to the waiting step in wait mode and while the passage plays for the
     * learner, on the run's clock once a timed run is armed (and where it stopped after), else ready before it.
     */
    val scroll: StaffScroll
        get() {
            val bpm = rung.bpm(passage)
            return when {
                demoStep != null -> {
                    StaffScroll.Wait(demoStep)
                }

                bpm == null -> {
                    StaffScroll.Wait(currentStep)
                }

                else -> {
                    runClock ?: StaffScroll.Ready
                }
            }
        }

    /** Whether the Listen button shows: the run has not started and nothing is playing. */
    val showsListen: Boolean
        get() =
            canListen && !memory && !listening && !played && phase == RunPhase.READY && currentStep == 0 &&
                !saveFailed && finishedAttemptId == null && connection == PracticeConnection.CONNECTED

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

/** Where a timed run is. Wait mode stays [READY]. */
public enum class RunPhase {
    /** Arming: the run counts in by itself shortly. */
    READY,

    /** The count-in (one bar, two below 60 BPM); [PracticeState.beat] counts it. */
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

/** What the live judge made of one score note. */
public sealed interface LiveMark {
    /** On time: drawn blue. */
    public data object Correct : LiveMark

    /** Right note, [deviationMs] off its time (+ late, - early): drawn hollow orange with a tag. */
    public data class TimingOff(
        val deviationMs: Int,
    ) : LiveMark
}

/** The link to the piano during the run. */
public enum class PracticeConnection {
    /** The piano's notes arrive. */
    CONNECTED,

    /** The piano's stream ended or failed; the run is discarded. */
    DISCONNECTED,
}

/**
 * Where the scrolling staff is. [Timed] follows the frame clock: the score position is the tick at the frame's time
 * ([anchorNanos] is when the count-in's first click sounds, [startNanos] when tick 0 does, [beatNanos] one click);
 * [Wait] slides to put step [step] on the play line; [Ready] rests with the first note just inside the right edge (a
 * timed run not yet armed); [Ended] stays where a timed run stopped, score position [tick].
 */
public sealed interface StaffScroll {
    public data class Timed(
        val anchorNanos: Long,
        val startNanos: Long,
        val beatNanos: Long,
    ) : StaffScroll

    public data class Wait(
        val step: Int,
    ) : StaffScroll

    public data object Ready : StaffScroll

    public data class Ended(
        val tick: Double,
    ) : StaffScroll
}

/** The beat unit of a quarter note in a time signature (the 4 of 3/4). */
internal const val QUARTER_UNIT = 4

/** One click's length in ticks for [passage]'s time signature: a quarter for x/4, an eighth for x/8. */
internal fun ticksPerBeat(passage: Passage): Int = TICKS_PER_QUARTER * QUARTER_UNIT / passage.timeSignature.beatUnit
