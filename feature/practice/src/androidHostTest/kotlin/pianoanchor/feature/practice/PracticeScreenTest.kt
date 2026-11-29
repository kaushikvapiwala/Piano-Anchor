package pianoanchor.feature.practice

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.Density
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import pianoanchor.core.model.BarRange
import pianoanchor.core.model.ChordMark
import pianoanchor.core.model.ChordQuality
import pianoanchor.core.model.MidiNote
import pianoanchor.core.model.RunMode
import pianoanchor.core.model.TimeSignature
import pianoanchor.engine.content.Curriculum
import pianoanchor.engine.content.Passages
import pianoanchor.engine.guidance.wrongKeyHint
import pianoanchor.engine.lesson.NoteLabels
import pianoanchor.engine.lesson.NoteNameStage
import pianoanchor.engine.matcher.ClimbStep
import pianoanchor.engine.matcher.TempoRung
import pianoanchor.ui.shell.PianoAnchorTheme
import pianoanchor.ui.shell.pianoAnchorColors
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The practice screen's accessibility text, on Robolectric. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SDK], qualifiers = "w915dp-h412dp-land")
class PracticeScreenTest {
    @Test
    fun staffDescriptionIncludesTheTimeSignature() =
        runComposeUiTest {
            setContent {
                PianoAnchorTheme {
                    PracticeScreen(PracticeState.start(Passages.CDE), onBack = {
                    }, onSelectRung = {}, onToggleClick = {}, onRetrySave = {}, onDiscard = {})
                }
            }

            onNodeWithContentDescription("Treble staff, 4/4. Notes C4, D4, E4. Waiting for C4.").assertExists()
        }

    @Test
    fun finishedStaffReadsDoneWithItsTimeSignature() =
        runComposeUiTest {
            val start = PracticeState.start(Passages.CDE.copy(timeSignature = TimeSignature(3, 4)))
            val done = start.copy(steps = start.steps.map { it.copy(status = StepStatus.DONE) })
            setContent {
                PianoAnchorTheme {
                    PracticeScreen(
                        done,
                        onBack = {},
                        onSelectRung = {},
                        onToggleClick = {},
                        onRetrySave = {},
                        onDiscard = {},
                    )
                }
            }

            onNodeWithContentDescription("Treble staff, 3/4. Notes C4, D4, E4. Done.").assertExists()
        }

    @Test
    fun aStaffWithBothHandsIsCalledAGrandStaffAndALeftHandOneABassStaff() =
        runComposeUiTest {
            val turns = Curriculum.passages.first { it.title == "Turn-taking" }
            val left = Curriculum.passages.first { it.id == "builtin:left-hand-walk" }
            var state by mutableStateOf(PracticeState.start(turns))
            setContent {
                PianoAnchorTheme { PracticeScreen(state, {}, {}, {}, {}, {}) }
            }

            onNodeWithContentDescription("Grand staff, 4/4.", substring = true).assertExists()

            state = PracticeState.start(left)
            onNodeWithContentDescription("Bass staff, 4/4.", substring = true).assertExists()
        }

    private fun ComposeUiTest.show(
        state: PracticeState,
        onSelectRung: (TempoRung) -> Unit = {},
        onToggleClick: () -> Unit = {},
        onKeepLooping: () -> Unit = {},
    ) = setContent {
        PianoAnchorTheme {
            PracticeScreen(
                state,
                {},
                onSelectRung,
                onToggleClick,
                {},
                {},
                onKeepLooping = onKeepLooping,
            )
        }
    }

    @Test
    fun performIsDisabledAtWaitAndSaysWhy() =
        runComposeUiTest {
            show(PracticeState.start(Passages.CDE))

            onNodeWithContentDescription("Pick a tempo to perform").assertIsNotEnabled()
            onNodeWithContentDescription("Practice").assertIsSelected()
        }

