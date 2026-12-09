@file:Suppress("TooManyFunctions") // One small route composable per screen of the app.

package pianoanchor.app

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.ManagedActivityResultLauncher
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject
import org.koin.core.component.KoinComponent
import org.koin.core.component.get
import org.koin.core.parameter.parametersOf
import pianoanchor.core.model.Band
import pianoanchor.core.model.BarRange
import pianoanchor.core.model.LessonStep
import pianoanchor.core.model.MidiDevice
import pianoanchor.core.model.RhythmPrep
import pianoanchor.core.model.RunMode
import pianoanchor.core.model.Skill
import pianoanchor.core.model.TryCheck
import pianoanchor.engine.content.Passages
import pianoanchor.engine.matcher.TempoRung
import pianoanchor.feature.ear.EarActions
import pianoanchor.feature.ear.EarScreen
import pianoanchor.feature.ear.EarViewModel
import pianoanchor.feature.lesson.LessonActions
import pianoanchor.feature.lesson.LessonExit
import pianoanchor.feature.lesson.LessonScreen
import pianoanchor.feature.lesson.LessonViewModel
import pianoanchor.feature.lesson.QuizActions
import pianoanchor.feature.lesson.QuizScreen
import pianoanchor.feature.lesson.QuizViewModel
import pianoanchor.feature.monitor.MonitorActions
import pianoanchor.feature.monitor.MonitorScreen
import pianoanchor.feature.monitor.MonitorViewModel
import pianoanchor.feature.onboarding.OnboardingActions
import pianoanchor.feature.onboarding.OnboardingScreen
import pianoanchor.feature.onboarding.OnboardingStep
import pianoanchor.feature.onboarding.OnboardingViewModel
import pianoanchor.feature.practice.CalibrationScreen
import pianoanchor.feature.practice.CalibrationViewModel
import pianoanchor.feature.practice.PracticeScreen
import pianoanchor.feature.practice.PracticeState
import pianoanchor.feature.practice.PracticeViewModel
import pianoanchor.feature.practice.ResultsScreen
import pianoanchor.feature.practice.ResultsState
import pianoanchor.feature.practice.ResultsViewModel
import pianoanchor.feature.practice.StopExit
import pianoanchor.feature.practice.offersTryAgain
import pianoanchor.feature.progress.ProgressActions
import pianoanchor.feature.progress.ProgressScreen
import pianoanchor.feature.progress.ProgressViewModel
import pianoanchor.feature.settings.RetentionReportScreen
import pianoanchor.feature.settings.RetentionReportViewModel
import pianoanchor.feature.settings.SettingsActions
import pianoanchor.feature.settings.SettingsScreen
import pianoanchor.feature.settings.SettingsViewModel
import pianoanchor.feature.songs.SongsActions
import pianoanchor.feature.songs.SongsScreen
import pianoanchor.feature.songs.SongsTarget
import pianoanchor.feature.songs.SongsViewModel
import pianoanchor.feature.today.LaunchTarget
import pianoanchor.feature.today.LeaveSessionDialog
import pianoanchor.feature.today.ProfilePickerScreen
import pianoanchor.feature.today.ProfilePickerViewModel
import pianoanchor.feature.today.SessionFlowActions
import pianoanchor.feature.today.SessionFlowScreen
import pianoanchor.feature.today.SessionFlowViewModel
import pianoanchor.feature.today.SessionProgress
import pianoanchor.feature.today.SessionStripFor
import pianoanchor.feature.today.TodayActions
import pianoanchor.feature.today.TodayScreen
import pianoanchor.feature.today.TodayTarget
import pianoanchor.feature.today.TodayViewModel
import pianoanchor.ui.shell.PianoAnchorTheme
import java.io.IOException
import pianoanchor.engine.lesson.Quiz as ReviewQuiz

private const val FIXTURE_MIME_TYPE = "application/x-ndjson"
private const val FIXTURE_FILE_NAME = "piano-anchor-fixture.jsonl"
private const val KIT_MIME_TYPE = "application/json"
private const val KIT_FILE_NAME = "piano-anchor-kit.json"
private val BLUETOOTH_PERMISSIONS = arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)

class MainActivity :
    ComponentActivity(),
    KoinComponent {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // The phone sits on the music rest throughout: keep the screen on while the app is in the foreground.
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        enableEdgeToEdge()
        get<ActivityConsentLauncher>().attach(this, get<AutoConnectHost>())
        setContent { PianoAnchorTheme { AppNavigation() } }
    }

    // The Bluetooth piano is let go after a grace period in the background, never while a system screen the app
    // opened is showing (docs/protocols/ble-midi.md).
    override fun onStart() {
        super.onStart()
        get<AutoConnectHost>().onForeground()
    }

    override fun onStop() {
        super.onStop()
        get<AutoConnectHost>().onBackground()
    }
}

/**
 * Where the app is: the first-launch onboarding, Today, the pianos (the note monitor), the settings, a lesson,
 * practising or calibrating, or the results.
 */
internal sealed interface Destination {
    /** The start screen. */
    data object Today : Destination

    /**
     * The pianos (the note monitor), opened from a rail; back returns to the screen that opened it ([from]). With
     * [check], it runs the first-note check on that device when it opens.
     */
    data class Monitor(
        val from: Destination,
        val check: MidiDevice? = null,
    ) : Destination

    /**
     * The one-tap session between its steps: the card that counts down to the next step, then the recap. [stepDone] is
     * true when a step just finished and handed control back.
     */
    data class Session(
        val stepDone: Boolean,
    ) : Destination

    /** The Songs screen, opened from the rail; back returns to Today. */
    data object Songs : Destination

    /** The Progress tab, opened from the rail; back returns to Today. */
    data object Progress : Destination

    /**
     * The onboarding, until it is finished: the first launch, a learner who never finished it, or "Add a learner" from
     * the settings. Back from its name step returns to [cancelTo] (null on a first launch: back closes the app).
     */
    data class Onboarding(
        val cancelTo: Destination? = null,
    ) : Destination

    /** The piano list opened from the onboarding; back returns to the onboarding ([onboarding]). */
    data class OnboardingPianos(
        val onboarding: Onboarding,
    ) : Destination

    /**
     * "Who's practising?": on a cold start with 2 or more learners, after a delete, and from the settings' "Switch
     * learner" ([from]: back returns there; null: back closes the app).
     */
    data class Picker(
        val from: Destination?,
    ) : Destination

    /** The settings, opened from a rail; back returns to the screen that opened them ([from]). */
    data class Settings(
        val from: Destination,
    ) : Destination

    /** The retention report, opened from the settings; back returns to them ([from]). */
    data class RetentionReport(
        val from: Destination,
    ) : Destination

    /**
     * Practising [passageId] on [device], starting on [rung] (a card's);
     * back returns to the screen that opened it ([from]): Today, Songs or the monitor. With [spot], it loops those
     * bars of the passage one rung below [rung] (a spot loop); "Play it" then plays the whole passage at [rung].
     * [fromLesson] is the concept whose lesson opened it: Results then offers "Finish lesson". A [placement] run is a
     * piece of the onboarding's placement test, hosted in the onboarding (no Results). A [flowStep] is a step of the
     * one-tap session: finishing it opens Results with "Continue" back to the session (a [backing] play-along step
     * returns to the session at once). [backing] is the session's play-along
     * step: chords and click, on a timed rung. [guidedStep] lets a clean Wait take in Practise prepare a timed take.
     * A [check] is the later-day rest check: an unaided perform run in new music.
     */
    data class Practice(
        val device: MidiDevice,
        val passageId: String = Passages.CDE.id,
        val rung: TempoRung = TempoRung.WAIT,
        val from: Destination,
        val mode: RunMode = RunMode.PRACTICE,
        val spot: BarRange? = null,
        val fromLesson: String? = null,
        val placement: Boolean = false,
        val flowStep: Boolean = false,
        val backing: Boolean = false,
        val guidedStep: Boolean = false,
        val check: Boolean = false,
        val rhythmPrep: RhythmPrep = RhythmPrep.NONE,
        val tryLesson: Destination.Lesson? = null,
    ) : Destination

