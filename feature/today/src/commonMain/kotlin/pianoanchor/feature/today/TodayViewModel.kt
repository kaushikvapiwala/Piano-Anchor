package pianoanchor.feature.today

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.toLocalDateTime
import pianoanchor.core.model.Attempt
import pianoanchor.core.model.MidiDevice
import pianoanchor.core.model.MidiDeviceUnavailableException
import pianoanchor.core.model.MidiTransport
import pianoanchor.core.model.Passage
import pianoanchor.core.model.Release
import pianoanchor.core.model.Settings
import pianoanchor.core.model.StorageUnavailableException
import pianoanchor.core.model.summary
import pianoanchor.core.ports.AttemptRepositoryPort
import pianoanchor.core.ports.CalibrationRepositoryPort
import pianoanchor.core.ports.InstrumentRepositoryPort
import pianoanchor.core.ports.MidiInputPort
import pianoanchor.core.ports.SettingsRepositoryPort
import pianoanchor.core.ports.UpdateCheckPort
import pianoanchor.engine.content.Curriculum
import pianoanchor.engine.learner.LearnerModel
import pianoanchor.engine.learner.learnerDay
import pianoanchor.engine.lesson.CourseMarks
import pianoanchor.engine.lesson.CourseMarksLoader
import pianoanchor.engine.lesson.CoursePath
import pianoanchor.engine.lesson.CourseProgress
import pianoanchor.engine.lesson.PianoPedal
import pianoanchor.engine.lesson.SkillCheckGenerator
import pianoanchor.engine.lesson.skillCheckAttempts
import pianoanchor.engine.midi.PedalTapDetector
import pianoanchor.engine.midi.PianoAutoConnect
import pianoanchor.engine.midi.pedalListening
import pianoanchor.engine.midi.ready
import pianoanchor.engine.session.PassageHistory
import pianoanchor.engine.session.SessionComposer
import pianoanchor.engine.session.SessionRunner
import pianoanchor.engine.session.WeekPause
import pianoanchor.engine.session.WeekStatusUseCase
import pianoanchor.engine.session.passageHistories
import pianoanchor.engine.sight.SightLevels
import pianoanchor.engine.sight.SightReadingGenerator
import pianoanchor.engine.sight.SightStaircase
import pianoanchor.engine.update.isNewer
import kotlin.math.roundToInt
import kotlin.time.Clock

private const val MORNING_FROM_HOUR = 5
private const val AFTERNOON_FROM_HOUR = 12
private const val EVENING_FROM_HOUR = 18
private const val NANOS_PER_MILLI = 1_000_000.0

/**
 * Today: composes the day's session from [learner]'s plan and the budget in [settings], with each passage's history
 * from [attempts], and follows the selected piano from [autoConnect] (with its latency offset from [calibration]) and
 * what [autoConnect] is doing about connecting one (the host starts and stops it with the app's foreground; Today only
 * shows it and lets the learner pick an offered alternative via [use], which opens Pianos to check it). Counts the
 * practice days for the weekly goal and the 16-day exit-check line from local attempts and ear reviews.
 * The day and the greeting follow [clock] in [zone]. A store that can't be read leaves [TodayState.storageFailed]
 * until [refresh].
 *
 * With `Settings.pedalControlOn` and a Ready piano, Today reads that piano's events (one reader, closed by
 * [releasePiano]) and a tap of the sustain pedal asks to start the session on [pedalStarts], as the Start button does.
 * [progress] says which steps of the session are finished today.
 *
 * Once per learner day, when Today opens with the update check on in [settings], it asks [updateCheck] for the latest
 * release (the day is recorded first, so it is at most one request a day, whatever the answer). [TodayState.update]
 * is the latest release seen when it is newer than [installedVersion] and not dismissed; a failed check shows nothing.
 */