    @Test
    fun tappingModeSegmentsSelectsTheMode() =
        runComposeUiTest {
            val picked = mutableListOf<RunMode>()
            val timed = PracticeState.start(Passages.CDE).copy(rung = TempoRung.P70)
            setContent {
                PianoAnchorTheme { PracticeScreen(timed, {}, {}, {}, {}, {}, onSelectMode = { picked += it }) }
            }

            onNodeWithContentDescription("Perform").performClick()
            onNodeWithContentDescription("Practice").performClick()

            assertEquals(listOf(RunMode.PERFORM, RunMode.PRACTICE), picked)
        }

    @Test
    fun memoryIsDisabledUntilAPieceHasACleanRunAndSaysWhy() =
        runComposeUiTest {
            show(PracticeState.start(Passages.CDE).copy(rung = TempoRung.P70))

            onNodeWithContentDescription("Play it with the notes first").assertIsNotEnabled()
        }

    @Test
    fun memoryIsOpenAndSelectedWhenTheStateSaysSo() =
        runComposeUiTest {
            val picked = mutableListOf<RunMode>()
            val open = PracticeState.start(Passages.CDE).copy(memoryOpen = true)
            setContent {
                PianoAnchorTheme { PracticeScreen(open, {}, {}, {}, {}, {}, onSelectMode = { picked += it }) }
            }

            onNodeWithContentDescription("Memory").performClick()

            assertEquals(listOf(RunMode.MEMORY), picked)
        }

    @Test
    fun aMemoryRunHasNoHintButtonAndItsStaffNamesNoNote() =
        runComposeUiTest {
            show(PracticeState.start(Passages.CDE).copy(mode = RunMode.MEMORY, memoryOpen = true))

            onNodeWithContentDescription("Show hint").assertDoesNotExist()
            onNodeWithContentDescription("Memory").assertIsSelected()
            onNodeWithText("Memory · wait mode").assertExists()
            onNodeWithContentDescription("Treble staff, 4/4. Play it from memory.").assertExists()
        }

    @Test
    fun aTimedMemoryRunNamesItsTempo() =
        runComposeUiTest {
            show(PracticeState.start(Passages.CDE).copy(mode = RunMode.MEMORY, rung = TempoRung.P60))

            onNodeWithText("Memory · 48 BPM").assertExists()
        }

    @Test
    fun theStuckLineOffersPractice() =
        runComposeUiTest {
            val picked = mutableListOf<RunMode>()
            val stuck = PracticeState.start(Passages.CDE).copy(mode = RunMode.MEMORY, memoryOpen = true, stuck = true)
            setContent {
                PianoAnchorTheme { PracticeScreen(stuck, {}, {}, {}, {}, {}, onSelectMode = { picked += it }) }
            }

            onNodeWithText("Stuck? Back to Practice to see the notes.").assertExists()
            onNodeWithText("Back to Practice").performClick()

            assertEquals(listOf(RunMode.PRACTICE), picked)
        }

    @Test
    fun noStuckLineUnlessStuck() =
        runComposeUiTest {
            show(PracticeState.start(Passages.CDE).copy(mode = RunMode.MEMORY, memoryOpen = true))

            onNodeWithText("Stuck? Back to Practice to see the notes.").assertDoesNotExist()
        }

    @Test
    fun practiceShowsTheHintButton() =
        runComposeUiTest {
            show(PracticeState.start(Passages.CDE).copy(rung = TempoRung.P70))

            onNodeWithContentDescription("Show hint").assertExists()
        }

    @Test
    fun performHidesTheHintButton() =
        runComposeUiTest {
            show(PracticeState.start(Passages.CDE).copy(rung = TempoRung.P70, mode = RunMode.PERFORM))

            onNodeWithContentDescription("Show hint").assertDoesNotExist()
            onNodeWithContentDescription("Perform").assertIsSelected()
        }

    @Test
    fun tappingARungSelectsIt() =
        runComposeUiTest {
            var picked: TempoRung? = null
            show(PracticeState.start(Passages.CDE), onSelectRung = { picked = it })

            onNodeWithContentDescription("85%").performClick()

            assertEquals(TempoRung.P85, picked)
        }

