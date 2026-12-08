package pianoanchor.feature.progress

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runComposeUiTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import pianoanchor.engine.progress.Highlight
import pianoanchor.engine.progress.WeekHighlightsView
import pianoanchor.ui.shell.PianoAnchorTheme
import kotlin.test.assertEquals

/** The Progress tab in landscape: the rail, the week, the bars, what was learned and "Day 1 vs today". */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SDK], qualifiers = "w915dp-h412dp-land")
class ProgressScreenTest {
    @Test
    fun theRailShowsProgressSelected() =
        runComposeUiTest {
            setContent { PianoAnchorTheme { ProgressScreen(STATE, ProgressActions()) } }

            // The rail label and the heading.
            onAllNodesWithText("Progress").assertCountEquals(2)
            onNodeWithText("Songs").assertIsDisplayed()
        }

    @Test
    fun theWeekCardAndTheBarsAreReadAloud() =
        runComposeUiTest {
            setContent { PianoAnchorTheme { ProgressScreen(STATE, ProgressActions()) } }

            onNodeWithText("This week · 3 of 4 days").assertIsDisplayed()
            onNodeWithText("2-week streak").assertIsDisplayed()
            onNodeWithContentDescription("Monday, 12 minutes, 20 minutes the week before").assertExists()
            onNodeWithContentDescription("Tuesday, no practice, 5 minutes the week before").assertExists()
            onNodeWithContentDescription("Wednesday (today), 7 minutes").assertExists()
        }

    @Test
    fun aDayWithoutPracticeShowsADashAndTodayWithoutOneSaysSo() =
        runComposeUiTest {
            val state = STATE.copy(minutesByDay = listOf(0, 0, 0, 0, 0, 0, 0))
            setContent { PianoAnchorTheme { ProgressScreen(state, ProgressActions()) } }

            onAllNodesWithText("–").assertCountEquals(0) // merged into the column descriptions
            onNodeWithContentDescription("Wednesday (today), no practice yet").assertExists()
        }

    @Test
    fun theHighlightsAreListedAndEachReadAsOneSentence() =
        runComposeUiTest {
            setContent { PianoAnchorTheme { ProgressScreen(STATE, ProgressActions()) } }

            onNodeWithContentDescription("Steps and skips, new concept").assertExists()
            val gain = HIGHLIGHTS.items[1] as Highlight.PieceGain
            onNodeWithContentDescription("${gain.passage.title} at 85 percent, up from 70").assertExists()
            onNodeWithContentDescription("7-week streak, goal 4 days a week").assertExists()
            onNodeWithText("Next week: Bars and counting").assertExists()
        }

    @Test
    fun aQuietWeekSaysSoAndHasNoNextWeekWhenBrowsing() =
        runComposeUiTest {
            var state by mutableStateOf(STATE.copy(highlights = WeekHighlightsView(emptyList(), null)))
            setContent { PianoAnchorTheme { ProgressScreen(state, ProgressActions()) } }
            onNodeWithText("A quiet week. Play a little today to start one.").assertExists()

            state = BROWSING.copy(highlights = WeekHighlightsView(emptyList(), null))
            onNodeWithText("A quiet week.").assertExists()
            onAllNodesWithText("Next week", substring = true).assertCountEquals(0)
        }

    @Test
    fun theCompareCardIsHiddenWithoutTwoTakes() =
        runComposeUiTest {
            setContent { PianoAnchorTheme { ProgressScreen(STATE.copy(compare = null), ProgressActions()) } }

            onAllNodesWithText("Day 1 vs today").assertCountEquals(0)
        }

    @Test
    fun theFirstTakeCardShowsTheMilestoneAndPlaysDay1() =
        runComposeUiTest {
            var state by mutableStateOf(STATE.copy(compare = null, firstTake = FIRST_TAKE))
            val actions =
                ProgressActions(
                    onPlay = { state = state.copy(playing = it) },
                    onStop = { state = state.copy(playing = null) },
                )
            setContent { PianoAnchorTheme { ProgressScreen(state, actions) } }
            val title = FIRST_TAKE.passage.title

            onAllNodesWithText("Day 1 vs today").assertCountEquals(0)
            onNodeWithContentDescription("First full take saved, $title, 3 Nov").assertExists()
            onNodeWithText("Play it again another day to hear what changed.").performScrollTo().assertIsDisplayed()
            onNodeWithContentDescription("Play your first take of $title").performScrollTo().performClick()
            assertEquals(Take.DAY_1, state.playing)
            onNodeWithContentDescription("Stop your first take of $title").performScrollTo().performClick()
            assertEquals(null, state.playing)
        }

    @Test
    fun theComparisonReplacesTheMilestone() =
        runComposeUiTest {
            setContent { PianoAnchorTheme { ProgressScreen(STATE.copy(firstTake = FIRST_TAKE), ProgressActions()) } }

            onNodeWithText("Day 1 vs today").assertIsDisplayed()
            onAllNodesWithText("First full take saved").assertCountEquals(0)
        }

