package pianoanchor.feature.progress

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import pianoanchor.core.model.Attempt
import pianoanchor.core.model.Passage
import pianoanchor.core.model.StorageUnavailableException
import pianoanchor.core.model.Strictness
import pianoanchor.core.ports.AttemptRepositoryPort
import pianoanchor.core.ports.InstrumentRepositoryPort
import pianoanchor.core.ports.SettingsRepositoryPort
import pianoanchor.core.ports.TonePort
import pianoanchor.engine.content.Curriculum
import pianoanchor.engine.guidance.WeakSpot
import pianoanchor.engine.learner.LearnerModel
import pianoanchor.engine.lesson.PianoPedal
import pianoanchor.engine.profile
import pianoanchor.engine.progress.TakeLane
import pianoanchor.engine.progress.TakePlayer
import pianoanchor.engine.progress.TimingMiss
import pianoanchor.engine.progress.WeekHighlights
import pianoanchor.engine.session.WeekPause
import pianoanchor.engine.session.WeekStatusUseCase
import kotlin.time.Clock

private const val DAYS_PER_WEEK = 7

/**
 * Progress: a week's days goal, streak and pause status (counted as Today does, by [WeekStatusUseCase]), the minutes
 * played on each day of it (Monday to Sunday) with the week before as ghosts, its highlights ([WeekHighlights]: new
 * concepts, a piece gain, the streak and, for this week, the next concept) and "Day 1 vs today": the piece played
 * most recently whose first and latest full runs started on different days in [zone], with a note-timing lane and the
 * typical timing miss per take. With no such piece, [ProgressState.firstTake] holds the first full run of the piece
 * played most recently that has one ("First full take saved"), which [play] sounds as [Take.DAY_1]. The week is this
 * one until [onPreviousWeek] steps back (down to the week of the first attempt); [onThisWeek] returns, and a new
 * ViewModel (the tab opening) starts on this week.
 * Days follow [clock] in [zone]. A store that can't be read leaves [ProgressState.storageFailed] until [refresh].
 * The highlights and the comparison's analysis of its takes run on [analysisDispatcher], off the main thread.
 *
 * [play] sounds one take on [tone] at a time (starting one stops the one playing); [stop] and clearing the ViewModel
 * stop the sound.
 */