    /**
     * The five-step lesson of the course concept [skillId] on [device], opened at [startAt] (null: the saved step);
     * back returns to Today.
     */
    data class Lesson(
        val device: MidiDevice,
        val skillId: String,
        val startAt: LessonStep? = null,
    ) : Destination

    /** The review quizzes on [device], run in order; back returns to Today. */
    data class Quiz(
        val device: MidiDevice,
        val quizzes: List<ReviewQuiz>,
    ) : Destination

    /** The ear screen on [device], running [skills] in order; back returns to Today. */
    data class Ear(
        val device: MidiDevice,
        val skills: List<Skill>,
    ) : Destination

    /** Calibrating [device]'s latency; [returnTo] is where to return to. */
    data class Calibrate(
        val device: MidiDevice,
        val returnTo: Destination,
    ) : Destination

    /**
     * The results of the run saved as [attemptId], played on [rung], which [practice] started; "Try again" returns
     * to it. [ladderDone] is true when the practice screen ended the tempo ladder with this run.
     */
    data class Results(
        val attemptId: String,
        val rung: TempoRung,
        val practice: Practice,
        val ladderDone: Boolean = false,
    ) : Destination
}

/**
 * The practice that "Try again", "Slower" and "Next" open from these results: the passage on the piano of the run, on
 * [rung] (the rung just played unless the learner picked another) and in the run's [mode], whole (never the spot
 * loop that may have started the screen). Not the entry rung: a rung reached on the practice screen's ladder counts.
 */
internal fun Destination.Results.practiceOn(
    rung: TempoRung = this.rung,
    mode: RunMode = practice.mode,
): Destination.Practice = practice.copy(rung = rung, mode = mode, spot = null)

/**
 * Where the Stop sheet's "Back to ..." goes from this practice, by origin; null for a placement piece, which has no
 * sheet (its Stop is the onboarding's "Stop here").
 */
internal fun Destination.Practice.stopExit(): StopExit? =
    when {
        placement -> null
        fromLesson != null || tryLesson != null -> StopExit.LESSON
        flowStep -> StopExit.TODAY
        from == Destination.Songs -> StopExit.SONGS
        else -> StopExit.BACK
    }

/** Opens a Today passage inside the session, carrying the handoff policy only for Practise. */
internal fun TodayTarget.Practice.sessionDestination(): Destination.Practice =
    Destination.Practice(
        device,
        passageId,
        rung,
        Destination.Today,
        mode,
        flowStep = true,
        backing = backing,
        guidedStep = guidedStep,
        check = check,
    )

/** Opens Practice from a lesson's Use step, starting on a timed rung with tap/hold prep when [rhythmPrep] is set. */
internal fun lessonPracticeDestination(
    device: MidiDevice,
    skillId: String,
    passageId: String,
    rhythmPrep: RhythmPrep,
): Destination.Practice =
    Destination.Practice(
        device = device,
        passageId = passageId,
        rung = if (rhythmPrep != RhythmPrep.NONE) TempoRung.P60 else TempoRung.WAIT,
        from = Destination.Lesson(device, skillId, LessonStep.USE),
        fromLesson = skillId,
        rhythmPrep = rhythmPrep,
    )

@Composable
private fun AppNavigation() {
    var scope by remember { mutableIntStateOf(0) }
    // A cold start asks who is practising once (with 2 or more learners); a switch or a finished onboarding doesn't.
    var askWho by remember { mutableStateOf(true) }
    // Everything below belongs to one learner: switching rebuilds it, so no ViewModel keeps the last one's data.
    key(scope) {
        LearnerScope(askWho) { ask ->
            askWho = ask
            scope++
        }
    }
}

/** The app on the active learner's data; [rescope] starts it again on the new active learner (asking who or not). */
@Composable
private fun LearnerScope(
    askWho: Boolean,
    rescope: (askWho: Boolean) -> Unit,
) {
    var destination by remember { mutableStateOf<Destination?>(null) }
    LaunchTargetEffect(askWho) { target ->
        destination =
            when (target) {
                LaunchTarget.PICKER -> Destination.Picker(from = null)
                LaunchTarget.ONBOARDING -> Destination.Onboarding()
                LaunchTarget.TODAY -> Destination.Today
            }
    }
    // The session flow's ViewModel outlives the step screens it opens, so it lives as long as the learner's scope.
    val flow: SessionFlowViewModel = koinViewModel(viewModelStoreOwner = rememberRouteViewModelStoreOwner())
    val coroutines = rememberCoroutineScope()
    val sessionProgress: SessionProgress = koinInject()
    // Leaving the scope closes the session flow's reader of the piano first (one reader per input) and stops the
    // session's pending marks from reaching the next learner.
    val leaveScope: (Boolean) -> Unit = { ask ->
        coroutines
            .launch {
                flow.releasePiano()
                sessionProgress.leaveLearner()
            }.invokeOnCompletion { rescope(ask) }
    }
    var flowActive by remember { mutableStateOf(false) }
    var leaving by remember { mutableStateOf(false) }
    var pendingLeave by remember { mutableStateOf<(() -> Unit)?>(null) }
    // Where a step returns to: the session while it runs, Today once the learner chose to leave it.
    val home = { if (flowActive && !leaving) Destination.Session(stepDone = true) else Destination.Today }
    val back = { destination = home() }
    val askLeave: (() -> Unit) -> Unit = { proceed -> if (flowActive) pendingLeave = proceed else proceed() }
    LaunchedEffect(destination) {
        if (destination == Destination.Today && flowActive) {
            flow.exit()
            flowActive = false
            leaving = false
        }
    }
    pendingLeave?.let { proceed ->
        LeaveSessionDialog(
            onKeepGoing = { pendingLeave = null },
            onLeave = {
                leaving = true
                pendingLeave = null
                proceed()
            },
        )
    }
    val current = destination ?: return
    CompositionLocalProvider(LocalLeaveGuard provides askLeave) {
        Navigation(current, flow, home, back, go = { destination = it }, leaveScope) {
            flowActive = true
            leaving = false
        }
    }
}

/** Asks "Leave today's session?" before running the action when the session flow is on; else runs it at once. */
private val LocalLeaveGuard = staticCompositionLocalOf<(() -> Unit) -> Unit> { { it() } }

