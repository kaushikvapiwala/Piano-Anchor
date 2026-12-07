package pianoanchor.feature.practice

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.v2.runComposeUiTest
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.datetime.LocalDate
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import pianoanchor.core.model.Band
import pianoanchor.core.model.BarRange
import pianoanchor.core.model.HintLevel
import pianoanchor.core.model.MidiDevice
import pianoanchor.core.model.MidiNote
import pianoanchor.core.model.Passage
import pianoanchor.core.model.RunMode
import pianoanchor.core.model.ScoreNoteRef
import pianoanchor.core.model.TimeSignature
import pianoanchor.engine.content.Curriculum
import pianoanchor.engine.content.NoteText
import pianoanchor.engine.content.Passages
import pianoanchor.engine.content.Skills
import pianoanchor.engine.guidance.wrongKeyHint
import pianoanchor.engine.lesson.EntrySlip
import pianoanchor.engine.lesson.NoteLabels
import pianoanchor.engine.lesson.NoteNameStage
import pianoanchor.engine.lesson.RestEntry
import pianoanchor.engine.lesson.SkillCheckGenerator
import pianoanchor.engine.matcher.ClimbStep
import pianoanchor.engine.matcher.TempoRung
import pianoanchor.testing.TEST_RIGHTS
import pianoanchor.ui.shell.PianoAnchorTheme

