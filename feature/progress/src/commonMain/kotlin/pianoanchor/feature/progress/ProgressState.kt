package pianoanchor.feature.progress

import kotlinx.datetime.LocalDate
import pianoanchor.core.model.Attempt
import pianoanchor.core.model.Passage
import pianoanchor.engine.progress.LaneDot
import pianoanchor.engine.progress.WeekHighlightsView
import pianoanchor.engine.session.WeekStatus

/**
 * What the Progress tab shows. [week] is null until it is read (or when the store can't be); [minutesByDay] has seven
 * entries, Monday to Sunday of [week]'s week, and [todayIndex] is today's place in it (0 is Monday, -1 when another
 * week is shown). [lastWeekMinutes] are the same seven days a week earlier (the ghost bars). [isThisWeek] is false
 * while an earlier week is browsed and [canGoBack] whether a week before the shown one has attempts to show.
 * [highlights] are the shown week's highlights (null until read or when the store can't be), with the next concept
 * only for this week. [compare] is null when no piece has two
 * full runs on different days; [firstTake] then shows the first full take of the piece played most recently, and with
 * neither the card is hidden, with no empty state. [playing] is the take that sounds now.
 */
public data class ProgressState(
    val week: WeekStatus? = null,
    val minutesByDay: List<Int> = emptyList(),
    val lastWeekMinutes: List<Int> = emptyList(),
    val highlights: WeekHighlightsView? = null,
    val compare: Compare? = null,
    val firstTake: FirstTake? = null,
    val playing: Take? = null,
    val storageFailed: Boolean = false,
    val todayIndex: Int = 0,
    val canGoBack: Boolean = false,
) {
    /** Whether the shown week is the current one (it holds today). */
    val isThisWeek: Boolean get() = todayIndex >= 0
}

/**
 * "Day 1 vs today" for [passage]: its [day1] (first full run) and [today] (latest full run) takes, started on
 * [day1Date] and [todayDate] (local calendar days, which differ), each with the dots of its note-timing lane.
 * [timingMiss] is the typical timing miss of the takes in ms, Day 1 then latest, null when either take has none.
 */
public data class Compare(
    val passage: Passage,
    val day1: Attempt,
    val today: Attempt,
    val day1Date: LocalDate,
    val todayDate: LocalDate,
    val day1Lane: List<LaneDot> = emptyList(),
    val todayLane: List<LaneDot> = emptyList(),
    val timingMiss: Pair<Int, Int>? = null,
)

/** Which of the two takes of [Compare]. */
public enum class Take { DAY_1, TODAY }

/** A piece with a saved first full take but nothing to compare yet: [take] started on [date] (a local calendar day). */
public data class FirstTake(
    val passage: Passage,
    val take: Attempt,
    val date: LocalDate,
)