@Composable
private fun Navigation(
    current: Destination,
    flow: SessionFlowViewModel,
    home: () -> Destination,
    back: () -> Unit,
    go: (Destination) -> Unit,
    leaveScope: (askWho: Boolean) -> Unit,
    onFlowStarted: () -> Unit,
) {
    when (current) {
        is Destination.Onboarding, is Destination.OnboardingPianos, is Destination.Picker -> {
            WhoNavigation(current, go = { go(it) }, leaveScope)
        }

        Destination.Today -> {
            TodayRoute(
                flow = flow,
                toSession = {
                    onFlowStarted()
                    go(Destination.Session(stepDone = false))
                },
                toSongs = { go(Destination.Songs) },
                toProgress = { go(Destination.Progress) },
                toPianos = { device -> go(Destination.Monitor(from = current, check = device)) },
                toSettings = { go(Destination.Settings(from = current)) },
                toLesson = { device, skillId -> go(Destination.Lesson(device, skillId)) },
            )
        }

        Destination.Songs, Destination.Progress -> {
            RailTab(current, back, go)
        }

        is Destination.Monitor -> {
            MonitorRoute(
                check = current.check,
                // Consumed once: coming back from Practice or Calibrate must not run the check again.
                onCheckStarted = { go(Destination.Monitor(from = current.from)) },
                onBack = { go(current.from) },
                onPractice = { go(Destination.Practice(it, from = current)) },
                onCalibrate = { go(Destination.Calibrate(it, returnTo = current)) },
            )
        }

        is Destination.Settings -> {
            SettingsDestination(current, go, leaveScope)
        }

        is Destination.RetentionReport -> {
            RetentionReportRoute(onBack = { go(current.from) })
        }

        is Destination.Session -> {
            SessionRoute(current, flow, go = { go(it) })
        }

        is Destination.Practice -> {
            PracticeDestination(current, home, go = { go(it) })
        }

        is Destination.Ear -> {
            EarRoute(current, onBack = back)
        }

        is Destination.Quiz -> {
            QuizRoute(current, onBack = back)
        }

        is Destination.Lesson -> {
            key(current) { LessonRoute(current, home, go = { go(it) }) }
        }

        is Destination.Calibrate -> {
            CalibrationRoute(current.device, onLeave = { go(current.returnTo) })
        }

        is Destination.Results -> {
            ResultsRoute(current, flow, home, go = { go(it) })
        }
    }
}

/** The Songs and Progress tabs, which lead to each other, to Today (back), to the pianos and to the settings. */
@Composable
private fun RailTab(
    current: Destination,
    back: () -> Unit,
    go: (Destination) -> Unit,
) {
    val toProgress = { go(Destination.Progress) }
    val toPianos = { go(Destination.Monitor(from = current)) }
    val toSettings = { go(Destination.Settings(from = current)) }
    if (current == Destination.Songs) {
        SongsRoute(
            onPractice = { go(it) },
            onToday = back,
            onProgress = toProgress,
            onPianos = toPianos,
            onSettings = toSettings,
        )
    } else {
        ProgressRoute(
            onToday = back,
            onSongs = { go(Destination.Songs) },
            onPianos = toPianos,
            onSettings = toSettings,
        )
    }
}

/** Practice of [current], keyed so "Play it" (the whole passage after a spot loop) builds a new ViewModel. */
@Composable
private fun PracticeDestination(
    current: Destination.Practice,
    home: () -> Destination,
    go: (Destination) -> Unit,
) {
    key(current) {
        PracticeRoute(
            current,
            onBack = { go(current.from) },
            onFinished = { id, rung, _, ladderDone ->
                go(
                    when {
                        current.tryLesson != null -> current.tryLesson.copy(startAt = LessonStep.USE)
                        current.flowStep && current.backing -> home()
                        else -> Destination.Results(id, rung, current, ladderDone)
                    },
                )
            },
            onPlayWhole = { rung -> go(current.copy(rung = rung, spot = null)) },
            canOpenPianos = true,
        )
    }
}

/** The settings; the Learners group opens the picker or the onboarding, or restarts the scope after a delete. */
@Composable
private fun SettingsDestination(
    current: Destination.Settings,
    go: (Destination) -> Unit,
    leaveScope: (askWho: Boolean) -> Unit,
) {
    SettingsRoute(
        onBack = { go(current.from) },
        onRetentionReport = { go(Destination.RetentionReport(current)) },
        onSwitchLearner = { go(Destination.Picker(from = current)) },
        onAddLearner = { go(Destination.Onboarding(cancelTo = current)) },
        onLearnerDeleted = { othersLeft -> leaveScope(othersLeft) },
    )
}

/** The picker, and the onboarding with the piano list it opens: the screens that start or restart a learner's scope. */
@Composable
private fun WhoNavigation(
    current: Destination,
    go: (Destination) -> Unit,
    leaveScope: (askWho: Boolean) -> Unit,
) {
    if (current is Destination.Picker) {
        PickerRoute(onBack = { current.from?.let(go) }, hasBack = current.from != null) { leaveScope(false) }
    } else {
        OnboardingNavigation(current, go = go, onFinished = { leaveScope(false) })
    }
}

/** The first-launch onboarding and the piano list it opens ([current] is one of the two); [go] navigates. */
@Composable
private fun OnboardingNavigation(
    current: Destination,
    go: (Destination) -> Unit,
    onFinished: () -> Unit,
) {
    if (current is Destination.Onboarding) {
        OnboardingRoute(
            cancelTo = current.cancelTo,
            onPianos = { go(Destination.OnboardingPianos(current)) },
            onFinished = onFinished,
            onCancel = { current.cancelTo?.let(go) },
        )
    } else {
        MonitorRoute(
            check = null,
            onCheckStarted = {},
            onBack = { go((current as Destination.OnboardingPianos).onboarding) },
            // No way out of the onboarding but back: it must be finished first.
            onPractice = null,
            onCalibrate = null,
        )
    }
}

/** A ViewModel store owner that lives as long as the calling route: its ViewModels are cleared when it leaves. */
@Composable
private fun rememberRouteViewModelStoreOwner(): ViewModelStoreOwner {
    val owner = remember { RouteViewModelStoreOwner() }
    DisposableEffect(owner) { onDispose { owner.viewModelStore.clear() } }
    return owner
}

/**
 * The practice screen, landscape (the phone sits on the music rest). Its ViewModel lives as long as the route, so
 * leaving discards the run and closes the piano for the monitor.
 */
@Composable
private fun PracticeRoute(
    practice: Destination.Practice,
    onBack: () -> Unit,
    onFinished: (attemptId: String, rung: TempoRung, band: Band?, ladderDone: Boolean) -> Unit,
    onPlayWhole: (TempoRung) -> Unit,
    stopRequested: Boolean = false,
    canOpenPianos: Boolean = false,
) {
    val viewModel: PracticeViewModel =
        koinViewModel(viewModelStoreOwner = rememberRouteViewModelStoreOwner()) {
            parametersOf(
                practice.device,
                practice.passageId,
                PracticeStart(
                    practice.rung,
                    practice.mode,
                    practice.spot,
                    practice.placement,
                    practice.fromLesson != null,
                    practice.backing,
                    climbs = !practice.flowStep && practice.tryLesson == null,
                    guidedStep = practice.guidedStep,
                    check = practice.check,
                    rhythmPrep = practice.rhythmPrep,
                    lessonTry = practice.tryLesson != null,
                ),
            )
        }
    val state by viewModel.state.collectAsState()
    val preparedPedalHint by viewModel.canStartPreparedRunWithPedal.collectAsState()
    val preparedStartKey by viewModel.preparedStartKey.collectAsState()
    val scope = rememberCoroutineScope()
    // "Open Pianos" from the reconnect dialog opens the pianos on top of this route, so back returns to this
    // ViewModel and its checkpoint. While it is up the ViewModel opens no reader (one reader per input).
    var pianosOpen by remember { mutableStateOf(false) }
    val monitor: MonitorViewModel? = if (canOpenPianos) koinViewModel() else null
    // Leave only once the run has closed the piano, so the monitor can reopen it (one reader per input); the pianos
    // on top, if up, close theirs first.
    val leave = { then: () -> Unit ->
        scope
            .launch {
                viewModel.close()
                if (pianosOpen) monitor?.setDeviceOpen(false)
            }.invokeOnCompletion { then() }
    }
    val askLeave = LocalLeaveGuard.current
    BackHandler { askLeave { leave(onBack) } }
    // The onboarding's "Stop here": leave like back does, closing the piano first.
    LaunchedEffect(stopRequested) { if (stopRequested) leave(onBack) }
    LaunchedEffect(state.finishedAttemptId) {
        state.finishedAttemptId?.let { id ->
            val rung = state.rung // the rung the run was played on, read before the screen closes
            val band = state.finishedBand
            val ladderDone = state.finishedLadderDone
            leave { onFinished(id, rung, band, ladderDone) }
        }
    }
    PracticeOrPianos(
        viewModel,
        state.copy(preparedStartKey = preparedStartKey),
        preparedPedalHint,
        pianosOpen,
        setPianosOpen = { pianosOpen = it },
        onBack = { askLeave { leave(onBack) } },
        onPlayWhole = { state.spotLoop?.let { loop -> leave { onPlayWhole(loop.fullRung) } } },
        stopExit = practice.stopExit(),
        canOpenPianos = canOpenPianos,
    )
}

