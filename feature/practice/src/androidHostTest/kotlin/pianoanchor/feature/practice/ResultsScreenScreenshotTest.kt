package pianoanchor.feature.practice

import androidx.compose.material3.Text
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import pianoanchor.core.model.Band
import pianoanchor.core.model.BarRange
import pianoanchor.core.model.RunMode
import pianoanchor.engine.content.Curriculum
import pianoanchor.engine.content.Skills
import pianoanchor.engine.grading.NoteValue
import pianoanchor.engine.grading.Observation
import pianoanchor.engine.grading.ResultsWords
import pianoanchor.engine.grading.Tip
import pianoanchor.engine.guidance.BarHeatEntry
import pianoanchor.engine.guidance.BarHeatMap
import pianoanchor.engine.guidance.HeatLevel
import pianoanchor.engine.lesson.EntrySlip
import pianoanchor.engine.lesson.RestEntry
import pianoanchor.engine.matcher.TempoRung
import pianoanchor.ui.shell.PianoAnchorTheme

/**
 * Golden screenshots of the results screen in light and dark, on the mock's landscape phone (915×412 dp).
 * `./gradlew :feature:practice:recordRoborazziAndroidHostTest` rewrites them under `feature/practice/screenshots/`;
 * fastCheck verifies them.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [SDK], qualifiers = "w915dp-h412dp-land-xxhdpi")
class ResultsScreenScreenshotTest {
    private val clean =
        ResultsState.Ready(
            passageTitle = "C-D-E",
            runNumber = 3,
            band = Band.CLEAN,
            correctSteps = 3,
            stepCount = 3,
            wrongNotes = 0,
            incompleteChords = 0,
        )

    private val wrongNotes = ResultsWords(listOf(Observation.WRONG_NOTES), Tip.SLOW_DOWN)

    private fun capture(
        name: String,
        state: ResultsState,
        fromLesson: Boolean = false,
        pedalHint: Boolean = false,
        detailsOpen: Boolean = false,
        inSession: Boolean = false,
    ) {
        for (dark in listOf(false, true)) {
            val theme = if (dark) "dark" else "light"
            captureRoboImage("screenshots/ResultsScreen_${name}_$theme.png") {
                PianoAnchorTheme(darkTheme = dark) {
                    ResultsScreen(
                        state,
                        onBack = {},
                        onTryAgain = {},
                        onRetry = {},
                        onFinishLesson = if (fromLesson) ({}) else null,
                        pedalHint = pedalHint,
                        detailsOpen = detailsOpen,
                        onContinue = if (inSession) ({}) else null,
                        sessionStrip = if (inSession) ({ Text("Next: Practise · in 7") }) else null,
                    )
                }
            }
        }
    }

    private val restCheck =
        clean.copy(
            band = Band.KEEP_PRACTISING,
            tempoBpm = 70,
            mode = RunMode.PERFORM,
            rung = TempoRung.P70,
            words = ResultsWords(listOf(Observation.WRONG_NOTES), null),
            wrongNotes = 1,
            check =
                CheckOutcome(
                    Skills.GRAND_STAFF_TURNS_RESTS.id,
                    RestEntry(2, EntrySlip.EARLY),
                    aided = false,
                    counted = false,
                    takesLeft = true,
                ),
        )

    @Test
    fun restCheckEarlyEntry() = capture("rest_check_early", restCheck, inSession = true)

    @Test
    fun restCheckClean() =
        capture(
            "rest_check_clean",
            restCheck.copy(
                band = Band.CLEAN,
                wrongNotes = 0,
                words = ResultsWords(listOf(Observation.CLEAN), null),
                check = restCheck.check?.copy(slip = null, counted = true),
            ),
            inSession = true,
        )

    @Test
    fun resultsInSession() = capture("in_session", clean, inSession = true)

    @Test
    fun everyNoteRight() = capture("clean", clean)

    @Test
    fun cleanWithNextTempo() =
        capture("next_tempo", clean.copy(tempoBpm = 48, rung = TempoRung.P60, nextRung = TempoRung.P70))

    @Test
    fun slipsWithSlowerAndLoop() =
        capture(
            "slower",
            clean.copy(
                band = Band.KEEP_PRACTISING,
                tempoBpm = 56,
                rung = TempoRung.P70,
                slowerRung = TempoRung.P60,
                spot = BarRange(2, 3),
                wrongNotes = 3,
                words = wrongNotes,
            ),
        )

    @Test
    fun fourButtonsWithDetailsOpen() =
        capture(
            "four_buttons",
            clean.copy(
                band = Band.KEEP_PRACTISING,
                tempoBpm = 56,
                rung = TempoRung.P70,
                slowerRung = TempoRung.P60,
                nextRung = TempoRung.P85,
                spot = BarRange(2, 3),
                wrongNotes = 3,
                words = wrongNotes,
            ),
            detailsOpen = true,
        )

    @Test
    fun ladderDone() =
        capture(
            "ladder_done",
            clean.copy(
                tempoBpm = 80,
                rung = TempoRung.P100,
                ladderDone = true,
                words = ResultsWords(listOf(Observation.CLEAN), null),
            ),
        )

    @Test
    fun sightReadingLevelUp() =
        capture(
            "sight_level_up",
            clean.copy(
                passageTitle = "Sight-reading level 2",
                runNumber = null,
                words = ResultsWords(listOf(Observation.CLEAN), tip = null),
                sight = SightOutcome(level = 2, change = SightChange.UP, newLevel = 3),
            ),
        )

    @Test
    fun lessonPassed() = capture("lesson_passed", clean.copy(lesson = LessonResult.PASSED), fromLesson = true)

    @Test
    fun cleanWithHints() = capture("clean_with_hints", clean.copy(lesson = LessonResult.CLEAN_WITH_HINTS))

    @Test
    fun finishLessonAfterACleanRun() = capture("finish_lesson", clean, fromLesson = true)

    @Test
    fun withThePedalHint() = capture("pedal_hint", clean, pedalHint = true)

    @Test
    fun pedalMissed() = capture("pedal_missed", clean.copy(pedalMissed = true))

    @Test
    fun oneWrongNote() = capture("good", clean.copy(band = Band.GOOD, wrongNotes = 1, words = wrongNotes))

    @Test
    fun keepPractising() =
        capture(
            "keep_practising",
            clean.copy(band = Band.KEEP_PRACTISING, wrongNotes = 2, incompleteChords = 1, words = wrongNotes),
        )

    @Test
    fun timedRunWithAllFourTiles() =
        capture(
            "timed",
            clean.copy(
                tempoBpm = 72,
                timing = TimingTile(31, TimingWorst(late = true, noteNumber = 6)),
                length = LengthTile(86, LengthWorst(tooLong = false, noteNumber = 3, value = NoteValue.HALF)),
                hesitation = HesitationTile(0, null),
            ),
        )

    @Test
    fun performedRun() =
        capture(
            "performed",
            clean.copy(
                tempoBpm = 72,
                mode = RunMode.PERFORM,
                timing = TimingTile(31, TimingWorst(late = true, noteNumber = 6)),
                length = LengthTile(86, LengthWorst(tooLong = false, noteNumber = 3, value = NoteValue.HALF)),
                hesitation = HesitationTile(0, null),
            ),
        )

    @Test
    fun waitRunWithAHesitation() =
        capture("wait_hesitation", clean.copy(hesitation = HesitationTile(1, Pause(14, "D4"))))

    @Test
    fun offeringASpotLoop() =
        capture(
            "spot_loop",
            clean.copy(band = Band.GOOD, wrongNotes = 2, spot = BarRange(5, 6)),
        )

    private val ode = checkNotNull(Curriculum.passage("builtin:go-tell-aunt-rhody"))

    private val bars = ode.steps.last().onsetTicks / ode.timeSignature.barTicks + 1

    private fun heatState(
        runs: Int,
        levels: List<HeatLevel>,
        worst: Int?,
    ) = clean.copy(
        band = Band.GOOD,
        wrongNotes = 3,
        words = wrongNotes,
        heat =
            ResultsHeat(
                ode,
                BarHeatMap(
                    levels.mapIndexed { bar, level -> BarHeatEntry(bar, level.ordinal * 0.2, level) },
                    runs,
                    worst,
                ),
            ),
    )

    private val levels =
        List(bars) { HeatLevel.NONE }.toMutableList().also {
            it[2] = HeatLevel.SOME
            it[4] = HeatLevel.MANY
        }

    @Test
    fun heatOverTheLastRuns() = capture("heat", heatState(5, levels, worst = 4), detailsOpen = true)

    @Test
    fun heatWithNoBarStandingOut() =
        capture("heat_none", heatState(3, List(bars) { HeatLevel.NONE }, worst = null), detailsOpen = true)

    @Test
    fun heatOverOneRun() = capture("heat_one_run", heatState(1, levels, worst = 4), detailsOpen = true)

    @Test
    fun notFound() = capture("not_found", ResultsState.NotFound)

    @Test
    fun unavailable() = capture("unavailable", ResultsState.Unavailable)
}
