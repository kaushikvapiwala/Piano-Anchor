package pianoanchor.feature.today

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.Density
import kotlinx.datetime.LocalDate
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import pianoanchor.core.model.MidiDevice
import pianoanchor.core.model.Release
import pianoanchor.engine.content.Curriculum
import pianoanchor.engine.content.Skills
import pianoanchor.engine.matcher.TempoRung
import pianoanchor.engine.midi.AutoConnectState
import pianoanchor.engine.session.Card
import pianoanchor.engine.session.Session
import pianoanchor.engine.session.SessionRunner
import pianoanchor.engine.session.WeekStatus
import pianoanchor.ui.shell.PianoAnchorTheme
import kotlin.test.assertEquals

/** The piano chip's text and TalkBack description in the states with no connected piano. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [CHIP_TEST_SDK], qualifiers = "w915dp-h412dp-land-xxhdpi")
class TodayScreenTest {
    private val casio = MidiDevice("ble:AA:BB", "Casio")

    @Test
    fun theConnectingChipSaysConnectingAndOffersPianos() =
        runComposeUiTest {
            setContent {
                PianoAnchorTheme {
                    TodayScreen(
                        TodayState(autoConnect = AutoConnectState.Connecting(casio)),
                        TodayActions(),
                    )
                }
            }

            onNodeWithText("Connecting…").assertExists()
            onNodeWithContentDescription("Connecting to your piano. Opens Pianos.").assertExists()
        }

    @Test
    fun theFailingChipNamesThePianoAndOffersPianos() =
        runComposeUiTest {
            setContent {
                PianoAnchorTheme {
                    TodayScreen(TodayState(autoConnect = AutoConnectState.Failing(casio, 3)), TodayActions())
                }
            }

            onNodeWithText("Can't reach Casio").assertExists()
            onNodeWithContentDescription("Can't reach Casio. Opens Pianos.").assertExists()
        }

    @Test
    fun theAllowBluetoothChipAsksForThePermissionInsteadOfOpeningPianos() =
        runComposeUiTest {
            var asked = 0
            var opened = 0
            setContent {
                PianoAnchorTheme {
                    TodayScreen(
                        TodayState(autoConnect = AutoConnectState.NeedsPermission),
                        TodayActions(onAllowBluetooth = { asked++ }, onPianos = { opened++ }),
                    )
                }
            }

            onNodeWithText("Allow Bluetooth").performClick()
            assertEquals(1, asked)
            assertEquals(0, opened)
            onNodeWithContentDescription("Allow Bluetooth to find your piano.").assertExists()
        }

    @Test
    fun theChipWithNoPianoOffersPianos() =
        runComposeUiTest {
            setContent { PianoAnchorTheme { TodayScreen(TodayState(), TodayActions()) } }

            onNodeWithText("No piano").assertExists()
            onNodeWithContentDescription("No piano. Opens Pianos.").assertExists()
        }

    @Test
    fun ambiguousShowsChooseAPianoAndOpensPianos() =
        runComposeUiTest {
            val usb = MidiDevice("usb:Roland/FP-30X", "FP-30X")
            var opened = 0
            setContent {
                PianoAnchorTheme {
                    TodayScreen(
                        TodayState(autoConnect = AutoConnectState.Ambiguous(listOf(usb, casio))),
                        TodayActions(onPianos = { opened++ }),
                    )
                }
            }

            onNodeWithText("Choose a piano").performClick()
            assertEquals(1, opened)
            onNodeWithContentDescription("Choose a piano. Opens Pianos.").assertExists()
        }

    @Test
    fun unavailableWithAnAlternativeUsesItOnTap() =
        runComposeUiTest {
            val usb = MidiDevice("usb:Roland/FP-30X", "FP-30X")
            val used = mutableListOf<MidiDevice>()
            var opened = 0
            setContent {
                PianoAnchorTheme {
                    TodayScreen(
                        TodayState(autoConnect = AutoConnectState.Unavailable(casio, usb)),
                        TodayActions(onPianos = { opened++ }, onUsePiano = { used += it }),
                    )
                }
            }

            onNodeWithText("Casio not found · Use FP-30X").performClick()
            assertEquals(listOf(usb), used)
            assertEquals(0, opened)
            onNodeWithContentDescription("Casio not found. Double tap to use FP-30X.").assertExists()
        }

    @Test
    fun unavailableWithoutAnAlternativeOpensPianos() =
        runComposeUiTest {
            var opened = 0
            setContent {
                PianoAnchorTheme {
                    TodayScreen(
                        TodayState(autoConnect = AutoConnectState.Unavailable(casio, null)),
                        TodayActions(onPianos = { opened++ }),
                    )
                }
            }

            onNodeWithText("Casio not found").performClick()
            assertEquals(1, opened)
            onNodeWithContentDescription("Casio not found. Opens Pianos.").assertExists()
        }

    @Test
    fun bluetoothOffShowsBluetoothOff() =
        runComposeUiTest {
            var opened = 0
            setContent {
                PianoAnchorTheme {
                    TodayScreen(
                        TodayState(autoConnect = AutoConnectState.BluetoothOff),
                        TodayActions(onPianos = { opened++ }),
                    )
                }
            }

            onNodeWithText("Bluetooth off").performClick()
            assertEquals(1, opened)
            onNodeWithContentDescription("Bluetooth off. Opens Pianos.").assertExists()
        }

    @Test
    fun zeroPracticeShows0OfNMin() =
        runComposeUiTest {
            setContent { PianoAnchorTheme { TodayScreen(state(), TodayActions()) } }

            onNodeWithContentDescription("0 of 14 minutes done, 4 steps").assertExists()
            onNodeWithText("0 of 14 min", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
        }

    @Test
    fun pedalLineSaysStartBeforeAnyStepAndContinueAfterOne() =
        runComposeUiTest {
            val piano = PianoChip(MidiDevice("usb:x", "FP-30X"), Transport.USB, null)
            val steps = SessionRunner.steps(session)
            var shown by mutableStateOf(state().copy(pedalControl = true, listening = true, piano = piano))
            setContent { PianoAnchorTheme { TodayScreen(shown, TodayActions()) } }

            onNodeWithContentDescription("Start session. Tap the pedal to start").assertExists()
            shown = shown.copy(steps = steps.drop(1), finishedMinutes = steps.first().minutes)
            waitForIdle()

            onNodeWithContentDescription("Start session. Tap the pedal to continue").assertExists()
            onNodeWithContentDescription("Start session. Tap the pedal to start").assertDoesNotExist()
            // The title keeps today's whole session, matching the caption's total.
            onNodeWithText("Today · about 14 minutes").assertExists()
        }

    @Test
    fun pausesLeftTextIsVisible() =
        runComposeUiTest {
            setContent { PianoAnchorTheme { TodayScreen(state(week()), TodayActions()) } }

            onNodeWithText("2 of 2 pauses left").assertIsDisplayed()
        }

    @Test
    fun noGreetingTextBeforeLoad() =
        runComposeUiTest {
            setContent { PianoAnchorTheme { TodayScreen(TodayState(), TodayActions()) } }

            onNodeWithText("Good morning").assertDoesNotExist()
            onNodeWithText("Good afternoon").assertDoesNotExist()
            onNodeWithText("Good evening").assertDoesNotExist()
        }

    private val passage = checkNotNull(Curriculum.passage("builtin:hot-cross-buns"))

    private val lesson = Card.Lesson(passage, TempoRung.WAIT, 5, Skills.HAND_SHAPE, emptyList())
    private val song = Card.Song(passage, TempoRung.P70, 6)
    private val ear = Card.Ear(listOf(Skills.MIDDLE_C), 3)
    private val session = Session(listOf(lesson, song, ear), 0, 5, 6, 3, emptyList())

    private fun state(
        week: WeekStatus? = null,
        doneToday: Boolean = false,
    ) = TodayState(
        session = session,
        steps = SessionRunner.steps(session),
        doneToday = doneToday,
        week = week,
        update = Release("0.2.0", "https://example.org/release"),
    )

    private fun week(
        paused: Boolean = false,
        pausesLeft: Int = 2,
    ) = WeekStatus(LocalDate(2026, 11, 16), 2, 4, paused, pausesLeft, !paused && pausesLeft > 0, 3)

    @Test
    fun atDoubleFontScaleBothPanesScrollTheirLastElementIntoView() =
        runComposeUiTest {
            setContent {
                val density = LocalDensity.current
                CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = LARGE_FONT_SCALE)) {
                    PianoAnchorTheme { TodayScreen(state(week()), TodayActions()) }
                }
            }

            onNodeWithText("Not now").performScrollTo().assertIsDisplayed()
            onNodeWithText("Choose steps").performScrollTo().assertIsDisplayed()
        }

    @Test
    fun theHeroShowsTheMinutesAndStartOpensTheSession() =
        runComposeUiTest {
            val starts = mutableListOf<Set<Int>>()
            setContent {
                PianoAnchorTheme { TodayScreen(state(), TodayActions(onStartSession = { starts += it })) }
            }

            onNodeWithText("Today · about 14 minutes").assertIsDisplayed()
            onNodeWithText("Start session").performClick()

            assertEquals(listOf<Set<Int>>(emptySet()), starts)
        }

    @Test
    fun theTrimViewUpdatesTheStartButtonAndSkipsTheSwitchedOffStep() =
        runComposeUiTest {
            val starts = mutableListOf<Set<Int>>()
            setContent {
                PianoAnchorTheme { TodayScreen(state(), TodayActions(onStartSession = { starts += it })) }
            }

            onNodeWithText("Choose steps").performClick()
            onNodeWithText("Start 4 steps · 14 min").assertIsDisplayed()
            onNodeWithContentDescription("Learn: ${Skills.HAND_SHAPE.title}, 5 minutes").performClick()
            onNodeWithText("Start 3 steps · 9 min").assertIsDisplayed()
            onNodeWithText("Start 3 steps · 9 min").performClick()

            assertEquals(listOf(setOf(0)), starts)
        }

    @Test
    fun aSongsPractiseAndPlayAlongStepsSwitchTogether() =
        runComposeUiTest {
            val starts = mutableListOf<Set<Int>>()
            setContent {
                PianoAnchorTheme { TodayScreen(state(), TodayActions(onStartSession = { starts += it })) }
            }

            onNodeWithText("Choose steps").performClick()
            onNodeWithContentDescription("Play along: ${passage.title}, 3 minutes").performClick()
            onNodeWithText("Start 2 steps · 8 min").assertIsDisplayed()
            onNodeWithText("Start 2 steps · 8 min").performClick()

            assertEquals(listOf(setOf(1)), starts)
        }

    @Test
    fun withEveryStepSwitchedOffStartIsDisabled() =
        runComposeUiTest {
            setContent { PianoAnchorTheme { TodayScreen(state(), TodayActions()) } }

            onNodeWithText("Choose steps").performClick()
            onNodeWithContentDescription("Learn: ${Skills.HAND_SHAPE.title}, 5 minutes").performClick()
            onNodeWithContentDescription("Practise: ${passage.title}, 3 minutes").performClick()
            onNodeWithContentDescription("Ear training, 3 minutes").performClick()

            onNodeWithText("Start 0 steps · 0 min").assertIsNotEnabled()
            onNodeWithText("Back to the whole session").performClick()
            onNodeWithText("Start session").assertIsDisplayed()
        }

    @Test
    fun theWeekCardOffersAPauseThatAsksToConfirm() =
        runComposeUiTest {
            var paused = 0
            setContent {
                PianoAnchorTheme { TodayScreen(state(week()), TodayActions(onPauseWeek = { paused++ })) }
            }

            onNodeWithText("This week · 2 of 4 days").assertIsDisplayed()
            onNodeWithText("3-week streak").assertIsDisplayed()
            onNodeWithText(
                "Pausing a week keeps your streak. One pause comes back 4 weeks after you use it.",
            ).assertIsDisplayed()
            onNodeWithText("Pause this week").performClick()
            onNodeWithText("Cancel").performClick()
            assertEquals(0, paused)
            onNodeWithText("Pause this week").performClick()
            onNodeWithText("Pause", substring = false).performClick()

            assertEquals(1, paused)
        }

    @Test
    fun aPausedWeekHidesThePauseButton() =
        runComposeUiTest {
            setContent { PianoAnchorTheme { TodayScreen(state(week(paused = true, pausesLeft = 1)), TodayActions()) } }

            onNodeWithText("This week is paused").assertIsDisplayed()
            onNodeWithText("Pause this week").assertDoesNotExist()
        }

    @Test
    fun noPauseButtonWhenNoPauseIsLeft() =
        runComposeUiTest {
            setContent { PianoAnchorTheme { TodayScreen(state(week(pausesLeft = 0)), TodayActions()) } }

            onNodeWithText("Pause this week").assertDoesNotExist()
            onNodeWithContentDescription("0 of 2 pauses left").assertExists()
        }

    @Test
    fun afterTheRecapTodayIsDoneForToday() =
        runComposeUiTest {
            val starts = mutableListOf<Set<Int>>()
            setContent {
                PianoAnchorTheme {
                    TodayScreen(state(week(), doneToday = true), TodayActions(onStartSession = { starts += it }))
                }
            }

            onNodeWithText("Done for today").assertIsDisplayed()
            onNodeWithText("Choose steps").assertDoesNotExist()
            onNodeWithText("Practise more").performClick()

            assertEquals(1, starts.size)
        }

    @Test
    fun theErrorCardTopsThePlan() =
        runComposeUiTest {
            setContent { PianoAnchorTheme { TodayScreen(TodayState(storageFailed = true), TodayActions()) } }

            onNodeWithText("Retry").assertIsDisplayed()
        }

    @Test
    fun courseFourSkillChecksShowTheirWarmUpLabels() =
        runComposeUiTest {
            val arpeggioCheck = Card.SkillCheck(Skills.C_ARPEGGIO.id, passage, 1)
            val keyOfDCheck = Card.SkillCheck(Skills.KEY_OF_D.id, passage, 1)
            val checkSession = Session(listOf(arpeggioCheck, keyOfDCheck), 0, 0, 0, 0, emptyList())
            setContent {
                PianoAnchorTheme {
                    TodayScreen(
                        TodayState(session = checkSession, steps = SessionRunner.steps(checkSession)),
                        TodayActions(),
                    )
                }
            }

            onNodeWithText("Choose steps").performClick()
            onNodeWithText("New music: play an arpeggio over two octaves").assertIsDisplayed()
            onNodeWithText("New music: read in the key of D").assertIsDisplayed()
        }
}

private const val LARGE_FONT_SCALE = 2f
private const val CHIP_TEST_SDK = 36