/** The practice screen, or the pianos on top of it while [pianosOpen] (the ViewModel opens no reader meanwhile). */
@Composable
private fun PracticeOrPianos(
    viewModel: PracticeViewModel,
    state: PracticeState,
    preparedPedalHint: Boolean,
    pianosOpen: Boolean,
    setPianosOpen: (Boolean) -> Unit,
    onBack: () -> Unit,
    onPlayWhole: () -> Unit,
    stopExit: StopExit?,
    canOpenPianos: Boolean,
) {
    Box {
        if (pianosOpen) {
            PianosOnTop(
                onBack = {
                    setPianosOpen(false)
                    viewModel.pianosClosed()
                },
            )
        } else {
            // While Pianos is up the practice screen is not composed, so TalkBack reaches only Pianos.
            PracticeScreenOf(
                viewModel,
                state,
                preparedPedalHint,
                onBack = onBack,
                onPlayWhole = onPlayWhole,
                stopExit = stopExit,
                // Only the top-level screen has Pianos to open (not the onboarding's placement test, whose Stop here
                // would leave the overlay unclosed); the ViewModel says no when the piano is back already.
                onOpenPianos =
                    if (canOpenPianos) {
                        { if (viewModel.openPianos()) setPianosOpen(true) }
                    } else {
                        null
                    },
            )
        }
    }
}

/**
 * The pianos on top of the practice screen (see `PracticeViewModel.openPianos`): back closes them, and so does any
 * other way out of the composition, after closing the monitor's reader (one reader per input).
 */
@Composable
private fun PianosOnTop(onBack: () -> Unit) {
    val monitor: MonitorViewModel = koinViewModel()
    DisposableEffect(monitor) {
        onDispose { monitor.viewModelScope.launch { monitor.setDeviceOpen(false) } }
    }
    MonitorRoute(
        check = null,
        onCheckStarted = {},
        onBack = onBack,
        onPractice = null,
        onCalibrate = null,
        viewModel = monitor,
    )
}

/** The practice screen wired to [viewModel]; [onBack], [onPlayWhole] and [onOpenPianos] are the route's. */
@Composable
private fun PracticeScreenOf(
    viewModel: PracticeViewModel,
    state: PracticeState,
    preparedPedalHint: Boolean,
    onBack: () -> Unit,
    onPlayWhole: () -> Unit,
    stopExit: StopExit?,
    onOpenPianos: (() -> Unit)?,
) {
    PracticeScreen(
        state,
        onBack = onBack,
        onSelectRung = viewModel::selectRung,
        onToggleClick = viewModel::toggleClick,
        onRetrySave = viewModel::retrySave,
        onDiscard = viewModel::discardRun,
        onHint = viewModel::showHint,
        onSelectMode = viewModel::selectMode,
        onPlayWhole = onPlayWhole,
        onKeepLooping = viewModel::keepLooping,
        onToggleBacking = viewModel::toggleBacking,
        onListen = viewModel::listen,
        onSkipListening = viewModel::skipListening,
        onStartPreparedRun = viewModel::startPreparedRun,
        onSlowerLoop = viewModel::slowerLoop,
        onFinishForNow = viewModel::finishForNow,
        onStartTap = viewModel::startTap,
        onSkipTap = viewModel::skipTap,
        onOpenPianos = onOpenPianos,
        onReconnectNow = viewModel::reconnectNow,
        preparedPedalHint = preparedPedalHint,
        // A placement piece has no sheet: its Stop leaves like back (the onboarding's "Stop here").
        // Skip is offered nowhere yet: the lesson and session skips live in hosts that are not on screen here.
        onStop = if (stopExit == null) onBack else ({ viewModel.stop(stopExit, canSkip = false) }),
        onTryAgain = viewModel::tryAgainAfterStop,
        onStopBack = onBack,
    )
}

/**
 * The ear screen. Its ViewModel lives as long as the route. Leaving (Done, back) closes the piano first, so Today or
 * the monitor can reopen it (one reader per input); skills already finished stay recorded.
 */
@Composable
private fun EarRoute(
    ear: Destination.Ear,
    onBack: () -> Unit,
) {
    val viewModel: EarViewModel =
        koinViewModel(viewModelStoreOwner = rememberRouteViewModelStoreOwner()) { parametersOf(ear.device, ear.skills) }
    val state by viewModel.state.collectAsState()
    val scope = rememberCoroutineScope()
    val leave = { scope.launch { viewModel.close() }.invokeOnCompletion { onBack() } }
    val askLeave = LocalLeaveGuard.current
    BackHandler { askLeave { leave() } }
    EarScreen(
        state,
        EarActions(
            onBack = { askLeave { leave() } },
            onReplay = viewModel::replay,
            onAnswer = viewModel::answer,
            onShowMe = viewModel::showMe,
            onNext = viewModel::next,
            onDone = { leave() },
        ),
    )
}

/**
 * The quiz screen, landscape. Its ViewModel lives as long as the route. Leaving (back, Done) closes the piano first, so
 * Today can reopen it (one reader per input); quizzes already finished stay recorded.
 */
@Composable
private fun QuizRoute(
    quiz: Destination.Quiz,
    onBack: () -> Unit,
) {
    val viewModel: QuizViewModel =
        koinViewModel(viewModelStoreOwner = rememberRouteViewModelStoreOwner()) {
            parametersOf(quiz.device, quiz.quizzes)
        }
    val state by viewModel.state.collectAsState()
    val scope = rememberCoroutineScope()
    // "Open Pianos" from the reconnect dialog opens the pianos on top of this route (one reader per input).
    var pianosOpen by remember { mutableStateOf(false) }
    // Only with the pianos up: a monitor made earlier would open the Ready piano under this route's reader.
    val monitor: MonitorViewModel? = if (pianosOpen) koinViewModel() else null
    val leave = {
        scope
            .launch {
                viewModel.close()
                monitor?.setDeviceOpen(false)
            }.invokeOnCompletion { onBack() }
    }
    val askLeave = LocalLeaveGuard.current
    BackHandler { askLeave { leave() } }
    // A tap of the sustain pedal in the summary is "Done".
    LaunchedEffect(viewModel) { viewModel.pedalDone.collect { leave() } }
    if (pianosOpen) {
        PianosOnTop(onBack = {
            pianosOpen = false
            viewModel.pianosClosed()
        })
    } else {
        QuizScreen(
            state,
            QuizActions(
                onBack = { askLeave { leave() } },
                onSkip = viewModel::skip,
                onDone = { leave() },
                onReconnectNow = viewModel::reconnectNow,
                onOpenPianos = { if (viewModel.openPianos()) pianosOpen = true },
                onRecoveryBack = { askLeave { leave() } },
            ),
        )
    }
}

