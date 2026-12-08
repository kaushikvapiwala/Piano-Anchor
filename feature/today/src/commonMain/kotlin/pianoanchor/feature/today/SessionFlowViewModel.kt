package pianoanchor.feature.today

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.takeWhile
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import pianoanchor.core.model.Attempt
import pianoanchor.core.model.InputOpened
import pianoanchor.core.model.LinkDropped
import pianoanchor.core.model.MidiDevice
import pianoanchor.core.model.MidiDeviceUnavailableException
import pianoanchor.core.model.Rating
import pianoanchor.core.model.RunMode
import pianoanchor.core.model.Settings
import pianoanchor.core.model.StorageUnavailableException
import pianoanchor.core.ports.AttemptRepositoryPort
import pianoanchor.core.ports.MidiInputPort
import pianoanchor.core.ports.SettingsRepositoryPort
import pianoanchor.engine.Tunables
import pianoanchor.engine.content.Curriculum
import pianoanchor.engine.guidance.WeakSpot
import pianoanchor.engine.learner.LearnerModel
import pianoanchor.engine.learner.learnerDay
import pianoanchor.engine.lesson.CourseProgress
import pianoanchor.engine.matcher.TapOffer
import pianoanchor.engine.matcher.TempoRung
import pianoanchor.engine.midi.PedalTapDetector
import pianoanchor.engine.midi.PianoAutoConnect
import pianoanchor.engine.midi.StartKey
import pianoanchor.engine.midi.StartKeyTap
import pianoanchor.engine.midi.ready
import pianoanchor.engine.profile
import pianoanchor.engine.session.Card
import pianoanchor.engine.session.PassageHistory
import pianoanchor.engine.session.Session
import pianoanchor.engine.session.SessionRunner
import pianoanchor.engine.session.SessionStep
import pianoanchor.engine.session.passageHistories
import kotlin.math.roundToInt
import kotlin.time.Clock
import kotlin.time.Instant

private const val MILLIS_PER_SECOND = 1_000L
private const val SECONDS_PER_MINUTE = 60.0
private const val MAX_LEARNED_SHOWN = 3

/**
 * The one-tap session: runs the day's [steps][SessionRunner] one after another. Each step is opened on [opens] (the
 * host navigates to the step's screen) and gets control back through [stepFinished]. Between two steps (and before
 * step 0 when the opening step is a song with an alternative and a piano is Ready) a card counts down
 * [Tunables.SESSION_NEXT_COUNTDOWN_S] seconds before the next step opens; [goNow] (or a tap of the sustain pedal,
 * which this ViewModel reads only while that card shows and `Settings.pedalControlOn` is set) opens it at once. After
 * the last step the [SessionFlowState.recap] shows what was played and learned. Finished steps are recorded in
 * [progress], so leaving with [exit] and starting again resumes at the first unfinished step.
 *
 * Steps and the pedal reader use the Ready device from [autoConnect]. The one piano reader (the pedal) is closed, and
 * joined, before a step is opened; the host also awaits [releasePiano] before it leaves for another screen.
 */