/**
 * Golden screenshots of the practice screen in light and dark, on the mock's landscape phone (915×412 dp).
 * `./gradlew :feature:practice:recordRoborazziAndroidHostTest` rewrites them under `feature/practice/screenshots/`;
 * fastCheck verifies them.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [SDK], qualifiers = "w915dp-h412dp-land-xxhdpi")
class PracticeScreenScreenshotTest {
    private val start = PracticeState.start(Passages.CDE)
    private val f4 = MidiNote(65)

    private fun capture(
        name: String,
        state: PracticeState,
        preparedPedalHint: Boolean = false,
        nowNanos: (() -> Long)? = null,
    ) {
        for (dark in listOf(false, true)) {
            val theme = if (dark) "dark" else "light"
            captureRoboImage("screenshots/PracticeScreen_${name}_$theme.png") {
                PianoAnchorTheme(
                    darkTheme = dark,
                ) {
                    PracticeScreen(
                        state,
                        {},
                        {},
                        {},
                        {},
                        {},
                        preparedPedalHint = preparedPedalHint,
                        onOpenPianos = {},
                        nowNanos = nowNanos,
                    )
                }
            }
        }
    }

    @Test
    fun stopSheetAfterStop() =
        capture("stop_sheet", start.copy(stopSheet = StopSheet(StopExit.LESSON, canSkip = false)))

    @Test
    fun repairAnEarlyEntryAfterARest() {
        val rest = checkNotNull(Curriculum.passage("builtin:rest-steps"))
        val state =
            PracticeState.start(rest).copy(
                rung = TempoRung.P60,
                phase = RunPhase.PREPARED,
                repair = RepairBanner.Slips(BarRange(1, 1), 60, RestEntry(1, EntrySlip.EARLY)),
                lessonTry = true,
            )
        capture("rest_pilot_repair", state)
    }

    @Test
    fun everyWhiteKeyLettered() =
        capture(
            "letters_all_white",
            start.copy(noteLabels = NoteLabels(NoteNameStage.ALL_WHITE, sharpsPassed = true, hints = true)),
        )

    @Test
    fun onlyTheKeyToPlayLettered() =
        capture(
            "letters_target_only",
            start.copy(noteLabels = NoteLabels(NoteNameStage.TARGET_ONLY, sharpsPassed = true, hints = true)),
        )

    @Test
    fun theRestCheckRun() {
        val check =
            checkNotNull(SkillCheckGenerator.passage(Skills.GRAND_STAFF_TURNS_RESTS.id, LocalDate(2026, 11, 18)))
        capture(
            "rest_check",
            PracticeState
                .start(check)
                .copy(rung = TempoRung.P70, mode = RunMode.PERFORM, check = true, noteLabels = NoteLabels()),
        )
    }

    @Test
    fun waitingForTheFirstNote() = capture("start", start)

    @Test
    fun midRunWithAWrongKey() =
        capture(
            "mid_run",
            start.copy(
                steps =
                    start.steps.mapIndexed { i, step ->
                        step.copy(status = listOf(StepStatus.DONE, StepStatus.WAITING, StepStatus.UPCOMING)[i])
                    },
                currentStep = 1,
                keysDown = setOf(f4),
                flash = KeyFlash(f4, correct = false),
                lastKey = KeyFlash(f4, correct = false),
            ),
        )

    @Test
    fun wrongKeyInWaitModeWithTheLandmarkHint() =
        capture(
            "wrong_key_hint",
            start.copy(
                keysDown = setOf(f4),
                flash = KeyFlash(f4, correct = false),
                lastKey = KeyFlash(f4, correct = false),
                wrongKeys = setOf(f4),
                hint = wrongKeyHint(played = 65, expected = 60),
                hintGlow = setOf(MidiNote(60)),
            ),
        )

    @Test
    fun unitZeroPracticeWithoutAStaff() =
        capture(
            "unit_zero",
            PracticeState
                .start(
                    Curriculum.units
                        .first { it.id == "unit-0" }
                        .passages
                        .first(),
                ).copy(
                    hintLevel = HintLevel.OFF,
                    hintVisible = false,
                    staffHidden = true,
                ),
        )

    private val laneRun =
        PracticeState
            .start(checkNotNull(Curriculum.passage("builtin:twos-and-threes")))
            .copy(staffHidden = true, hintLevel = HintLevel.OFF, hintVisible = false, rung = TempoRung.P60)

    @Test
    fun noteLaneCountInShowsTheClickAndTheRing() =
        capture(
            "lane_count_in",
            laneRun.copy(
                phase = RunPhase.COUNT_IN,
                countInPulses = 8,
                countInLeft = 5,
                anchorNanos = LANE_ANCHOR,
                quarterBpm = 36,
            ),
            nowNanos = { 0L },
        )

    @Test
    fun noteLaneLastClickSaysPlayNext() =
        capture(
            "lane_play_next",
            laneRun.copy(
                phase = RunPhase.COUNT_IN,
                countInPulses = 8,
                countInLeft = 1,
                anchorNanos = LANE_ANCHOR,
                quarterBpm = 36,
            ),
            nowNanos = { 0L },
        )

    @Test
    fun noteLaneLoopBracketsTheBars() =
        capture(
            "lane_loop",
            laneRun.copy(spotLoop = SpotLoopState(BarRange(1, 2), TempoRung.P60)),
        )

    @Test
    fun hearItFirst() =
        capture(
            "hear_first",
            start.copy(
                canListen = true,
                listening = true,
                demoStep = 1,
                demoKeys = setOf(MidiNote(62)),
            ),
        )

    private val off = start.copy(hintLevel = HintLevel.OFF, hintVisible = false)

    @Test
    fun hintsOffWithTheHintButton() = capture("hint_off", off)

    @Test
    fun delayedBeforeTheHint() = capture("hint_delayed_before", off.copy(hintLevel = HintLevel.DELAYED))

    @Test
    fun delayedAfterTheHint() =
        capture("hint_delayed_after", off.copy(hintLevel = HintLevel.DELAYED, hintVisible = true))

    private val timed = start.copy(rung = TempoRung.P70, doneRungs = setOf(TempoRung.P60))

    @Test
    fun timedRungReady() = capture("timed_ready", timed)

    @Test
    fun guidedWaitPreparesTheFirstTimedRung() =
        capture(
            "guided_wait_passed",
            start.copy(rung = TempoRung.P60, phase = RunPhase.PREPARED),
            preparedPedalHint = true,
        )

    @Test
    fun guidedRepairLoopPrepared() =
        capture(
            "guided_repair_slips",
            start.copy(
                rung = TempoRung.P70,
                phase = RunPhase.PREPARED,
                repair = RepairBanner.Slips(BarRange(5, 6), 70),
            ),
            preparedPedalHint = true,
        )

    @Test
    fun guidedRepairWholePhrasePrepared() =
        capture(
            "guided_repair_whole",
            start.copy(
                rung = TempoRung.P85,
                phase = RunPhase.PREPARED,
                repair = RepairBanner.WholePiece(BarRange(5, 6), 85),
            ),
        )

    @Test
    fun guidedRepairStuckCard() =
        capture("guided_repair_stuck", timed.copy(stuck = StuckCard(TempoRung.P60, "attempt-3", Band.GOOD)))

    @Test
    fun tapCueBeforeFirstTimedTake() = capture("tap_cue", timed.copy(tap = TapPhase.Cue()))

    @Test
    fun tapHoldCueBeforeFirstTimedTake() = capture("tap_hold_cue", timed.copy(tap = TapPhase.Cue(hold = true)))

    @Test
    fun syllableRowInFourFour() {
        val anchor = 4_000_000_000L
        val fourFour =
            Passage(
                id = "test:tap-4-4",
                title = "Tap 4/4",
                steps = NoteText.parse("C4q D4q E4e F4e G4q | C4w", TimeSignature(4, 4)),
                timeSignature = TimeSignature(4, 4),
                tempoBpm = 80,
                rights = TEST_RIGHTS,
            )
        capture(
            "tap_syllables_4_4",
            PracticeState.start(fourFour).copy(
                rung = TempoRung.P100,
                phase = RunPhase.PLAYING,
                beat = 1,
                anchorNanos = anchor,
                quarterBpm = 80,
                positionTicks = 0.0,
                tap = TapPhase.Tapping(),
            ),
            nowNanos = { anchor },
        )
    }

    @Test
    fun syllableRowInSixEight() {
        val anchor = 4_000_000_000L
        val sixEight =
            Passage(
                id = "test:tap-6-8",
                title = "Tap 6/8",
                steps = NoteText.parse("C4e D4e E4e G4e F4e E4e | C4q. D4q.", TimeSignature(6, 8)),
                timeSignature = TimeSignature(6, 8),
                tempoBpm = 80,
                rights = TEST_RIGHTS,
            )
        capture(
            "tap_syllables_6_8",
            PracticeState.start(sixEight).copy(
                rung = TempoRung.P100,
                phase = RunPhase.PLAYING,
                beat = 1,
                anchorNanos = anchor,
                quarterBpm = 80,
                positionTicks = 0.0,
                tap = TapPhase.Tapping(),
            ),
            nowNanos = { anchor },
        )
    }

    @Test
    fun tapSlipsAfterUntidyTapRun() =
        capture(
            "tap_slips",
            timed.copy(
                phase = RunPhase.FINISHED,
                tap = TapPhase.Slips(firstTimingOff = TapTimingOff(0, 180), missed = 1, extrasInRest = 1),
            ),
        )

    @Test
    fun climbBannerAfterACleanRun() =
        capture("climb_up", timed.copy(stripEligible = true, climb = ClimbBanner(ClimbStep.Up(TempoRung.P85), 68)))

    @Test
    fun climbBannerAfterOneCleanRun() =
        capture(
            "climb_again",
            timed.copy(stripEligible = true, climb = ClimbBanner(ClimbStep.Again(TempoRung.P70, 1), 56)),
        )

    @Test
    fun goalStripCompact() =
        capture("goal_strip_compact", timed.copy(stripEligible = true, climbedFrom = setOf(TempoRung.WAIT)))

    @Test
    fun goalStripFixInFull() {
        val loop = SpotLoopState(BarRange(1, 2), TempoRung.P70, auto = true)
        capture(
            "goal_strip_fix",
            timed.copy(
                stripEligible = true,
                rung = TempoRung.WAIT,
                spotLoop = loop,
                climb = ClimbBanner(ClimbStep.FixSpot(loop.bars, TempoRung.WAIT), null),
            ),
        )
    }

    @Test
    fun countInShowsTheNumeralTwo() =
        capture("count_in", timed.copy(phase = RunPhase.COUNT_IN, beat = 3, countInLeft = 2))

    @Test
    fun playingWithOneTimingOffMark() =
        capture(
            "timed_playing",
            timed.copy(
                phase = RunPhase.PLAYING,
                beat = 2,
                currentStep = 1,
                steps =
                    start.steps.mapIndexed { i, step ->
                        step.copy(status = if (i == 1) StepStatus.WAITING else StepStatus.UPCOMING)
                    },
                liveMarks =
                    mapOf(
                        ScoreNoteRef(0, MidiNote(60)) to LiveMark.TimingOff(92),
                    ),
                keysDown = setOf(MidiNote(60)),
                flash = KeyFlash(MidiNote(60), correct = true, deviationMs = 92),
                lastKey = KeyFlash(MidiNote(60), correct = true, deviationMs = 92),
            ),
        )

    @Test
    fun modeSwitchInPracticeAtATimedRung() = capture("mode_practice", timed)

    @Test
    fun performTakeMidRunWithNeutralKeys() =
        capture(
            "perform_playing",
            timed.copy(
                mode = RunMode.PERFORM,
                hintVisible = false,
                phase = RunPhase.PLAYING,
                beat = 2,
                currentStep = 1,
                steps =
                    start.steps.mapIndexed { i, step ->
                        step.copy(status = if (i == 1) StepStatus.WAITING else StepStatus.UPCOMING)
                    },
                keysDown = setOf(MidiNote(60), f4),
            ),
        )

    private val memoryTimed =
        timed.copy(
            rung = TempoRung.P60,
            mode = RunMode.MEMORY,
            hintVisible = false,
            memoryOpen = true,
        )

    @Test
    fun memoryUnavailableUntilACleanRun() = capture("memory_disabled", start.copy(memoryOpen = false))

    @Test
    fun memoryMidRunShowsOnlyTheNotesAlreadyPlayed() =
        capture(
            "memory_playing",
            memoryTimed.copy(
                phase = RunPhase.PLAYING,
                beat = 1,
                anchorNanos = 4_000_000_000L,
                quarterBpm = 48,
                positionTicks = 192.0,
                currentStep = 0,
                steps = start.steps.map { it.copy(status = StepStatus.UPCOMING) },
                liveMarks = mapOf(ScoreNoteRef(0, MidiNote(60)) to LiveMark.Correct),
                keysDown = setOf(MidiNote(60)),
                lastKey = KeyFlash(MidiNote(60), correct = true),
            ),
            nowNanos = { 4_250_000_000L },
        )

    @Test
    fun memoryInWaitModeAfterOneNoteWithAWrongKeyGrey() =
        capture(
            "memory_wait",
            start.copy(
                mode = RunMode.MEMORY,
                memoryOpen = true,
                hintVisible = false,
                steps =
                    start.steps.mapIndexed { i, step ->
                        step.copy(status = listOf(StepStatus.DONE, StepStatus.WAITING, StepStatus.UPCOMING)[i])
                    },
                currentStep = 1,
                keysDown = setOf(f4),
                liveMarks = mapOf(ScoreNoteRef(0, MidiNote(60)) to LiveMark.Correct),
                wrongKeys = setOf(f4),
                flash = KeyFlash(f4, correct = false),
                lastKey = KeyFlash(f4, correct = false),
            ),
        )

    @Test
    fun memoryStuckOffersPractice() =
        capture(
            "memory_stuck",
            start.copy(mode = RunMode.MEMORY, memoryOpen = true, hintVisible = false, memoryStuck = true),
        )

    private val loop = start.copy(spotLoop = SpotLoopState(BarRange(5, 6), fullRung = TempoRung.P85))

    @Test
    fun spotLoopRunningAfterANotCleanLoop() =
        capture(
            "spot_loop",
            loop.copy(
                spotLoop =
                    loop.spotLoop?.copy(
                        lastLoop = LoopResult(clean = false, wrongNotes = 2, incompleteChords = 0),
                    ),
            ),
        )

    @Test
    fun spotLoopBarsAreClean() =
        capture(
            "spot_loop_clean",
            loop.copy(
                steps = start.steps.map { it.copy(status = StepStatus.DONE) },
                currentStep = start.steps.lastIndex,
                spotLoop =
                    loop.spotLoop?.copy(
                        cleanLoops = 2,
                        offerFull = true,
                        lastLoop = LoopResult(clean = true, wrongNotes = 0, incompleteChords = 0),
                    ),
            ),
        )

    @Test
    fun disconnected() = capture("disconnected", start.copy(connection = PracticeConnection.DISCONNECTED))

    private val away = MidiDevice("usb:Roland/FP-30X", "FP-30X")

    @Test
    fun reconnecting() =
        capture(
            "reconnecting",
            start.copy(connection = PracticeConnection.RECOVERING, recovery = Recovery(away, offerPianos = false)),
        )

    @Test
    fun reconnectingOffersPianos() =
        capture(
            "reconnecting_open_pianos",
            start.copy(connection = PracticeConnection.RECOVERING, recovery = Recovery(away, offerPianos = true)),
        )

    @Test
    fun pianoIsBackPrepared() =
        capture(
            "piano_back",
            start.copy(
                rung = TempoRung.P70,
                phase = RunPhase.PREPARED,
                repair = RepairBanner.PianoBack("FP-30X", 70),
            ),
            preparedPedalHint = true,
        )

    @Test
    fun saveFailed() =
        capture(
            "save_failed",
            start.copy(
                steps = start.steps.map { it.copy(status = StepStatus.DONE) },
                currentStep = start.steps.lastIndex,
                saveFailed = true,
            ),
        )

    private val longPassage = Curriculum.passage("builtin:ode-to-joy-held-bass")!!

    @OptIn(ExperimentalTestApi::class)
    private fun captureStillTimed(
        name: String,
        state: PracticeState,
        times: List<Long>,
    ) {
        for (dark in listOf(false, true)) {
            val theme = if (dark) "dark" else "light"
            runComposeUiTest {
                var now by mutableLongStateOf(times.first())
                setContent {
                    PianoAnchorTheme(darkTheme = dark) {
                        PracticeScreen(
                            state,
                            {},
                            {},
                            {},
                            {},
                            {},
                            reduceMotion = true,
                            nowNanos = { now },
                        )
                    }
                }
                waitForIdle()
                onNodeWithTag(SCROLLING_STAFF_TAG).captureToImage()
                times.drop(1).forEach { next ->
                    now = next
                    waitForIdle()
                    onNodeWithTag(SCROLLING_STAFF_TAG).captureToImage()
                }
                onRoot().captureRoboImage("screenshots/PracticeScreen_${name}_$theme.png")
            }
        }
    }

    @Test
    fun stillStaffMidPage() {
        val anchor = 4_000_000_000L
        // 100% of Ode to Joy (66 BPM): 3.3 beats fit right of lineX. From the 4-beat lead-in, beat 4 turns once and
        // beat 2 (step 1) sits mid-page.
        val timedStill =
            PracticeState.start(longPassage).copy(
                rung = TempoRung.P100,
                phase = RunPhase.PLAYING,
                beat = 2,
                anchorNanos = anchor,
                quarterBpm = longPassage.tempoBpm,
                positionTicks = 960.0,
                currentStep = 1,
                steps =
                    longPassage.steps.mapIndexed { i, step ->
                        stepView(step.pitches, i, current = 1)
                    },
            )
        val beatNanos = 60_000_000_000L / longPassage.tempoBpm
        captureStillTimed(
            "still_mid_page",
            timedStill,
            listOf(anchor - 4 * beatNanos, anchor - beatNanos, anchor + beatNanos),
        )
    }

    @Test
    fun stillStaffRightAfterATurn() {
        val anchor = 4_000_000_000L
        val afterTurn =
            PracticeState.start(longPassage).copy(
                rung = TempoRung.P100,
                phase = RunPhase.PLAYING,
                beat = 3,
                anchorNanos = anchor,
                quarterBpm = longPassage.tempoBpm,
                positionTicks = 1920.0,
                currentStep = 2,
                steps =
                    longPassage.steps.mapIndexed { i, step ->
                        stepView(step.pitches, i, current = 2)
                    },
            )
        val beatNanos = 60_000_000_000L / longPassage.tempoBpm
        captureStillTimed(
            "still_after_turn",
            afterTurn,
            listOf(anchor - 4 * beatNanos, anchor - beatNanos, anchor + beatNanos, anchor + 2 * beatNanos),
        )
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun stillStaffInWait() {
        val afterStep0 =
            start.copy(
                currentStep = 1,
                steps =
                    start.steps.mapIndexed { i, step ->
                        step.copy(status = listOf(StepStatus.DONE, StepStatus.WAITING, StepStatus.UPCOMING)[i])
                    },
            )
        for (dark in listOf(false, true)) {
            val theme = if (dark) "dark" else "light"
            runComposeUiTest {
                var shown by mutableStateOf(start)
                setContent {
                    PianoAnchorTheme(darkTheme = dark) {
                        PracticeScreen(shown, {}, {}, {}, {}, {}, reduceMotion = true)
                    }
                }
                waitForIdle()
                onNodeWithTag(SCROLLING_STAFF_TAG).captureToImage()
                shown = afterStep0
                waitForIdle()
                onRoot().captureRoboImage("screenshots/PracticeScreen_still_wait_$theme.png")
            }
        }
    }
}

private fun stepView(
    pitches: Set<pianoanchor.core.model.MidiNote>,
    index: Int,
    current: Int,
): StepView =
    StepView(
        notes = pitches,
        status =
            when {
                index < current -> StepStatus.DONE
                index == current -> StepStatus.WAITING
                else -> StepStatus.UPCOMING
            },
    )

/** Android API level the Robolectric tests run with (the newest Robolectric supports). */
internal const val SDK = 36

/** Tick 0 of the lane screenshots sounds 10 s after the frame clock's 0, so the frame sits inside the lead-in. */
private const val LANE_ANCHOR = 10_000_000_000L