internal fun guidedTryDestination(
    lesson: Destination.Lesson,
    check: TryCheck.Passage,
): Destination.Practice {
    val back = lesson.copy(startAt = LessonStep.TRY)
    return Destination.Practice(
        lesson.device,
        check.passageId,
        if (check.rhythmPrep != RhythmPrep.NONE) TempoRung.P70 else TempoRung.WAIT,
        from = back,
        guidedStep = true,
        rhythmPrep = check.rhythmPrep,
        tryLesson = back,
    )
}

/**
 * The lesson screen, landscape. Its ViewModel lives as long as the route. Leaving (back, Done, Play it, Next lesson)
 * closes the piano first, so the next screen can open it (one reader per input).
 */
@Composable
private fun LessonRoute(
    lesson: Destination.Lesson,
    home: () -> Destination,
    go: (Destination) -> Unit,
) {
    val viewModel: LessonViewModel =
        koinViewModel(viewModelStoreOwner = rememberRouteViewModelStoreOwner()) {
            parametersOf(lesson.device, lesson.skillId, lesson.startAt)
        }
    val state by viewModel.state.collectAsState()
    val scope = rememberCoroutineScope()
    // "Open Pianos" from the reconnect dialog opens the pianos on top of this route (one reader per input).
    var pianosOpen by remember { mutableStateOf(false) }
    // Only with the pianos up: a monitor made earlier would open the Ready piano under this route's reader.
    val monitor: MonitorViewModel? = if (pianosOpen) koinViewModel() else null
    val leave = { to: Destination ->
        scope
            .launch {
                viewModel.close()
                monitor?.setDeviceOpen(false)
            }.invokeOnCompletion { go(to) }
    }
    val askLeave = LocalLeaveGuard.current
    BackHandler { askLeave { leave(home()) } }
    val playIt = {
        state.usePassage?.let { passage ->
            // Back from practice returns to this lesson's Use step; Results then offers "Finish lesson".
            leave(lessonPracticeDestination(lesson.device, lesson.skillId, passage.id, state.rhythmPrep))
        }
    }
    val nextLesson = { state.recap?.nextSkillId?.let { leave(Destination.Lesson(lesson.device, it)) } }
    // What a pedal tap or the Use step's timer asks for, as the buttons do.
    LaunchedEffect(viewModel) {
        viewModel.exits.collect { exit ->
            when (exit) {
                LessonExit.PLAY_IT -> {
                    playIt()
                }

                LessonExit.TRY_IT -> {
                    state.guidedTry?.let { leave(guidedTryDestination(lesson, it)) }
                }

                LessonExit.NEXT_LESSON -> {
                    nextLesson()
                }

                LessonExit.DONE -> {
                    leave(home())
                }
            }
        }
    }
    if (pianosOpen) {
        return PianosOnTop(onBack = { pianosOpen = false.also { viewModel.pianosClosed() } })
    }
    LessonScreen(
        state,
        lessonActions(
            viewModel,
            onLeave = { askLeave { leave(home()) } },
            onDone = { leave(home()) },
            onPlayIt = { playIt() },
            onNextLesson = { nextLesson() },
            onOpenPianos = { pianosOpen = true },
        ),
    )
}

/** The lesson screen's actions wired to [viewModel]; [onLeave] is back and the dialog's Back. */
private fun lessonActions(
    viewModel: LessonViewModel,
    onLeave: () -> Unit,
    onDone: () -> Unit,
    onPlayIt: () -> Unit,
    onNextLesson: () -> Unit,
    onOpenPianos: () -> Unit,
) = LessonActions(
    onReconnectNow = viewModel::reconnectNow,
    onOpenPianos = { if (viewModel.openPianos()) onOpenPianos() },
    onRecoveryBack = onLeave,
    onBack = onLeave,
    onGoTo = viewModel::goTo,
    onNext = viewModel::next,
    onSkip = viewModel::skip,
    onPlayAgain = viewModel::replaySee,
    onPlayIt = onPlayIt,
    onTryIt = viewModel::tryIt,
    onNextLesson = onNextLesson,
    onDone = onDone,
    onNoPedal = viewModel::noPedal,
)

/**
 * The calibration screen, landscape like practice. Leaving (Done, Cancel, back) closes the piano first, so the screen
 * it returns to can reopen it (one reader per input).
 */
@Composable
private fun CalibrationRoute(
    device: MidiDevice,
    onLeave: () -> Unit,
) {
    val viewModel: CalibrationViewModel =
        koinViewModel(viewModelStoreOwner = rememberRouteViewModelStoreOwner()) { parametersOf(device) }
    val state by viewModel.state.collectAsState()
    val scope = rememberCoroutineScope()
    val leave = { scope.launch { viewModel.close() }.invokeOnCompletion { onLeave() } }
    BackHandler { leave() }
    CalibrationScreen(
        state,
        onStart = viewModel::start,
        onRetrySave = viewModel::retrySave,
        onDone = { leave() },
        onCancel = { leave() },
    )
}

/**
 * The results of the run saved as [results], landscape like practice. "Try again" practises on the same piano; "Loop
 * bars" opens a spot loop on those bars at the run's rung; [go] navigates.
 */
