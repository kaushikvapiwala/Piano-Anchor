package pianoanchor.feature.practice

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.datetime.TimeZone
import pianoanchor.core.model.Attempt
import pianoanchor.core.model.Band
import pianoanchor.core.model.BarRange
import pianoanchor.core.model.ControlChange
import pianoanchor.core.model.InputOpened
import pianoanchor.core.model.LinkDropped
import pianoanchor.core.model.LinkResumed
import pianoanchor.core.model.MatchEvent
import pianoanchor.core.model.MidiDevice
import pianoanchor.core.model.MidiDeviceUnavailableException
import pianoanchor.core.model.MidiEvent
import pianoanchor.core.model.MidiNote
import pianoanchor.core.model.MidiTransport
import pianoanchor.core.model.NoteOff
import pianoanchor.core.model.NoteOn
import pianoanchor.core.model.Passage
import pianoanchor.core.model.RhythmPrep
import pianoanchor.core.model.RunMode
import pianoanchor.core.model.ScoreNoteRef
import pianoanchor.core.model.StorageUnavailableException
import pianoanchor.core.model.Strictness
import pianoanchor.core.model.StrictnessProfile
import pianoanchor.core.model.SysEx
import pianoanchor.core.model.WrongNote
import pianoanchor.core.ports.AttemptRepositoryPort
import pianoanchor.core.ports.CalibrationRepositoryPort
import pianoanchor.core.ports.ClockPort
import pianoanchor.core.ports.MetronomePort
import pianoanchor.core.ports.MidiInputPort
import pianoanchor.core.ports.MidiOutputPort
import pianoanchor.core.ports.SettingsRepositoryPort
import pianoanchor.core.ports.TonePort
import pianoanchor.engine.Tunables
import pianoanchor.engine.analysis.PlayedNotes
import pianoanchor.engine.analysis.releasesAllKeys
import pianoanchor.engine.content.Curriculum
import pianoanchor.engine.content.Skills
import pianoanchor.engine.grading.Grader
import pianoanchor.engine.guidance.WeakSpot
import pianoanchor.engine.guidance.slice
import pianoanchor.engine.guidance.wrongKeyHint
import pianoanchor.engine.learner.LearnerModel
import pianoanchor.engine.lesson.ChordChange
import pianoanchor.engine.lesson.ChordChangeSlip
import pianoanchor.engine.lesson.LeftHandPulse
import pianoanchor.engine.lesson.LeftHandSlip
import pianoanchor.engine.lesson.NoteLabels
import pianoanchor.engine.lesson.NoteLabelsUseCase
import pianoanchor.engine.lesson.RestEntries
import pianoanchor.engine.lesson.RestEntry
import pianoanchor.engine.matcher.ClickSchedule
import pianoanchor.engine.matcher.ClimbStep
import pianoanchor.engine.matcher.GuidedNext
import pianoanchor.engine.matcher.GuidedRepair
import pianoanchor.engine.matcher.LadderClimb
import pianoanchor.engine.matcher.LiveVerdict
import pianoanchor.engine.matcher.MatchState
import pianoanchor.engine.matcher.RunTimebase
import pianoanchor.engine.matcher.TempoJudge
import pianoanchor.engine.matcher.TempoRung
import pianoanchor.engine.matcher.WaitModeMatcher
import pianoanchor.engine.matcher.pulseBpm
import pianoanchor.engine.midi.PedalPresses
import pianoanchor.engine.midi.PianoAutoConnect
import pianoanchor.engine.midi.SUSTAIN_CONTROLLER
import pianoanchor.engine.midi.awaitSamePiano
import pianoanchor.engine.midi.measureLinkLatencyNanos
import pianoanchor.engine.midi.pedalListening
import pianoanchor.engine.midi.ready
import pianoanchor.engine.playalong.Backing
import pianoanchor.engine.profile
import pianoanchor.engine.sight.SightReadingGenerator
import kotlin.math.abs
import kotlin.time.Clock
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.nanoseconds
import kotlin.time.Instant

/**
 * Practice of [passage] on [device]. Wait mode follows the piano's notes with [WaitModeMatcher]; a timed rung
 * ([selectRung]) arms itself (the link delay is measured, then after `Tunables.TEMPO_AUTO_START_DELAY_MS` it counts
 * in one bar with [metronome]), then moves the cursor with [time] and judges each note live ([TempoJudge]). A wrong or
 * missed note never stops the run: it ends one beat after the last note. It shows progress and the live keys, and
 * when the run is done grades it ([Grader]) and saves it to [attempts] with its played notes. A run that ends early
 * (disconnect, [restart], [selectRung], leaving the screen) is discarded. When the store is unavailable
 * the graded attempt is kept with [PracticeState.saveFailed] until [retrySave] or [discardRun]. [clock] gives the
 * attempt's start time (at the first note); [learner] records each saved attempt as a cold check on the learner day
 * ([zone]); [newId] the attempt's id; [settings] keeps whether the metronome clicks: it seeds
 * [PracticeState.clickOn] and [toggleClick] writes it back (a store that fails leaves the choice in force for this
 * screen only); [noteLabels] gives the strip's letters ([PracticeState.noteLabels] stays null until it has read them).
 *
 * A timed run subtracts the piano's link delay from played times (`docs/algorithms/latency-calibration.md`): the
 * offset a tap calibration stored in [calibration], else the one [measureLinkLatencyNanos] finds over [output] before
 * the run opens the input (measured once per ViewModel), else the default of the piano's transport. Wait mode
 * measures nothing. The attempt records the offset used.
 * The ViewModel starts on [initialRung] (wait mode by default) in [initialMode] (practice by default); a
 * spot loop starts one rung below [initialRung]. A spot loop's [passage] is a slice of the piece [pieceId]; its
 * attempts are saved under [pieceId] with [spot] set, so a spot loop must name its piece (else
 * [IllegalArgumentException]).
 *
 * [selectMode] switches between practice and perform (`docs/algorithms/guidance.md`). A perform run needs a timed
 * rung: no hint ever shows, the live verdicts (marks, tags, the key strip's text, wrong-key colours) stay hidden, and
 * the attempt is saved as [RunMode.PERFORM] with `hintShown` false. WAIT always practises.
 *
 * With a [player] the passage plays once, at its written tempo, before the first run of a passage never played
 * (hear it first; [skipListening] stops it) and again on [listen] while no run is under way. A wrong key in wait mode
 * sets [PracticeState.hint] and the glow keys (`docs/algorithms/wrong-key-hint.md`).
 *
 * A sight-reading [passage] (its id parses with `SightReadingGenerator.parse`) always practises in wait mode from the
 * staff alone: hint level OFF, no Hint button, no hear-first or Listen, no tempo rungs or perform mode, whatever
 * [initialRung] and [initialMode] say. The wrong-key line still shows.
 *
 * A [placement] run (a piece of the onboarding's placement test, `docs/algorithms/learner-model.md`) runs the same
 * way, and its attempt is saved as usual but records no skill review, passed or failed: the onboarding places the
 * skills of the passed units itself, which only works for skills with no state yet.
 * [PracticeState.finishedBand] is the band of the saved attempt.
 *
 * An [unaided] run (the whole-passage wait-mode run of a lesson's Use step, `docs/course/beginner-course.md`,
 * "Mastery"; a timed rung or spot loop keeps its hints) has hint level OFF whatever the passage's history says: no key
 * band, no Unit 0 glow of the next key, no Hint button. The wrong-key line still
 * shows (it is feedback, not a hint), and the attempt is saved with `hintShown` false, so a clean run passes the
 * concept.
 *
 * A passage with a chord line shows the "Chords + click" chip ([toggleBacking]). With the backing on, a timed run plays
 * [Backing.tones] through [backingTone] (the speaker, never the piano input) so that its first tone lands on bar 1
 * beat 1, one count-in bar after the click starts (`docs/algorithms/play-along.md`). Every restart of the run cancels
 * the backing and plays it again with the new count-in; the end of the run, leaving and turning the chip off stop it.
 * [initialBacking] is the play-along step's: backing on, and a wait-mode start moves to the slowest timed rung.
 *
 * The tempo ladder climbs on this screen (`docs/algorithms/guidance.md`, "Ladder climb"): after a saved full practice
 * or perform run [LadderClimb] says what follows, and the run does not finish: a clean run arms the same rung again
 * ("Clean! 1 of 3 clean passes") or, after `Tunables.LADDER_CLEAN_RUNS` in a row, the next rung
 * ([PracticeState.climb] is the goal strip's change message; it stays until the next run's first judged or accepted
 * note, or Start). A practice run with slips banners the worst
 * bars, then loops them in place one rung slower; once the loop is clean it banners and plays the whole piece again at
 * the rung it left, each behind a banner with the next run already armed. [PracticeState.finishedAttemptId] is set
 * only when Results should open: a perform run with slips,
 * a run with slips and no bars to loop, a top rung clean enough times, a run that does not climb (sight-reading,
 * placement, an unaided run, the play-along step, a spot loop that was opened with its bars, or [climbs] false for
 * a session step, which ends on Results with Continue, except that a guided timed take with slips is repaired in place
 * as `GuidedRepair` says). The slips of a take are graded like any other; a take with no key in it is not saved and
 * arms again (a guided prepared take waits for the pedal or Start again), and after
 * `Tunables.TEMPO_IDLE_TAKES_BEFORE_PAUSE` of them in a row the screen pauses ([PracticeState.paused]) until a key is
 * played. The slips of a practice run are analysed on [analysisDispatcher], off the main thread.
 *
 * A screen opened while [autoConnect] says [device] is Ready recovers from a drop (`docs/protocols/ble-midi.md`,
 * "Resume after a drop"): the partial take is discarded unsaved, [PracticeState.connection] becomes
 * [PracticeConnection.RECOVERING] and the screen waits, with no reader open, until [autoConnect] says the same piano is
 * Ready again. It then prepares the same passage, mode and rung (a timed rung behind the pedal or Start, a Wait rung
 * ready for its first note) and a fresh count-in follows. The guided-repair counters and the spot loop are kept.
 * Without [autoConnect] (or a Ready [device] at the start) a drop ends in [PracticeConnection.DISCONNECTED].
 */