public class ProgressViewModel(
    private val attempts: AttemptRepositoryPort,
    private val learner: LearnerModel,
    private val settings: SettingsRepositoryPort,
    private val tone: TonePort,
    private val clock: Clock,
    private val zone: TimeZone,
    private val instruments: InstrumentRepositoryPort,
    private val analysisDispatcher: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {
    private val weekStatus = WeekStatusUseCase(attempts, learner, zone)
    private val highlights = WeekHighlights(attempts, learner, zone)
    private val player = TakePlayer(tone, viewModelScope)
    private val mutableState = MutableStateFlow(ProgressState())
    public val state: StateFlow<ProgressState> = mutableState.asStateFlow()

    private var weeksBack = 0
    private var load: Job? = null

    init {
        viewModelScope.launch {
            player.playing.collect { key ->
                mutableState.update { it.copy(playing = key?.let(Take::valueOf)) }
            }
        }
        refresh()
    }

    /** Loads the tab again, e.g. after a failed read. */
    public fun refresh() {
        load?.cancel()
        load = viewModelScope.launch { loadProgress() }
    }

    /** Shows the week before the one shown; does nothing at the week of the first attempt. */
    public fun onPreviousWeek() {
        if (!mutableState.value.canGoBack) return
        weeksBack++
        refresh()
    }

    /** Shows this week again. */
    public fun onThisWeek() {
        weeksBack = 0
        refresh()
    }

    /**
     * Plays [take] of the comparison (or the first take of the milestone card, which is [Take.DAY_1]), stopping the one
     * that sounds; does nothing without either.
     */
    public fun play(take: Take) {
        val state = mutableState.value
        val attempt =
            state.compare?.let { if (take == Take.DAY_1) it.day1 else it.today }
                ?: state.firstTake?.take?.takeIf { take == Take.DAY_1 }
                ?: return
        player.play(take.name, attempt)
    }

    /** Stops the take that sounds, if any. */
    public fun stop() {
        player.stop()
    }

    private suspend fun loadProgress() {
        try {
            val today = clock.now().toLocalDateTime(zone).date
            val monday = WeekPause.mondayOf(today).minus(weeksBack * DAYS_PER_WEEK, DateTimeUnit.DAY)
            val stored = settings.settings.first()
            // The last day of the shown week that has happened: today for this week, else its Sunday.
            val lastDay = minOf(today, monday.plus(DAYS_PER_WEEK - 1, DateTimeUnit.DAY))
            // Progress has no Ready piano: the piano seen last decides.
            val pedal = PianoPedal.has(instruments, deviceId = null)
            val week = weekStatus.load(lastDay, stored.weeklyGoalDays, stored.pausedWeeks).status
            val minutes = attempts.minutesByDay(monday.minus(DAYS_PER_WEEK, DateTimeUnit.DAY), zone)
            val days = (0 until DAYS_PER_WEEK).map { monday.plus(it, DateTimeUnit.DAY) }
            val (weekHighlights, found) =
                withContext(analysisDispatcher) { highlights.of(monday, today, week, pedal) to findCompare() }
            mutableState.update {
                it.copy(
                    week = week,
                    minutesByDay = days.map { day -> minutes[day] ?: 0 },
                    lastWeekMinutes = days.map { day -> minutes[day.minus(DAYS_PER_WEEK, DateTimeUnit.DAY)] ?: 0 },
                    todayIndex = days.indexOf(today),
                    canGoBack = monday > firstMonday(),
                    highlights = weekHighlights,
                    compare = found.first,
                    firstTake = found.second,
                    storageFailed = false,
                )
            }
        } catch (_: StorageUnavailableException) {
            // The take that sounds and the shown week's place (an earlier week keeps its "This week" button) survive.
            mutableState.update {
                ProgressState(
                    todayIndex = it.todayIndex,
                    playing = it.playing,
                    storageFailed = true,
                )
            }
        }
    }

    /** The Monday of the week of the first attempt; the earliest browsable week (this one when nothing was played). */
    private suspend fun firstMonday(): LocalDate {
        val first = attempts.practiceDays(LocalDate.fromEpochDays(0), zone).minOrNull()
        return first?.let(WeekPause::mondayOf) ?: WeekPause.mondayOf(clock.now().toLocalDateTime(zone).date)
    }

    /**
     * The piece played most recently (by [AttemptRepositoryPort.lastPlayed]) with a first and a latest full run on
     * different local days; without one, the milestone of the piece played most recently that has a full run. A
     * comparison of any piece wins over a milestone of a more recent one, so the comparison card is picked as before.
     */
    private suspend fun findCompare(): Pair<Compare?, FirstTake?> {
        val pieces = Curriculum.passages.filter { it.piece }
        val recentFirst = pieces.mapNotNull { piece -> attempts.lastPlayed(piece.id)?.let { piece to it } }
        var firstTake: FirstTake? = null
        for ((piece, _) in recentFirst.sortedByDescending { it.second }) {
            val first = attempts.firstFullRun(piece.id) ?: continue
            val firstDate = first.startedAt.toLocalDateTime(zone).date
            compareOfPiece(piece, first, firstDate)?.let { return it to null }
            if (firstTake == null) firstTake = FirstTake(piece, first, firstDate)
        }
        return null to firstTake
    }

    /** [piece]'s comparison from its [first] full run, or null when its latest full run started on the same day. */
    private suspend fun compareOfPiece(
        piece: Passage,
        first: Attempt,
        firstDate: LocalDate,
    ): Compare? {
        val latest = attempts.latestFullRun(piece.id) ?: return null
        val latestDate = latest.startedAt.toLocalDateTime(zone).date
        return if (firstDate == latestDate) null else compareOf(piece, first, latest, firstDate, latestDate)
    }

    /** Both takes analysed once (standard strictness, as the lane and the timing miss judge them). */
    private fun compareOf(
        piece: Passage,
        first: Attempt,
        latest: Attempt,
        firstDate: LocalDate,
        latestDate: LocalDate,
    ): Compare {
        val strictness = Strictness.STANDARD.profile()
        val firstAnalysis = WeakSpot.analyse(piece, first, strictness)
        val latestAnalysis = WeakSpot.analyse(piece, latest, strictness)
        val firstMiss = TimingMiss.typicalMs(firstAnalysis)
        val latestMiss = TimingMiss.typicalMs(latestAnalysis)
        return Compare(
            passage = piece,
            day1 = first,
            today = latest,
            day1Date = firstDate,
            todayDate = latestDate,
            day1Lane = TakeLane.dots(first, firstAnalysis, strictness),
            todayLane = TakeLane.dots(latest, latestAnalysis, strictness),
            // Hidden when either take has none (wait mode, no exact note).
            timingMiss = if (firstMiss != null && latestMiss != null) firstMiss to latestMiss else null,
        )
    }
}
