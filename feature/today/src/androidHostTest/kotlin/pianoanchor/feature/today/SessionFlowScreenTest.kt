package pianoanchor.feature.today

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import pianoanchor.core.model.BarRange
import pianoanchor.core.model.RunMode
import pianoanchor.engine.content.Curriculum
import pianoanchor.engine.content.Skills
import pianoanchor.engine.matcher.TempoRung
import pianoanchor.engine.session.Card
import pianoanchor.engine.session.SessionStep
import pianoanchor.ui.shell.PianoAnchorTheme
import kotlin.test.assertEquals

/** The between-steps strip with its done card, and the recap. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w915dp-h412dp-land-xxhdpi")
class SessionFlowScreenTest {
    private val passage = checkNotNull(Curriculum.passage("builtin:hot-cross-buns"))
    private val steps =
        listOf<SessionStep>(
            SessionStep.Learn(Card.Lesson(passage, TempoRung.WAIT, 5, Skills.HAND_SHAPE, emptyList()), 5),
            SessionStep.Practise(Card.Song(passage, TempoRung.P70, 6), 6),
        )

    private fun between(
        secondsLeft: Int = 7,
        paused: Boolean = false,
    ) = SessionFlowState(steps, 0, Between(steps[1], secondsLeft, paused), pedalHint = true)

    @Test
    fun aMemorySongStepSaysPlayFromMemory() =
        runComposeUiTest {
            val memory = SessionStep.Practise(Card.Song(passage, TempoRung.WAIT, 6, RunMode.MEMORY), 6)
            val state = SessionFlowState(listOf(steps[0], memory), 0, Between(memory, 7, false), pedalHint = true)
            setContent { PianoAnchorTheme { SessionFlowScreen(state, SessionFlowActions(), reduceMotion = true) } }

            onNodeWithText("Next: Play from memory: ${passage.title}").assertIsDisplayed()
        }

    private fun ComposeUiTest.shows(
        result: StepResult?,
        text: String,
    ) {
        val state = between().copy(lastResult = result)
        setContent { PianoAnchorTheme { SessionFlowScreen(state, SessionFlowActions(), reduceMotion = true) } }
        onNodeWithText(text).assertIsDisplayed()
    }

    @Test
    fun theDoneCardReadsEachStepResult() {
        runComposeUiTest { shows(StepResult.Learn("Hand shape", true), "Learned: Hand shape") }
        runComposeUiTest { shows(StepResult.Learn("Hand shape", false), "Practised: Hand shape") }
        runComposeUiTest { shows(StepResult.PlayAlong("Ode"), "Played along: Ode") }
        runComposeUiTest { shows(StepResult.Ear(2), "Ear training · 2 skills") }
        runComposeUiTest { shows(null, "✓ Learn done") }
    }

    @Test
    @Config(sdk = [36], qualifiers = "w360dp-h412dp-land-xxhdpi")
    fun theCurrentChipIsInViewOnALongSession() =
        runComposeUiTest {
            val long = List(8) { steps[it % 2] }
            val state = SessionFlowState(long, 5, Between(long[6], 7, false), pedalHint = true)
            setContent { PianoAnchorTheme { SessionFlowScreen(state, SessionFlowActions(), reduceMotion = true) } }
            waitForIdle()

            onNode(hasStateDescription("next")).assertIsDisplayed()
        }

    @Test
    fun aWarmUpCardShowsOneTickPerRecalledReview() =
        runComposeUiTest {
            shows(StepResult.WarmUp(3, 2), "Warm-up done · 3 reviews")
            onNodeWithContentDescription("2 of 3 recalled").assertIsDisplayed()
        }

    @Test
    fun theRecapListsTheStepResults() =
        runComposeUiTest {
            val recap = SessionRecap(5, 2, emptyList(), null, listOf(StepResult.Ear(2), StepResult.PlayAlong("Ode")))
            setContent {
                PianoAnchorTheme {
                    SessionFlowScreen(
                        SessionFlowState(steps, 1, recap = recap),
                        SessionFlowActions(),
                        reduceMotion = true,
                    )
                }
            }

            onNodeWithText("Ear training · 2 skills").assertIsDisplayed()
            onNodeWithText("Played along: Ode").assertIsDisplayed()
        }

    @Test
    fun theDoneCardNamesTheSongsReason() =
        runComposeUiTest {
            val song = SessionStep.Practise(Card.Song(passage, TempoRung.P70, 6, reason = Skills.MELODY_AND_CHORDS), 6)
            val state = SessionFlowState(listOf(steps[0], song), 0, Between(song, 7, false), pedalHint = true)
            setContent { PianoAnchorTheme { SessionFlowScreen(state, SessionFlowActions(), reduceMotion = true) } }

            onNodeWithText("Puts your lesson into music: Melody plus chords.").assertIsDisplayed()
        }

    @Test
    fun theAlternativeButtonShowsItsTitleAndPlaysIt() =
        runComposeUiTest {
            val mary = checkNotNull(Curriculum.passage("builtin:mary-had-a-little-lamb"))
            val card = Card.Song(passage, TempoRung.P70, 6, alternative = Card.Song(mary, TempoRung.P70, 6))
            val song = SessionStep.Practise(card, 6)
            val state = SessionFlowState(listOf(steps[0], song), 0, Between(song, 7, false), pedalHint = true)
            var played = 0
            setContent {
                PianoAnchorTheme {
                    SessionFlowScreen(state, SessionFlowActions(onPlayAlternative = { played++ }), reduceMotion = true)
                }
            }

            onNodeWithText("Or play: ${mary.title}").performClick()

            assertEquals(1, played)
        }

    @Test
    fun openingSongStepShowsStepOneWithAlternativeButton() =
        runComposeUiTest {
            val mary = checkNotNull(Curriculum.passage("builtin:mary-had-a-little-lamb"))
            val card = Card.Song(passage, TempoRung.P70, 6, alternative = Card.Song(mary, TempoRung.P70, 6))
            val song = SessionStep.Practise(card, 3)
            val along = SessionStep.PlayAlong(card, 3)
            val state = SessionFlowState(listOf(song, along), -1, Between(song, 7, false), pedalHint = true)
            var played = 0
            setContent {
                PianoAnchorTheme {
                    SessionFlowScreen(state, SessionFlowActions(onPlayAlternative = { played++ }), reduceMotion = true)
                }
            }

            onNodeWithText("Next: Practise: ${passage.title}").assertIsDisplayed()
            onNodeWithText("Or play: ${mary.title}").performClick()

            assertEquals(1, played)
        }

    @Test
    fun noAlternativeButtonBeforeThePlayAlong() =
        runComposeUiTest {
            val mary = checkNotNull(Curriculum.passage("builtin:mary-had-a-little-lamb"))
            val card = Card.Song(passage, TempoRung.P70, 6, alternative = Card.Song(mary, TempoRung.P70, 6))
            val along = SessionStep.PlayAlong(card, 3)
            val state = SessionFlowState(listOf(steps[0], along), 0, Between(along, 7, false), pedalHint = true)
            setContent { PianoAnchorTheme { SessionFlowScreen(state, SessionFlowActions(), reduceMotion = true) } }

            onNodeWithText("Or play", substring = true).assertDoesNotExist()
        }

    @Test
    fun noAlternativeNoButton() =
        runComposeUiTest {
            setContent { PianoAnchorTheme { SessionFlowScreen(between(), SessionFlowActions(), reduceMotion = true) } }

            onNodeWithText("Or play", substring = true).assertDoesNotExist()
        }

    @Test
    fun noReasonNoLine() =
        runComposeUiTest {
            setContent { PianoAnchorTheme { SessionFlowScreen(between(), SessionFlowActions(), reduceMotion = true) } }

            onNodeWithText("Puts your lesson into music", substring = true).assertDoesNotExist()
        }

    @Test
    fun theStripNamesTheNextStepAndPausesAndResumes() =
        runComposeUiTest {
            var state by mutableStateOf(between())
            val log = mutableListOf<String>()
            setContent {
                PianoAnchorTheme {
                    SessionFlowScreen(
                        state,
                        SessionFlowActions(
                            onPause = {
                                log += "pause"
                                state = between(paused = true)
                            },
                            onResume = {
                                log += "resume"
                                state = between()
                            },
                            onSkip = { log += "skip" },
                        ),
                        reduceMotion = true,
                    )
                }
            }

            onNodeWithText("Next: Practise: ${passage.title}").assertIsDisplayed()
            onNodeWithText("in 7").assertIsDisplayed()
            onNodeWithContentDescription("7 seconds until the next step").assertExists()
            onNodeWithText("Skip step").assertIsDisplayed()
            onNodeWithText("Continue now").assertIsDisplayed()
            onNodeWithText("Pause").performClick()
            onNodeWithText("Resume").assertIsDisplayed()
            onNodeWithText("Resume").performClick()
            onNodeWithText("Skip step").performClick()

            assertEquals(listOf("pause", "resume", "skip"), log)
        }

    @Test
    fun continueNowGoesNow() =
        runComposeUiTest {
            var goes = 0
            setContent {
                PianoAnchorTheme {
                    SessionFlowScreen(between(), SessionFlowActions(onGoNow = { goes++ }), reduceMotion = false)
                }
            }

            onNodeWithText("Continue now").performClick()

            assertEquals(1, goes)
        }

    @Test
    fun theDoneCardNamesTheFinishedStepAndTheChipsMarkProgress() =
        runComposeUiTest {
            setContent { PianoAnchorTheme { SessionFlowScreen(between(), SessionFlowActions(), reduceMotion = true) } }

            onNodeWithText("✓ Learn done").assertIsDisplayed()
            onNode(hasContentDescription("Learn") and hasStateDescription("done")).assertExists()
            onNode(hasContentDescription("Practise") and hasStateDescription("next")).assertExists()
        }

    @Test
    fun continueNowCarriesThePedalHintForTalkBack() =
        runComposeUiTest {
            setContent { PianoAnchorTheme { SessionFlowScreen(between(), SessionFlowActions(), reduceMotion = true) } }

            onNodeWithContentDescription("Continue now. Tap the pedal to continue").assertExists()
        }

    @Test
    fun beforeTheFirstStepThereIsNoDoneCard() =
        runComposeUiTest {
            val state = SessionFlowState(steps, -1, Between(steps[0], 7, false))
            setContent { PianoAnchorTheme { SessionFlowScreen(state, SessionFlowActions(), reduceMotion = true) } }

            onNodeWithText("done", substring = true).assertDoesNotExist()
            onNode(hasContentDescription("Learn") and hasStateDescription("next")).assertExists()
            onNode(hasContentDescription("Practise") and hasStateDescription("ahead")).assertExists()
        }

    @Test
    fun theRecapShowsTimeStepsLearnedAndATip() =
        runComposeUiTest {
            var done = 0
            val recap = SessionRecap(14, 3, listOf(Skills.HAND_SHAPE), RecapTip("Hot Cross Buns", BarRange(2, 3)))
            setContent {
                PianoAnchorTheme {
                    SessionFlowScreen(
                        SessionFlowState(steps, 1, recap = recap),
                        SessionFlowActions(onDone = { done++ }),
                    )
                }
            }

            onNodeWithText("14 min").assertIsDisplayed()
            onNodeWithText("3").assertIsDisplayed()
            onNodeWithText(Skills.HAND_SHAPE.title).assertIsDisplayed()
            onNodeWithText("Work on bars 2 to 3 of Hot Cross Buns.").assertIsDisplayed()
            onNodeWithText("Done").performClick()

            assertEquals(1, done)
        }

    @Test
    fun theRecapWithNothingLearnedAndNoTipSaysSo() =
        runComposeUiTest {
            setContent {
                PianoAnchorTheme {
                    SessionFlowScreen(
                        SessionFlowState(steps, 1, recap = SessionRecap(1, 0, emptyList(), null)),
                        SessionFlowActions(),
                    )
                }
            }

            onNodeWithText("Nothing new today. Reviews are how it sticks.").assertIsDisplayed()
            onNodeWithText("No weak spot stood out. Nicely played.").assertIsDisplayed()
        }

    @Test
    fun aTipOnOneBarNamesTheBar() =
        runComposeUiTest {
            val recap = SessionRecap(1, 1, emptyList(), RecapTip("Hot Cross Buns", BarRange(2, 2)))
            setContent {
                PianoAnchorTheme { SessionFlowScreen(SessionFlowState(steps, 1, recap = recap), SessionFlowActions()) }
            }

            onNodeWithText("Work on bar 2 of Hot Cross Buns.").assertIsDisplayed()
        }

    @Test
    fun theLeaveDialogOffersKeepGoingAndLeave() =
        runComposeUiTest {
            val log = mutableListOf<String>()
            setContent {
                PianoAnchorTheme {
                    LeaveSessionDialog(onKeepGoing = { log += "keep" }, onLeave = { log += "leave" })
                }
            }

            onNodeWithText("Leave today's session?").assertIsDisplayed()
            onNodeWithText("Keep going").performClick()
            onNodeWithText("Leave").performClick()

            assertEquals(listOf("keep", "leave"), log)
        }
}