    @Test
    fun aDoneRungIsReadAsDoneAndTheSelectedOneIsSelected() =
        runComposeUiTest {
            show(PracticeState.start(Passages.CDE).copy(rung = TempoRung.P70, doneRungs = setOf(TempoRung.P60)))

            onNodeWithContentDescription("60%, done").assertExists()
            onNodeWithContentDescription("70%").assertIsSelected()
            onNodeWithContentDescription("Wait").assertIsNotSelected()
        }

    @Test
    fun theClickSwitchNamesItsStateAndToggles() =
        runComposeUiTest {
            var toggles = 0
            val start = PracticeState.start(Passages.CDE)
            val state = mutableStateOf(start)
            setContent {
                PianoAnchorTheme { PracticeScreen(state.value, {}, {}, { toggles++ }, {}, {}) }
            }

            onNodeWithContentDescription("Click on").performClick()
            assertEquals(1, toggles)

            state.value = start.copy(clickOn = false)
            onNodeWithContentDescription("Click off").assertExists()
        }

    @Test
    fun theChordsChipShowsOnlyForPassagesWithChordsAndToggles() =
        runComposeUiTest {
            var toggles = 0
            val chorded = Passages.CDE.copy(chords = listOf(ChordMark(0, 0, ChordQuality.MAJOR)))
            val state = mutableStateOf(PracticeState.start(Passages.CDE))
            setContent {
                PianoAnchorTheme {
                    PracticeScreen(state.value, {}, {}, {}, {}, {}, onToggleBacking = { toggles++ })
                }
            }

            onNodeWithText("Chords + click").assertDoesNotExist()

            state.value = PracticeState.start(chorded)
            onNodeWithText("Chords + click").assertIsNotSelected().performClick()
            assertEquals(1, toggles)

            state.value = PracticeState.start(chorded).copy(backingOn = true)
            onNodeWithText("Chords + click").assertIsSelected()
        }

    @Test
    fun theHintButtonIsReadAsShowHintAndTapsThrough() =
        runComposeUiTest {
            var hints = 0
            setContent {
                PianoAnchorTheme {
                    PracticeScreen(PracticeState.start(Passages.CDE), {}, {}, {}, {}, {}, onHint = { hints++ })
                }
            }

            onNodeWithContentDescription("Show hint").performClick()

            assertEquals(1, hints)
        }

    @Test
    fun aSightReadingExerciseHidesTheHintButtonTempoChipsAndPerformSwitch() =
        runComposeUiTest {
            setContent {
                PianoAnchorTheme {
                    PracticeScreen(
                        PracticeState.start(Passages.CDE).copy(sightReading = true),
                        onBack = {},
                        onSelectRung = {},
                        onToggleClick = {},
                        onRetrySave = {},
                        onDiscard = {},
                    )
                }
            }

            onNodeWithContentDescription("Show hint").assertDoesNotExist()
            onNodeWithText("Wait").assertDoesNotExist()
            onNodeWithText("Perform").assertDoesNotExist()
            onNodeWithContentDescription("Click on").assertExists()
        }

    @Test
    fun armingTimedRunSaysGetReady() =
        runComposeUiTest {
            show(PracticeState.start(Passages.CDE).copy(rung = TempoRung.P60))

            onNodeWithText("Get ready…").assertExists()
            onNodeWithText("Tempo run · 48 BPM").assertExists()
        }

