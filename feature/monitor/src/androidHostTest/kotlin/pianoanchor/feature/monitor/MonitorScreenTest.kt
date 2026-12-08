package pianoanchor.feature.monitor

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.Density
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import pianoanchor.core.model.Instrument
import pianoanchor.core.model.MidiDevice
import pianoanchor.engine.midi.AutoConnectState
import pianoanchor.ui.shell.PianoAnchorTheme
import kotlin.test.assertEquals
import kotlin.time.Instant

/** The monitor's Practice, Calibrate and back buttons: shown unless the composition root passes null. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SDK], qualifiers = "w915dp-h412dp-land-xxhdpi")
class MonitorScreenTest {
    /** The left pane is the first scrollable: a lazy list, so scroll to the item rather than to its node. */
    private fun androidx.compose.ui.test.ComposeUiTest.scrollLeftPaneToTheKitButton() {
        onNodeWithText("Advanced", substring = true).performClick()
        onAllNodes(hasScrollAction())[0].performScrollToNode(hasText("Save contribution kit"))
    }

    @Test
    fun practiceAndCalibrateAreShownByDefault() =
        runComposeUiTest {
            setContent { PianoAnchorTheme { MonitorScreen(MonitorState(), MonitorActions()) } }

            onNodeWithText("Practice").assertExists()
            onNodeWithText("Advanced", substring = true).performClick()
            onNodeWithText("Fine-tune timing").assertExists()
        }

    @Test
    fun theTitleIsPianosAndAdvancedIsCollapsedUntilOpened() =
        runComposeUiTest {
            setContent { PianoAnchorTheme { MonitorScreen(MonitorState(), MonitorActions()) } }

            onNodeWithText("Note monitor").assertDoesNotExist()
            onAllNodesWithText("Pianos").assertCountEquals(2)
            onNodeWithText("Fine-tune timing").assertDoesNotExist()
            onNodeWithText("Start recording").assertDoesNotExist()
            onNodeWithText("Export fixture").assertDoesNotExist()
            onNodeWithText("Practice").assertExists()
            onNodeWithContentDescription("Advanced, collapsed").assertExists()

            onNodeWithText("Advanced", substring = true).performClick()

            onNodeWithContentDescription("Advanced, expanded").assertExists()
            onNodeWithText("Fine-tune timing").assertExists()
            onNodeWithText("Start recording").assertExists()
            onNodeWithText("Export fixture").assertExists()
        }

    @Test
    fun theBluetoothHintShowsOnlyForAConnectedBluetoothPiano() =
        runComposeUiTest {
            val ble = MidiDevice("ble:AA", "FP-30X", pianoanchor.core.model.MidiTransport.BLUETOOTH)
            val usb = MidiDevice("usb:1", "Digital Piano", pianoanchor.core.model.MidiTransport.USB)
            val hint = "Connected through Piano Anchor. Android's Bluetooth settings won't list it — that's normal."
            var state by mutableStateOf(MonitorState(selected = usb, connection = Connection.CONNECTED))
            setContent { PianoAnchorTheme { MonitorScreen(state, MonitorActions()) } }
            onNodeWithText(hint).assertDoesNotExist()

            state = MonitorState(selected = ble, connection = Connection.CONNECTING)
            onNodeWithText(hint).assertDoesNotExist()

            state = MonitorState(selected = ble, connection = Connection.CONNECTED)
            onNodeWithText(hint).assertExists()
        }

    @Test
    fun sleepHintShowsOnlyWhenSet() =
        runComposeUiTest {
            var state by mutableStateOf(MonitorState())
            setContent { PianoAnchorTheme { MonitorScreen(state, MonitorActions()) } }
            val hint =
                "Pianos turn Bluetooth off when they sit idle. " +
                    "Turn yours off and on again, then wait a few seconds."

            onNodeWithText(hint).assertDoesNotExist()
            state = MonitorState(sleepHint = true)

            onNodeWithText("No piano found", substring = true).assertExists()
            onNodeWithText(hint).assertExists()
        }

    @Test
    fun nullCallbacksHideTheButtons() =
        runComposeUiTest {
            setContent {
                PianoAnchorTheme {
                    MonitorScreen(MonitorState(), MonitorActions(onPractice = null, onCalibrate = null))
                }
            }

            onNodeWithText("Practice").assertDoesNotExist()
            onNodeWithText("Advanced", substring = true).performClick()
            onNodeWithText("Fine-tune timing").assertDoesNotExist()
        }

    @Test
    fun backButtonShowsOnlyWithACallbackAndGoesBack() =
        runComposeUiTest {
            var back = 0
            var actions by mutableStateOf(MonitorActions())
            setContent { PianoAnchorTheme { MonitorScreen(MonitorState(), actions) } }
            onNodeWithContentDescription("Back").assertDoesNotExist()

            actions = MonitorActions(onBack = { back++ })
            onNodeWithContentDescription("Back").performClick()

            assertEquals(1, back)
        }

    @Test
    fun otherPairedDevicesAreCollapsedUntilOpenedAndOfferTryAsPiano() =
        runComposeUiTest {
            val mystery = MidiDevice("ble:BB", "Mystery")
            var state by mutableStateOf(MonitorState(otherPaired = listOf(mystery)))
            var toggled = 0
            var tried: MidiDevice? = null
            setContent {
                PianoAnchorTheme {
                    MonitorScreen(
                        state,
                        MonitorActions(onToggleOtherPaired = { toggled++ }, onTryAsPiano = { tried = it }),
                    )
                }
            }
            onNodeWithContentDescription("Other paired Bluetooth devices, collapsed").assertExists()
            onNodeWithText("Mystery").assertDoesNotExist()

            onNodeWithContentDescription("Other paired Bluetooth devices, collapsed").performClick()
            assertEquals(1, toggled)

            state = state.copy(otherPairedOpen = true)
            onNodeWithContentDescription("Other paired Bluetooth devices, expanded").assertExists()
            onNodeWithContentDescription("Try Mystery as piano").performClick()
            assertEquals(mystery, tried)
        }

    @Test
    fun theSustainPedalSwitchIsShownForAStoredPianoAndTurnsItOff() =
        runComposeUiTest {
            val seen = Instant.fromEpochSeconds(1_000)
            val calls = mutableListOf<Boolean>()
            setContent {
                PianoAnchorTheme {
                    MonitorScreen(
                        MonitorState(instrument = Instrument("usb:1", "FP-30X", null, seen, seen)),
                        MonitorActions(onSetSustainPedal = { calls += it }),
                    )
                }
            }
            onAllNodes(hasScrollAction())[0].performScrollToNode(hasText("Sustain pedal"))
            onNodeWithText("Off skips the pedal lessons on this piano until its pedal is pressed.").assertExists()

            onNodeWithText("Sustain pedal").performClick()

            assertEquals(listOf(false), calls)
        }

    @Test
    fun noSustainPedalSwitchWithoutAStoredPiano() =
        runComposeUiTest {
            setContent { PianoAnchorTheme { MonitorScreen(MonitorState(), MonitorActions()) } }

            onNodeWithText("Sustain pedal").assertDoesNotExist()
        }

    @Test
    fun theNotMidiCardNamesTheDeviceAndDismisses() =
        runComposeUiTest {
            var dismissed = 0
            setContent {
                PianoAnchorTheme {
                    MonitorScreen(
                        MonitorState(notMidi = MidiDevice("ble:BB", "Mystery")),
                        MonitorActions(onDismissError = { dismissed++ }),
                    )
                }
            }
            onNodeWithText("Mystery didn't answer as a MIDI piano.").assertExists()
            onNodeWithText("Dismiss").performClick()
            assertEquals(1, dismissed)
        }

    @Test
    fun forgetIsOnlyOnTheRememberedPianosRowAndForgets() =
        runComposeUiTest {
            val remembered = MidiDevice("ble:AA", "FP-30X")
            val other = MidiDevice("usb:1", "Digital Piano")
            var forgotten = 0
            setContent {
                PianoAnchorTheme {
                    MonitorScreen(
                        MonitorState(devices = listOf(other, remembered), lastPiano = remembered),
                        MonitorActions(onForget = { forgotten++ }),
                    )
                }
            }
            onAllNodesWithText("Forget").assertCountEquals(1)

            onNodeWithContentDescription("Forget FP-30X").performClick()

            assertEquals(1, forgotten)
        }

    @Test
    fun anUnlistedRememberedPianoIsOfferedUnderPairedWithForget() =
        runComposeUiTest {
            var forgotten = 0
            setContent {
                PianoAnchorTheme {
                    MonitorScreen(
                        MonitorState(lastPiano = MidiDevice("ble:AA", "FP-30X")),
                        MonitorActions(onForget = { forgotten++ }),
                    )
                }
            }
            onNodeWithText("Paired with this phone").assertExists()
            onNodeWithContentDescription("Forget FP-30X").performClick()
            assertEquals(1, forgotten)
        }

    @Test
    fun aKnownPianoHasConnectAndShowsConnectingWhileItRuns() =
        runComposeUiTest {
            val known = MidiDevice("ble:BB", "Paired Piano")
            var connected: MidiDevice? = null
            var state by mutableStateOf(MonitorState(known = listOf(known)))
            setContent {
                PianoAnchorTheme { MonitorScreen(state, MonitorActions(onConnect = { connected = it })) }
            }
            onNodeWithContentDescription("Connect Paired Piano").performClick()
            assertEquals(known, connected)

            state = state.copy(selected = known, connection = Connection.CONNECTING)

            onNodeWithContentDescription("Connect Paired Piano").assertDoesNotExist()
            onAllNodesWithText("Connecting…").assertCountEquals(1)
            onNodeWithText("Connecting to Paired Piano…").assertExists()
        }

    @Test
    fun aFailingPianoShowsTheFixItHintWithTheBluetoothSettingsButton() =
        runComposeUiTest {
            val stale = MidiDevice("ble:CC", "Stale Piano")
            var opened = 0
            setContent {
                PianoAnchorTheme {
                    MonitorScreen(
                        MonitorState(autoConnect = AutoConnectState.Failing(stale, 3)),
                        MonitorActions(onOpenBluetoothSettings = { opened++ }),
                    )
                }
            }
            onNodeWithText(
                "Can't reach Stale Piano. Is it switched on? If it was paired with another phone or reset, " +
                    "remove it in Bluetooth settings, then turn the piano off and on.",
            ).assertExists()
            onNodeWithText("Bluetooth settings").performClick()
            assertEquals(1, opened)
        }

    @Test
    fun aScanThePlatformCouldNotRunIsExplainedWithoutBluetoothOff() =
        runComposeUiTest {
            setContent {
                PianoAnchorTheme { MonitorScreen(MonitorState(error = MonitorError.SCAN_FAILED), MonitorActions()) }
            }
            onNodeWithText("Couldn't search right now. Try again in a few seconds.").assertExists()
        }

    @Test
    fun theChooseCardAndUseButtonsStartTheFirstNoteCheck() =
        runComposeUiTest {
            val usb = MidiDevice("usb-1", "Digital Piano")
            val ble = MidiDevice("ble-1", "FP-30X", pianoanchor.core.model.MidiTransport.BLUETOOTH)
            val checked = mutableListOf<MidiDevice>()
            setContent {
                PianoAnchorTheme {
                    MonitorScreen(
                        MonitorState(devices = listOf(usb, ble), choose = listOf(usb, ble)),
                        MonitorActions(onCheckPiano = { checked += it }),
                    )
                }
            }

            onNodeWithText("Which piano are you playing?").assertExists()
            onNodeWithText("FP-30X · BLE").performClick()
            onAllNodesWithText("Use this piano")[0].performClick()

            assertEquals(listOf(ble, usb), checked)
        }

    @Test
    fun kitButtonIsDisabledWithoutARecording() =
        runComposeUiTest {
            setContent { PianoAnchorTheme { MonitorScreen(MonitorState(), MonitorActions()) } }

            onNodeWithText("Advanced", substring = true).performClick()
            onNodeWithText("Save contribution kit").assertIsNotEnabled()
        }

    @Test
    fun kitButtonSavesAfterARecording() =
        runComposeUiTest {
            var saved = 0
            setContent {
                PianoAnchorTheme {
                    MonitorScreen(MonitorState(recordedCount = 3), MonitorActions(onSaveKit = { saved++ }))
                }
            }

            scrollLeftPaneToTheKitButton()
            onNodeWithText("Save contribution kit").assertIsEnabled().performClick()
            assertEquals(1, saved)
        }

    @Test
    fun atDoubleFontScaleTheLeftPaneScrollsToTheKitButton() =
        runComposeUiTest {
            val log = List(LOG_LINES) { LogLine("C4 ↑ 64", it * 10L) }
            setContent {
                val density = LocalDensity.current
                CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = LARGE_FONT_SCALE)) {
                    PianoAnchorTheme { MonitorScreen(MonitorState(log = log), MonitorActions()) }
                }
            }

            scrollLeftPaneToTheKitButton()
            onNodeWithText("Save contribution kit").assertIsDisplayed()
        }
}

private const val LARGE_FONT_SCALE = 2f
private const val LOG_LINES = 20

private const val SDK = 36
