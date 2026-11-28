package pianoanchor.feature.progress

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import pianoanchor.core.model.Attempt
import pianoanchor.core.model.Passage
import pianoanchor.core.model.Skill
import pianoanchor.core.model.StorageUnavailableException
import pianoanchor.core.ports.AttemptRepositoryPort
import pianoanchor.core.ports.SettingsRepositoryPort
import pianoanchor.core.ports.TonePort
import pianoanchor.engine.content.Curriculum
import pianoanchor.engine.learner.LearnerModel
import pianoanchor.engine.progress.TakeLane
import pianoanchor.engine.progress.TakeReplay
import pianoanchor.engine.progress.TimingMiss
import pianoanchor.engine.session.WeekPause
import pianoanchor.engine.session.WeekStatusUseCase
import kotlin.coroutines.coroutineContext
import kotlin.time.Clock

private const val DAYS_PER_WEEK = 7

/**
 * Progress: a week's days goal, streak and pause status (counted as Today does, by [WeekStatusUseCase]), the minutes
 * played on each day of it (Monday to Sunday) with the week before as ghosts, the skills learned in it and "Day 1 vs
 * today": the piece played most recently whose first and latest full runs started on different days in [zone], with a
 * note-timing lane and the typical timing miss per take. The week is this one until [onPreviousWeek] steps back (down
 * to the week of the first attempt); [onThisWeek] returns, and a new ViewModel (the tab opening) starts on this week.
 * Days follow [clock] in [zone]. A store that can't be read leaves [ProgressState.storageFailed] until [refresh].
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
) : ViewModel() {
    private val weekStatus = WeekStatusUseCase(attempts, learner, zone)
    private val mutableState = MutableStateFlow(ProgressState())
    public val state: StateFlow<ProgressState> = mutableState.asStateFlow()

    private var weeksBack = 0
    private var load: Job? = null
    private var playback: Job? = null

    init {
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

    /** Plays [take] of the comparison, stopping the one that sounds; does nothing without a comparison. */
    public fun play(take: Take) {
        val compare = mutableState.value.compare ?: return
        val attempt = if (take == Take.DAY_1) compare.day1 else compare.today
        playback?.cancel()
        mutableState.update { it.copy(playing = take) }
        playback =
            viewModelScope.launch {
                val self = coroutineContext.job
                try {
                    tone.play(TakeReplay.tones(attempt))
                } finally {
                    // A take that was replaced by another leaves the new one's state alone.
                    if (playback === self) {
                        playback = null
                        mutableState.update { it.copy(playing = null) }
                    }
                }
            }
    }

    /** Stops the take that sounds, if any. */
    public fun stop() {
        playback?.cancel()
        playback = null
        mutableState.update { it.copy(playing = null) }
    }

    private suspend fun loadProgress() {
        try {
            val today = clock.now().toLocalDateTime(zone).date
            val monday = WeekPause.mondayOf(today).minus(weeksBack * DAYS_PER_WEEK, DateTimeUnit.DAY)
            val stored = settings.settings.first()
            // The last day of the shown week that has happened: today for this week, else its Sunday.
            val lastDay = minOf(today, monday.plus(DAYS_PER_WEEK - 1, DateTimeUnit.DAY))
            val week = weekStatus.load(lastDay, stored.weeklyGoalDays, stored.pausedWeeks).status
            val minutes = attempts.minutesByDay(monday.minus(DAYS_PER_WEEK, DateTimeUnit.DAY), zone)
            val days = (0 until DAYS_PER_WEEK).map { monday.plus(it, DateTimeUnit.DAY) }
            val compare = findCompare()
            mutableState.update {
                it.copy(
                    week = week,
                    minutesByDay = days.map { day -> minutes[day] ?: 0 },
                    lastWeekMinutes = days.map { day -> minutes[day.minus(DAYS_PER_WEEK, DateTimeUnit.DAY)] ?: 0 },
                    todayIndex = days.indexOf(today),
                    isThisWeek = weeksBack == 0,
                    canGoBack = monday > firstMonday(),
                    learnedThisWeek = learnedIn(monday),
                    compare = compare,
                    timingMiss = compare?.let(::timingMissOf),
                    storageFailed = false,
                )
            }
        } catch (_: StorageUnavailableException) {
            mutableState.update {
                it.copy(
                    week = null,
                    minutesByDay = emptyList(),
                    lastWeekMinutes = emptyList(),
                    canGoBack = false,
                    learnedThisWeek = emptyList(),
                    compare = null,
                    timingMiss = null,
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

    /** The skills that became learned during the week starting on [monday]. */
    private suspend fun learnedIn(monday: LocalDate): List<Skill> {
        val later = learner.learnedSince(monday.plus(DAYS_PER_WEEK, DateTimeUnit.DAY)).map { it.id }.toSet()
        return learner.learnedSince(monday).filter { it.id !in later }
    }

    /** The piece played most recently with a first and a latest full run on different local days. */
    private suspend fun findCompare(): Compare? {
        val pieces = Curriculum.passages.filter { it.piece }
        val recentFirst = pieces.mapNotNull { piece -> attempts.lastPlayed(piece.id)?.let { piece to it } }
        for ((piece, _) in recentFirst.sortedByDescending { it.second }) {
            compareOfPiece(piece)?.let { return it }
        }
        return null
    }

    /** [piece]'s comparison, or null when it lacks a full run or both started on the same local day. */
    private suspend fun compareOfPiece(piece: Passage): Compare? {
        val first = attempts.firstFullRun(piece.id)
        val latest = attempts.latestFullRun(piece.id)
        if (first == null || latest == null) return null
        val firstDate = first.startedAt.toLocalDateTime(zone).date
        val latestDate = latest.startedAt.toLocalDateTime(zone).date
        return if (firstDate == latestDate) null else compareOf(piece, first, latest, firstDate, latestDate)
    }

    private fun compareOf(
        piece: Passage,
        first: Attempt,
        latest: Attempt,
        firstDate: LocalDate,
        latestDate: LocalDate,
    ) = Compare(
        passage = piece,
        day1 = first,
        today = latest,
        day1Date = firstDate,
        todayDate = latestDate,
        day1Lane = TakeLane.dots(piece, first),
        todayLane = TakeLane.dots(piece, latest),
    )
}

/** Day 1's and today's typical timing miss in ms, or null when either take has none (wait mode, no exact note). */
private fun timingMissOf(compare: Compare): Pair<Int, Int>? {
    val day1 = TimingMiss.typicalMs(compare.passage, compare.day1)
    val today = TimingMiss.typicalMs(compare.passage, compare.today)
    return if (day1 != null && today != null) day1 to today else null
}