    @Test
    fun theClimbBannersReadAsSentences() =
        runComposeUiTest {
            val timed = PracticeState.start(Passages.CDE).copy(rung = TempoRung.P60)
            var state by mutableStateOf(timed)
            setContent { PianoAnchorTheme { PracticeScreen(state, {}, {}, {}, {}, {}) } }
            val banners =
                listOf(
                    ClimbBanner(ClimbStep.Again(TempoRung.P60, 1), 48) to "Clean · 1 of 3",
                    ClimbBanner(ClimbStep.Up(TempoRung.P70), 56) to "3 clean! Next: 70 % · 56 BPM",
                    ClimbBanner(ClimbStep.FixSpot(BarRange(5, 6), TempoRung.P60), 48) to
                        "Slips in bars 5–6. Let's loop them at 60 %.",
                    ClimbBanner(ClimbStep.FixSpot(BarRange(5, 5), TempoRung.P60), 48) to
                        "Slip in bar 5. Let's loop it at 60 %.",
                    ClimbBanner(ClimbStep.FixSpot(BarRange(5, 6), TempoRung.WAIT), null) to
                        "Slips in bars 5–6. Let's loop them in wait mode.",
                    ClimbBanner(ClimbStep.FixSpot(BarRange(5, 5), TempoRung.WAIT), null) to
                        "Slip in bar 5. Let's loop it in wait mode.",
                )
            for ((banner, text) in banners) {
                state = timed.copy(climb = banner)
                onNodeWithText(text).assertExists()
            }
        }

    @Test
    fun theUpBannerIsSpokenInWords() =
        runComposeUiTest {
            show(
                PracticeState
                    .start(Passages.CDE)
                    .copy(rung = TempoRung.P60, climb = ClimbBanner(ClimbStep.Up(TempoRung.P70), 56)),
            )

            onNodeWithContentDescription("3 clean. Next: 70 percent, 56 BPM").assertExists()
        }

    @Test
    fun anAutoLoopThatIsCleanBannersTheWholePieceAndATapKeepsLooping() =
        runComposeUiTest {
            var kept = 0
            val banner = ClimbBanner(ClimbStep.FixSpot(BarRange(5, 6), TempoRung.P60), 48, wholeAgain = BarRange(5, 6))
            show(
                PracticeState.start(Passages.CDE).copy(rung = TempoRung.P70, climb = banner),
                onKeepLooping = { kept++ },
            )

            onNodeWithText("Bars 5–6 clean. The whole piece again.")
                .assertHasClickAction()
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
                .performClick()
            assertEquals(1, kept)
            onNodeWithText("Play it").assertDoesNotExist()
        }

    @Test
    fun aOneBarAutoLoopNamesTheBar() =
        runComposeUiTest {
            val banner = ClimbBanner(ClimbStep.FixSpot(BarRange(5, 5), TempoRung.P60), 48, wholeAgain = BarRange(5, 5))
            show(PracticeState.start(Passages.CDE).copy(rung = TempoRung.P70, climb = banner))

            onNodeWithText("Bar 5 clean. The whole piece again.").assertExists()
        }

    @Test
    fun aPausedRunSaysSo() =
        runComposeUiTest {
            show(PracticeState.start(Passages.CDE).copy(rung = TempoRung.P60, paused = true))

            onNodeWithText("Paused. Play any key to start.").assertExists()
            onNodeWithText("Get ready…").assertDoesNotExist()
        }

    @Test
    fun aRunRestartedByAResumedLinkSaysWhy() =
        runComposeUiTest {
            show(PracticeState.start(Passages.CDE).copy(rung = TempoRung.P60, linkResumed = true))

            onNodeWithText("The piano disconnected for a moment. Starting again.").assertExists()
            onNodeWithText("Get ready…").assertExists()
        }

    @Test
    fun countInShowsTheCounterAndTheTimedStaffReadsThePlayLine() =
        runComposeUiTest {
            show(PracticeState.start(Passages.CDE).copy(rung = TempoRung.P60, phase = RunPhase.COUNT_IN, beat = 2))

            onNodeWithContentDescription("2").assertExists()
            onNodeWithContentDescription("Beat 2 of 4").assertDoesNotExist()
            onNodeWithText("Count-in").assertExists()
            onNodeWithContentDescription(
                "Treble staff, 4/4. Notes C4, D4, E4. Next: C4 at the play line.",
            ).assertExists()
        }