    @Test
    fun thePlayButtonsToggleBetweenPlayAndStop() =
        runComposeUiTest {
            var state by mutableStateOf(STATE)
            val actions =
                ProgressActions(
                    onPlay = { state = state.copy(playing = it) },
                    onStop = { state = state.copy(playing = null) },
                )
            setContent { PianoAnchorTheme { ProgressScreen(state, actions) } }
            val title = COMPARE.passage.title

            onNodeWithText("Day 1 vs today").assertIsDisplayed()
            onNodeWithText(title).performScrollTo().assertIsDisplayed()
            onNodeWithContentDescription("Play Day 1, 3 Nov").performScrollTo().performClick()
            assertEquals(Take.DAY_1, state.playing)
            onNodeWithContentDescription("Stop Day 1, 3 Nov").assertExists()
            onNodeWithContentDescription("Play Today, 18 Nov").performScrollTo().performClick()
            assertEquals(Take.TODAY, state.playing)
            onNodeWithContentDescription("Play Day 1, 3 Nov").assertExists()
            onNodeWithContentDescription("Stop Today, 18 Nov").performScrollTo().performClick()
            assertEquals(null, state.playing)
        }

    @Test
    fun theLaneSaysHowManyNotesWereOffTheBeat() =
        runComposeUiTest {
            setContent { PianoAnchorTheme { ProgressScreen(STATE, ProgressActions()) } }

            onNodeWithContentDescription("Day 1: 4 notes, 2 off the beat").assertExists()
            onNodeWithContentDescription("Today: 4 notes, 0 off the beat").assertExists()
        }

    @Test
    fun aStorageErrorShowsTheBannerWithRetry() =
        runComposeUiTest {
            var retried = false
            val state = ProgressState(storageFailed = true)
            setContent { PianoAnchorTheme { ProgressScreen(state, ProgressActions(onRetry = { retried = true })) } }

            onNodeWithText("Couldn't load your progress.").assertIsDisplayed()
            onNodeWithText("Retry").performClick()
            assertEquals(true, retried)
        }

    @Test
    fun theRailLeadsToTheOtherTabs() =
        runComposeUiTest {
            val visited = mutableListOf<String>()
            val actions =
                ProgressActions(
                    onToday = { visited += "today" },
                    onSongs = { visited += "songs" },
                    onPianos = { visited += "pianos" },
                    onSettings = { visited += "settings" },
                )
            setContent { PianoAnchorTheme { ProgressScreen(STATE, actions) } }

            onAllNodesWithText("Today").onFirst().performClick()
            onNodeWithText("Songs").performClick()
            onNodeWithText("Pianos").performClick()
            onNodeWithText("Settings").performClick()
            assertEquals(listOf("today", "songs", "pianos", "settings"), visited)
        }

    @Test
    fun theBarsNameLastWeekAsGhostsAndInTheLegend() =
        runComposeUiTest {
            setContent { PianoAnchorTheme { ProgressScreen(STATE, ProgressActions()) } }

            onNodeWithContentDescription("Monday, 12 minutes, 20 minutes the week before").assertExists()
            onNodeWithContentDescription("Tuesday, no practice, 5 minutes the week before").assertExists()
            onNodeWithText("this week").assertExists()
            onNodeWithText("last week").assertExists()
        }

    @Test
    fun browsingShowsTheWeekHeaderLegendAndBothButtons() =
        runComposeUiTest {
            var back = 0
            var returned = 0
            val actions = ProgressActions(onPreviousWeek = { back++ }, onThisWeek = { returned++ })
            setContent { PianoAnchorTheme { ProgressScreen(BROWSING, actions) } }

            onNodeWithText("Week of 9 November").assertIsDisplayed()
            onNodeWithText("week of 9 Nov").assertExists()
            onNodeWithText("week before").assertExists()
            onNodeWithText("2 of 4 days that week").assertIsDisplayed()
            onNodeWithText("That week’s highlights").assertIsDisplayed()
            onNodeWithText("‹ Last week").performClick()
            onNodeWithText("This week").performClick()
            assertEquals(1, back)
            assertEquals(1, returned)
        }

    @Test
    fun thisWeekOffersOnlyLastWeekAndTheEarliestWeekOnlyThisWeek() =
        runComposeUiTest {
            var state by mutableStateOf(STATE)
            setContent { PianoAnchorTheme { ProgressScreen(state, ProgressActions()) } }
            onNodeWithText("‹ Last week").assertIsDisplayed()
            onAllNodesWithText("This week").assertCountEquals(0)

            state = BROWSING.copy(canGoBack = false)
            onAllNodesWithText("‹ Last week").assertCountEquals(0)
            onNodeWithText("This week").assertIsDisplayed()
            onNodeWithText("That week’s highlights").assertIsDisplayed()
        }

    @Test
    fun theTimingMissHeadlineIsReadAloudAndHiddenWithoutIt() =
        runComposeUiTest {
            var state by mutableStateOf(STATE)
            setContent { PianoAnchorTheme { ProgressScreen(state, ProgressActions()) } }
            onNodeWithContentDescription("Typical timing miss: 140 milliseconds on Day 1, 35 today.").assertExists()

            state = STATE.copy(compare = COMPARE.copy(timingMiss = null))
            onAllNodesWithText("typical timing miss, Day 1 to today").assertCountEquals(0)
        }
}