@Composable
private fun ResultsRoute(
    results: Destination.Results,
    flow: SessionFlowViewModel,
    home: () -> Destination,
    go: (Destination) -> Unit,
) {
    val viewModel: ResultsViewModel =
        koinViewModel(viewModelStoreOwner = rememberRouteViewModelStoreOwner()) {
            parametersOf(ResultsStart(results.attemptId, results.rung, results.ladderDone), results.practice.device)
        }
    val state by viewModel.state.collectAsState()
    val pedalHint by viewModel.pedalHint.collectAsState()
    val scope = rememberCoroutineScope()
    // Results read the piano for the pedal: leave only once it is closed, so the next screen can open it.
    val leave: (Destination) -> Unit = { to ->
        scope.launch { viewModel.releasePiano() }.invokeOnCompletion { go(to) }
    }
    val guard = LocalLeaveGuard.current
    val inSession = results.practice.flowStep
    // The countdown to the next step stops while "Leave today's session?" asks, so it can't open the step under it.
    val askLeave: (() -> Unit) -> Unit = { proceed ->
        flow.pauseCountdown()
        guard(proceed)
    }
    // A lone practice run reaching Results ends a session of its own; a session step ends with the recap instead.
    val triggers: SyncTriggers = koinInject()
    LaunchedEffect(results) { if (!inSession) triggers.request() }
    // Back from a session step asks "Leave today's session?" like the step itself does.
    val onBack = {
        val toFrom = { leave(results.practice.from) }
        if (inSession) askLeave(toFrom) else toFrom()
    }
    // The run's own mode: a perform take is tried again as one.
    val playedMode = (state as? ResultsState.Ready)?.mode ?: results.practice.mode
    val onTryAgain = { leave(results.practiceOn(mode = playedMode)) }
    val onRung = { rung: TempoRung -> leave(results.practiceOn(rung, playedMode)) }
    val lesson = results.practice.fromLesson
    val onFinishLesson =
        lesson?.let { skillId -> { leave(Destination.Lesson(results.practice.device, skillId, LessonStep.RECAP)) } }
    val session = resultsSession(inSession, state is ResultsState.Loading, flow, pedalHint) { leave(home()) }
    BackHandler(onBack = onBack)
    // A tap of the sustain pedal does what the primary button does.
    // After a rest check that counted or has no takes left, "Try again" is not offered, so the pedal doesn't play it.
    val offersTryAgain = (state as? ResultsState.Ready)?.offersTryAgain != false
    // Read at each tap: the session's actions change every second while the strip counts down.
    val onPedal by rememberUpdatedState(session.onPedal ?: onFinishLesson ?: onTryAgain.takeIf { offersTryAgain })
    LaunchedEffect(viewModel) { viewModel.pedalContinues.collect { onPedal?.invoke() } }
    ResultsScreen(
        state,
        onBack = onBack,
        onTryAgain = onTryAgain,
        onRetry = viewModel::retry,
        onNext = onRung,
        onSlower = onRung,
        onFinishLesson = onFinishLesson,
        onContinue = session.onContinue,
        sessionStrip = session.strip,
        onRetryInSession = flow::pauseCountdown,
        pedalHint = session.pedalHint,
        onPractiseRest = {
            (state as? ResultsState.Ready)?.check?.let { check ->
                // Leaving the session for the lesson asks first, like back does.
                val toLesson = { leave(Destination.Lesson(results.practice.device, check.skillId, LessonStep.TRY)) }
                if (inSession) askLeave(toLesson) else toLesson()
            }
        },
        onLoopBars = { spot ->
            (state as? ResultsState.Ready)?.let {
                leave(results.practice.copy(rung = it.rung, mode = RunMode.PRACTICE, spot = spot, check = false))
            }
        },
    )
}

/** The strip's controls of [this] flow. */
private fun SessionFlowViewModel.actions() =
    SessionFlowActions(
        onPause = ::pauseCountdown,
        onResume = ::resumeCountdown,
        onSkip = ::skipStep,
        onGoNow = ::goNow,
    )

/**
 * What Results shows and does for a session step: the [strip] that counts down to the next step (no "Continue"), or
 * [onContinue] after the last step, which has no next one; [onPedal] is what a pedal tap does, [pedalHint] whether the
 * primary button says so.
 */
private class ResultsSession(
    val strip: (@Composable () -> Unit)?,
    val onContinue: (() -> Unit)?,
    val onPedal: (() -> Unit)?,
    val pedalHint: Boolean,
)

/**
 * The [flow] seen from the Results of a session step ([inSession]): the step is finished once the read is no longer
 * [loading] (a read that can't show still counts down, so the session is never stuck). The end of the countdown,
 * "Continue now" and a skip that drops the last step all [leaveToSession].
 */
@Composable
private fun resultsSession(
    inSession: Boolean,
    loading: Boolean,
    flow: SessionFlowViewModel,
    pedalHint: Boolean,
    leaveToSession: () -> Unit,
): ResultsSession {
    val flowState by flow.state.collectAsState()
    LaunchedEffect(inSession, loading) { if (inSession && !loading) flow.resultsShown() }
    LaunchedEffect(flow, inSession) { if (inSession) flow.leaveResults.collect { leaveToSession() } }
    LaunchedEffect(flowState.recap != null) { if (inSession && flowState.recap != null) leaveToSession() }
    val showStrip = inSession && flowState.between != null
    val onContinue = if (inSession && !showStrip) leaveToSession else null
    return ResultsSession(
        strip = if (showStrip) ({ SessionStripFor(flowState.copy(pedalHint = pedalHint), flow.actions()) }) else null,
        onContinue = onContinue,
        onPedal = if (showStrip) flow::goNow else onContinue,
        pedalHint = pedalHint && !showStrip,
    )
}

/**
 * The first-launch onboarding. Its ViewModel lives as long as the route. Leaving for the piano list closes the piano
 * (one reader per input) and leaves the Bluetooth pianos
 * the search connected connected, so the list shows them without a new scan. The pieces of the placement test run in
 * the screen's slot: onboarding has closed the piano for them, and each run closes it again before it reports. "Stop
 * here" is passed to the run, which closes the piano and then ends the test, so it never leaves composition with the
 * piano still open.
 */
@Composable
private fun OnboardingRoute(
    cancelTo: Destination?,
    onPianos: () -> Unit,
    onFinished: () -> Unit,
    onCancel: () -> Unit,
) {
    val viewModel: OnboardingViewModel = koinViewModel(viewModelStoreOwner = rememberRouteViewModelStoreOwner())
    val state by viewModel.state.collectAsState()
    val scope = rememberCoroutineScope()
    // "Stop here" goes through the hosted run, which closes the piano before it reports (one reader per input).
    var stopRequested by remember(state.piece?.number) { mutableStateOf(false) }
    val autoConnect: AutoConnectHost = koinInject()
    val askBluetooth =
        rememberLauncherForActivityResult(
            ActivityResultContracts.RequestMultiplePermissions(),
        ) {
            autoConnect.endExternal()
            autoConnect.start()
            viewModel.scanBluetooth()
        }
    // Scan whatever the answer: without permission the adapter reports it and the search goes on over USB.
    LaunchedEffect(viewModel, state.step) {
        if (state.step == OnboardingStep.CONNECT) autoConnect.launchHolding(askBluetooth, BLUETOOTH_PERMISSIONS)
    }
    // "Add a learner" can be given up on the name step, before anything is created; a first launch has nowhere to go.
    if (cancelTo != null && state.step == OnboardingStep.NAME) BackHandler(onBack = onCancel)
    LaunchedEffect(state.finished) { if (state.finished) onFinished() }
    OnboardingScreen(
        state,
        OnboardingActions(
            onNameChange = viewModel::setName,
            onNameNext = viewModel::confirmName,
            onOpenPianoList = { scope.launch { viewModel.handOverToPianoList() }.invokeOnCompletion { onPianos() } },
            onReplay = viewModel::replay,
            onContinue = viewModel::continueToStartPoint,
            onTestMe = viewModel::testMe,
            onStartAtBeginning = viewModel::startFromBeginning,
            onStopHere = { if (state.device == null) viewModel.stopHere() else stopRequested = true },
            onNextPiece = viewModel::continueTest,
        ),
    ) { piece ->
        // The placement test's runs are hosted here, in the onboarding's slot, on the piano the learner picked.
        state.device?.let { device ->
            key(piece.number) {
                PracticeRoute(
                    Destination.Practice(device, piece.passageId, from = Destination.Onboarding(), placement = true),
                    onBack = viewModel::stopHere,
                    onFinished = { _, _, band, _ -> viewModel.placementRunFinished(band ?: Band.KEEP_PRACTISING) },
                    onPlayWhole = {},
                    stopRequested = stopRequested,
                )
            }
        }
    }
}