    @Test
    fun timingOffNotesAreAnnouncedLateOrEarly() =
        runComposeUiTest {
            val start = PracticeState.start(Passages.CDE).copy(rung = TempoRung.P60, phase = RunPhase.PLAYING)
            val c4 = MidiNote(60)
            val late = start.copy(lastKey = KeyFlash(c4, correct = true, deviationMs = 92))
            val state = mutableStateOf(late)
            setContent { PianoAnchorTheme { PracticeScreen(state.value, {}, {}, {}, {}, {}) } }

            onNodeWithContentDescription("Late, 92 ms").assertExists()
            onNodeWithText("C4 · late, 92 ms").assertExists()

            state.value = start.copy(lastKey = KeyFlash(c4, correct = true, deviationMs = -40))
            onNodeWithContentDescription("Early, 40 ms").assertExists()

            state.value = start.copy(lastKey = KeyFlash(c4, correct = true))
            onNodeWithText("C4 · on time").assertExists()

            state.value = start.copy(lastKey = KeyFlash(c4, correct = false))
            onNodeWithText("C4 · wrong note").assertExists()
        }

    private val spot =
        PracticeState.start(Passages.CDE).copy(spotLoop = SpotLoopState(BarRange(5, 6), fullRung = TempoRung.P85))

    @Test
    fun aSpotLoopShowsItsProgressAndNoModeSwitch() =
        runComposeUiTest {
            show(spot)

            onNodeWithText("Spot loop · bars 5–6 · clean 0 of 2").assertExists()
            onNodeWithContentDescription("Practice").assertDoesNotExist()
        }

    @Test
    fun aOneBarSpotLoopSaysBar() =
        runComposeUiTest {
            show(spot.copy(spotLoop = SpotLoopState(BarRange(3, 3), TempoRung.WAIT, cleanLoops = 1)))

            onNodeWithText("Spot loop · bar 3 · clean 1 of 2").assertExists()
        }

    @Test
    fun theLastLoopsResultShows() =
        runComposeUiTest {
            val clean = LoopResult(clean = true, wrongNotes = 0, incompleteChords = 0)
            val withSlips = LoopResult(clean = false, wrongNotes = 2, incompleteChords = 1)
            val timingOnly = LoopResult(clean = false, wrongNotes = 0, incompleteChords = 0)
            val last = mutableStateOf(clean)
            setContent {
                PianoAnchorTheme {
                    PracticeScreen(
                        spot.copy(spotLoop = spot.spotLoop?.copy(lastLoop = last.value)),
                        {},
                        {},
                        {},
                        {},
                        {},
                    )
                }
            }

            onNodeWithText("Clean").assertExists()
            last.value = withSlips
            onNodeWithText("2 wrong notes, 1 chord incomplete").assertExists()
            last.value = timingOnly
            onNodeWithText("Not clean").assertExists()
        }

    @Test
    fun theCleanCardOffersThePieceOrMoreLoops() =
        runComposeUiTest {
            val calls = mutableListOf<String>()
            val done = spot.copy(spotLoop = spot.spotLoop?.copy(cleanLoops = 2, offerFull = true))
            setContent {
                PianoAnchorTheme {
                    PracticeScreen(
                        done,
                        {},
                        {},
                        {},
                        {},
                        {},
                        onPlayWhole = { calls += "play" },
                        onKeepLooping = { calls += "keep" },
                    )
                }
            }

            onNodeWithText("Bars 5–6 are clean. Play the whole piece?").assertExists()
            onNodeWithText("Play it").performClick()
            onNodeWithText("Keep looping").performClick()
            assertEquals(listOf("play", "keep"), calls)
        }

    @Test
    fun theCleanCardForOneBarSaysBar() =
        runComposeUiTest {
            val one = SpotLoopState(BarRange(3, 3), TempoRung.WAIT, offerFull = true)
            show(spot.copy(spotLoop = one))

            onNodeWithText("Bar 3 is clean. Play the whole piece?").assertExists()
        }

