package pianoanchor.feature.practice

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.TimeZone
import pianoanchor.core.model.Attempt
import pianoanchor.core.model.AttemptSummary
import pianoanchor.core.model.Band
import pianoanchor.core.model.BarRange
import pianoanchor.core.model.ErrorKind
import pianoanchor.core.model.Finding
import pianoanchor.core.model.MidiDevice
import pianoanchor.core.model.MidiDeviceUnavailableException
import pianoanchor.core.model.Passage
import pianoanchor.core.model.RunMode
import pianoanchor.core.model.StorageUnavailableException
import pianoanchor.core.model.Strictness
import pianoanchor.core.model.StrictnessProfile
import pianoanchor.core.model.summary
import pianoanchor.core.ports.AttemptRepositoryPort
import pianoanchor.core.ports.InstrumentRepositoryPort
import pianoanchor.core.ports.MidiInputPort
import pianoanchor.core.ports.SettingsRepositoryPort
import pianoanchor.engine.Tunables
import pianoanchor.engine.analysis.PerformanceAnalyser
import pianoanchor.engine.analysis.PerformanceAnalysis
import pianoanchor.engine.analysis.TempoReference
import pianoanchor.engine.calibration.LatencyCalibration
import pianoanchor.engine.content.Curriculum
import pianoanchor.engine.content.Memorised
import pianoanchor.engine.content.PassageLookup
import pianoanchor.engine.grading.HesitationSummary
import pianoanchor.engine.grading.LengthSummary
import pianoanchor.engine.grading.ResultsSummary
import pianoanchor.engine.grading.ResultsWordsRule
import pianoanchor.engine.grading.TimingSummary
import pianoanchor.engine.grading.noteNumber
import pianoanchor.engine.grading.noteValue
import pianoanchor.engine.guidance.BarHeat
import pianoanchor.engine.guidance.WeakSpot
import pianoanchor.engine.learner.LearnerModel
import pianoanchor.engine.learner.learnerDay
import pianoanchor.engine.lesson.CourseProgress
import pianoanchor.engine.lesson.LeftHandPulse
import pianoanchor.engine.lesson.NoteNameRule
import pianoanchor.engine.lesson.PedalGate
import pianoanchor.engine.lesson.PianoPedal
import pianoanchor.engine.lesson.RestEntries
import pianoanchor.engine.lesson.SKILL_CHECK_ID_PREFIX
import pianoanchor.engine.lesson.SkillCheckGenerator
import pianoanchor.engine.lesson.SkillCheckId
import pianoanchor.engine.lesson.SkillChecks
import pianoanchor.engine.matcher.TempoRung
import pianoanchor.engine.matcher.pulseBpm
import pianoanchor.engine.midi.PedalTapDetector
import pianoanchor.engine.midi.pedalListening
import pianoanchor.engine.profile
import pianoanchor.engine.sight.SightLevels
import pianoanchor.engine.sight.SightReadingGenerator
import pianoanchor.engine.sight.SightStaircase

/**
 * The results of the run saved as [attemptId] in [attempts]: [ResultsState.Loading] until it is read, then
 * [ResultsState.Ready] or [ResultsState.NotFound], or [ResultsState.Unavailable] when the store can't be read. The
 * run number is one more than the passage's runs started before this one. [rung] is the rung the run was played on
 * (Practice passes it, so rungs that share a tempo stay distinct); [ladderDone] says the practice screen ended the
 * tempo ladder with this run. The run is analysed with the strictness stored
 * in [settings] (Standard if unreadable), on [analysisDispatcher], off the main thread, so a long passage doesn't
 * stall the screen as it opens.
 *
 * With `Settings.pedalControlOn`, a tap of the sustain pedal on the piano [device] (read from [input]; the run that
 * led here has closed it) asks for the primary action on [pedalContinues] once the results show, and [pedalHint] says
 * so (not for a passage with pedal marks: lifting the pedal at the end is music). [releasePiano] closes the reader
 * before another screen opens the piano (one reader per input).
 *
 * The staff's bar heat ([ResultsState.Ready.heat]) is read from the passage's newest runs
 * (`AttemptRepositoryPort.recent`); a store that can't be read leaves the results without it.
 *
 * A daily sight-reading exercise has no run number and no spot loop; [ResultsState.Ready.sight] says how it moved the
 * level, from the staircase over the attempts up to and before this one, capped at the level [learner] has opened.
 *
 * A later-day rest check ([ResultsState.Ready.check]) says where the first slip after a rest was and whether another
 * take is left today.
 */
