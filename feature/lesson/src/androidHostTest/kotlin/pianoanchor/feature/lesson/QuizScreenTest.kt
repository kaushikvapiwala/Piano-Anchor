package pianoanchor.feature.lesson

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.test.espresso.Espresso
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import pianoanchor.core.model.MidiDevice
import pianoanchor.core.model.MidiTransport
import pianoanchor.core.model.TimeSignature
import pianoanchor.core.model.TryCheck
import pianoanchor.engine.lesson.ChordName
import pianoanchor.engine.lesson.Quiz
import pianoanchor.engine.lesson.QuizPrompt
import pianoanchor.engine.lesson.TryRun
import pianoanchor.engine.midi.RecoveryView
import pianoanchor.ui.shell.PianoAnchorTheme
import kotlin.test.assertEquals

/** The quiz screen's content and actions, on Robolectric in landscape. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SDK], qualifiers = "w915dp-h412dp-land")
class QuizScreenTest {
    @Test
    fun theHeaderPromptAndProgressShow() =
        runComposeUiTest {
            setContent { PianoAnchorTheme { QuizScreen(quizState(everyFQuiz), QuizActions()) } }

            onNodeWithText("Quiz 2 of 3").assertIsDisplayed()
            onNodeWithText("Play every F").assertIsDisplayed()
            onNodeWithText("0 of 3").assertIsDisplayed()
            onNodeWithText("Skip").assertIsDisplayed()
        }

    @Test
    fun theOtherPromptsAreWorded() =
        runComposeUiTest {
            setContent { PianoAnchorTheme { QuizScreen(quizState(skipQuiz), QuizActions()) } }
            onNodeWithText("A skip up from E4").assertIsDisplayed()
        }

    @Test
    fun aStaffQuizShowsTheNoteOnAMiniStaff() =
        runComposeUiTest {
            setContent { PianoAnchorTheme { QuizScreen(quizState(staffQuiz), QuizActions()) } }
            onNodeWithText("Play the note on the staff: second line").assertIsDisplayed()
            onNodeWithContentDescription("A note on the staff: G4").assertIsDisplayed()
        }

    @Test
    fun aWrongKeyGivesTheLandmarkHint() =
        runComposeUiTest {
            val wrong = TryRun(skipQuiz.check).onNoteOn(63, 64, 0).progress
            setContent { PianoAnchorTheme { QuizScreen(quizState(skipQuiz, progress = wrong), QuizActions()) } }
            onNodeWithText("That was D♯4. E is just right of the two black keys.").assertIsDisplayed()
        }

    @Test
    fun aRhythmQuizNamesTheCountAndHintsAtEarlyTaps() =
        runComposeUiTest {
            val rhythm =
                Quiz(
                    "eighth-pairs",
                    TryCheck.Rhythm(60, listOf(960, 960, 480, 480, 960), 60),
                    QuizPrompt.TapRhythm(60, listOf(960, 960, 480, 480, 960)),
                )
            val early = TryRun(rhythm.check).onNoteOn(60, 64, 0).onNoteOn(60, 64, 300).progress
            setContent { PianoAnchorTheme { QuizScreen(quizState(rhythm, progress = early), QuizActions()) } }
            onNodeWithText("Tap C4 in this rhythm: 1 2 3 & 4").assertIsDisplayed()
            onNodeWithText("That one came early. Keep the taps even with the click.").assertIsDisplayed()
        }

    @Test
    fun aSixEightRhythmQuizCountsAllSixEighths() =
        runComposeUiTest {
            val sixEight = TimeSignature(6, 8)
            val lengths = listOf(960, 480, 960, 480, 1440)
            val rhythm =
                Quiz(
                    "six-eight-swing",
                    TryCheck.Rhythm(60, lengths, 90, timeSignature = sixEight),
                    QuizPrompt.TapRhythm(60, lengths, sixEight),
                )
            setContent { PianoAnchorTheme { QuizScreen(quizState(rhythm), QuizActions()) } }
            onNodeWithText("Tap C4 in this rhythm: 1 (2) 3 4 (5) 6 1").assertIsDisplayed()
        }

    @Test
    fun aChordGivesAPlainTryAgain() =
        runComposeUiTest {
            val chord =
                Quiz(
                    "c-chord",
                    TryCheck.Chord(setOf(60, 64, 67)),
                    QuizPrompt.ChordOf(ChordName.C),
                )
            val wrong = TryRun(chord.check).onNoteOn(61, 64, 0).progress
            setContent { PianoAnchorTheme { QuizScreen(quizState(chord, progress = wrong), QuizActions()) } }
            onNodeWithText("Play the C chord").assertIsDisplayed()
            onNodeWithText("That was C#4. Try again.").assertIsDisplayed()
        }

    @Test
    fun skipAndBackAreActions() =
        runComposeUiTest {
            var skips = 0
            var backs = 0
            setContent {
                PianoAnchorTheme {
                    QuizScreen(quizState(everyFQuiz), QuizActions(onBack = { backs++ }, onSkip = { skips++ }))
                }
            }
            onNodeWithText("Skip").performClick()
            onNodeWithContentDescription("Back").performClick()
            assertEquals(1, skips)
            assertEquals(1, backs)
        }

    @Test
    fun theSummaryHasADoneButton() =
        runComposeUiTest {
            var done = 0
            val summary = quizState(everyFQuiz).copy(quiz = null, progress = null, summary = QuizSummary(3, 2))
            setContent { PianoAnchorTheme { QuizScreen(summary, QuizActions(onDone = { done++ })) } }
            onNodeWithText("3 quizzes: 2 clean").assertIsDisplayed()
            onNodeWithText("Done").performClick()
            assertEquals(1, done)
        }

    @Test
    fun aSingleQuizSummaryAndAFailedSave() =
        runComposeUiTest {
            val summary =
                quizState(everyFQuiz).copy(
                    quiz = null,
                    progress = null,
                    summary = QuizSummary(1, 1),
                    storageFailed = true,
                )
            setContent { PianoAnchorTheme { QuizScreen(summary, QuizActions()) } }
            onNodeWithText("1 quiz: 1 clean").assertIsDisplayed()
            onNodeWithText("Your results couldn't be saved.").assertIsDisplayed()
        }

    @Test
    fun aDroppedPianoShowsTheReconnectingLineThenTheDialog() =
        runComposeUiTest {
            val piano = MidiDevice("ble:AA", "FP-30X", MidiTransport.BLUETOOTH)
            var back = 0
            var state by mutableStateOf(
                quizState(everyFQuiz).copy(
                    connection = LessonConnection.RECOVERING,
                    countIn = 3,
                    storageFailed = true,
                    recovery = RecoveryView(piano, dialog = false, offerPianos = false),
                ),
            )
            setContent {
                PianoAnchorTheme { QuizScreen(state, QuizActions(onRecoveryBack = { back++ })) }
            }

            onNodeWithText("Reconnecting…").assertIsDisplayed()
            onNodeWithText("Your results couldn't be saved.").assertIsDisplayed()
            onNodeWithText("The piano isn't connected", substring = true).assertDoesNotExist()

            state = state.copy(recovery = RecoveryView(piano, dialog = true, offerPianos = true))
            waitForIdle()
            onNodeWithText("Piano disconnected").assertIsDisplayed()
            onNodeWithText("Reconnect now").assertIsDisplayed()
            Espresso.pressBack()
            assertEquals(1, back)
        }

    @Test
    fun sharpsAndFlatsAreNamedWithTheirSign() =
        runComposeUiTest {
            val flat =
                QuizPrompt
                    .PlayKey(63, flat = true)
            val quiz =
                Quiz(
                    "sharps-and-flats",
                    TryCheck.PlayKey(63, lit = false),
                    flat,
                )
            setContent { PianoAnchorTheme { QuizScreen(quizState(quiz), QuizActions()) } }
            onNodeWithText("Play E♭4").assertIsDisplayed()
        }

    @Test
    fun aNoteRoundNamesBothNotesAfterAWrongKey() =
        runComposeUiTest {
            val card = staffQuiz.copy(round = true, landmarks = true)
            val wrong = TryRun(card.check).onNoteOn(65, 64, 0).progress
            setContent { PianoAnchorTheme { QuizScreen(quizState(card, progress = wrong), QuizActions()) } }
            onNodeWithText("That's F4. This one is G4.").assertIsDisplayed()
        }
}