    private val start = PracticeState.start(Passages.CDE)

    @Test
    fun theHintLineIsShownAndAnnounced() =
        runComposeUiTest {
            val state = start.copy(hint = wrongKeyHint(played = 65, expected = 60), hintGlow = setOf(MidiNote(60)))
            setContent { PianoAnchorTheme { PracticeScreen(state, {}, {}, {}, {}, {}) } }

            onNodeWithText("That was F4. C is just left of the two black keys.")
                .assertExists()
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
        }

    @Test
    fun everyLandmarkHasItsLine() =
        runComposeUiTest {
            val state = mutableStateOf(start)
            setContent { PianoAnchorTheme { PracticeScreen(state.value, {}, {}, {}, {}, {}) } }
            val lines =
                listOf(
                    wrongKeyHint(65, 62) to "That was F4. D is between the two black keys.",
                    wrongKeyHint(60, 64) to "That was C4. E is just right of the two black keys.",
                    wrongKeyHint(60, 65) to "That was C4. F is just left of the three black keys.",
                    wrongKeyHint(60, 67) to "That was C4. G is in the three black keys, just left of the middle one.",
                    wrongKeyHint(60, 69) to "That was C4. A is in the three black keys, just right of the middle one.",
                    wrongKeyHint(60, 71) to "That was C4. B is just right of the three black keys.",
                    wrongKeyHint(60, 61) to "That was C4. C♯ is the black key just right of C.",
                    wrongKeyHint(72, 60) to "That was C5. Same letter, other octave: try C4.",
                )
            lines.forEach { (hint, text) ->
                state.value = start.copy(hint = hint)
                onNodeWithText(text).assertExists()
            }
        }

    @Test
    fun noHintLineWithoutAWrongKey() =
        runComposeUiTest {
            setContent { PianoAnchorTheme { PracticeScreen(start, {}, {}, {}, {}, {}) } }

            onNodeWithText("That was", substring = true).assertDoesNotExist()
        }

    @Test
    fun theCountInCountsUpAndTalkBackReadsEachBeatWithoutAPlayCue() =
        runComposeUiTest {
            val timed = start.copy(rung = TempoRung.P100)
            val state = mutableStateOf(timed.copy(phase = RunPhase.COUNT_IN, beat = 1, countInElapsedBeat = 1))
            setContent { PianoAnchorTheme { PracticeScreen(state.value, {}, {}, {}, {}, {}, nowNanos = { 0L }) } }

            onNodeWithContentDescription("Count-in, 1")
                .assertExists()
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
            for (beat in 2..4) {
                state.value = timed.copy(phase = RunPhase.COUNT_IN, beat = beat, countInElapsedBeat = beat)
                onNodeWithContentDescription(beat.toString())
                    .assertExists()
                    .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
            }
            // A second bar's 1 is just "1": "Count-in" is said once.
            state.value = timed.copy(phase = RunPhase.COUNT_IN, beat = 1, countInElapsedBeat = 5)
            onNodeWithContentDescription("1").assertExists()
            onNodeWithContentDescription("Count-in, 1").assertDoesNotExist()
            state.value = timed.copy(phase = RunPhase.PLAYING, beat = 1)
            onNodeWithText("Play!").assertDoesNotExist()
            onNodeWithText("Count-in").assertDoesNotExist()
            onNodeWithContentDescription("Beat 1 of 4").assertExists()
        }

    @Test
    fun listenAndSkipCallBack() =
        runComposeUiTest {
            val calls = mutableListOf<String>()
            val state = mutableStateOf(start.copy(canListen = true))
            setContent {
                PianoAnchorTheme {
                    PracticeScreen(
                        state.value,
                        {},
                        {},
                        {},
                        {},
                        {},
                        onListen = { calls += "listen" },
                        onSkipListening = { calls += "skip" },
                    )
                }
            }

            onNodeWithText("Listen").performClick()
            state.value = start.copy(canListen = true, listening = true, demoStep = 1)
            onNodeWithText("Skip").performClick()
            assertEquals(listOf("listen", "skip"), calls)
        }