@Suppress("TooManyFunctions") // One small function per part of the results.
public class ResultsViewModel(
    private val attemptId: String,
    private val rung: TempoRung,
    private val attempts: AttemptRepositoryPort,
    private val settings: SettingsRepositoryPort,
    private val learner: LearnerModel,
    private val instruments: InstrumentRepositoryPort,
    private val device: MidiDevice,
    private val input: MidiInputPort,
    private val analysisDispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val passageOf: (String) -> Passage? = PassageLookup::byId,
    private val ladderDone: Boolean = false,
    private val zone: TimeZone = TimeZone.UTC,
) : ViewModel() {
    private val mutableState = MutableStateFlow<ResultsState>(ResultsState.Loading)
    public val state: StateFlow<ResultsState> = mutableState.asStateFlow()

    private var loading: Job? = null
    private var pedalReader: Job? = null
    private val pedalOn = MutableStateFlow(false)
    private val connected = MutableStateFlow(true)
    private val listening = MutableStateFlow(false)
    private val pedalRequests = Channel<Unit>(Channel.BUFFERED)

    /** Emits when a pedal tap asks for the primary action ("Try again", or "Finish lesson" in a lesson). */
    public val pedalContinues: Flow<Unit> = pedalRequests.receiveAsFlow()

    /** True when the results show "Tap the pedal to continue": a tap acts, and the piano is connected and open. */
    public val pedalHint: StateFlow<Boolean> =
        combine(pedalOn, connected, listening, state) { on, link, ears, current ->
            on && link && ears && current is ResultsState.Ready && !current.pedalMarks
        }.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    init {
        retry()
        pedalReader = viewModelScope.launch { readPedal() }
        viewModelScope.launch { watchPedalSetting() }
    }

    /** Stops reading the piano and returns once it is closed, so the next screen can open it. */
    public suspend fun releasePiano() {
        connected.value = false
        withContext(NonCancellable) { pedalReader?.cancelAndJoin() }
    }

    private suspend fun watchPedalSetting() {
        try {
            settings.settings.collect { stored -> pedalOn.value = stored.pedalControlOn }
        } catch (_: StorageUnavailableException) {
            // Without the setting the pedal stays a plain pedal.
        }
    }

    private suspend fun readPedal() {
        val detector = PedalTapDetector()
        try {
            input.events(device).onCompletion { listening.value = false }.collect { event ->
                listening.value = pedalListening(listening.value, event)
                if (detector.onEvent(event) && pedalHint.value) {
                    // One request: the host leaves for the next screen.
                    pedalOn.value = false
                    pedalRequests.trySend(Unit)
                }
            }
        } catch (_: MidiDeviceUnavailableException) {
            // The piano is gone: there is no pedal control.
        }
        connected.value = false
    }

    /**
     * Reads the run again ([ResultsState.Loading] meanwhile), e.g. after [ResultsState.Unavailable]; a read still
     * running is cancelled, so only the newest one sets the state.
     */
    public fun retry() {
        loading?.cancel()
        mutableState.value = ResultsState.Loading
        loading =
            viewModelScope.launch {
                mutableState.value =
                    try {
                        load()
                    } catch (_: StorageUnavailableException) {
                        ResultsState.Unavailable
                    }
            }
    }

    private suspend fun load(): ResultsState {
        val attempt = attempts.get(attemptId) ?: return ResultsState.NotFound
        val passage = passageOf(attempt.passageId)
        val sight = sightOutcome(attempt)
        val isCheck = SkillChecks.parse(attempt.passageId) != null
        val strictness = storedStrictness()
        val analysed = analyse(passage, attempt, strictness)
        val summary = analysed?.first
        val tiles = tilesOf(passage, summary, attempt)
        val lesson = lessonResult(attempt)
        val words = ResultsWordsRule.of(summary ?: waitSummary(attempt), attempt.tempoBpm, attempt.band)
        return ResultsState.Ready(
            passageTitle = passage?.title ?: attempt.passageId,
            runNumber = runNumber(attempt, sight),
            band = attempt.band,
            // Wait mode moves on only when a step is right, so a finished run has every step correct.
            correctSteps = summary?.correctPitches ?: attempt.stepCount,
            stepCount = summary?.scoreNotes ?: attempt.stepCount,
            wrongNotes = summary?.wrongNotes ?: attempt.wrongNotes,
            incompleteChords = summary?.incompleteChords ?: attempt.incompleteChords,
            missedNotes = summary?.missedNotes ?: 0,
            tempoBpm = attempt.tempoBpm?.let { passage?.let { p -> pulseBpm(p.timeSignature, it) } ?: it },
            timing = tiles.timing,
            length = tiles.length,
            hesitation = tiles.hesitation,
            mode = attempt.mode,
            // A check is a one-off take: no loop, climb or slower take that would pass the day's limit.
            spot = analysed?.second.takeUnless { isCheck },
            rung = rung,
            words = words,
            shiftBeats = shiftBeats(summary?.timing, attempt.tempoBpm),
            sight = sight,
            lesson = lesson,
            pedalMarks = passage?.pedal?.isNotEmpty() == true,
            heat = passage?.let { barHeat(it, attempt, strictness) },
            nextRung = nextRungOf(attempt.band, sight).takeUnless { isCheck },
            slowerRung = slowerRungOf(attempt.band, sight).takeUnless { isCheck },
            ladderDone = ladderDone,
            memoryReady = memoryReady(passage, attempt.mode),
            pedalMissed = pedalMissed(attempt, lesson),
            check = checkOutcome(attempt, passage, strictness),
        )
    }

    /**
     * What a later-day rest check said: the first slip after a rest, whether a hint aided the take, whether it counts
     * and whether takes are left today. Null for any other run, and when the store can't be read.
     */
    private suspend fun checkOutcome(
        attempt: Attempt,
        passage: Passage?,
        strictness: StrictnessProfile,
    ): CheckOutcome? {
        val check = SkillChecks.parse(attempt.passageId)
        val checks =
            try {
                attempts.summariesWithPassagePrefix(SKILL_CHECK_ID_PREFIX)
            } catch (_: StorageUnavailableException) {
                null
            }
        return if (check == null || checks == null) null else outcomeOf(check, checks, attempt, passage, strictness)
    }

    private suspend fun outcomeOf(
        check: SkillCheckId,
        checks: List<AttemptSummary>,
        attempt: Attempt,
        passage: Passage?,
        strictness: StrictnessProfile,
    ): CheckOutcome {
        val slip =
            passage?.let { music ->
                withContext(analysisDispatcher) {
                    WeakSpot.analyse(music, attempt, strictness)?.let { RestEntries.firstSlip(music, it) }
                }
            }
        val day = learnerDay(attempt.startedAt, zone)
        val sameVariant = checks.filter { it.passageId == attempt.passageId }
        // A take that names a slip never counts, whatever its band says.
        val counted = slip == null && SkillChecks.counts(attempt, sameVariant, zone)
        return CheckOutcome(
            check.skillId,
            slip,
            attempt.hintShown,
            counted,
            SkillCheckGenerator.takesLeft(checks, check.skillId, day, zone),
        )
    }

    /**
     * True when [attempt] is a clean, hint-free Wait run of a course passage with pedal marks that pressed the pedal
     * fewer times than a pedal concept of it needs (`PedalGate`), and that concept is not passed yet, on a piano that
     * has a pedal. Never alongside "Lesson passed" ([lesson]), and null-safe: a store that can't be read says nothing.
     */
    private suspend fun pedalMissed(
        attempt: Attempt,
        lesson: LessonResult?,
    ): Boolean {
        val passage = Curriculum.passage(attempt.passageId)
        return passage != null && passage.pedal.isNotEmpty() && lesson != LessonResult.PASSED &&
            attempt.isCleanUnaidedWait() && missesPedalConcept(attempt, passage)
    }

    private fun Attempt.isCleanUnaidedWait() =
        mode !in setOf(RunMode.MEMORY, RunMode.TAP, RunMode.TAP_HOLD) && band == Band.CLEAN && tempoBpm == null &&
            !hintShown && spot == null

    private suspend fun missesPedalConcept(
        attempt: Attempt,
        passage: Passage,
    ): Boolean =
        try {
            val placed = learner.placedSkills()
            val missed =
                courseConceptsOf(attempt).filter { it.id !in placed }.any { concept ->
                    val needed = PedalGate.minPresses(Curriculum, passage, concept.id)
                    needed > 0 && attempt.pedalPresses < needed && !passed(concept.id)
                }
            missed && PianoPedal.has(instruments, device.id)
        } catch (_: StorageUnavailableException) {
            false
        }

    /** Whether some passage of [conceptId] has a clean unaided wait-mode run that counts for it (`PedalGate`). */
    private suspend fun passed(conceptId: String): Boolean =
        Curriculum.passages.filter { conceptId in it.skills }.any {
            attempts.firstCleanUnaidedWaitRun(it.id, PedalGate.minPresses(Curriculum, it, conceptId)) != null
        }

    private suspend fun memoryReady(
        passage: Passage?,
        mode: RunMode,
    ): Boolean {
        if (!ladderDone || passage?.piece != true || mode != RunMode.PRACTICE) return false
        return !Memorised.of(attempts.firstCleanRun(passage.id), attempts.cleanMemoryRuns(passage.id), zone)
    }

    /** The Timing, Note length and Hesitation tiles of [summary] (none for an unknown passage or a loop). */
    private fun tilesOf(
        passage: Passage?,
        summary: ResultsSummary?,
        attempt: Attempt,
    ): Tiles =
        if (passage == null || summary == null) {
            Tiles(null, null, null)
        } else {
            Tiles(
                timing =
                    summary.timing?.let {
                        timingTile(
                            passage,
                            it,
                            calibrated = attempt.latencyOffsetNanos != null,
                        )
                    },
                length = summary.length?.let { lengthTile(passage, it) },
                hesitation = summary.hesitation?.let { hesitationTile(it) },
            )
        }

    /**
     * The run's summary and the bars to loop, off the main thread; null for an unknown passage and for a loop, whose
     * notes and steps are the slice's, not the piece's (no analysis against the whole piece).
     */
    private suspend fun analyse(
        passage: Passage?,
        attempt: Attempt,
        strictness: StrictnessProfile,
    ): Pair<ResultsSummary, BarRange?>? =
        passage?.takeIf { attempt.spot == null }?.let {
            withContext(analysisDispatcher) {
                val analysis = WeakSpot.analyse(it, attempt, strictness)
                ResultsSummary.of(it, attempt, analysis) to WeakSpot.find(it, attempt, analysis?.findings.orEmpty())
            }
        }

    /** The faster rung "Next" plays: after a clean run when one exists; none for a sight-reading exercise. */
    private fun nextRungOf(
        band: Band,
        sight: SightOutcome?,
    ): TempoRung? = rung.above()?.takeIf { band == Band.CLEAN && sight == null }

    /** The rung "Slower" plays: below the run's after a keep-practising run, never from Wait or in sight-reading. */
    private fun slowerRungOf(
        band: Band,
        sight: SightOutcome?,
    ): TempoRung? = rung.below().takeIf { band == Band.KEEP_PRACTISING && sight == null && rung != TempoRung.WAIT }

    /** The passage's newest runs for the bar heat; null when the store can't be read. */
    private suspend fun recentRuns(passageId: String): List<Attempt>? =
        try {
            attempts.recent(passageId, Tunables.BAR_HEAT_RUNS).first()
        } catch (_: StorageUnavailableException) {
            null
        }

    /**
     * The bar heat over the passage's newest runs ([BarHeat.shownFor] says which runs get it); null too when no run
     * has an analysis or when the store can't be read: the results still show without it.
     */
    private suspend fun barHeat(
        passage: Passage,
        attempt: Attempt,
        strictness: StrictnessProfile,
    ): ResultsHeat? {
        val recent = if (BarHeat.shownFor(attempt)) recentRuns(attempt.passageId) else null
        return recent
            ?.let { runs -> withContext(analysisDispatcher) { BarHeat.of(passage, runs, strictness) } }
            ?.let { ResultsHeat(passage, it) }
    }

    /**
     * What [attempt] did for the course concepts of its passage that the learner was not placed past: PASSED when it is
     * the first clean wait-mode run with no hint for one of them, CLEAN_WITH_HINTS when it is clean with hints and one
     * of them is not passed yet. Null when a store can't be read: the results still show.
     */
    private suspend fun lessonResult(attempt: Attempt): LessonResult? {
        val clean =
            attempt.mode != RunMode.MEMORY && attempt.band == Band.CLEAN && attempt.tempoBpm == null &&
                attempt.spot == null
        return if (clean) {
            try {
                lessonResultOfCleanRun(attempt)
            } catch (_: StorageUnavailableException) {
                null
            }
        } else {
            null
        }
    }

    private suspend fun lessonResultOfCleanRun(attempt: Attempt): LessonResult? {
        val placed = learner.placedSkills()
        val concepts = courseConceptsOf(attempt).filter { it.id !in placed }
        if (concepts.isEmpty()) return null
        // For each concept, when each of its passages first had a clean run with no hint that counts for it (a pedal
        // concept needs the presses: `PedalGate`).
        val firstRuns =
            concepts.map { concept ->
                Curriculum.passages
                    .filter { concept.id in it.skills }
                    .mapNotNull {
                        attempts.firstCleanUnaidedWaitRun(
                            it.id,
                            PedalGate.minPresses(Curriculum, it, concept.id),
                        )
                    }
            }
        return if (attempt.hintShown) {
            LessonResult.CLEAN_WITH_HINTS.takeIf { firstRuns.any { it.isEmpty() } }
        } else {
            // This run counts for the concept, and no passage of it had a counting run before this one.
            val passage = Curriculum.passage(attempt.passageId)
            LessonResult.PASSED.takeIf {
                concepts.indices.any { i ->
                    val needed = passage?.let { PedalGate.minPresses(Curriculum, it, concepts[i].id) } ?: 0
                    attempt.pedalPresses >= needed && firstRuns[i].none { it < attempt.startedAt }
                }
            }
        }
    }

    /** The course concepts the passage of [attempt] exercises (none for a sight-reading exercise). */
    private fun courseConceptsOf(attempt: Attempt) =
        Curriculum
            .passage(attempt.passageId)
            ?.let { passage ->
                CourseProgress.skills(Curriculum).filter { it.id in passage.skills }
            }.orEmpty()

    /** One more than the passage's runs started before [attempt]; none for a sight-reading exercise. */
    private suspend fun runNumber(
        attempt: Attempt,
        sight: SightOutcome?,
    ): Int? = if (sight == null) attempts.countStartedBefore(attempt.passageId, attempt.startedAt) + 1 else null

    /** How [attempt] moved the sight-reading level; null when it is not a sight-reading exercise. */
    private suspend fun sightOutcome(attempt: Attempt): SightOutcome? {
        val (level, _) = SightReadingGenerator.parse(attempt.passageId) ?: return null
        val open = SightLevels.open(learner.learnedSkills())
        val all = attempts.summariesWithPassagePrefix(SightReadingGenerator.ID_PREFIX)
        val upTo = all.takeWhile { it.id != attempt.id } + attempt.summary
        val before = upTo.dropLast(1)
        val now = SightStaircase.level(upTo, open)
        val change =
            when {
                before.any { it.passageId == attempt.passageId } -> SightChange.REPLAY
                now > SightStaircase.level(before, open) -> SightChange.UP
                now < SightStaircase.level(before, open) -> SightChange.DOWN
                else -> SightChange.STAYS
            }
        return SightOutcome(level, change, now)
    }

    private fun shiftBeats(
        timing: TimingSummary?,
        tempoBpm: Int?,
    ): Double =
        if (timing == null ||
            tempoBpm == null
        ) {
            0.0
        } else {
            ResultsWordsRule.shiftBeats(timing.medianSignedDeviationMs, tempoBpm)
        }

    /** The learner's strictness profile, read on each load; Standard when the settings can't be read. */
    private suspend fun storedStrictness(): StrictnessProfile =
        try {
            settings.settings
                .first()
                .strictness
                .profile()
        } catch (_: StorageUnavailableException) {
            Strictness.STANDARD.profile()
        }

    private fun timingTile(
        passage: Passage,
        timing: TimingSummary,
        calibrated: Boolean,
    ) = TimingTile(
        meanMs = timing.meanAbsDeviationMs,
        calibrated = calibrated,
        worst = timing.worst?.let { TimingWorst(it.kind == ErrorKind.LATE, noteNumber(passage, it.at)) },
    )

    private fun lengthTile(
        passage: Passage,
        length: LengthSummary,
    ) = LengthTile(
        heldRightPercent = length.heldRightPercent,
        worst =
            length.worst?.let {
                val shortBass = it.at.pitch.takeIf { _ -> LeftHandPulse.isShortUseBass(passage, it) }
                LengthWorst(
                    it.kind == ErrorKind.TOO_LONG,
                    noteNumber(passage, it.at),
                    noteValue(passage, it.at),
                    shortBass?.let { pitch -> NoteNameRule.keyNameOf(pitch.number) },
                )
            },
    )

    private fun hesitationTile(hesitation: HesitationSummary) =
        HesitationTile(
            count = hesitation.count,
            longest =
                hesitation.longestMs?.let { ms ->
                    hesitation.longestAt?.let { Pause((ms + MILLIS_PER_TENTH / 2) / MILLIS_PER_TENTH, it.pitch.name) }
                },
        )
}

private const val MILLIS_PER_TENTH = 100

/** The tiles behind Details that a run can fill. */
private class Tiles(
    val timing: TimingTile?,
    val length: LengthTile?,
    val hesitation: HesitationTile?,
)

/** What an attempt with no analysis says: its own counts, no timing, length or pauses. */
private fun waitSummary(attempt: Attempt) =
    ResultsSummary(
        correctPitches = attempt.stepCount,
        scoreNotes = attempt.stepCount,
        timing = null,
        length = null,
        hesitation = null,
        wrongNotes = attempt.wrongNotes,
        incompleteChords = attempt.incompleteChords,
    )