@Suppress("TooManyFunctions") // One small function per control of the flow.
public class SessionFlowViewModel(
    private val learner: LearnerModel,
    private val settings: SettingsRepositoryPort,
    private val attempts: AttemptRepositoryPort,
    private val input: MidiInputPort,
    private val autoConnect: PianoAutoConnect,
    private val clock: Clock,
    private val zone: TimeZone,
    private val progress: SessionProgress,
) : ViewModel() {
    private val mutableState = MutableStateFlow(SessionFlowState(emptyList(), 0))
    public val state: StateFlow<SessionFlowState> = mutableState.asStateFlow()

    private val openings = Channel<TodayTarget>(Channel.BUFFERED)

    /** Where the host goes next: the screen of the step to run, or Pianos when no piano is Ready. */
    public val opens: Flow<TodayTarget> = openings.receiveAsFlow()

    // Not buffered for later: a leave sent while no Results collects it is dropped, so it can't close a later Results.
    private val leaves = MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    /**
     * The countdown reached zero, or [goNow] was called, while Results shows the strip: the host leaves Results, and
     * [stepFinished] then opens the next step.
     */
    public val leaveResults: Flow<Unit> = leaves.asSharedFlow()

    private var onResults = false
    private var countdown: Job? = null
    private var pedalReader: Job? = null
    private var startedAt: Instant = clock.now()
    private var learnedBefore: Set<String> = emptySet()
    private var stepsDone = 0
    private var finishedPassages = emptyList<Card.PassageCard>()
    private var results = emptyList<StepResult>()
    private var awaitingStep = false
    private var starting: Job? = null

    private val day: LocalDate get() = learnerDay(clock.now(), zone)

    /**
     * Starts the run of [session] without the steps of the cards at the indices [skipped] in [Session.cards] and
     * without the steps already finished today, and opens the first step. A start while an earlier one is still
     * running (a double tap) is ignored.
     */
    public fun start(
        session: Session,
        skipped: Set<Int>,
    ) {
        if (starting?.isActive == true) return
        startedAt = clock.now()
        stepsDone = 0
        finishedPassages = emptyList()
        results = emptyList()
        awaitingStep = false
        onResults = false
        mutableState.value = SessionFlowState(emptyList(), 0)
        starting =
            viewModelScope.launch {
                // A day already completed starts the whole session again (and forgets the earlier run); one left midway
                // resumes after its finished steps, also after a restart of the app.
                val finished =
                    if (progress.completedOn(day)) {
                        progress.restart(day)
                        emptySet()
                    } else {
                        progress.finishedOn(day)
                    }
                val steps = SessionRunner.steps(session, skipped).filter { it.key() !in finished }
                val firstAlternative = (steps.firstOrNull() as? SessionStep.Practise)?.card?.alternative
                val offerFirstAlternative = firstAlternative != null && autoConnect.state.value.ready != null
                mutableState.value = SessionFlowState(steps, if (offerFirstAlternative) -1 else 0)
                learnedBefore = learnedNow()
                when {
                    steps.isEmpty() -> {
                        showRecap()
                    }

                    offerFirstAlternative -> {
                        showBetween(
                            steps.first(),
                            Tunables.SESSION_NEXT_COUNTDOWN_S,
                            paused = false,
                        )
                    }

                    else -> {
                        open(0)
                    }
                }
            }
    }

    /**
     * The step on screen is done: the strip between steps shows, or the recap after the last. When Results already
     * counted down on the strip ([resultsShown]), the next step opens at once instead.
     */
    public fun stepFinished() {
        val flow = mutableState.value
        if (onResults && flow.between != null) {
            onResults = false
            goNow()
            return
        }
        val step = flow.steps.getOrNull(flow.current)
        if (!awaitingStep || step == null) return
        val next = flow.steps.getOrNull(flow.current + 1)
        noteFinished(step)
        viewModelScope.launch {
            val result = settle(step)
            if (next == null) {
                showRecap()
            } else {
                showBetween(next, Tunables.SESSION_NEXT_COUNTDOWN_S, paused = false, result = result)
            }
        }
    }

    /**
     * Results of the current step is on screen: the step is finished and the strip counts down to the next step on
     * it. Called again when Results returns from "Try again" or a spot loop, it restarts the countdown. After the last
     * step nothing starts: Results offers "Continue", and [stepFinished] shows the recap.
     */
    public fun resultsShown() {
        val flow = mutableState.value
        val between = flow.between
        if (onResults && between != null) {
            mutableState.value =
                flow.copy(between = between.copy(secondsLeft = Tunables.SESSION_NEXT_COUNTDOWN_S, paused = false))
            startCountdown()
            return
        }
        val step = flow.steps.getOrNull(flow.current)
        val next = flow.steps.getOrNull(flow.current + 1)
        if (!awaitingStep || step == null || next == null) return
        onResults = true
        noteFinished(step)
        // The strip shows at once, so a tap on Results (Try again, the pedal) already finds it to pause or go on.
        mutableState.update { it.copy(between = Between(next, Tunables.SESSION_NEXT_COUNTDOWN_S, paused = false)) }
        startCountdown()
        viewModelScope.launch {
            val result = settle(step)
            mutableState.update { it.copy(lastResult = result) }
        }
    }

    /** Notes [step] as finished, before any coroutine runs, so a read by Today right after the call already sees it. */
    private fun noteFinished(step: SessionStep) {
        awaitingStep = false
        stepsDone++
        (step.card as? Card.PassageCard)?.let { finishedPassages = finishedPassages + it }
        progress.recordFinished(day, step)
    }

    /** Saves the finished [step] and returns what it achieved. */
    private suspend fun settle(step: SessionStep): StepResult? {
        progress.flush()
        return resultOf(step)?.also { results = results + it }
    }

    /** Freezes the countdown on the strip between steps. */
    public fun pauseCountdown() {
        val between = mutableState.value.between?.takeIf { !it.paused } ?: return
        countdown?.cancel()
        mutableState.update { it.copy(between = between.copy(paused = true)) }
    }

    /** Continues a frozen countdown. */
    public fun resumeCountdown() {
        val between = mutableState.value.between?.takeIf { it.paused } ?: return
        mutableState.update { it.copy(between = between.copy(paused = false)) }
        startCountdown()
    }

    /** Leaves out the step the strip between steps announces; the one after it (or the recap) comes next. */
    public fun skipStep() {
        val flow = mutableState.value
        val between = flow.between ?: return
        val steps = flow.steps.filterIndexed { index, _ -> index != flow.current + 1 }
        val next = steps.getOrNull(flow.current + 1)
        if (next == null) {
            // Stop the countdown now: a tick before the recap shows must not open a step past the list.
            countdown?.cancel()
            mutableState.value = flow.copy(steps = steps, between = null)
            viewModelScope.launch { showRecap() }
        } else {
            mutableState.value = flow.copy(steps = steps, between = between.copy(next = next))
        }
    }

    /**
     * Swaps the announced song step to the card's alternative and starts it now. Does nothing unless the card between
     * steps announces a song's Practise step that has an alternative. The song's steps are rebuilt for the alternative
     * ([SessionRunner.steps]), so its play-along (or none) and minutes follow the alternative piece.
     */
    public fun playAlternative() {
        val flow = mutableState.value
        val between = flow.between
        val alternative = (between?.next as? SessionStep.Practise)?.card?.alternative
        if (between == null || alternative == null) return
        val song = between.next.card
        val first = flow.current + 1
        val rebuilt = SessionRunner.steps(Session(listOf(alternative), 0, 0, alternative.minutes, 0, emptyList()))
        val steps =
            flow.steps.take(first) + rebuilt + flow.steps.drop(first).filter { it.card != song }
        mutableState.value = flow.copy(steps = steps, between = between.copy(next = steps[first]))
        goNow()
    }

    /** Opens the next step now, without waiting for the countdown. */
    public fun goNow() {
        val flow = mutableState.value
        if (flow.between == null) return
        if (onResults) {
            leaves.tryEmit(Unit)
            return
        }
        val index = flow.current + 1
        mutableState.value = flow.copy(current = index, between = null)
        viewModelScope.launch { open(index) }
    }

    /** Back to Today: stops the countdown and the pedal reader. Steps finished so far stay done. */
    public fun exit() {
        awaitingStep = false
        onResults = false
        viewModelScope.launch {
            releasePiano()
            mutableState.value = SessionFlowState(emptyList(), 0)
        }
    }

    /** Stops the countdown and the pedal reader, and returns once the piano is closed (one reader per input). */
    public suspend fun releasePiano() {
        withContext(NonCancellable) {
            countdown?.cancelAndJoin()
            pedalReader?.cancelAndJoin()
        }
        countdown = null
        pedalReader = null
    }

    private suspend fun open(index: Int) {
        releasePiano()
        onResults = false
        mutableState.update { it.copy(current = index, between = null, lastResult = null, pedalHint = false) }
        val device = autoConnect.state.value.ready
        awaitingStep = device != null
        val step = mutableState.value.steps[index]
        openings.send(
            device?.let { targetOf(step.card, it, backing = step is SessionStep.PlayAlong) } ?: TodayTarget.Pianos,
        )
    }

    private suspend fun showBetween(
        next: SessionStep,
        secondsLeft: Int,
        paused: Boolean,
        result: StepResult? = null,
    ) {
        val controls = startControls()
        val device = autoConnect.state.value.ready
        // The hint waits until the reader is open (InputOpened), so a tap it asks for is heard.
        mutableState.update {
            it.copy(
                between = Between(next, secondsLeft, paused),
                lastResult = result,
                pedalHint = false,
            )
        }
        if (!paused) startCountdown()
        if (device != null && (controls.pedalControlOn || controls.startKey != null)) {
            pedalReader = viewModelScope.launch { readStartInputs(device, controls) }
        }
    }

    private fun startCountdown() {
        countdown?.cancel()
        countdown =
            viewModelScope.launch {
                while ((mutableState.value.between?.secondsLeft ?: 0) > 0) {
                    delay(MILLIS_PER_SECOND)
                    mutableState.update { flow ->
                        flow.copy(between = flow.between?.let { it.copy(secondsLeft = it.secondsLeft - 1) })
                    }
                }
                goNow()
            }
    }

    private suspend fun readStartInputs(
        device: MidiDevice,
        controls: Settings,
    ) {
        val pedal = PedalTapDetector()
        val tap = controls.startKey?.let(::StartKeyTap)
        var previous: SessionStep? = null
        var keyIsSafe = false
        try {
            input
                .events(device)
                .takeWhile { autoConnect.state.value.ready == device }
                .onCompletion { mutableState.update { it.copy(pedalHint = false) } }
                .collect { event ->
                    if (controls.pedalControlOn) {
                        when (event) {
                            is InputOpened -> mutableState.update { it.copy(pedalHint = it.between != null) }
                            is LinkDropped -> mutableState.update { it.copy(pedalHint = false) }
                            else -> Unit
                        }
                    }
                    val next = mutableState.value.between?.next ?: return@collect
                    if (next != previous) {
                        previous = next
                        tap?.reset()
                        keyIsSafe = controls.startKey?.let { keyIsSafeFor(next, it) } == true
                    }
                    val keyTapped = tap?.onEvent(event) == true
                    val pedalTapped = controls.pedalControlOn && pedal.onEvent(event)
                    val requested = (keyTapped && keyIsSafe) || pedalTapped
                    if (requested && mutableState.value.between?.next == next) goNow()
                }
        } catch (_: MidiDeviceUnavailableException) {
            // The countdown continues after a piano disconnects.
        }
    }

    private suspend fun keyIsSafeFor(
        next: SessionStep,
        key: Int,
    ): Boolean {
        val card = next.card as? Card.PassageCard ?: return false
        return StartKey.safeFor(key, card.passage) && !offersAnyKeyTap(card)
    }

    private suspend fun offersAnyKeyTap(card: Card.PassageCard): Boolean {
        if (card is Card.Lesson || card.mode != RunMode.PRACTICE || card.rung == TempoRung.WAIT) return false
        return try {
            val history = PassageHistory(lastPlayed = null, cleanTempos = attempts.cleanTempos(card.passage.id))
            TapOffer.wanted(card.passage, history)
        } catch (_: StorageUnavailableException) {
            true
        }
    }

    private suspend fun startControls(): Settings =
        try {
            settings.settings.first()
        } catch (_: StorageUnavailableException) {
            Settings(pedalControlOn = false)
        }

    private suspend fun showRecap() {
        onResults = false
        releasePiano()
        val recap =
            SessionRecap(
                minutes = ((clock.now() - startedAt).inWholeSeconds / SECONDS_PER_MINUTE).roundToInt(),
                stepsDone = stepsDone,
                learned = newlyLearned(),
                tip = weakestSpot(),
                results = results,
            )
        progress.markCompleted(day)
        mutableState.update { it.copy(between = null, recap = recap, pedalHint = false) }
    }

    /** What [step] achieved, read from the stores; null when there is nothing to say or a store is unreadable. */
    private suspend fun resultOf(step: SessionStep): StepResult? =
        try {
            when (step) {
                is SessionStep.WarmUp -> {
                    val quizzes = (step.card as? Card.Quizzes)?.quizzes.orEmpty()
                    val today = learner.reviewsOf(quizzes.map { it.skillId }.distinct()).filter { it.day == day }
                    StepResult
                        .WarmUp(today.size, today.count { it.rating == Rating.GOOD || it.rating == Rating.EASY })
                        .takeIf { today.isNotEmpty() }
                }

                is SessionStep.Learn -> {
                    val passed =
                        CourseProgress.passed(
                            Curriculum,
                            attempts.passageHistories(Curriculum.passages),
                            learner.placedSkills(),
                        )
                    StepResult.Learn(step.card.skill.title, step.card.skill.id in passed)
                }

                is SessionStep.PlayAlong -> {
                    StepResult.PlayAlong(step.card.passage.title)
                }

                is SessionStep.Ear -> {
                    val reviewed =
                        learner.reviewsOf(step.card.skills.map { it.id }).filter { it.day == day }.map { it.skillId }
                    StepResult.Ear(reviewed.distinct().size).takeIf { reviewed.isNotEmpty() }
                }

                else -> {
                    null
                }
            }
        } catch (_: StorageUnavailableException) {
            null
        }

    private suspend fun learnedNow(): Set<String> =
        try {
            learner.learnedSkills()
        } catch (_: StorageUnavailableException) {
            emptySet()
        }

    /** The skills that became learned during the run, at most [MAX_LEARNED_SHOWN]. */
    private suspend fun newlyLearned() =
        (learnedNow() - learnedBefore).mapNotNull { Curriculum.graph.byId(it) }.take(MAX_LEARNED_SHOWN)

    /**
     * The worst spot of the run: the bars with the most findings in the least accurate unclean run of a passage step
     * played during this session, or null.
     */
    private suspend fun weakestSpot(): RecapTip? =
        try {
            val strictness =
                settings.settings
                    .first()
                    .strictness
                    .profile()
            finishedPassages
                .mapNotNull { card -> latestRun(card)?.let { card to it } }
                .sortedBy { (_, run) -> run.accuracy }
                .firstNotNullOfOrNull { (card, run) ->
                    WeakSpot.of(card.passage, run, strictness)?.let { RecapTip(card.passage.title, it) }
                }
        } catch (_: StorageUnavailableException) {
            null
        }

    private suspend fun latestRun(card: Card.PassageCard): Attempt? =
        attempts
            .recent(card.passage.id, 1)
            .first()
            .firstOrNull()
            ?.takeIf { it.startedAt >= startedAt }
}