    @Test
    fun aUnitZeroPassageHasNoStaff() =
        runComposeUiTest {
            val unit0 =
                Curriculum.units
                    .first { it.id == "unit-0" }
                    .passages
                    .first()
            setContent {
                PianoAnchorTheme {
                    PracticeScreen(
                        PracticeState.start(unit0).copy(staffHidden = true),
                        {},
                        {},
                        {},
                        {},
                        {},
                    )
                }
            }

            onNodeWithContentDescription("Treble staff", substring = true).assertDoesNotExist()
        }

    @Test
    fun aHiddenStaffStillSpeaksTheNextKey() =
        runComposeUiTest {
            val unit0 = PracticeState.start(Passages.CDE).copy(staffHidden = true)
            val state = mutableStateOf(unit0)
            setContent { PianoAnchorTheme { PracticeScreen(state.value, {}, {}, {}, {}, {}) } }

            onNodeWithContentDescription("Waiting for C4.")
                .assertExists()
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
            state.value = unit0.copy(steps = unit0.steps.map { it.copy(status = StepStatus.DONE) })
            onNodeWithContentDescription("Done.").assertExists()
        }

    @Test
    fun theCountInCounterShowsWithoutAStaff() =
        runComposeUiTest {
            val state =
                PracticeState
                    .start(Passages.CDE)
                    .copy(staffHidden = true, rung = TempoRung.P60, phase = RunPhase.COUNT_IN, beat = 3)
            setContent { PianoAnchorTheme { PracticeScreen(state, {}, {}, {}, {}, {}) } }

            onNodeWithContentDescription("3").assertIsDisplayed()
        }

    @Test
    fun aWrongKeyWithoutAHintKeepsTheLastKeyLine() =
        runComposeUiTest {
            val wrong = start.copy(lastKey = KeyFlash(MidiNote(65), correct = false))
            val state = mutableStateOf(wrong)
            setContent { PianoAnchorTheme { PracticeScreen(state.value, {}, {}, {}, {}, {}) } }

            onNodeWithText("F4 · waiting for C4").assertExists()
            onNodeWithContentDescription("Wrong, F4").assertExists()
            state.value = wrong.copy(hint = wrongKeyHint(65, 60))
            onNodeWithText("F4 · waiting for C4").assertDoesNotExist()
        }

    @Test
    fun theWrongKeyColourIsGreyNotRedInBothThemes() =
        runComposeUiTest {
            val colors = mutableListOf<Color>()
            setContent {
                for (dark in listOf(false, true)) {
                    PianoAnchorTheme(darkTheme = dark) { colors += MaterialTheme.pianoAnchorColors.wrongKey }
                }
            }

            assertEquals(2, colors.size)
            colors.forEach {
                assertTrue(abs(it.red - it.green) < GREY_TOLERANCE && abs(it.green - it.blue) < GREY_TOLERANCE)
            }
        }
}

private const val GREY_TOLERANCE = 0.02f

private val LETTER = Regex("[A-G][♯♭]?")

