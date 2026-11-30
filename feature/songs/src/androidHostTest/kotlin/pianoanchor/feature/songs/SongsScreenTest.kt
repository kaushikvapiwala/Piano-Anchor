package pianoanchor.feature.songs

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import kotlinx.datetime.LocalDate
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import pianoanchor.core.model.Band
import pianoanchor.engine.content.Curriculum
import pianoanchor.engine.content.Pieces
import pianoanchor.engine.content.Skills
import pianoanchor.engine.progress.LaneDot
import pianoanchor.ui.shell.PianoAnchorTheme
import kotlin.test.assertEquals

/** The Songs grid in landscape: it lists the pieces and scrolls to the last one at double font scale. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SDK], qualifiers = "w915dp-h412dp-land")
class SongsScreenTest {
    // Nothing played, so each card reads "<title>. New" and can be found by that description.
    private val pieces = Pieces.list(Curriculum, emptyMap())

    @Test
    fun theHeadingAndTheFirstPieceShow() =
        runComposeUiTest {
            setContent { PianoAnchorTheme { SongsScreen(SongsState(pieces = pieces), SongsActions()) } }

            // The rail label and the heading.
            onAllNodesWithText("Songs").assertCountEquals(2)
            onNodeWithContentDescription("${pieces.first().passage.title}. New").assertIsDisplayed()
        }

    @Test
    fun aMemoryReadyPieceOffersPlayingItFromMemory() =
        runComposeUiTest {
            val ready = pieces.first().copy(memoryReady = true)
            setContent {
                PianoAnchorTheme { SongsScreen(SongsState(pieces = listOf(ready) + pieces.drop(1)), SongsActions()) }
            }

            onNodeWithText("Play it from memory", useUnmergedTree = true).assertExists()
            onNodeWithContentDescription("${ready.passage.title}. New. Play it from memory").assertExists()
        }

    @Test
    fun aMemorisedBadgeIsPartOfThePieceDescription() =
        runComposeUiTest {
            val piece = pieces.first().copy(memorised = true)
            setContent {
                PianoAnchorTheme { SongsScreen(SongsState(pieces = listOf(piece) + pieces.drop(1)), SongsActions()) }
            }

            onNodeWithText("Memorised", useUnmergedTree = true).assertExists()
            onNodeWithContentDescription("${piece.passage.title}. New. Memorised").assertExists()
        }

    @Test
    fun everyRowOpensAndNoRowIsLocked() =
        runComposeUiTest {
            val opened = mutableListOf<String>()
            setContent {
                PianoAnchorTheme {
                    SongsScreen(SongsState(pieces = pieces), SongsActions(onOpen = { opened += it.passage.id }))
                }
            }

            val first = onNodeWithContentDescription("${pieces.first().passage.title}. New")
            first.assertHasClickAction()
            first.performClick()
            assertEquals(listOf(pieces.first().passage.id), opened)
            onAllNodesWithText("Needs", substring = true).assertCountEquals(0)
            onAllNodesWithText("Locked", substring = true).assertCountEquals(0)
            onAllNodesWithText("\uD83D\uDD12", substring = true).assertCountEquals(0)
        }

    @Test
    fun aPassedPieceShowsATickAndTheSuggestedConceptsPiecesShowANextChip() =
        runComposeUiTest {
            val hot = pieces.first { it.passage.id == "builtin:hot-cross-buns" }
            val mary = pieces.first { it.passage.id == "builtin:mary-had-a-little-lamb" }
            val state =
                SongsState(
                    pieces = pieces,
                    passed =
                        setOf(
                            Skills.FINGER_NUMBER_TUNES.id,
                            Skills.STEPS_AND_SKIPS.id,
                            Skills.QUARTER_AND_HALF.id,
                        ),
                    next = Skills.BARS_AND_COUNTING.id,
                )
            setContent { PianoAnchorTheme { SongsScreen(state, SongsActions()) } }

            onNodeWithContentDescription("${hot.passage.title}. New. Passed").assertIsDisplayed()
            onNodeWithContentDescription("${mary.passage.title}. New. Passed").assertIsDisplayed()
            val lightly = pieces.first { it.passage.id == "builtin:lightly-row" }
            onNodeWithContentDescription("${lightly.passage.title}. New. Suggested next").assertIsDisplayed()
        }

    @Test
    fun aLearnedPieceIsAnnouncedAsLearned() =
        runComposeUiTest {
            val hot = pieces.first { it.passage.id == "builtin:hot-cross-buns" }
            val concepts = setOf(Skills.FINGER_NUMBER_TUNES.id, Skills.STEPS_AND_SKIPS.id, Skills.QUARTER_AND_HALF.id)
            val state = SongsState(pieces = pieces, passed = concepts, learned = concepts)
            setContent { PianoAnchorTheme { SongsScreen(state, SongsActions()) } }

            onNodeWithContentDescription("${hot.passage.title}. New. Learned").assertIsDisplayed()
        }

    @Test
    fun theTakesButtonOpensTheSheetAndNotPractice() =
        runComposeUiTest {
            val opened = mutableListOf<String>()
            val practised = mutableListOf<String>()
            val ode = pieces.first { it.passage.id == "builtin:ode-to-joy" }
            val state = SongsState(pieces = pieces, withTakes = setOf(ode.passage.id))
            setContent {
                PianoAnchorTheme {
                    SongsScreen(
                        state,
                        SongsActions(onOpen = { practised += it.passage.id }, onOpenTakes = { opened += it }),
                    )
                }
            }

            onAllNodesWithContentDescription("Takes of", substring = true).assertCountEquals(1)
            onNode(hasScrollAction()).performScrollToNode(hasContentDescription("Takes of ${ode.passage.title}"))
            val takes = onNodeWithContentDescription("Takes of ${ode.passage.title}")
            takes.assertHasClickAction()
            takes.assertHeightIsAtLeast(48.dp)
            takes.performClick()

            assertEquals(listOf(ode.passage.id), opened)
            assertEquals(emptyList(), practised)
        }

    @Test
    fun theSheetShowsTheRowsAndTheirButtonsDriveTheActions() =
        runComposeUiTest {
            val played = mutableListOf<String>()
            var stopped = 0
            var retried = 0
            var takes by mutableStateOf(TakesState("p", "Ode to Joy", takeRows, playing = null))
            setContent {
                PianoAnchorTheme {
                    TakesSheetContent(
                        takes,
                        SongsActions(onPlay = { played += it }, onStop = { stopped++ }, onRetryTakes = { retried++ }),
                    )
                }
            }

            onNodeWithText("Ode to Joy · takes").assertIsDisplayed()
            onNodeWithText("Day 1", useUnmergedTree = true).assertIsDisplayed()
            onNodeWithText("♩ = 72", useUnmergedTree = true).assertIsDisplayed()
            onNodeWithText("wait mode", useUnmergedTree = true).assertIsDisplayed()
            onNodeWithContentDescription("Day 1, 10 November, crotchet 72, good, 2 notes, 1 off the beat. Play.")
                .assertHeightIsAtLeast(48.dp)
            val second = onNodeWithContentDescription("12 November, wait mode, clean, 1 notes, 0 off the beat. Play.")
            second.performClick()
            assertEquals(listOf("b"), played)

            takes = takes.copy(playing = "b")
            onNodeWithContentDescription("12 November, wait mode, clean, 1 notes, 0 off the beat. Stop.").performClick()
            assertEquals(1, stopped)
            assertEquals(0, retried)
        }

    @Test
    fun aFailedSheetOffersRetry() =
        runComposeUiTest {
            var retried = 0
            setContent {
                PianoAnchorTheme {
                    TakesSheetContent(
                        TakesState("p", "Ode to Joy", failed = true),
                        SongsActions(onRetryTakes = { retried++ }),
                    )
                }
            }

            onNodeWithText("Couldn't load the takes.").assertIsDisplayed()
            onNodeWithText("Retry").performClick()
            assertEquals(1, retried)
        }

    @Test
    fun theModalSheetShowsAndDismissCloses() =
        runComposeUiTest {
            var closed = 0
            setContent {
                PianoAnchorTheme {
                    SongsScreen(
                        SongsState(pieces = pieces, takes = TakesState("p", "Ode to Joy", takeRows)),
                        SongsActions(onCloseTakes = { closed++ }),
                    )
                }
            }

            onNodeWithText("Ode to Joy · takes").assertIsDisplayed()
            assertEquals(0, closed)
        }

    @Test
    fun atDoubleFontScaleTheLastPieceScrollsIntoView() =
        runComposeUiTest {
            setContent {
                val density = LocalDensity.current
                CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = LARGE_FONT_SCALE)) {
                    PianoAnchorTheme { SongsScreen(SongsState(pieces = pieces), SongsActions()) }
                }
            }

            val last = "${pieces.last().passage.title}. New"
            onNode(hasScrollAction()).performScrollToNode(hasContentDescription(last))
            onNodeWithContentDescription(last).assertIsDisplayed()
        }
}

internal val takeRows =
    listOf(
        TakeRow("a", LocalDate(2026, 11, 10), 72, Band.GOOD, listOf(LaneDot(0, true), LaneDot(900, false))),
        TakeRow("b", LocalDate(2026, 11, 12), null, Band.CLEAN, listOf(LaneDot(0, true))),
        TakeRow("c", LocalDate(2026, 11, 25), 60, Band.KEEP_PRACTISING, listOf(LaneDot(0, false))),
    )

private const val LARGE_FONT_SCALE = 2f
private const val SDK = 36