@Suppress("TooManyFunctions", "LargeClass") // ViewModel coordinating WaitRun, TimedRun, TapController, climb & repair.
public class PracticeViewModel(
    private val device: MidiDevice,
    passage: Passage,
    private val input: MidiInputPort,
    output: MidiOutputPort,
    private val attempts: AttemptRepositoryPort,
    calibration: CalibrationRepositoryPort,
    private val metronome: MetronomePort,
    private val time: ClockPort,
    private val clock: Clock,
    private val learner: LearnerModel,
    private val zone: TimeZone,
    private val settings: SettingsRepositoryPort,
    private val noteLabels: NoteLabelsUseCase,
    initialRung: TempoRung = TempoRung.WAIT,
    initialMode: RunMode = RunMode.PRACTICE,
    spot: BarRange? = null,
    private val player: PassagePlayer? = null,
    private val pieceId: String = passage.id,
    private val placement: Boolean = false,
    private val unaided: Boolean = false,
    private val backingTone: TonePort? = null,
    initialBacking: Boolean = false,
    private val climbs: Boolean = true,
    private val guidedStep: Boolean = false,
    private val check: Boolean = false,
    private val lessonTry: Boolean = false,
    private val autoConnect: PianoAutoConnect? = null,
    private val rhythmPrep: RhythmPrep = RhythmPrep.NONE,
    private val analysisDispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val newId: () -> String,
) : ViewModel() {
    /** The passage in play: the piece, or the slice of a spot loop (which can start and end in place). */
    private var passage: Passage = passage
    private var needsTap = lessonTry && rhythmPrep == RhythmPrep.TAP
    private var leftHandLoop = false
    private val chordPilot = lessonTry && Skills.G_AND_F_CHORDS.id in passage.skills
    private val handsPilot = lessonTry && Skills.HANDS_TOGETHER_HELD.id in passage.skills
    private val restPilot = lessonTry && Skills.GRAND_STAFF_TURNS_RESTS.id in passage.skills

    /** The bars of the spot loop in play, null for a whole-passage run. */
    private var spot: BarRange? = spot

    /** The whole passage while a loop the screen started itself is in play: the run it goes back to. */
    private var wholePassage: Passage? = null

    /**
     * Whether the run is plain: a sight-reading exercise (`docs/algorithms/sight-reading.md`) or a placement piece.
     * Both are played in wait mode from the staff alone, with no hint, hear-first or Listen.
     */
    private val plain = placement || SightReadingGenerator.parse(passage.id) != null

    /**
     * Whether no hint shows in the run now: a plain run, or the whole-passage wait-mode run of a lesson's Use step
     * ([unaided]; a timed rung or a spot loop opened from it keeps its hints).
     */
    private val noHints: Boolean get() = plain || check || mutableState.value.unaided || mutableState.value.memory

    /** Whether this is the play-along step: the passage has chords to play and a speaker to play them on. */
    private val playsAlong = initialBacking && passage.chords.isNotEmpty() && spot == null && backingTone != null

    private val mutableState =
        MutableStateFlow(
            PracticeState
                .start(passage)
                .copy(
                    spotLoop = spot?.let { SpotLoopState(it, initialRung) },
                    staffHidden = isUnitZero(passage),
                    sightReading = plain,
                    lessonTry = lessonTry,
                    unaided = unaided && spot == null && initialRung == TempoRung.WAIT,
                    backingOn = playsAlong,
                    check = check,
                    stripEligible =
                        (climbs || guidedStep || lessonTry || spot != null) && !plain && !check && !playsAlong,
                    rungsLocked = guidedStep || lessonTry,
                    noteLabels = NoteLabels().takeIf { check },
                ),
        )
    public val state: StateFlow<PracticeState> = mutableState.asStateFlow()

    private val guidedRunStart = GuidedRunStart(settings)

    /** True when a fresh sustain tap can start a prepared guided run (the piano's reader is open, `InputOpened`). */
    public val canStartPreparedRunWithPedal: StateFlow<Boolean> =
        guidedRunStart.pedalHint(state).stateIn(viewModelScope, SharingStarted.Eagerly, false)

    /** The assigned Start key while it can safely start the prepared take. */
    public val preparedStartKey: StateFlow<Int?> =
        guidedRunStart.keyHint(state).stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private var run: Job? = null

    /** Whether a drop can be waited out: the screen opened on the piano [autoConnect] had Ready. */
    private val recoverable =
        autoConnect
            ?.state
            ?.value
            ?.ready
            ?.id == device.id

    /** The wait for the dropped piano, while [PracticeConnection.RECOVERING] and no Pianos screen is on top. */
    private var recovery: Job? = null

    /** A "Reconnect now" attempt ([reconnectNow]), while one runs. */
    private var reconnect: Job? = null

    /** The Wait run that was playing when the piano dropped, with its notes matched so far; null if none had been. */
    private var droppedWait: WaitRun? = null

    /** Whether the drop being waited out was a listen-and-tap run's: the screen then returns to the Tap cue. */
    private var tapDropped = false
    private val linkLatency = PracticeLinkLatency(device, calibration, input, output, time)
    private var flashTimer: Job? = null

    /** The passage playing for the learner, if any. */
    private val demo =
        PracticeDemo(viewModelScope, mutableState, player, attempts, pieceId, spot == null && !plain && !check)

    /** The graded attempt whose save failed, until it is saved or discarded; null while a retry runs. */
    private var unsaved: Attempt? = null

    /** True once the learner toggled the click here: the stored choice, if read later, no longer applies. */
    private var clickToggled = false

    private val hints = PracticeHints(viewModelScope, mutableState, HintHistory(attempts, pieceId)) { noHints }
    private val memory = PracticeMemory(viewModelScope, mutableState)
    private val records = PracticeRecords(attempts, learner, zone, pieceId, placement)

    /** The strictness profile runs are judged and graded with, read from the settings when the screen opens. */
    private var strictness: StrictnessProfile = Strictness.STANDARD.profile()

    /** The click pattern of the timed run in progress, null outside one. */
    private var pattern: ClickSchedule? = null

    /** The chords of the timed run in progress, null outside one or when the backing is off. */
    private var backing: Job? = null

    /** Clean full runs in a row on this rung and mode; a slip, a rung or a mode change starts it again. */
    private var cleanInARow = 0

    /** Silent timed takes in a row; a key, a rung or a mode change starts it again. */
    private var idleTakes = 0

    /** Whether the run being settled was the top rung's last clean one: Results say "Ladder done". */
    private var ladderDone = false

    /** Guided repair loop takes in a row without a clean one; a clean one, a rung or mode change starts it again. */
    private var failedLoops = 0

    /** The guided take armed now (its rung and banner): a take that can't count is prepared again, never self-armed. */
    private var preparedTake: Pair<TempoRung, RepairBanner?>? = null

    private val tapController =
        PracticeTapController(
            device = device,
            passage = passage,
            pieceId = pieceId,
            spot = spot,
            plain = plain,
            rhythmPrep = rhythmPrep,
            input = input,
            player = player,
            attempts = attempts,
            metronome = metronome,
            time = time,
            clock = clock,
            state = mutableState,
            linkLatency = linkLatency,
            hints = hints,
            guidedRunStart = guidedRunStart,
            newId = newId,
            callbacks =
                PracticeTapController.TapCallbacks(
                    onKeyPressedInRun = ::keyPressedInRun,
                    onPressKey = { note, flash -> pressKey(note, flash) },
                    onUpdateKeys = ::updateKeys,
                    onPatternChange = { pattern = it },
                    onSaveFailed = { attempt -> settle(attempt, saved = false) },
                    onCleanTap = ::afterCleanTap,
                    onDropped = { dropped(tap = true) },
                ),
        )

    init {
        require(spot == null || pieceId != passage.id) { "a spot loop needs the id of its piece" }
        // First, so the letters are usually read before the first content frame.
        // Letters the keys as the learner's setting and progress say; the strip shows none until this has read them.
        viewModelScope.launch {
            // A check shows no letters (`NoteNameRule` names none), whatever the learner's setting.
            if (!check) {
                noteLabels.load().let { labels ->
                    mutableState.update { it.copy(noteLabels = labels) }
                }
            }
        }
        viewModelScope.launch { refreshDoneRungs() }
        viewModelScope.launch { seedClickOn() }
        if (guidedStep || recoverable) viewModelScope.launch { guidedRunStart.watchSettings() }
        val first =
            if ((playsAlong || rhythmPrep != RhythmPrep.NONE) && initialRung == TempoRung.WAIT) {
                TempoRung.P60
            } else {
                initialRung
            }
        start(if (spot == null) first else first.below(), initialMode)
    }

    /** Discards the run and starts over on the same rung, reopening the piano once the old run has closed it. */
    public fun restart() {
        start(mutableState.value.rung, mutableState.value.mode)
    }

    /**
     * Stops the take without saving it (click, backing and any demo off, a pending count-in cancelled) and shows the
     * "What next?" sheet. Nothing reads the piano until [tryAgainAfterStop] or a new choice, so a pedal tap does
     * nothing.
     */
    public fun stop(
        exit: StopExit,
        canSkip: Boolean,
    ) {
        guidedRunStart.cancel()
        endRecovery()
        preparedTake = null
        flashTimer?.cancel()
        hints.cancel()
        memory.reset()
        demo.cancel()
        unsaved = null
        run?.cancel()
        mutableState.update { it.resetForRun(passage, it.rung, it.mode).copy(stopSheet = StopSheet(exit, canSkip)) }
    }

    /** Closes the Stop sheet and starts over on the same rung, like [restart]. */
    public fun tryAgainAfterStop(): Unit = restart()

    /**
     * Discards any run and goes to [rung], ready to start: wait mode as before, a timed rung arming itself. The
     * piano is reopened once the old run has closed it (one reader per input).
     */
    public fun selectRung(rung: TempoRung) {
        cleanInARow = 0
        failedLoops = 0
        idleTakes = 0
        // A spot loop's clean streak counts loops at one rung: a new rung starts it again.
        mutableState.update { it.copy(spotLoop = it.spotLoop?.restarted()) }
        start(rung, mutableState.value.mode)
    }

    /**
     * Discards any run and switches to [mode], ready to start, like [selectRung]. Perform needs a timed rung and
     * Memory needs a clean take or a Memory entry point. A spot loop runs in practice mode.
     */
    public fun selectMode(mode: RunMode) {
        val current = mutableState.value
        if (spot != null || mode == current.mode || !current.allows(mode)) return
        cleanInARow = 0
        failedLoops = 0
        idleTakes = 0
        start(current.rung, mode)
    }

    private fun start(
        wanted: TempoRung,
        requested: RunMode,
        banner: ClimbBanner? = null,
    ) {
        guidedRunStart.cancel()
        endRecovery()
        preparedTake = null
        val rung = if (plain) TempoRung.WAIT else wanted
        val practiceOnly = spot != null || plain || (requested == RunMode.MEMORY && (unaided || isUnitZero(passage)))
        val mode = startMode(requested, rung, practiceOnly)
        flashTimer?.cancel()
        hints.cancel()
        memory.reset()
        demo.cancel()
        unsaved = null
        ladderDone = false
        mutableState.update {
            it.resetForRun(
                passage,
                rung,
                mode,
                player != null && !plain && !check,
                unaided && spot == null && rung == TempoRung.WAIT,
                banner,
            )
        }
        relaunch {
            hints.load()
            val bpm = rung.bpm(passage)
            if (bpm != null && shouldOfferTap(mode)) {
                tapController.offered = true
                mutableState.update { it.copy(tap = TapPhase.Cue(hold = tapController.hold)) }
                return@relaunch
            }
            demo.hearFirst()
            if (bpm == null) WaitRun().play() else playTimed(bpm)
        }
    }

    private suspend fun shouldOfferTap(mode: RunMode): Boolean =
        if (lessonTry) needsTap else tapController.shouldOffer(mode)

    /** Runs [block] as the screen's run once the old run has closed the piano (one reader per input). */
    private fun relaunch(block: suspend () -> Unit) {
        val previous = run
        run =
            viewModelScope.launch {
                previous?.cancelAndJoin()
                block()
            }
    }

    /** Plays the passage again for the learner (the Listen button), unless a run is under way or it is playing. */
    public fun listen(): Unit = demo.listen()

    /** Stops the passage playing for the learner (the Skip button). */
    public fun skipListening(): Unit = demo.cancel()

    /**
     * Starts the listen-first + count-in + tap run on any key at the current timed rung (from the Tap cue, "Tap
     * again" after slips, or directly for a tap-first lesson step).
     */
    public fun startTap() {
        val current = mutableState.value
        val bpm = current.rung.bpm(passage) ?: return
        tapController.offered = true
        guidedRunStart.cancel()
        preparedTake = null
        flashTimer?.cancel()
        hints.cancel()
        memory.reset()
        demo.cancel()
        unsaved = null
        mutableState.update {
            it
                .resetForRun(
                    passage,
                    current.rung,
                    RunMode.PRACTICE,
                    player != null && !plain && !check,
                    false,
                ).copy(tap = TapPhase.Listening)
        }
        relaunch { tapController.playTap(bpm, strictness) }
    }

    /**
     * Skips the Tap cue (starting the normal count-in at the current rung) or chooses "Play anyway" after tap slips
     * (entering the prepared pitched run at the same rung).
     */
    public fun skipTap() {
        val current = mutableState.value
        val tapPhase = current.tap?.takeUnless { needsTap } ?: return
        tapController.offered = true
        val rung = current.rung
        val bpm = rung.bpm(passage)
        if (tapPhase is TapPhase.Slips && bpm != null) {
            relaunch { prepareRun(rung, null) }
            return
        }
        mutableState.update { it.copy(tap = null) }
        if (bpm != null) {
            relaunch {
                playTimed(bpm)
            }
        }
    }

    private suspend fun afterCleanTap() {
        if (needsTap) {
            needsTap = false
            start(TempoRung.WAIT, RunMode.PRACTICE)
        } else {
            prepareRun(mutableState.value.rung, null)
        }
    }

    /** Starts the prepared guided take (pedal or the Start button); other states ignore this intent. */
    public fun startPreparedRun() {
        if (mutableState.value.phase == RunPhase.PREPARED && guidedRunStart.start()) {
            mutableState.update { it.copy(phase = RunPhase.READY, repair = null, climb = null) }
        }
    }

    /** Shows the key band on the waiting step, for that step only (the Hint button). */
    public fun showHint(): Unit = hints.showWithName()

    /**
     * Switches the metronome on or off, also while a run is in progress: the pattern keeps its timing, so turning the
     * click back on rejoins the beat. The choice is stored in the settings; if that fails it still holds until this
     * screen closes.
     */
    public fun toggleClick() {
        val on = !mutableState.value.clickOn
        clickToggled = true
        mutableState.update { it.copy(clickOn = on) }
        viewModelScope.launch {
            try {
                // Stores what the learner now sees, even if the store held something else.
                settings.update { it.copy(clickOn = on) }
            } catch (_: StorageUnavailableException) {
                // Not surfaced here: the choice stays in force for this session.
            }
        }
        val running = pattern?.takeUnless { check } ?: return
        viewModelScope.launch {
            if (on) running.start(metronome) else metronome.stop()
            // The run ended (and stopped the click) while this start ran: don't leave it clicking.
            if (on && pattern !== running) metronome.stop()
        }
    }

    /**
     * Turns the chords on or off ("Chords + click" chip). Off stops the chords playing now; on takes effect from the
     * next count-in, since the chords can only start on the first beat of the passage. Ignored for a passage with no
     * chord line.
     */
    public fun toggleBacking() {
        if (!mutableState.value.hasChords) return
        val on = !mutableState.value.backingOn
        mutableState.update { it.copy(backingOn = on) }
        if (!on) backing?.cancel()
    }

    /**
     * Takes the stored click choice as the starting one, unless the learner toggled the click before it was read, and
     * the stored strictness for the runs; a store that can't be read leaves the defaults.
     */
    private suspend fun seedClickOn() {
        val stored =
            try {
                settings.settings.first()
            } catch (_: StorageUnavailableException) {
                return
            }
        strictness = stored.strictness.profile()
        if (clickToggled) return
        mutableState.update { it.copy(clickOn = stored.clickOn) }
        // A timed run that started before the read returned began clicking on the default: silence it.
        if (!stored.clickOn && pattern != null && !check) metronome.stop()
    }

    /**
     * Saves again the attempt whose save failed, under the same id. An id already stored means an earlier save did
     * commit, so it counts as saved. Ignored while a retry runs or when nothing is unsaved.
     */
    public fun retrySave() {
        val attempt = unsaved ?: return
        unsaved = null // a tap while this retry runs finds nothing to retry
        run =
            viewModelScope.launch {
                try {
                    attempts.save(attempt)
                } catch (_: IllegalArgumentException) {
                    // Already stored: an earlier save committed after all.
                } catch (_: StorageUnavailableException) {
                    return@launch settle(attempt, saved = false)
                }
                savedSettle(attempt)
            }
    }

    /** Drops the attempt whose save failed and starts a fresh run on the same piano, like Try again. */
    public fun discardRun(): Unit = again()

    /** Starts the take over: a guided prepared take is prepared again behind its banner, any other run [restart]s. */
    private fun again() {
        val (rung, repair) = preparedTake ?: return restart()
        unsaved = null
        val start = showPrepared(rung, repair)
        relaunch { playPrepared(rung, start) }
    }

    /**
     * Ends the run and returns once the piano is closed, so the next screen can open it (one reader per input).
     * A run not yet saved is discarded.
     */
    public suspend fun close() {
        reconnect?.cancelAndJoin()
        recovery?.cancelAndJoin()
        guidedRunStart.cancel()
        flashTimer?.cancel()
        hints.cancel()
        memory.stopWaiting()
        demo.close()
        run?.cancelAndJoin()
    }

    private suspend fun playTimed(
        bpm: Int,
        preparedStart: CompletableDeferred<Unit>? = null,
    ) {
        val offsetNanos = linkLatency.offsetNanos()
        val timed = TimedRun(bpm, offsetNanos, preparedStart)
        val outcome =
            try {
                timed.play()
            } finally {
                pattern = null
                withContext(NonCancellable) { metronome.stop() }
            }
        if (outcome == RunOutcome.Dropped) return dropped()
        // A take with no key in it (nobody there) is not saved: the run arms again, or pauses when it keeps happening.
        if (timed.silent) return afterSilentTake()
        mutableState.update { it.copy(phase = RunPhase.FINISHED, beat = 0, playNow = false) }
        save(
            Grader.timedAttempt(
                id = newId(),
                passage = passage,
                deviceId = device.id,
                startedAt = checkNotNull(timed.startedAt),
                bpm = bpm,
                notes = timed.notes(),
                latencyOffsetNanos = offsetNanos,
                strictness = strictness,
                pedalPresses = timed.pedalCount(),
                gradeLength = !chordPilot,
            ),
        )
    }

    /**
     * The piano dropped under a run that was ready, prepared, counting in or running: the take is discarded. A screen
     * that can recover waits for the same piano ([awaitPiano]) and keeps its checkpoint (passage, mode, rung, spot
     * loop, repair counters); any other ends in the Disconnected card. A second signal while waiting is ignored. After
     * a [tap] run's drop the screen goes back to the Tap cue when the piano is back.
     */
    internal fun dropped(tap: Boolean = false) {
        if (mutableState.value.connection == PracticeConnection.RECOVERING) return
        guidedRunStart.cancel()
        preparedTake = null
        idleTakes = 0
        if (!recoverable) {
            // A tap run never counted towards the loop streak: its drop leaves the streak alone.
            if (!tap) failedLoops = 0
            return mutableState.update {
                it.disconnected().let { s -> if (tap) s else s.copy(spotLoop = s.spotLoop?.restarted()) }
            }
        }
        tapDropped = tap
        mutableState.update {
            it.disconnected().copy(
                connection = PracticeConnection.RECOVERING,
                recovery = Recovery(device, offerPianos = false),
            )
        }
        recovery = viewModelScope.launch { awaitPiano() }
    }

    /**
     * Waits for the same piano ([awaitSamePiano]: Ready again, still Ready after `Tunables.RESUME_RETRY_MS` and it
     * [opens]), showing the wait in [PracticeState.recovery], then [resume]s. After
     * `Tunables.RECONNECT_DIALOG_DELAY_MS` the dialog flag is set; after `Tunables.RESUME_HELP_AFTER_MS` from the drop
     * the banner offers Pianos.
     */
    private suspend fun awaitPiano() {
        val back =
            awaitSamePiano(checkNotNull(autoConnect).state, device, { opens() }) { view ->
                mutableState.update {
                    // Within one drop the help shown only grows: a wait restarted after Pianos keeps its dialog and
                    // its Pianos offer (each drop starts from a quiet Recovery).
                    val shown = it.recovery?.takeIf { old -> old.device.id == view.device.id }
                    val offer = view.offerPianos || shown?.offerPianos == true
                    val dialog = view.dialog || shown?.dialog == true
                    it.copy(recovery = Recovery(view.device, offer, dialog, shown?.reconnecting == true))
                }
            }
        resume(back)
    }

    /** Whether the piano opens now: a probe reader that stays open for a moment, closed before the real one opens. */
    private suspend fun opens(): Boolean =
        try {
            withTimeoutOrNull(OPEN_PROBE_MS) { input.events(device).collect { } } == null
        } catch (_: MidiDeviceUnavailableException) {
            false
        }

    /**
     * The same piano is Ready again and opens: a timed rung is prepared behind the pedal or Start, a Wait rung is
     * ready for its first note, a dropped tap run goes back to the Tap cue; the old reader (if any) closes before the
     * new one opens, and a fresh count-in follows. A Wait run that had matched notes carries on instead ([resumeWait]).
     */
    @Suppress("ReturnCount") // one early exit per kind of resume
    private fun resume(back: MidiDevice) {
        recovery = null
        reconnect?.cancel()
        val rung = mutableState.value.rung
        val kept = droppedWait
        if (kept != null) return resumeWait(kept)
        val percent = rung.percent ?: return start(rung, mutableState.value.mode)
        flashTimer?.cancel()
        hints.cancel()
        memory.reset()
        demo.cancel()
        unsaved = null
        if (tapDropped) {
            tapDropped = false
            mutableState.update {
                it
                    .resetForRun(passage, rung, RunMode.PRACTICE, player != null && !plain && !check, false)
                    .copy(tap = TapPhase.Cue(hold = tapController.hold))
            }
            return
        }
        val begin = showPrepared(rung, RepairBanner.PianoBack(back.name, percent))
        // Only a guided screen re-prepares its take (behind a pedal or Start); any other one arms itself again.
        if (!guidedStep) preparedTake = null
        relaunch { playPrepared(rung, begin) }
    }

    /**
     * A Wait run that had matched notes carries on at the step it was waiting for: the same run, the matched notes
     * and the cursor kept, hints and their timers started again from that step, the new reader opening after the old.
     */
    private fun resumeWait(kept: WaitRun) {
        droppedWait = null
        hints.cancel()
        kept.reopened()
        mutableState.update { it.copy(connection = PracticeConnection.CONNECTED, recovery = null) }
        relaunch { kept.play() }
    }

    /**
     * "Reconnect now" (Bluetooth pianos only): asks [PianoAutoConnect.connectChosen] for the dropped piano once. Does
     * nothing unless the screen is RECOVERING, the piano is not USB, and no attempt is running. A failure or a piano
     * that is still not Ready changes nothing visible; the automatic wait keeps going.
     */
    public fun reconnectNow() {
        val waiting = mutableState.value.recovery?.takeIf { recovery != null } ?: return // not under Pianos
        if (waiting.device.transport == MidiTransport.USB || waiting.reconnecting) return
        mutableState.update { it.copy(recovery = waiting.copy(reconnecting = true)) }
        reconnect =
            viewModelScope.launch {
                try {
                    checkNotNull(autoConnect).connectChosen(waiting.device)
                } catch (_: Exception) {
                    // The automatic wait goes on; a failed attempt shows nothing.
                } finally {
                    mutableState.update { it.copy(recovery = it.recovery?.copy(reconnecting = false)) }
                }
            }
    }

    private fun endRecovery() {
        reconnect?.cancel()
        recovery?.cancel()
        droppedWait = null
    }

    /**
     * Pianos opens on top of this screen: stops waiting (no reader may open under it); [pianosClosed] waits again. The
     * checkpoint is kept. Returns false, and does nothing, when the screen is not waiting (the piano is back already):
     * the host must not open Pianos then, as the screen reads the piano.
     */
    public fun openPianos(): Boolean {
        val waiting = recovery?.takeIf { mutableState.value.connection == PracticeConnection.RECOVERING }
        reconnect?.cancel()
        waiting?.cancel()
        if (waiting != null) recovery = null
        return waiting != null
    }

    /** Pianos closed again: a screen still [PracticeConnection.RECOVERING] waits for its piano once more. */
    public fun pianosClosed() {
        if (mutableState.value.connection != PracticeConnection.RECOVERING || recovery != null) return
        recovery = viewModelScope.launch { awaitPiano() }
    }

    /** Arms again after a silent take, or waits for a key once `TEMPO_IDLE_TAKES_BEFORE_PAUSE` came in a row. */
    private suspend fun afterSilentTake() {
        idleTakes++
        if (idleTakes < Tunables.TEMPO_IDLE_TAKES_BEFORE_PAUSE) return again()
        mutableState.update { it.copy(phase = RunPhase.READY, beat = 0, playNow = false, paused = true) }
        val key =
            try {
                input.events(device).firstOrNull { it is NoteOn }
            } catch (_: MidiDeviceUnavailableException) {
                null
            }
        if (key == null) return dropped()
        idleTakes = 0
        again() // the key itself is not judged
    }

    private suspend fun save(graded: Attempt) {
        hints.cancel()
        memory.stopWaiting()
        val attempt =
            graded.copy(
                hintLevel = hints.level,
                hintShown = hints.shown || memory.wasStuck,
                band = if (memory.wasStuck) maxOf(graded.band, Band.GOOD) else graded.band,
                mode = mutableState.value.mode,
                passageId = pieceId,
                spot = spot,
            )
        try {
            attempts.save(attempt)
        } catch (_: StorageUnavailableException) {
            return settle(attempt, saved = false)
        }
        savedSettle(attempt)
    }

    /** After a successful save: records the learning, refreshes the done rungs and finishes the run. */
    private suspend fun savedSettle(attempt: Attempt) {
        preparedTake = null
        records.record(passage, attempt)
        refreshDoneRungs()
        if (spot == null) hints.clearHistory() // a whole run changes the history the hint level is read from
        when {
            attempt.mode == RunMode.TAP || attempt.mode == RunMode.TAP_HOLD -> {
                mutableState.update { it.copy(saveFailed = false) }
                afterCleanTap()
            }

            isGuidedWaitEligible() && attempt.band == Band.CLEAN -> {
                val rung = if (lessonTry) TempoRung.P70 else checkNotNull(TempoRung.WAIT.above())
                mutableState.update { it.copy(climbedFrom = it.climbedFrom + TempoRung.WAIT) }
                prepareRun(rung, null)
            }

            lessonTry && isGuidedWaitEligible() -> {
                start(TempoRung.WAIT, RunMode.PRACTICE)
            }

            repairsGuided() -> {
                guidedAfter(attempt)
            }

            !climbs || !climbsFrom(attempt) -> {
                settle(attempt, saved = true)
            }
        }
    }

    private fun isGuidedPractice(): Boolean {
        val current = mutableState.value
        return guidedStep && current.mode == RunMode.PRACTICE && !plain && !check && !current.unaided && !playsAlong
    }

    private fun isGuidedWaitEligible() = isGuidedPractice() && mutableState.value.rung == TempoRung.WAIT && spot == null

    /** Whether a saved take belongs to the guided repair: a whole timed take, or a loop the screen started itself. */
    private fun repairsGuided(): Boolean =
        isGuidedPractice() && (wholePassage != null || (spot == null && mutableState.value.rung != TempoRung.WAIT))

    /** Arms [rung] as a prepared take on the passage in play: it starts with the pedal or Start, behind [repair]. */
    private suspend fun prepareRun(
        rung: TempoRung,
        repair: RepairBanner?,
    ): Unit = playPrepared(rung, showPrepared(rung, repair))

    /** Shows [rung] prepared behind [repair]; returns the signal the pedal or Start completes. */
    private fun showPrepared(
        rung: TempoRung,
        repair: RepairBanner?,
    ): CompletableDeferred<Unit> =
        guidedRunStart.prepare().also {
            preparedTake = rung to repair
            mutableState.update { it.resetForRun(passage, rung).copy(noteLabels = it.noteLabels, repair = repair) }
        }

    private suspend fun playPrepared(
        rung: TempoRung,
        start: CompletableDeferred<Unit>,
    ) {
        hints.load()
        playTimed(checkNotNull(rung.bpm(passage)), start)
    }

    /**
     * Carries on after the saved guided take [attempt] as [GuidedRepair] says: a clean whole take ends the step; slips
     * prepare a loop of the weak bars one rung slower, the same rung again or, once the loop is clean, the whole piece.
     */
    private suspend fun guidedAfter(attempt: Attempt) {
        val rung = mutableState.value.rung
        val cleanLoop = spot != null && attempt.band == Band.CLEAN
        val rest = restSlip(attempt)
        val left = leftHandSlip(attempt)
        val chord = chordSlip(attempt)
        val next =
            if (spot == null) {
                guidedWholeNext(attempt, rung, rest?.bar, left, chord)
            } else {
                failedLoops = if (attempt.band == Band.CLEAN) 0 else failedLoops + 1
                mutableState.update { it.withLoopCounted(attempt, offerFull = false) }
                val loop = checkNotNull(mutableState.value.spotLoop)
                GuidedRepair.afterLoop(loop.fullRung, loop.bars, rung, attempt.band, loop.cleanLoops, failedLoops)
            }
        when (next) {
            GuidedNext.Done -> {
                settle(attempt, saved = true)
            }

            is GuidedNext.Again -> {
                prepareRun(rung, RepairBanner.OneMore(checkNotNull(rung.percent)))
            }

            is GuidedNext.Loop -> {
                armLoop(next.bars, next.loopRung, slipped = !cleanLoop, rest = rest, left = left, chord = chord)
            }

            is GuidedNext.Whole -> {
                finishGuidedLoop(next.rung, rung)
            }

            is GuidedNext.Stuck -> {
                mutableState.update { it.copy(stuck = StuckCard(next.slower, attempt.id, attempt.band)) }
            }
        }
    }

    private suspend fun guidedWholeNext(
        attempt: Attempt,
        rung: TempoRung,
        restBar: Int?,
        left: LeftHandSlip?,
        chord: ChordChangeSlip?,
    ): GuidedNext {
        val band = if (left != null || chord != null) maxOf(attempt.band, Band.GOOD) else attempt.band
        val slipBar = chord?.bar ?: left?.bar ?: restBar
        val bars =
            when {
                band == Band.CLEAN -> null
                slipBar != null -> BarRange(slipBar, slipBar)
                else -> weakBars(attempt)
            }
        return GuidedRepair.afterTake(rung, band, bars).also {
            if (it is GuidedNext.Loop) {
                val whole = passage
                setGuidedLoop(it.bars, rung, left)
                if (chord != null) passage = ChordChange.transition(whole, chord.onsetTicks)
            }
        }
    }

    private fun setGuidedLoop(
        bars: BarRange,
        rung: TempoRung,
        left: LeftHandSlip?,
    ) {
        setLoop(bars, rung)
        leftHandLoop = left != null
        if (leftHandLoop) passage = LeftHandPulse.isolate(passage)
    }

    private suspend fun finishGuidedLoop(
        fullRung: TempoRung,
        loopRung: TempoRung,
    ) {
        val bars = checkNotNull(spot)
        if (leftHandLoop) {
            setGuidedLoop(bars, fullRung, left = null)
            prepareRun(loopRung, RepairBanner.BothHands(checkNotNull(loopRung.percent)))
        } else {
            clearLoop()
            prepareRun(fullRung, RepairBanner.WholePiece(bars, checkNotNull(fullRung.percent)))
        }
    }

    private suspend fun restSlip(attempt: Attempt): RestEntry? {
        if (!restPilot || spot != null || attempt.band == Band.CLEAN) return null
        return withContext(analysisDispatcher) {
            WeakSpot.analyse(passage, attempt, strictness)?.let { RestEntries.firstSlip(passage, it) }
        }
    }

    private suspend fun leftHandSlip(attempt: Attempt): LeftHandSlip? {
        if (!handsPilot || spot != null) return null
        return withContext(analysisDispatcher) {
            WeakSpot.analyse(passage, attempt, strictness)?.let { LeftHandPulse.firstSlip(passage, it) }
        }
    }

    private suspend fun chordSlip(attempt: Attempt): ChordChangeSlip? {
        if (!chordPilot || spot != null) return null
        return withContext(analysisDispatcher) {
            WeakSpot.analyse(passage, attempt, strictness)?.let { ChordChange.firstSlip(passage, it) }
        }
    }

    private suspend fun weakBars(attempt: Attempt) =
        withContext(analysisDispatcher) { WeakSpot.of(passage, attempt, strictness) }

    /**
     * Arms a loop take of [bars] at [rung]: a timed one waits for the pedal or Start, a Wait one starts at once. The
     * banner names the slips only when the last take [slipped]; after a clean loop take it reads "One more".
     */
    private suspend fun armLoop(
        bars: BarRange,
        rung: TempoRung,
        slipped: Boolean = true,
        rest: RestEntry? = null,
        left: LeftHandSlip? = null,
        chord: ChordChangeSlip? = null,
    ) {
        val percent =
            rung.percent
                ?: return start(
                    rung,
                    RunMode.PRACTICE,
                    ClimbBanner(ClimbStep.FixSpot(bars, rung), null).takeIf { slipped },
                )
        prepareRun(
            rung,
            if (slipped) RepairBanner.Slips(bars, percent, rest, left, chord) else RepairBanner.OneMore(percent),
        )
    }

    /** The stuck card's "Slower": the loop one rung down, with the tries starting over. */
    public fun slowerLoop() {
        val slower = mutableState.value.stuck?.slower ?: return
        val bars = checkNotNull(spot)
        failedLoops = 0
        mutableState.update { it.copy(stuck = null, spotLoop = it.spotLoop?.restarted()) }
        relaunch { armLoop(bars, slower) }
    }

    /** The stuck card's "Finish for now": ends the step on the last loop take, which is already saved. */
    public fun finishForNow() {
        val card = mutableState.value.stuck ?: return
        mutableState.update { it.copy(stuck = null, finishedAttemptId = card.attemptId, finishedBand = card.band) }
    }

    /** Whether this saved run was a full practice or perform run that climbs: [climbAfter] has then carried on. */
    private suspend fun climbsFrom(attempt: Attempt): Boolean {
        val current = mutableState.value
        val climbing = spot == null && !plain && !check && !current.unaided && !playsAlong
        return climbing && climbAfter(attempt, current.rung, current.mode)
    }

    /**
     * Carries on after the saved full run [attempt] on [rung] in [mode] as [LadderClimb] says: arms the same or the
     * next rung behind a banner, or banners the slips and loops the worst bars. False when Results should open instead.
     */
    private suspend fun climbAfter(
        attempt: Attempt,
        rung: TempoRung,
        mode: RunMode,
    ): Boolean {
        val clean = attempt.band == Band.CLEAN
        cleanInARow = if (clean) cleanInARow + 1 else 0
        // Only a practice run with slips can have bars to loop: skip the analysis otherwise.
        val bars =
            if (clean || mode != RunMode.PRACTICE) {
                null
            } else {
                weakBars(attempt)
            }
        return when (val step = LadderClimb.after(rung, mode, attempt.band, cleanInARow, bars)) {
            is ClimbStep.Again -> {
                start(rung, mode, ClimbBanner(step, rung.shownBpm(passage)))
                true
            }

            is ClimbStep.Up -> {
                cleanInARow = 0
                mutableState.update { it.copy(climbedFrom = it.climbedFrom + rung) }
                start(step.to, mode, ClimbBanner(step, step.to.shownBpm(passage)))
                true
            }

            is ClimbStep.FixSpot -> {
                enterLoop(step.bars, rung, step.loopRung, ClimbBanner(step, step.loopRung.shownBpm(passage)))
                true
            }

            ClimbStep.LadderDone -> {
                ladderDone = true
                false
            }

            ClimbStep.ShowResults -> {
                false
            }
        }
    }

    /**
     * Starts the loop of [bars] in place at [loopRung], the run it came from being at [fullRung]; the loop run arms
     * behind [banner] like any climb run.
     */
    private fun enterLoop(
        bars: BarRange,
        fullRung: TempoRung,
        loopRung: TempoRung,
        banner: ClimbBanner?,
    ) {
        setLoop(bars, fullRung)
        start(loopRung, RunMode.PRACTICE, banner)
    }

    /** Narrows the passage in play to the loop of [bars], the run it came from being at [fullRung]. */
    private fun setLoop(
        bars: BarRange,
        fullRung: TempoRung,
    ) {
        val whole = wholePassage ?: passage
        wholePassage = whole
        passage = whole.slice(bars)
        spot = bars
        cleanInARow = 0
        failedLoops = 0
        mutableState.update { it.copy(spotLoop = SpotLoopState(bars, fullRung, auto = true)) }
    }

    /** Widens the passage in play back to the whole piece. */
    private fun clearLoop() {
        passage = checkNotNull(wholePassage)
        wholePassage = null
        spot = null
        leftHandLoop = false
        cleanInARow = 0
        mutableState.update { it.copy(spotLoop = null) }
    }

    /**
     * The loop the screen started is clean: back to the whole piece at the rung it left, a fresh streak, behind a
     * banner that says so ([keepLooping] takes the learner back to the loop).
     */
    private fun playWhole(rung: TempoRung) {
        val bars = checkNotNull(spot)
        clearLoop()
        start(rung, RunMode.PRACTICE, ClimbBanner(ClimbStep.FixSpot(bars, rung.below()), rung.shownBpm(passage), bars))
    }

    /** Marks the rungs whose tempo has a clean timed attempt; a store that can't be read leaves them as they are. */
    private suspend fun refreshDoneRungs() {
        val done = records.doneRungs(passage) ?: return
        val memoryOpen = !plain && !unaided && !isUnitZero(passage) && records.hasCleanRun()
        mutableState.update { it.copy(doneRungs = done, memoryOpen = it.memoryOpen || memoryOpen) }
    }

    /** An attempt that was [saved] finishes the run; one that wasn't is kept for Retry or Discard. */
    private fun settle(
        attempt: Attempt,
        saved: Boolean,
    ) {
        unsaved = if (saved) null else attempt
        // A save that failed may still have reached the store: read the history again on the next start.
        if (!saved) hints.clearHistory()
        if (saved && spot != null) return loopFinished(attempt)
        mutableState.update {
            if (saved) {
                it.copy(
                    saveFailed = false,
                    finishedAttemptId = attempt.id,
                    finishedBand = attempt.band,
                    finishedLadderDone = ladderDone,
                )
            } else {
                it.copy(saveFailed = true)
            }
        }
    }

    /**
     * A saved spot loop: counts it towards the clean streak and starts the next loop. At the target an auto loop
     * (`SpotLoopState.auto`) plays the whole piece again by itself behind a banner, any other loop offers the card.
     */
    private fun loopFinished(attempt: Attempt) {
        mutableState.update { it.withLoopCounted(attempt, offerFull = true) }
        val loop = checkNotNull(mutableState.value.spotLoop)
        if (!loop.reachedTarget) return restart()
        if (loop.auto) playWhole(loop.fullRung)
    }

    /** After the "bars are clean" card: loops on, with the clean streak starting again. */
    public fun keepLooping() {
        mutableState.value.climb?.wholeAgain?.let { bars ->
            return enterLoop(bars, mutableState.value.rung, mutableState.value.rung.below(), null)
        }
        val loop = mutableState.value.spotLoop ?: return
        mutableState.update { it.copy(spotLoop = loop.restarted()) }
        restart()
    }

    /** The first key of a run ends any passage playing for the learner and hides the Listen button. */
    private fun keyPressedInRun() {
        demo.cancel()
        idleTakes = 0
        // A Wait run counts the first key as its first note. The strip's change message outlives it (`GoalStrip.kt`).
        if (!mutableState.value.played) mutableState.update { it.copy(played = true) }
    }

    /**
     * A key press: lights it, flashes it and, in wait mode, [needed] (the notes the matcher still needs of the step,
     * [advanced] when the step just moved on) points a wrong key to the right one.
     */
    private fun pressKey(
        note: MidiNote,
        flash: KeyFlash?,
        needed: Set<MidiNote>? = null,
        advanced: Boolean = false,
    ) {
        if (flash == null || mutableState.value.mode == RunMode.PERFORM) {
            // The key still lights, in a neutral colour: no verdict, no flash, no last-key text.
            // Also a left-hand note before any chord.
            return mutableState.update { it.copy(keysDown = it.keysDown + note) }
        }
        mutableState.update { state ->
            state.keyPressed(note, flash, needed.takeUnless { state.memory }, advanced, noHints)
        }
        flashTimer?.cancel()
        flashTimer =
            viewModelScope.launch {
                delay(Tunables.KEY_FLASH_MS)
                mutableState.update { it.copy(flash = null) }
            }
    }

    private fun updateKeys(event: MidiEvent) {
        if (event is NoteOff) mutableState.update { it.released(event.note) }
        if (event is ControlChange && event.releasesAllKeys()) mutableState.update { it.releasedAll() }
    }

    /** One wait-mode run's progress: the matcher state, its events so far and the wall time of the first note. */
    private inner class WaitRun {
        var match: MatchState = WaitModeMatcher.start(passage)
        val events = mutableListOf<MatchEvent>()
        val midi = mutableListOf<MidiEvent>()
        var startedAt: Instant? = null

        /** The sustain-pedal presses since the run opened (the tail included). */
        val pedalPresses = PedalPresses().apply { seed(guidedRunStart.sustainDown) }

        /** Where notes still sounding end: the cap, or the moment the tail ended otherwise (the drop, after one). */
        private var endNanos = 0L

        /**
         * How long the piano was away, over all drops: later events move back by it, so the run reads on from the
         * drop and the gap counts as no pause (hesitation) and no held note.
         */
        private var awayNanos = 0L

        /** This event [nanos] later (earlier when negative). */
        private fun MidiEvent.shiftedBy(nanos: Long): MidiEvent {
            if (nanos == 0L) return this
            val t = timestampNanos + nanos
            return when (this) {
                is NoteOn -> copy(timestampNanos = t)
                is NoteOff -> copy(timestampNanos = t)
                is ControlChange -> copy(timestampNanos = t)
                is SysEx -> copy(timestampNanos = t)
                is LinkDropped -> copy(timestampNanos = t)
                is LinkResumed -> copy(timestampNanos = t)
                is InputOpened -> copy(timestampNanos = t)
            }
        }

        /** The run's own clock: [time] without the gaps the piano was away. */
        private fun now() = time.nowNanos() - awayNanos

        /**
         * A new reader is about to open after a drop: keys that were down at the drop will not send their release, so
         * they end at the drop; the pedal may have moved meanwhile, and a chord half played starts again.
         */
        fun reopened() {
            PlayedNotes.sounding(midi).forEach { midi += NoteOff(endNanos, 0, it, 0) }
            awayNanos = time.nowNanos() - endNanos
            pedalPresses.seed(false)
            match = match.copy(pressed = emptySet(), windowStartNanos = null)
        }

        suspend fun play() {
            hints.startStep()
            coroutineScope {
                val ended = CompletableDeferred<Unit>()
                launch {
                    try {
                        input.events(device).collect { onEvent(it, this@coroutineScope, ended) }
                    } catch (_: MidiDeviceUnavailableException) {
                        // Not listed (or gone) when the run opened it: same as a drop.
                    }
                    end(ended) // a drop: after the completing note it grades the run, before it nothing is saved
                }
                ended.await()
                coroutineContext.cancelChildren() // the reader (closing the piano) and a cap timer
            }
            memory.stopWaiting()
            finishGrace() // a drop (or the reader ending) during the grace: the take counts, held spans reported
            if (!match.complete) {
                droppedWait = this.takeIf { startedAt != null && recoverable }
                return dropped()
            }
            save(
                Grader.attempt(
                    id = newId(),
                    passage = passage,
                    deviceId = device.id,
                    startedAt = checkNotNull(startedAt),
                    startedAtNanos = checkNotNull(match.startedAtNanos),
                    events = events,
                    playedNotes = PlayedNotes.from(midi, endNanos),
                    strictness = strictness,
                    pedalPresses = pedalPresses.count,
                ),
            )
        }

        private fun end(
            ended: CompletableDeferred<Unit>,
            at: Long = now(),
        ) {
            if (ended.complete(Unit)) endNanos = at
        }

        private fun onEvent(
            received: MidiEvent,
            scope: CoroutineScope,
            ended: CompletableDeferred<Unit>,
        ) {
            guidedRunStart.trackSustain(received)
            guidedRunStart.keyEvent(received)
            val event = received.shiftedBy(-awayNanos)
            if (!ended.isCompleted && event is ControlChange && event.controller == SUSTAIN_CONTROLLER) {
                pedalPresses.onPedal(event.value)
            }
            // Events already buffered when the tail ended are ignored.
            when {
                ended.isCompleted -> {}

                event is LinkResumed -> {
                    onLinkResumed(event, ended)
                }

                match.complete -> {
                    onTail(event, ended)
                }

                // A key after the grace deadline ends the grace, then the take, like any key after completion.
                pastGrace(event) -> {
                    finishGrace()
                    onTail(event, ended)
                }

                else -> {
                    midi += event
                    if (event is NoteOn) {
                        keyPressedInRun()
                        onNoteOn(event)
                        if (match.complete) startTail(scope, ended)
                        if (match.finishing && graceTimer == null) startGrace(scope, ended)
                    } else {
                        updateKeys(event)
                    }
                }
            }
        }

        /**
         * The link dropped and came back: wait mode loses nothing that matters (it waits for the next right key), but
         * a key let go in the gap would stay lit and held notes would never end. Releases them all at the resume
         * stamp; a take that was only waiting for its keys to come up ends here.
         */
        private fun onLinkResumed(
            event: LinkResumed,
            ended: CompletableDeferred<Unit>,
        ) {
            memory.stopWaiting()
            pedalPresses.seed(false) // the pedal may have moved in the gap: the next press after it counts
            PlayedNotes.sounding(midi).forEach { midi += NoteOff(event.timestampNanos, 0, it, 0) }
            mutableState.update { it.releasedAll() }
            if (match.complete) end(ended)
        }

        /** After the completing NoteOn: keys up and pedal changes join the take until nothing sounds. */
        private fun onTail(
            event: MidiEvent,
            ended: CompletableDeferred<Unit>,
        ) {
            if (event is NoteOn) return end(ended, event.timestampNanos)
            midi += event
            updateKeys(event)
            if (PlayedNotes.sounding(midi).isEmpty()) end(ended)
        }

        /** Whether [event] is a key struck after the grace deadline. */
        private fun pastGrace(event: MidiEvent): Boolean {
            val ends = match.graceEndsNanos
            return ends != null && event is NoteOn && event.timestampNanos > ends
        }

        /** The one job that ends the last chord's grace at its deadline; null before the grace opens. */
        private var graceTimer: Job? = null

        /** The grace for the last chord just opened: [graceOver] runs at its deadline on the run's clock. */
        private fun startGrace(
            scope: CoroutineScope,
            ended: CompletableDeferred<Unit>,
        ) {
            val endsNanos = checkNotNull(match.graceEndsNanos)
            graceTimer =
                scope.launch {
                    delay((endsNanos - now()).coerceAtLeast(0).nanoseconds)
                    graceOver(scope, ended)
                }
        }

        /** The grace ended by its deadline or a late key: the held spans are reported and the tail starts. */
        private fun graceOver(
            scope: CoroutineScope,
            ended: CompletableDeferred<Unit>,
        ) {
            if (!finishGrace()) return
            mutableState.update { it.copy(steps = statuses(it.steps, match)) }
            if (PlayedNotes.sounding(midi).isEmpty()) end(ended) else startTail(scope, ended)
        }

        /** Runs the matcher's `finish` when the grace is open; true when it did. */
        private fun finishGrace(): Boolean {
            graceTimer?.cancel()
            if (!match.finishing) return false
            val step = WaitModeMatcher.finish(match)
            match = step.state
            events += step.events
            return true
        }

        /** Ends the tail at the cap, counted from the last melody note, whatever still sounds. */
        private fun startTail(
            scope: CoroutineScope,
            ended: CompletableDeferred<Unit>,
        ) {
            val capNanos =
                checkNotNull(match.advancedAtNanos) +
                    Tunables.WAIT_MODE_RELEASE_TIMEOUT_MS.milliseconds.inWholeNanoseconds
            scope.launch {
                delay((capNanos - now()).coerceAtLeast(0).nanoseconds)
                end(ended, capNanos)
            }
        }

        private fun onNoteOn(event: NoteOn) {
            val first = startedAt == null
            if (first) startedAt = clock.now()
            val stepBefore = match.stepIndex
            val step = WaitModeMatcher.reduce(match, event)
            match = step.state
            if (match.complete || match.finishing) {
                hints.cancel() // no step left to help with, and a late hint must not count as shown
            } else if (match.stepIndex != stepBefore) {
                hints.startStep()
            }
            events += step.events
            val correct = step.events.none { it is WrongNote }
            memory.waitKey(ScoreNoteRef(stepBefore, event.note), correct, first, match.complete || match.finishing)
            if (correct && mutableState.value.climb != null) {
                mutableState.update { it.copy(climb = null) } // the strip's change message ends here
            }
            mutableState.update { it.copy(steps = statuses(it.steps, match), currentStep = match.stepIndex) }
            val done = match.complete || match.finishing
            val advanced = done || match.stepIndex != stepBefore
            val needed = if (done) emptySet() else passage.steps[match.stepIndex].pitches - match.pressed
            pressKey(event.note, KeyFlash(event.note, correct = correct), needed, advanced)
        }
    }

    /** Hands a click schedule to the metronome. */
    private suspend fun ClickSchedule.start(metronome: MetronomePort) =
        metronome.start(firstBeatNanos, intervalNanos, clicksPerBar)

    /** How a timed run ended. */
    private sealed interface RunOutcome {
        /** The clock ran to the judge's end: the take is graded and saved. */
        data object Completed : RunOutcome

        /** The piano's stream ended or failed first. */
        data object Dropped : RunOutcome
    }

    /**
     * One timed run on the rung at [bpm]: arms itself (waits `Tunables.TEMPO_AUTO_START_DELAY_MS` with the piano open),
     * counts in and runs the clock until the judge's end, whatever the learner plays. Keys before the judge's
     * first window (arming, count-in) light neutrally and are not part of the take. Behind a climb banner it first
     * waits out the banner, which a key ends early.
     */
    private inner class TimedRun(
        private val bpm: Int,
        private val latencyOffsetNanos: Long,
        private val preparedStart: CompletableDeferred<Unit>? = null,
    ) {
        var startedAt: Instant? = null

        /** True once the run has started over, stopped or its clock has ended: later events belong to someone else. */
        private var finished = false
        private val ended = CompletableDeferred<RunOutcome>()

        /** Completes at the first key of a run armed behind a banner: the banner ends early. */
        private val bannerEnded = CompletableDeferred<Unit>()
        private var judge: TempoJudge? = null

        /** The run's one timebase (count-in, onsets, judging, position); null until the run begins. */
        private var timebase: RunTimebase? = null
        private var endNanos = 0L

        /** The cursor step whose hint timer runs (or ran), -1 before the run plays. */
        private var hintStep = -1

        /** Steps that got a Correct or TimingOff verdict, possibly before the cursor reached them. */
        private val answered = mutableSetOf<Int>()

        private val midi = mutableListOf<MidiEvent>()

        /** The pedal presses of the take: from the first window on, not the count-in or a tap that started it. */
        private val pedalPresses = PedalPresses().apply { seed(guidedRunStart.sustainDown) }
        private var counting = false

        /** The take's pedal presses so far; a pedal held since the count-in counts as one. */
        fun pedalCount(): Int {
            startCounting()
            return pedalPresses.count
        }

        private fun startCounting() {
            if (counting) return
            counting = true
            pedalPresses.countHeld()
        }

        /** Whether no key was played in the take. */
        val silent: Boolean get() = midi.none { it is NoteOn }

        /** The take's played notes, rebased so 0 is the written time of tick 0; keys still down end with the run. */
        fun notes() = PlayedNotes.from(midi, endNanos).map { it.shiftedBy(-checkNotNull(timebase).startNanos) }

        /** Runs until the judge's end or the end of the piano's stream. */
        suspend fun play(): RunOutcome =
            coroutineScope {
                launch {
                    try {
                        input
                            .events(device)
                            .onStart {
                                if (preparedStart != null) {
                                    mutableState.update { it.copy(phase = RunPhase.PREPARED) }
                                }
                            }.onCompletion { guidedRunStart.listening.value = false }
                            .collect { onEvent(it) }
                    } catch (_: MidiDeviceUnavailableException) {
                        // Not listed (or gone) when the run opened it: same as a drop.
                    }
                    ended.complete(RunOutcome.Dropped)
                }
                val scope = this
                launch {
                    preparedStart?.await()
                    if (mutableState.value.climb !=
                        null
                    ) {
                        withTimeoutOrNull(Tunables.LADDER_BANNER_MS) { bannerEnded.await() }
                    }
                    delay(Tunables.TEMPO_AUTO_START_DELAY_MS)
                    begin(scope)
                }
                val outcome = ended.await()
                coroutineContext.cancelChildren() // the reader (closing the piano), the arming delay, a clock
                outcome
            }

        private fun onEvent(event: MidiEvent) {
            // A run that started over, or whose take is over, reads nothing more.
            if (finished) return
            guidedRunStart.trackSustain(event)
            val prepared = mutableState.value.phase == RunPhase.PREPARED
            val shortcut = guidedRunStart.keyEvent(event, if (prepared) passage else null)
            if (prepared) return onPreparedEvent(event, shortcut)
            if (event is NoteOn) onKeyPressed()
            updateKeys(event)
            val judge = judge
            when {
                event is LinkResumed -> {
                    onLinkResumed(judge)
                }

                // Arming or counting in: the key sounds and lights neutrally, but nothing judges it.
                event is NoteOn && (judge == null || judge.beforeFirstWindow(event.timestampNanos)) -> {
                    mutableState.update { it.copy(keysDown = it.keysDown + event.note) }
                }

                judge == null -> {
                    if (event !is NoteOff) midi += event // a pedal already down is part of the take
                }

                else -> {
                    midi += event
                    if (event is NoteOn) {
                        // The first judged note (from the first written onset's window on) ends the change message.
                        if (mutableState.value.climb != null) mutableState.update { it.copy(climb = null) }
                        onNoteOn(event, judge)
                    }
                    countPedal(event, judge)
                }
            }
        }

        private fun countPedal(
            event: MidiEvent,
            judge: TempoJudge,
        ) {
            val counted = !judge.beforeFirstWindow(event.timestampNanos)
            if (counted) startCounting()
            if (event is ControlChange && event.controller == SUSTAIN_CONTROLLER) {
                if (counted) pedalPresses.onPedal(event.value) else pedalPresses.follow(event.value)
            }
        }

        private fun onKeyPressed() {
            bannerEnded.complete(Unit)
            keyPressedInRun()
            if (mutableState.value.linkResumed) mutableState.update { it.copy(linkResumed = false) }
        }

        private fun onPreparedEvent(
            event: MidiEvent,
            shortcut: Boolean?,
        ) {
            when {
                shortcut != null -> {
                    if (shortcut) startPreparedRun()
                }

                event is InputOpened || event is LinkDropped -> {
                    guidedRunStart.listening.value = pedalListening(guidedRunStart.listening.value, event)
                }

                event is LinkResumed -> {
                    guidedRunStart.linkResumed()
                    mutableState.update { it.releasedAll() }
                }

                event is ControlChange && event.controller == SUSTAIN_CONTROLLER -> {
                    if (!guidedRunStart.pedalStartsRun(passage)) {
                        midi += event
                    } else if (guidedRunStart.tapped(event)) {
                        startPreparedRun()
                    }
                }

                event is NoteOn -> {
                    mutableState.update { it.copy(keysDown = it.keysDown + event.note) }
                }

                else -> {
                    updateKeys(event)
                }
            }
        }

        /**
         * The link dropped and came back: messages in the gap are lost. While arming there is no take, so only the keys
         * come up. Otherwise the take is meaningless: it is discarded unsaved and the run starts over like [restart]
         * (same rung, mode and spot loop; a guided prepared take is prepared again), saying why until the next note.
         */
        private fun onLinkResumed(judge: TempoJudge?) {
            if (judge == null) {
                mutableState.update { it.releasedAll() }
            } else {
                finished = true // this reader may still hold buffered events: the new run owns the piano's notes now
                again()
                mutableState.update { it.copy(linkResumed = true) }
            }
        }

        private suspend fun begin(scope: CoroutineScope) {
            startedAt = clock.now()
            val base =
                RunTimebase(
                    passage.timeSignature,
                    bpm,
                    time.nowNanos() + Tunables.TEMPO_COUNT_IN_LEAD_MS.milliseconds.inWholeNanoseconds,
                )
            timebase = base
            val timing = TempoJudge(passage, base, latencyOffsetNanos, strictness)
            judge = timing
            endNanos = timing.endNanos + latencyOffsetNanos.coerceAtLeast(0)
            val click = base.click()
            pattern = click
            startBacking(scope, base)
            // A check clicks in its lead-in whatever the click setting says, then plays on in silence.
            if (check || mutableState.value.clickOn) click.start(metronome)
            if (check) {
                // The click sounds in the lead-in only: the music is played from the staff alone.
                scope.launch {
                    delay((base.startNanos - time.nowNanos()).nanoseconds)
                    pattern = null
                    metronome.stop()
                }
            }
            scope.launch {
                runClock(timing)
                if (!finished) {
                    finished = true
                    ended.complete(RunOutcome.Completed)
                }
            }
        }

        /**
         * Plays the chords from tick 0 of [base], the clock the click follows (a chord's offset is its written tick).
         * It lives in [scope], so the end of the run, a restart or leaving stops it; [toggleBacking] stops it too.
         */
        private fun startBacking(
            scope: CoroutineScope,
            base: RunTimebase,
        ) {
            // A loop's chords are for judging only, and a memory run shows no score to play along with.
            if (mutableState.value.memory || mutableState.value.spotLoop != null) return
            val speaker = backingTone
            val tones = Backing.tones(passage, bpm)
            if (speaker == null || tones.isEmpty() || !mutableState.value.backingOn) return
            backing =
                scope.launch {
                    delay((base.startNanos - time.nowNanos()).nanoseconds)
                    speaker.play(tones)
                }
        }

        private fun onNoteOn(
            event: NoteOn,
            judge: TempoJudge,
        ) {
            val flash =
                when (val verdict = judge.onNoteOn(event)) {
                    is LiveVerdict.Correct -> {
                        mark(verdict.at, LiveMark.Correct)
                        KeyFlash(event.note, correct = true)
                    }

                    is LiveVerdict.TimingOff -> {
                        mark(verdict.at, LiveMark.TimingOff(verdict.deviationMs))
                        KeyFlash(event.note, correct = true, deviationMs = verdict.deviationMs)
                    }

                    is LiveVerdict.ChordTone -> {
                        KeyFlash(event.note, correct = true)
                    }

                    is LiveVerdict.Neutral -> {
                        null
                    }

                    is LiveVerdict.Wrong -> {
                        KeyFlash(event.note, correct = false)
                    }
                }
            publish(time.nowNanos(), judge)
            pressKey(event.note, flash)
        }

        private fun mark(
            at: ScoreNoteRef,
            mark: LiveMark,
        ) {
            answered += at.stepIndex
            if (at.stepIndex == hintStep) hints.cancel() // played in time: no help needed for this step
            if (mutableState.value.mode == RunMode.PERFORM) return
            mutableState.update { it.copy(liveMarks = it.liveMarks + (at to mark)) }
        }

        /** Publishes the clock's state at every beat subdivision until the judge's end. */
        private suspend fun runClock(judge: TempoJudge) {
            val base = checkNotNull(timebase)
            val subdivision = base.pulseNanos / Tunables.TEMPO_CURSOR_SUBDIVISIONS
            while (true) {
                val now = time.nowNanos()
                publish(now, judge)
                if (now >= endNanos) return
                val next = base.firstBeatNanos + ((now - base.firstBeatNanos).floorDiv(subdivision) + 1) * subdivision
                delay((next - now).nanoseconds)
            }
        }

        private fun publish(
            now: Long,
            judge: TempoJudge,
        ) {
            val base = checkNotNull(timebase)
            val playing = now >= base.startNanos
            val cursor = if (playing) judge.cursorStep(now) else 0
            if (playing && cursor != hintStep) {
                hintStep = cursor
                hints.startStep(answered = cursor in answered)
            }
            mutableState.update {
                // A check marks the waiting note only while the Hint button's band shows.
                val marked = it.showsVerdicts || (it.check && it.hintVisible)
                it.copy(
                    phase = if (playing) RunPhase.PLAYING else RunPhase.COUNT_IN,
                    beat = base.pulseInBar(now),
                    countInLeft = base.countInPulsesLeft(now),
                    anchorNanos = base.startNanos,
                    quarterBpm = base.quarterBpm,
                    countInPulses = base.countInPulses,
                    positionTicks = base.tickAt(now),
                    playNow = playing && now < base.startNanos + base.pulseNanos,
                    currentStep = cursor,
                    steps = it.steps.mapIndexed { i, step -> step.copy(status = cursorStatus(i, cursor, marked)) },
                )
            }
        }
    }
}