@Suppress("TooManyFunctions") // One small function per part of the day.
public class TodayViewModel(
    private val learner: LearnerModel,
    private val settings: SettingsRepositoryPort,
    private val attempts: AttemptRepositoryPort,
    private val input: MidiInputPort,
    private val autoConnect: PianoAutoConnect,
    private val calibration: CalibrationRepositoryPort,
    private val clock: Clock,
    private val zone: TimeZone,
    private val updateCheck: UpdateCheckPort,
    private val installedVersion: String,
    private val progress: SessionProgress,
    private val instruments: InstrumentRepositoryPort,
) : ViewModel() {
    private val weekStatus = WeekStatusUseCase(attempts, learner, zone)
    private val mutableState = MutableStateFlow(TodayState())
    public val state: StateFlow<TodayState> = mutableState.asStateFlow()

    private val pedalRequests = Channel<Unit>(Channel.BUFFERED)

    /** Each time a pedal tap asks to start the session; the host starts it as the Start button does. */
    public val pedalStarts: Flow<Unit> = pedalRequests.receiveAsFlow()
    private val checkRequests = Channel<MidiDevice>(Channel.BUFFERED)

    /** Each device the learner chose with the chip: the host opens Pianos with it to check. */
    public val pianoChecks: Flow<MidiDevice> = checkRequests.receiveAsFlow()
    private var pedalReader: Job? = null
    private var released = false
    private var pedalAsked = false

    private var load: Job? = null

    // The Ready piano the lesson is loaded for: the collector below moves it and loads again, so the first load and
    // the first emission don't both run.
    private var readyId: String? =
        autoConnect.state.value.ready
            ?.id

    init {
        pedalReader = viewModelScope.launch { readPedal() }
        viewModelScope.launch { watchPedalSetting() }
        refresh()
        viewModelScope.launch { checkForUpdate() }
        viewModelScope.launch {
            autoConnect.state.collect { connect ->
                val ready = connect.ready
                val piano = ready?.let { PianoChip(it, transportOf(it), latencyMsOf(it)) }
                mutableState.update { it.copy(piano = piano, autoConnect = connect) }
                // Another piano may have another pedal setting, so the lesson may change.
                if (ready?.id != readyId) {
                    readyId = ready?.id
                    refresh()
                }
            }
        }
    }

    /** Loads the plan and counts again, e.g. after a run was saved or a failed read. */
    public fun refresh() {
        load?.cancel()
        load = viewModelScope.launch { loadToday() }
    }

    /**
     * The chip's "Use <other>": asks the host to open Pianos and run the first-note check on [device] (it is
     * remembered only once a note arrives from it), via [pianoChecks].
     */
    public fun use(device: MidiDevice) {
        checkRequests.trySend(device)
    }

    /**
     * Claims leaving Today: true for the first caller, false once any navigation has started. From then on a pedal tap
     * is ignored, so a pedal tap and a button tap can't both navigate.
     */
    public fun beginLeaving(): Boolean {
        val first = !released
        released = true
        return first
    }

    /**
     * Stops reading the piano and returns once it is closed, so the next screen can open it (one reader per input);
     * Today then ignores the pedal.
     */
    public suspend fun releasePiano() {
        released = true
        withContext(NonCancellable) { pedalReader?.cancelAndJoin() }
    }

    /** Hides the update banner until a newer version than the one it names is released. */
    public fun dismissUpdate() {
        val release = mutableState.value.update ?: return
        mutableState.update { it.copy(update = null) }
        viewModelScope.launch {
            try {
                settings.update { it.copy(dismissedUpdate = release.version) }
            } catch (_: StorageUnavailableException) {
                // The banner stays hidden for this visit; it may come back next time.
            }
        }
    }

    /**
     * Pauses the current week after the learner confirmed: stores its Monday in `Settings.pausedWeeks` and counts
     * again. Does nothing when the week can't be paused (no pause left, or already paused).
     */
    public fun pauseWeek() {
        val week = mutableState.value.week?.takeIf { it.canPause } ?: return
        viewModelScope.launch {
            try {
                settings.update { stored ->
                    if (week.weekStart in stored.pausedWeeks) {
                        stored
                    } else {
                        stored.copy(pausedWeeks = WeekPause.pause(week.weekStart, week, stored.pausedWeeks))
                    }
                }
                refresh()
            } catch (_: StorageUnavailableException) {
                // The week stays unpaused; the card still offers the pause.
            }
        }
    }

    private suspend fun watchPedalSetting() {
        try {
            settings.settings.collect { stored ->
                mutableState.update { it.copy(pedalControl = stored.pedalControlOn) }
            }
        } catch (_: StorageUnavailableException) {
            // Without the setting the pedal stays a plain pedal.
        }
    }

    /** Follows the connected piano and turns a pedal tap on it into a request for the first card. */
    private suspend fun readPedal() {
        mutableState
            // The piano is read only while the pedal control is on, so turning it off leaves the input closed.
            .map { current -> current.piano?.device?.takeIf { current.pedalControl } }
            // Same piano, new metadata (a renamed device): keep reading, a restart would drop a tap.
            .distinctUntilChanged { old, new -> old?.id == new?.id }
            .collectLatest { device ->
                if (device != null) {
                    val detector = PedalTapDetector()
                    try {
                        input
                            .events(
                                device,
                            ).onCompletion { mutableState.update { it.copy(listening = false) } }
                            .collect { event ->
                                mutableState.update { it.copy(listening = pedalListening(it.listening, event)) }
                                val canStart = mutableState.value.pedalHint && !released && !pedalAsked
                                if (detector.onEvent(event) && canStart) {
                                    pedalAsked = true
                                    pedalRequests.trySend(Unit)
                                }
                            }
                    } catch (_: MidiDeviceUnavailableException) {
                        // The piano is gone: the chip says so, and there is no pedal control.
                    }
                }
            }
    }

    private suspend fun loadToday() {
        try {
            val now = clock.now()
            val local = now.toLocalDateTime(zone)
            // The plan follows the learner day; practice days are calendar days (as the attempts store them).
            val plan = learner.plan(learnerDay(now, zone))
            val today = local.date
            val stored = settings.settings.first()
            val history = attempts.passageHistories(Curriculum.passages)
            val windowStart = today.minus(PRACTICE_WINDOW_DAYS - 1, DateTimeUnit.DAY)
            // The streak counts weeks back to the first one that missed its goal: read it window by window.
            val report = weekStatus.load(today, stored.weeklyGoalDays, stored.pausedWeeks)
            val days = report.playedDays
            val sight = attempts.summariesWithPassagePrefix(SightReadingGenerator.ID_PREFIX)
            val learned = learner.learnedSkills()
            val placed = learner.placedSkills()
            val pedal = PianoPedal.has(instruments, readyId)
            val checks = attempts.skillCheckAttempts()
            val marks = CourseMarksLoader.load(history, placed, learner, zone, checks, pedal)
            val dueCheck = dueCheck(history, marks, checks, learnerDay(now, zone))
            val session =
                SessionComposer.compose(
                    plan,
                    Curriculum,
                    stored.dailyBudget,
                    history,
                    learned,
                    learnerDay(now, zone),
                    quizzesDone = learner.quizzesOn(learnerDay(now, zone)),
                    noteRoundDays = learner.noteRoundDays(),
                    sightLevel = SightStaircase.level(sight, SightLevels.open(learned)),
                    sightDoneToday = sight.any { learnerDay(it.startedAt, zone) == learnerDay(now, zone) },
                    placed = placed,
                    zone = zone,
                    pedal = pedal,
                    skillCheck = dueCheck,
                )
            val day = learnerDay(now, zone)
            val (done, todo) = SessionRunner.steps(session).partition { it.key() in progress.finishedOn(day) }
            mutableState.update {
                it.copy(
                    session = session,
                    steps = todo,
                    finishedMinutes = done.sumOf { it.minutes },
                    doneToday = progress.completedOn(day),
                    greeting = greetingAt(local.hour),
                    week = report.status,
                    practicedDays = days.count { day -> day in windowStart..today },
                    storageFailed = false,
                    path =
                        CoursePath.build(
                            Curriculum,
                            marks,
                            plan.due.mapTo(HashSet()) { it.skillId },
                            stored.lessonSteps.keys,
                        ),
                )
            }
        } catch (_: StorageUnavailableException) {
            mutableState.update { it.copy(session = null, steps = emptyList(), storageFailed = true, path = null) }
        }
    }

    /** The later-day rest check phrase when one is due on [day]: passed before, not transferred, takes left. */
    private fun dueCheck(
        history: Map<String, PassageHistory>,
        marks: CourseMarks,
        checks: List<Attempt>,
        day: LocalDate,
    ): Passage? =
        SkillCheckGenerator
            .due(
                CourseProgress.passedOn(Curriculum, history, zone),
                marks.transferred,
                checks.map { it.summary },
                day,
                zone,
            )?.let { SkillCheckGenerator.passage(it, day) }

    private suspend fun checkForUpdate() {
        try {
            val day = learnerDay(clock.now(), zone)

            fun Settings.due() = updateCheckOn && lastUpdateCheck != day
            if (settings.settings.first().due()) {
                var previousCheck: LocalDate? = null
                var claimed = false
                // Check again and claim the day in one update, so two Today screens opening together ask once.
                settings.update { stored ->
                    claimed = stored.due()
                    previousCheck = stored.lastUpdateCheck
                    if (claimed) stored.copy(lastUpdateCheck = day) else stored
                }
                if (claimed) fetchLatest(day, previousCheck)
            }
            mutableState.update { it.copy(update = settings.settings.first().bannerRelease()) }
        } catch (_: StorageUnavailableException) {
            // The banner is optional: without storage there is nothing to show or remember.
        }
    }

    /**
     * Asks for the latest release and stores it. A request cut short by leaving Today gives the day back (to
     * [previousCheck]), so the next Today visit asks again instead of missing the day.
     */
    private suspend fun fetchLatest(
        day: LocalDate,
        previousCheck: LocalDate?,
    ) {
        val release =
            try {
                updateCheck.latest()
            } catch (e: CancellationException) {
                withContext(NonCancellable) {
                    settings.update { if (it.lastUpdateCheck == day) it.copy(lastUpdateCheck = previousCheck) else it }
                }
                throw e
            }
        if (release != null) settings.update { it.copy(latestRelease = release) }
    }

    /** The release to announce: seen, newer than the installed version and newer than any dismissed one. */
    private fun Settings.bannerRelease(): Release? =
        latestRelease?.takeIf { release ->
            updateCheckOn &&
                isNewer(release.version, installedVersion) == true &&
                dismissedUpdate?.let { isNewer(release.version, it) } != false
        }

    private suspend fun latencyMsOf(device: MidiDevice): Int? =
        try {
            calibration.latencyOffsetNanos(device.id)?.let { (it / NANOS_PER_MILLI).roundToInt() }
        } catch (_: StorageUnavailableException) {
            null
        }
}

private fun transportOf(device: MidiDevice): Transport? =
    when (device.transport) {
        MidiTransport.USB -> Transport.USB
        MidiTransport.BLUETOOTH -> Transport.BLE
        MidiTransport.OTHER -> null
    }

private fun greetingAt(hour: Int): Greeting =
    when (hour) {
        in MORNING_FROM_HOUR until AFTERNOON_FROM_HOUR -> Greeting.MORNING
        in AFTERNOON_FROM_HOUR until EVENING_FROM_HOUR -> Greeting.AFTERNOON
        else -> Greeting.EVENING
    }