/** The letters the practice key strip writes on its keys, on Robolectric. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SDK], qualifiers = "w915dp-h412dp-land-xxhdpi")
class PracticeKeyLettersTest {
    private val start = PracticeState.start(Passages.CDE)

    /** The letters on show (they hide from TalkBack, so the unmerged tree is read). */
    private fun ComposeUiTest.lettersOf(state: PracticeState): List<String> {
        setContent { PianoAnchorTheme { KeyStrip(state) } }
        return onAllNodes(
            SemanticsMatcher("a key letter") {
                it.config.getOrNull(SemanticsProperties.Text)?.any { text -> LETTER.matches(text.text) } == true
            },
            useUnmergedTree = true,
        ).fetchSemanticsNodes().flatMap { node -> node.config[SemanticsProperties.Text].map { it.text } }
    }

    private fun labels(
        stage: NoteNameStage,
        sharps: Boolean = false,
    ) = NoteLabels(stage, sharps, hints = true)

    @Test
    fun noLettersAreComposedUntilTheLabelsLoad() =
        runComposeUiTest {
            assertEquals(emptyList(), lettersOf(start.copy(noteLabels = null)))
        }

    @Test
    fun everyWhiteKeyIsLetteredAtFirstAndBlackKeysWaitForSharps() =
        runComposeUiTest {
            val whites = lettersOf(start.copy(noteLabels = labels(NoteNameStage.ALL_WHITE)))

            assertTrue(whites.isNotEmpty() && whites.all { it.length == 1 }, whites.toString())
        }

    @Test
    fun blackKeysGetSharpNamesOnceSharpsArePassed() =
        runComposeUiTest {
            val letters = lettersOf(start.copy(noteLabels = labels(NoteNameStage.ALL_WHITE, sharps = true)))

            assertTrue("C♯" in letters, letters.toString())
        }

    @Test
    fun onlyTheWaitingKeyIsLetteredOnceKeyNamesArePassed() =
        runComposeUiTest {
            assertEquals(listOf("C"), lettersOf(start.copy(noteLabels = labels(NoteNameStage.TARGET_ONLY))))
        }

    @Test
    fun noLettersOnceKeyNamesAreLearned() =
        runComposeUiTest {
            assertEquals(emptyList(), lettersOf(start.copy(noteLabels = labels(NoteNameStage.NONE))))
        }

    @Test
    fun aWrongKeyHintLettersTheTwoKeysAtAnyStage() =
        runComposeUiTest {
            val hinted =
                start.copy(
                    noteLabels = labels(NoteNameStage.NONE),
                    hint = wrongKeyHint(played = 65, expected = 60),
                )

            assertEquals(listOf("C", "F"), lettersOf(hinted))
        }

    @Test
    fun aPerformTakeShowsNoLetters() =
        runComposeUiTest {
            val perform =
                start.copy(
                    noteLabels = labels(NoteNameStage.ALL_WHITE),
                    mode = RunMode.PERFORM,
                    rung = TempoRung.P70,
                )

            assertEquals(emptyList(), lettersOf(perform))
        }

    /** Whether every letter on the strip's target key sits inside its band, at [fontScale]. */
    private fun ComposeUiTest.lettersSitOnTheBand(
        state: PracticeState,
        names: Set<String>,
        fontScale: Float,
    ): Boolean {
        setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                PianoAnchorTheme { KeyStrip(state) }
            }
        }
        val band = onNodeWithTag(TARGET_BAND_TAG, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val letters =
            onAllNodes(
                SemanticsMatcher("a target letter") {
                    it.config.getOrNull(SemanticsProperties.Text)?.any { text -> text.text in names } == true
                },
                useUnmergedTree = true,
            ).fetchSemanticsNodes()
        return letters.size == names.size && letters.all { it.boundsInRoot.top >= band.top - 1f }
    }

    @Test
    fun aBlackTargetKeysTwoNamesSitOnItsBand() =
        runComposeUiTest {
            val black =
                start.copy(
                    passage = Passages.CDE,
                    noteLabels = NoteLabels(NoteNameStage.TARGET_ONLY, sharpsPassed = true, hints = true),
                    steps =
                        start.steps.mapIndexed { i, step ->
                            if (i ==
                                0
                            ) {
                                step.copy(notes = setOf(MidiNote(61)))
                            } else {
                                step
                            }
                        },
                )

            assertTrue(lettersSitOnTheBand(black, setOf("C♯", "D♭"), fontScale = 1f))
        }

    @Test
    fun aWhiteTargetKeysLetterSitsOnItsBandAtLargeFonts() =
        runComposeUiTest {
            val white = start.copy(noteLabels = labels(NoteNameStage.TARGET_ONLY))

            assertTrue(lettersSitOnTheBand(white, setOf("C"), fontScale = 2f))
        }
}
