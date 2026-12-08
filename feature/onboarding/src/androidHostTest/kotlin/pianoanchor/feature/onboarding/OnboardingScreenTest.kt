package pianoanchor.feature.onboarding

import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.Density
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import pianoanchor.core.model.MidiDevice
import pianoanchor.core.model.MidiNote
import pianoanchor.ui.shell.PianoAnchorTheme
import kotlin.test.assertEquals

/** The onboarding screen's texts and buttons, on Robolectric. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SDK], qualifiers = "w915dp-h412dp-land-xxhdpi")
class OnboardingScreenTest {
    private val piano = MidiDevice("usb:Roland/FP-30X", "FP-30X")
    private val calls = mutableListOf<String>()
    private val actions =
        OnboardingActions(
            onOpenPianoList = { calls += "list" },
            onReplay = { calls += "replay" },
            onContinue = { calls += "continue" },
            onTestMe = { calls += "test" },
            onStartAtBeginning = { calls += "beginning" },
            onStopHere = { calls += "stop" },
            onNextPiece = { calls += "next" },
            onNameChange = { calls += "name $it" },
            onNameNext = { calls += "name next" },
        )

    private fun androidx.compose.ui.test.ComposeUiTest.show(state: OnboardingState) =
        setContent {
            PianoAnchorTheme {
                OnboardingScreen(state, actions) { Text("run of ${it.passageId}") }
            }
        }

    private val piece = PlacementPiece(3, 6, "builtin:held-bass", "Hold and play")

    @Test
    fun theNameStepDisablesNextWhileBlankAndReportsTyping() =
        runComposeUiTest {
            // The focused field's blinking cursor never goes idle, so the clock is stepped by hand.
            mainClock.autoAdvance = false
            show(OnboardingState())
            onNodeWithText("What's your name?").assertExists()
            onNodeWithText("Step 1 of 4").assertExists()
            onNodeWithText("Next").assertIsNotEnabled()
            onNodeWithText("Name").performTextInput("Maya")
            mainClock.advanceTimeBy(500)
            assertEquals(listOf("name Maya"), calls)
        }

    @Test
    fun theNameStepOffersNextOnceNamed() =
        runComposeUiTest {
            show(OnboardingState(name = "Maya", storageFailed = true))
            onNodeWithText("Next").assertIsEnabled().performClick()
            onNodeWithText("Couldn't save your name. Try again.").assertExists()
            assertEquals(listOf("name next"), calls)
        }

    @Test
    fun connectShowsTheSearchThenThePianoListAfterTheHint() =
        runComposeUiTest {
            show(OnboardingState(OnboardingStep.CONNECT, pianoListHint = true))

            onNodeWithText("Press any key on your piano").assertExists()
            onNodeWithText("Searching for your piano…").assertExists()
            onNodeWithText("Step 2 of 4").assertExists()
            onNodeWithText("Press any key to continue.").assertDoesNotExist()
            onNodeWithText(SLEEP_LINE).assertExists()
            onNodeWithText("Not found? Open the piano list").performClick()

            assertEquals(listOf("list"), calls)
        }

    @Test
    fun aListedPianoIsNamedWhileWaitingForAKey() =
        runComposeUiTest {
            show(OnboardingState(OnboardingStep.CONNECT, listed = piano))

            onNodeWithText("Press any key on your piano").assertExists()
            onNodeWithText("Connected · FP-30X").assertExists()
            onNodeWithText("Searching for your piano…").assertDoesNotExist()
            onNodeWithText("Press any key to continue.").assertExists()
            onNodeWithText(SLEEP_LINE).assertDoesNotExist()
        }

    @Test
    fun aPickedPianoSaysAKeyPressContinues() =
        runComposeUiTest {
            show(OnboardingState(OnboardingStep.CONNECT, device = piano))

            onNodeWithText("Press any key to continue.").assertExists()
        }

    @Test
    fun searchingDoesNotSayToPressAKeyToContinue() =
        runComposeUiTest {
            show(OnboardingState(OnboardingStep.CONNECT))

            onNodeWithText("Press any key to continue.").assertDoesNotExist()
        }

    @Test
    fun theConnectedPianoIsNamed() =
        runComposeUiTest {
            show(OnboardingState(OnboardingStep.ECHO, piano, echo = EchoPhase.LISTENING, keysHighlighted = true))

            onNodeWithText("Connected · FP-30X").assertExists()
            onNodeWithText("Play C, E, G — one at a time").assertExists()
            onNodeWithContentDescription(
                "Piano keys from C3 to C6; play C, E and G, the highlighted keys",
            ).assertExists()
        }

    @Test
    fun aMissOffersReplayAndSkipOnlyAfterThreeMisses() =
        runComposeUiTest {
            show(OnboardingState(OnboardingStep.ECHO, piano, echo = EchoPhase.MISSED, misses = 1))
            onNodeWithText("Close! Start again from C.").assertExists()
            onNodeWithText("Skip").assertDoesNotExist()
            onNodeWithText("Replay").performClick()

            assertEquals(listOf("replay"), calls)
        }

    @Test
    fun skipAppearsAfterThreeMisses() =
        runComposeUiTest {
            show(OnboardingState(OnboardingStep.ECHO, piano, echo = EchoPhase.MISSED, misses = 3))

            onNodeWithText("Skip").performClick()

            assertEquals(listOf("continue"), calls)
        }

    @Test
    fun successContinuesToTheStartPoint() =
        runComposeUiTest {
            show(OnboardingState(OnboardingStep.ECHO, piano, echo = EchoPhase.PASSED))

            onNodeWithText("You played C, E and G by ear!").assertExists()
            onNodeWithText("or tap the pedal").assertDoesNotExist()
            onNodeWithText("Choose where to start").performClick()

            assertEquals(listOf("continue"), calls)
        }

    @Test
    fun successMentionsThePedalOnlyWhileItListens() =
        runComposeUiTest {
            show(OnboardingState(OnboardingStep.ECHO, piano, echo = EchoPhase.PASSED, pedalListening = true))

            onNodeWithText("or tap the pedal").assertExists()
        }

    @Test
    fun acceptedNotesAreTickedAndTheirNamesAnnounced() =
        runComposeUiTest {
            show(OnboardingState(OnboardingStep.ECHO, piano, echo = EchoPhase.LISTENING, echoAccepted = 2))

            onNodeWithContentDescription("C").assertExists()
            onNodeWithContentDescription("E").assertExists()
            onNodeWithContentDescription("G").assertDoesNotExist()
        }

    @Test
    fun aWrongNoteIsNamedWithTheOneExpected() =
        runComposeUiTest {
            show(
                OnboardingState(
                    OnboardingStep.ECHO,
                    piano,
                    echo = EchoPhase.MISSED,
                    misses = 1,
                    echoWrong = MidiNote(69) to 7,
                ),
            )

            onNodeWithText("A instead of G — try that note again.").assertExists()
        }

    @Test
    fun aWrongFirstNoteKeepsTheStartAgainLine() =
        runComposeUiTest {
            show(
                OnboardingState(
                    OnboardingStep.ECHO,
                    piano,
                    echo = EchoPhase.MISSED,
                    misses = 1,
                    echoWrong = MidiNote(62) to 0,
                ),
            )

            onNodeWithText("Close! Start again from C.").assertExists()
        }

    @Test
    fun theKeysShowTheFlashes() =
        runComposeUiTest {
            show(
                OnboardingState(
                    OnboardingStep.ECHO,
                    piano,
                    echo = EchoPhase.LISTENING,
                    flashing =
                        mapOf(
                            MidiNote(60) to KeyFlash.ACCEPTED,
                            MidiNote(61) to KeyFlash.WRONG,
                            MidiNote(62) to KeyFlash.OTHER,
                        ),
                ),
            )

            onNodeWithContentDescription("Piano keys from C3 to C6; the keys you press light up").assertExists()
        }

    @Test
    fun theStartPointIsStepFourOfFour() =
        runComposeUiTest {
            show(OnboardingState(OnboardingStep.START_POINT, piano))

            onNodeWithText("Step 4 of 4").assertExists()
        }

    @Test
    fun theStartPointOffersTheTestAndTheBeginning() =
        runComposeUiTest {
            show(OnboardingState(OnboardingStep.START_POINT, piano))

            onNodeWithText("Play short pieces — we stop as soon as one is tricky.").assertExists()
            onNodeWithText("New to piano? Start here.").performScrollTo().assertExists()
            onNodeWithText("Test me").performScrollTo().performClick()
            onNodeWithText("Start from the beginning").performScrollTo().performClick()
            onNodeWithText("Unit 1 · Five-finger tunes").assertDoesNotExist()

            assertEquals(listOf("test", "beginning"), calls)
        }

    @Test
    fun aTestPieceShowsItsHeaderAndHostsTheRun() =
        runComposeUiTest {
            show(OnboardingState(OnboardingStep.START_POINT, piano, piece = piece))

            onNodeWithText("Piece 3 of 6 · Hold and play").assertExists()
            onNodeWithText("run of builtin:held-bass").assertExists()
            onNodeWithText("Stop here").performClick()

            assertEquals(listOf("stop"), calls)
        }

    @Test
    fun aPassedPieceSaysSoAndOffersTheNext() =
        runComposeUiTest {
            show(OnboardingState(OnboardingStep.START_POINT, piano, piece = piece, verdict = PlacementVerdict.PASSED))

            onNodeWithText("Passed, next piece").assertExists()
            onNodeWithText("run of builtin:held-bass").assertDoesNotExist()
            onNodeWithText("Next piece").performClick()

            assertEquals(listOf("next"), calls)
        }

    @Test
    fun theLastVerdictSaysWhereWeStart() =
        runComposeUiTest {
            show(
                OnboardingState(
                    OnboardingStep.START_POINT,
                    piano,
                    piece = piece,
                    verdict = PlacementVerdict.START_HERE,
                ),
            )

            onNodeWithText("That's where we'll start").assertExists()
            onNodeWithText("Continue").performClick()

            assertEquals(listOf("next"), calls)
        }

    @Test
    fun aFailedSaveIsSaid() =
        runComposeUiTest {
            show(OnboardingState(OnboardingStep.START_POINT, piano, storageFailed = true))

            onNodeWithText("Couldn't save your start point. Tap again to retry.").assertExists()
        }

    @Test
    fun atDoubleFontScaleTheLastStartPointScrollsIntoView() =
        runComposeUiTest {
            setContent {
                val density = LocalDensity.current
                CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = LARGE_FONT_SCALE)) {
                    PianoAnchorTheme {
                        OnboardingScreen(
                            OnboardingState(OnboardingStep.START_POINT, piano, storageFailed = true),
                            actions,
                        )
                    }
                }
            }

            onNodeWithText("Start from the beginning").performScrollTo().assertIsDisplayed()
        }
}

private const val LARGE_FONT_SCALE = 2f

private const val SDK = 36

private const val SLEEP_LINE =
    "Pianos turn Bluetooth off when they sit idle. Turn yours off and on again, then wait a few seconds."