/** How long, in milliseconds, a probe reader must stay open to show that the piano opens. */
private const val OPEN_PROBE_MS = 100L

/** The rung's tempo as the learner sees it (pulses a minute in the passage's meter); null for wait mode. */
private fun TempoRung.shownBpm(passage: Passage): Int? = bpm(passage)?.let { pulseBpm(passage.timeSignature, it) }

private const val UNIT_ZERO_ID = "unit-0"

/** Whether every skill of [passage] belongs to Unit 0 (a passage with no skills is not): the staff is left out. */
private fun isUnitZero(passage: Passage): Boolean {
    val unit = Curriculum.units.firstOrNull { it.id == UNIT_ZERO_ID } ?: return false
    return passage.skills.isNotEmpty() && unit.skills.containsAll(passage.skills)
}

/** The loop with its clean streak and the "bars are clean" offer cleared. */
private fun SpotLoopState.restarted() = copy(cleanLoops = 0, offerFull = false)

/** A timed step's colour: the cursor step waits (amber) in practice; a perform take draws every note neutrally. */
private fun cursorStatus(
    step: Int,
    cursor: Int,
    showsVerdicts: Boolean,
) = if (step == cursor && showsVerdicts) StepStatus.WAITING else StepStatus.UPCOMING

private fun statuses(
    steps: List<StepView>,
    match: MatchState,
): List<StepView> =
    steps.mapIndexed { i, step ->
        val status =
            when {
                match.complete || match.finishing || i < match.stepIndex -> StepStatus.DONE
                i == match.stepIndex -> StepStatus.WAITING
                else -> StepStatus.UPCOMING
            }
        step.copy(status = status)
    }