/** The settings screen; its ViewModel lives as long as the route. */
@Composable
private fun SettingsRoute(
    onBack: () -> Unit,
    onRetentionReport: () -> Unit,
    onSwitchLearner: () -> Unit,
    onAddLearner: () -> Unit,
    onLearnerDeleted: (othersLeft: Boolean) -> Unit,
) {
    val viewModel: SettingsViewModel = koinViewModel(viewModelStoreOwner = rememberRouteViewModelStoreOwner())
    val state by viewModel.state.collectAsState()
    BackHandler(onBack = onBack)
    // After a delete the picker opens when there is a choice (2 or more learners left); else Today.
    LaunchedEffect(state.learnerDeleted) { if (state.learnerDeleted) onLearnerDeleted(state.learners >= 2) }
    SettingsScreen(
        state,
        SettingsActions(
            onBack = onBack,
            onDailyBudget = viewModel::setDailyBudget,
            onWeeklyGoalStep = viewModel::changeWeeklyGoalDays,
            onClickOn = viewModel::setClickOn,
            onPedalControlOn = viewModel::setPedalControlOn,
            onCaptureStartKey = viewModel::captureStartKey,
            onCancelStartKey = viewModel::cancelStartKey,
            onClearStartKey = viewModel::clearStartKey,
            onNoteNames = viewModel::setNoteNames,
            onStrictness = viewModel::setStrictness,
            onUpdateCheckOn = viewModel::setUpdateCheckOn,
            onDismissError = viewModel::dismissError,
            onRetentionReport = onRetentionReport,
            onRenameLearner = viewModel::renameLearner,
            onSwitchLearner = onSwitchLearner,
            onAddLearner = onAddLearner,
            onDeleteLearner = viewModel::requestDeleteLearner,
            onConfirmDeleteLearner = viewModel::confirmDeleteLearner,
            onCancelDeleteLearner = viewModel::cancelDeleteLearner,
        ),
    )
}

/**
 * "Who's practising?"; its ViewModel lives as long as the route. A tap makes the learner active, then [onChosen]
 * restarts the app on them. Back returns to the settings that opened it, or (opened at start) closes the app.
 */
@Composable
private fun PickerRoute(
    onBack: () -> Unit,
    hasBack: Boolean,
    onChosen: () -> Unit,
) {
    val viewModel: ProfilePickerViewModel = koinViewModel(viewModelStoreOwner = rememberRouteViewModelStoreOwner())
    val state by viewModel.state.collectAsState()
    LaunchedEffect(state.chosen) { if (state.chosen) onChosen() }
    if (hasBack) BackHandler(onBack = onBack)
    ProfilePickerScreen(state, onChoose = viewModel::choose)
}

/** The retention report; its ViewModel lives as long as the route. */
@Composable
private fun RetentionReportRoute(onBack: () -> Unit) {
    val viewModel: RetentionReportViewModel = koinViewModel(viewModelStoreOwner = rememberRouteViewModelStoreOwner())
    val state by viewModel.state.collectAsState()
    BackHandler(onBack = onBack)
    RetentionReportScreen(state, onBack = onBack, onRetry = viewModel::retry)
}

/** Today; its ViewModel lives as long as the route, so coming back from a run loads the plan afresh. */
@Composable
private fun TodayRoute(
    flow: SessionFlowViewModel,
    toSession: () -> Unit,
    toSongs: () -> Unit,
    toProgress: () -> Unit,
    toPianos: (check: MidiDevice?) -> Unit,
    toSettings: () -> Unit,
    toLesson: (MidiDevice, String) -> Unit,
) {
    val viewModel: TodayViewModel = koinViewModel(viewModelStoreOwner = rememberRouteViewModelStoreOwner())
    val state by viewModel.state.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // The chip's "Allow Bluetooth": the same request Pianos uses; auto-connect starts again once it is answered.
    val autoConnect: AutoConnectHost = koinInject()
    val askBluetooth =
        rememberLauncherForActivityResult(
            ActivityResultContracts.RequestMultiplePermissions(),
        ) {
            autoConnect.endExternal()
            autoConnect.start()
        }
    // Today reads the piano for the pedal: leave only once it is closed, so the next screen can open it (one reader).
    val release: (() -> Unit) -> Unit = { then ->
        if (viewModel.beginLeaving()) scope.launch { viewModel.releasePiano() }.invokeOnCompletion { then() }
    }
    val onSongs = { release { toSongs() } }
    val onProgress = { release { toProgress() } }
    val onPianos = { release { toPianos(null) } }
    val onSettings = { release { toSettings() } }
    // Start runs the whole session (less the steps switched off); with no piano it opens Pianos.
    val startSession = { skipped: Set<Int> ->
        val session = state.session
        if (state.piano == null || session == null) {
            onPianos()
        } else {
            release {
                flow.start(session, skipped)
                toSession()
            }
        }
    }
    // A concept picked on the course path opens its lesson; with no piano it opens Pianos.
    val openLesson = { skillId: String ->
        val device = state.piano?.device
        if (device == null) onPianos() else release { toLesson(device, skillId) }
    }
    // A tap of the sustain pedal starts the session, as its button does.
    LaunchedEffect(viewModel) { viewModel.pedalStarts.collect { startSession(emptySet()) } }
    // The chip's "Use <piano>" opens Pianos, which checks that piano with its first note.
    LaunchedEffect(viewModel) { viewModel.pianoChecks.collect { device -> release { toPianos(device) } } }
    TodayScreen(
        state,
        TodayActions(
            onStartSession = startSession,
            onSongs = onSongs,
            onProgress = onProgress,
            onPianos = onPianos,
            onAllowBluetooth = { autoConnect.launchHolding(askBluetooth, BLUETOOTH_PERMISSIONS) },
            onUsePiano = viewModel::use,
            onSettings = onSettings,
            onRetry = viewModel::refresh,
            onSeeRelease = { release -> openInBrowser(context, release.pageUrl) },
            onDismissUpdate = viewModel::dismissUpdate,
            onPauseWeek = viewModel::pauseWeek,
            onOpenLesson = openLesson,
        ),
    )
}

/**
 * The session between its steps. Each step the flow opens is a destination of its own; this route shows the card
 * between steps and the recap. Leaving (back, Done) ends the flow; finished steps stay done.
 */
@Composable
private fun SessionRoute(
    session: Destination.Session,
    flow: SessionFlowViewModel,
    go: (Destination) -> Unit,
) {
    val state by flow.state.collectAsState()
    val scope = rememberCoroutineScope()
    val triggers: SyncTriggers = koinInject()
    LaunchedEffect(session) { if (session.stepDone) flow.stepFinished() }
    // The recap is the end of a session: queue a sync (only while signed in).
    LaunchedEffect(state.recap != null) { if (state.recap != null) triggers.request() }
    LaunchedEffect(flow) {
        flow.opens.collect { target ->
            // The flow closed its piano reader before it opened the step, so the step's screen can read the piano.
            when (target) {
                is TodayTarget.Practice -> {
                    go(target.sessionDestination())
                }

                is TodayTarget.SightReading -> {
                    go(Destination.Practice(target.device, target.passageId, from = Destination.Today, flowStep = true))
                }

                is TodayTarget.Ear -> {
                    go(Destination.Ear(target.device, target.skills))
                }

                is TodayTarget.Quizzes -> {
                    go(Destination.Quiz(target.device, target.quizzes))
                }

                is TodayTarget.Lesson -> {
                    go(Destination.Lesson(target.device, target.skillId))
                }

                TodayTarget.Pianos -> {
                    go(Destination.Monitor(from = Destination.Today))
                }
            }
        }
    }
    val leave = { scope.launch { flow.releasePiano() }.invokeOnCompletion { go(Destination.Today) } }
    BackHandler { leave() }
    SessionFlowScreen(
        state,
        SessionFlowActions(
            onPause = flow::pauseCountdown,
            onResume = flow::resumeCountdown,
            onSkip = flow::skipStep,
            onPlayAlternative = flow::playAlternative,
            onGoNow = flow::goNow,
            onDone = { leave() },
        ),
    )
}