/** A pressed [note]: lit and flashed; in wait mode [needed] and [advanced] give the hint (none with [noHints]). */
private fun PracticeState.keyPressed(
    note: MidiNote,
    flash: KeyFlash,
    needed: Set<MidiNote>?,
    advanced: Boolean,
    noHints: Boolean,
): PracticeState {
    val lit =
        copy(
            keysDown = keysDown + note,
            wrongKeys = if (flash.correct) wrongKeys - note else wrongKeys + note,
            flash = flash,
            lastKey = flash,
        ).withHint(note, flash.correct, needed, advanced)
    return if (noHints) lit.copy(hintGlow = emptySet()) else lit
}

/**
 * After a press of [note] in wait mode, with [needed] the notes the matcher still needs of the step ([advanced] when
 * the step just moved on, which drops any hint). A wrong key points to the nearest needed key and makes the needed
 * keys glow. A right key in the same step recomputes both from what is still needed (the matcher forgets chord
 * presses after the chord window), and the hint goes when nothing is.
 */
private fun PracticeState.withHint(
    note: MidiNote,
    correct: Boolean,
    needed: Set<MidiNote>?,
    advanced: Boolean,
): PracticeState =
    when {
        needed == null -> this
        advanced -> copy(hint = null, hintGlow = emptySet())
        !correct -> pointedFrom(note.number, needed)
        hint == null -> this
        else -> pointedFrom(hint.played, needed)
    }