/**
 * Songs; its ViewModel lives as long as the route, so coming back from a run loads the pieces afresh, and leaving
 * the screen closes the takes sheet and stops the take that sounds.
 */
@Composable
private fun SongsRoute(
    onPractice: (Destination.Practice) -> Unit,
    onToday: () -> Unit,
    onProgress: () -> Unit,
    onPianos: () -> Unit,
    onSettings: () -> Unit,
) {
    val viewModel: SongsViewModel = koinViewModel(viewModelStoreOwner = rememberRouteViewModelStoreOwner())
    val state by viewModel.state.collectAsState()
    DisposableEffect(viewModel) { onDispose { viewModel.closeTakes() } }
    BackHandler(onBack = onToday)
    SongsScreen(
        state,
        SongsActions(
            onOpen = { piece ->
                when (val target = viewModel.target(piece)) {
                    is SongsTarget.Practice -> {
                        onPractice(
                            Destination.Practice(
                                target.device,
                                target.passageId,
                                target.rung,
                                Destination.Songs,
                                target.mode,
                            ),
                        )
                    }

                    SongsTarget.Pianos -> {
                        onPianos()
                    }
                }
            },
            onToday = onToday,
            onProgress = onProgress,
            onPianos = onPianos,
            onSettings = onSettings,
            onRetry = viewModel::refresh,
            onOpenTakes = viewModel::openTakes,
            onPlay = viewModel::play,
            onStop = viewModel::stop,
            onCloseTakes = viewModel::closeTakes,
            onRetryTakes = viewModel::retryTakes,
        ),
    )
}

/**
 * Progress; its ViewModel lives as long as the route, so coming back loads the week afresh, and leaving the tab stops
 * the take that sounds.
 */
@Composable
private fun ProgressRoute(
    onToday: () -> Unit,
    onSongs: () -> Unit,
    onPianos: () -> Unit,
    onSettings: () -> Unit,
) {
    val viewModel: ProgressViewModel = koinViewModel(viewModelStoreOwner = rememberRouteViewModelStoreOwner())
    val state by viewModel.state.collectAsState()
    DisposableEffect(viewModel) { onDispose { viewModel.stop() } }
    BackHandler(onBack = onToday)
    ProgressScreen(
        state,
        ProgressActions(
            onToday = onToday,
            onSongs = onSongs,
            onPianos = onPianos,
            onSettings = onSettings,
            onPlay = viewModel::play,
            onStop = viewModel::stop,
            onPreviousWeek = viewModel::onPreviousWeek,
            onThisWeek = viewModel::onThisWeek,
            onRetry = viewModel::refresh,
        ),
    )
}

/** A ViewModel store scoped to one route: cleared when the route leaves the composition. */
private class RouteViewModelStoreOwner : ViewModelStoreOwner {
    override val viewModelStore = ViewModelStore()
}

/** Platform glue for the note monitor: Bluetooth permission, settings intents and the SAF export. */
@Composable
private fun MonitorRoute(
    check: MidiDevice?,
    onCheckStarted: () -> Unit,
    onBack: () -> Unit,
    onPractice: ((MidiDevice) -> Unit)?,
    onCalibrate: ((MidiDevice) -> Unit)?,
    viewModel: MonitorViewModel = koinViewModel(),
) {
    val state by viewModel.state.collectAsState()
    // Coming back from practice: reopen the piano the monitor closed for it.
    // With a piano to check, the check opens it itself: reopening the old one first would be a second reader.
    LaunchedEffect(viewModel) { if (check == null) viewModel.setDeviceOpen(true) }
    // Today's "Use <piano>" chip opens Pianos with the piano to check; leaving ends the check.
    LaunchedEffect(viewModel, check) {
        check?.let {
            viewModel.checkPiano(it)
            onCheckStarted()
        }
    }
    DisposableEffect(viewModel) { onDispose { viewModel.cancelCheck() } }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // Today's cards open Practice on this piano: close the monitor's reader first (one reader per input).
    BackHandler { scope.handOverPiano(viewModel, onBack) }
    // Scan whatever the answer: without permission the adapter reports it and the screen offers the settings.
    val autoConnect: AutoConnectHost = koinInject()
    val askBluetooth =
        rememberLauncherForActivityResult(
            ActivityResultContracts.RequestMultiplePermissions(),
        ) {
            autoConnect.endExternal()
            autoConnect.start() // auto-connect waits for the permission; a grant starts it again
            viewModel.scanBluetooth()
        }
    val export = rememberSaveLauncher(FIXTURE_MIME_TYPE) { viewModel.exportJsonl() }
    val saveKit = rememberSaveLauncher(KIT_MIME_TYPE) { viewModel.exportKit() }
    MonitorScreen(
        state = state,
        actions =
            MonitorActions(
                onSelect = viewModel::select,
                onScan = { autoConnect.launchHolding(askBluetooth, BLUETOOTH_PERMISSIONS) },
                onCheckPiano = viewModel::checkPiano,
                onConnect = viewModel::connect,
                onTryAsPiano = viewModel::tryAsPiano,
                onToggleOtherPaired = viewModel::toggleOtherPaired,
                onForget = viewModel::forget,
                onStartRecording = viewModel::startRecording,
                onStopRecording = viewModel::stopRecording,
                onExport = { autoConnect.launchHolding(export, FIXTURE_FILE_NAME) },
                onSaveKit = { autoConnect.launchHolding(saveKit, KIT_FILE_NAME) },
                onOpenSettings = {
                    val appDetails = Uri.fromParts("package", context.packageName, null)
                    context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, appDetails))
                },
                onEnableBluetooth = { context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) },
                onOpenBluetoothSettings = { context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) },
                onDismissError = viewModel::dismissError,
                onSetSustainPedal = viewModel::setSustainPedal,
                onBack = { scope.handOverPiano(viewModel, onBack) },
                // An input has one reader: the next screen opens the piano once the monitor has closed it.
                onPractice = onPractice?.let { go -> { device -> scope.handOverPiano(viewModel) { go(device) } } },
                onCalibrate = onCalibrate?.let { go -> { device -> scope.handOverPiano(viewModel) { go(device) } } },
            ),
    )
}

/** Closes the monitor's reader of the piano, then runs [next], which opens it elsewhere (one reader per input). */
private fun CoroutineScope.handOverPiano(
    monitor: MonitorViewModel,
    next: () -> Unit,
) {
    launch {
        monitor.setDeviceOpen(false)
        next()
    }
}

/** A "save as" launcher: writes [text] (null: nothing to write) to the file the user picks; toasts on failure. */
@Composable
private fun rememberSaveLauncher(
    mimeType: String,
    text: () -> String?,
): ManagedActivityResultLauncher<String, Uri?> {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val autoConnect: AutoConnectHost = koinInject()
    return rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(mimeType)) { uri ->
        autoConnect.endExternal() // first: before any early return
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val written =
                withContext(Dispatchers.IO) {
                    val content = text() ?: return@withContext false
                    try {
                        context.contentResolver
                            .openOutputStream(uri)
                            ?.use { it.write(content.encodeToByteArray()) } != null
                    } catch (_: IOException) {
                        false
                    }
                }
            if (!written) Toast.makeText(context, R.string.export_failed, Toast.LENGTH_LONG).show()
        }
    }
}