/** The state with a hint from the [played] key to the nearest of [needed], which glow; none if nothing is needed. */
private fun PracticeState.pointedFrom(
    played: Int,
    needed: Set<MidiNote>,
): PracticeState {
    val expected = needed.filter { it.number != played }.minByOrNull { abs(it.number - played) }
    return if (expected == null) {
        copy(hint = null, hintGlow = emptySet())
    } else {
        copy(hint = wrongKeyHint(played, expected.number), hintGlow = needed)
    }
}

private fun PracticeState.released(note: MidiNote) = copy(keysDown = keysDown - note, wrongKeys = wrongKeys - note)

/** All Notes Off / All Sound Off: every key comes up, pedal or not; a running flash fades on its own timer. */
private fun PracticeState.releasedAll() = copy(keysDown = emptySet(), wrongKeys = emptySet())

/** The run is discarded: the piano is gone, nothing is on screen from it. */
private fun PracticeState.disconnected() =
    copy(
        connection = PracticeConnection.DISCONNECTED,
        keysDown = emptySet(),
        wrongKeys = emptySet(),
        phase = RunPhase.READY,
        beat = 0,
        countInLeft = 0,
        anchorNanos = null,
        quarterBpm = null,
        countInPulses = 0,
        positionTicks = null,
        liveMarks = emptyMap(),
        tap = null,
        paused = false,
    )
