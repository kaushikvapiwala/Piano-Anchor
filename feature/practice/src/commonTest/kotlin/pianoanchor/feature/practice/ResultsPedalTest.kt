package pianoanchor.feature.practice

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import pianoanchor.core.model.Attempt
import pianoanchor.core.model.Band
import pianoanchor.core.model.BarRange
import pianoanchor.core.model.Instrument
import pianoanchor.core.model.Passage
import pianoanchor.core.model.PedalSpan
import pianoanchor.core.model.RunMode
import pianoanchor.engine.content.Curriculum
import pianoanchor.engine.content.Passages
import pianoanchor.engine.learner.LearnerModel
import pianoanchor.engine.matcher.TempoRung
import pianoanchor.testing.FakeAttemptRepository
import pianoanchor.testing.FakeInstrumentRepository
import pianoanchor.testing.FakeLearnerRepository
import pianoanchor.testing.FakePiano
import pianoanchor.testing.FakeSettingsRepository
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Instant

/** The sustain pedal as "continue" on the results. */
@OptIn(ExperimentalCoroutinesApi::class)
class ResultsPedalTest {
    private val dispatcher = StandardTestDispatcher()
    private val piano = FakePiano()
    private val instruments = FakeInstrumentRepository()
    private val attempts = FakeAttemptRepository()
    private val settings = FakeSettingsRepository()
    private val learner = LearnerModel(Curriculum.graph, FakeLearnerRepository())

    @BeforeTest
    fun setUp() = Dispatchers.setMain(dispatcher)

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private fun attempt(id: String) =
        Attempt(
            id = id,
            passageId = Passages.CDE.id,
            deviceId = "usb-1",
            startedAt = Instant.fromEpochSeconds(100),
            durationNanos = 2_000_000_000,
            stepCount = 3,
            wrongNotes = 0,
            incompleteChords = 0,
            accuracy = 1.0,
            band = Band.CLEAN,
            events = emptyList(),
            tempoBpm = null,
            playedNotes = emptyList(),
        )

    private suspend fun TestScope.results(
        id: String,
        vararg saved: Attempt,
        passageOf: (String) -> Passage? = { Curriculum.passage(it) },
    ): ResultsViewModel {
        saved.forEach { attempts.save(it) }
        return ResultsViewModel(
            id,
            TempoRung.WAIT,
            attempts,
            settings,
            learner,
            instruments,
            piano.device,
            piano,
            dispatcher,
            passageOf,
        ).also { runCurrent() }
    }

    private fun TestScope.tapPedal() {
        piano.play(byteArrayOf(0xB0.toByte(), 64, 127))
        piano.play(byteArrayOf(0xB0.toByte(), 64, 0))
        runCurrent()
    }

    private fun TestScope.collectContinues(vm: ResultsViewModel): MutableList<Unit> {
        val taps = mutableListOf<Unit>()
        backgroundScope.launch(dispatcher) { vm.pedalContinues.collect { taps += it } }
        runCurrent()
        return taps
    }

    private val grace = checkNotNull(Curriculum.passage("builtin:ringing-chords"))
    private val amazingGrace = checkNotNull(Curriculum.passage("builtin:amazing-grace"))

    private fun pedalRun(
        presses: Int,
        passageId: String = grace.id,
        tempoBpm: Int? = null,
        hintShown: Boolean = false,
        band: Band = Band.CLEAN,
        mode: RunMode = RunMode.PRACTICE,
    ) = attempt("a-1").copy(
        mode = mode,
        passageId = passageId,
        pedalPresses = presses,
        tempoBpm = tempoBpm,
        hintShown = hintShown,
        band = band,
    )

    private suspend fun TestScope.pedalMissed(
        run: Attempt,
        vararg earlier: Attempt,
    ): Boolean {
        val vm = results("a-1", *earlier, run)
        val state = vm.state.value as ResultsState.Ready
        vm.releasePiano()
        return state.pedalMissed
    }

    @Test
    fun aCleanWaitRunOfAPedalConceptWithNoPressesShowsThePedalLine() =
        runTest(dispatcher) { assertTrue(pedalMissed(pedalRun(presses = 0))) }

    @Test
    fun enoughPressesShowNoPedalLine() =
        runTest(dispatcher) { assertFalse(pedalMissed(pedalRun(presses = grace.pedal.size))) }

    @Test
    fun aPassageWithoutMarksShowsNoPedalLine() =
        runTest(dispatcher) { assertFalse(pedalMissed(pedalRun(presses = 0, passageId = Passages.CDE.id))) }

    @Test
    fun aTimedRunShowsNoPedalLine() =
        runTest(dispatcher) { assertFalse(pedalMissed(pedalRun(presses = 0, tempoBpm = TIMED_BPM))) }

    @Test
    fun aHintedRunShowsNoPedalLine() =
        runTest(dispatcher) { assertFalse(pedalMissed(pedalRun(presses = 0, hintShown = true))) }

    @Test
    fun aRunThatIsNotCleanShowsNoPedalLine() =
        runTest(dispatcher) { assertFalse(pedalMissed(pedalRun(presses = 0, band = Band.GOOD))) }

    @Test
    fun aSpotLoopShowsNoPedalLine() =
        runTest(dispatcher) {
            assertFalse(pedalMissed(pedalRun(presses = 0).copy(spot = BarRange(1, 2))))
        }

    @Test
    fun aMemoryRunShowsNoPedalLine() =
        runTest(dispatcher) { assertFalse(pedalMissed(pedalRun(presses = 0, mode = RunMode.MEMORY))) }

    @Test
    fun aTapRunShowsNoPedalLine() =
        runTest(dispatcher) { assertFalse(pedalMissed(pedalRun(presses = 0, mode = RunMode.TAP))) }

    @Test
    fun aTapHoldRunShowsNoPedalLine() =
        runTest(dispatcher) { assertFalse(pedalMissed(pedalRun(presses = 0, mode = RunMode.TAP_HOLD))) }

    @Test
    fun aSightReadingExerciseShowsNoPedalLine() =
        runTest(dispatcher) {
            assertFalse(pedalMissed(pedalRun(presses = 0, passageId = "sight:13:1")))
        }

    @Test
    fun aPianoSetToNoPedalShowsNoPedalLine() =
        runTest(dispatcher) {
            val seen = Instant.fromEpochSeconds(1)
            instruments.upsert(Instrument(piano.device.id, "Piano", null, seen, seen))
            instruments.setSustainPedal(piano.device.id, false, seen)

            assertFalse(pedalMissed(pedalRun(presses = 0)))
        }

    @Test
    fun aConceptAlreadyPassedShowsNoPedalLine() =
        runTest(dispatcher) {
            val passed = pedalRun(presses = grace.pedal.size).copy(id = "a-0", startedAt = Instant.fromEpochSeconds(50))

            assertFalse(pedalMissed(pedalRun(presses = 0), passed))
        }

    @Test
    fun aRunThatSaysLessonPassedNeverAlsoAsksForThePedal() =
        runTest(dispatcher) {
            // Amazing Grace without the pedal passes the legato song, so Results say so and leave the pedal line out.
            assertFalse(pedalMissed(pedalRun(presses = 0, passageId = amazingGrace.id)))
        }

    @Test
    fun aPedalTapOnTheResultsAsksToContinueOnce() =
        runTest(dispatcher) {
            val vm = results("a-1", attempt("a-1"))
            val taps = collectContinues(vm)
            assertTrue(vm.pedalHint.value)

            tapPedal()
            tapPedal()

            assertEquals(1, taps.size)
            vm.releasePiano()
        }

    @Test
    fun theHintWaitsUntilThePianoIsOpen() =
        runTest(dispatcher) {
            piano.openDelayMs = OPEN_MS
            val vm = results("a-1", attempt("a-1"))
            assertFalse(vm.pedalHint.value)

            advanceTimeBy(OPEN_MS + 1)
            runCurrent()

            assertTrue(vm.pedalHint.value)
            vm.releasePiano()
        }

    @Test
    fun `hint clears on drop and returns after the link is back`() =
        runTest(dispatcher) {
            val vm = results("a-1", attempt("a-1"))
            assertTrue(vm.pedalHint.value)

            piano.loseLink()
            runCurrent()
            assertFalse(vm.pedalHint.value)

            piano.resumeLink()
            runCurrent()
            assertTrue(vm.pedalHint.value)
            vm.releasePiano()
        }

    @Test
    fun theResultsIgnoreThePedalWithTheSettingOff() =
        runTest(dispatcher) {
            settings.update { it.copy(pedalControlOn = false) }
            val vm = results("a-1", attempt("a-1"))
            val taps = collectContinues(vm)

            tapPedal()

            assertTrue(taps.isEmpty())
            assertFalse(vm.pedalHint.value)
            vm.releasePiano()
        }

    @Test
    fun noPedalHintWhileTheResultsAreNotShown() =
        runTest(dispatcher) {
            val vm = results("missing")
            val taps = collectContinues(vm)

            tapPedal()

            assertTrue(taps.isEmpty())
            assertFalse(vm.pedalHint.value)
            vm.releasePiano()
        }

    @Test
    fun anUnreadableSettingLeavesThePedalOff() =
        runTest(dispatcher) {
            settings.failing = true
            val vm = results("a-1", attempt("a-1"))

            tapPedal()

            assertFalse(vm.pedalHint.value)
            vm.releasePiano()
        }

    @Test
    fun theFirstTapAfterALinkDropActs() =
        runTest(dispatcher) {
            val vm = results("a-1", attempt("a-1"))
            val taps = collectContinues(vm)

            piano.dropLink() // LinkResumed, then InputOpened: the hint stays and the next tap acts
            runCurrent()
            assertTrue(vm.pedalHint.value)
            tapPedal()

            assertEquals(1, taps.size)
            vm.releasePiano()
        }

    @Test
    fun aPianoThatGoesAwayTakesThePedalHintWithIt() =
        runTest(dispatcher) {
            val vm = results("a-1", attempt("a-1"))
            assertTrue(vm.pedalHint.value)

            piano.unplug()
            runCurrent()

            assertFalse(vm.pedalHint.value)
            vm.releasePiano()
        }

    @Test
    fun aPianoThatIsAlreadyGoneHasNoPedalControl() =
        runTest(dispatcher) {
            piano.unplug()
            val vm = results("a-1", attempt("a-1"))

            assertFalse(vm.pedalHint.value)
            vm.releasePiano()
        }

    @Test
    fun releasingThePianoClosesTheReader() =
        runTest(dispatcher) {
            val vm = results("a-1", attempt("a-1"))
            val taps = collectContinues(vm)
            vm.releasePiano()

            tapPedal()

            assertTrue(taps.isEmpty())
            assertFalse(vm.pedalHint.value)
        }

    @Test
    fun aPassageWithPedalMarksIgnoresThePedalTap() =
        runTest(dispatcher) {
            val marked = Passages.CDE.copy(pedal = listOf(PedalSpan(0, 3840)))
            val vm = results("a-1", attempt("a-1"), passageOf = { marked })
            val taps = collectContinues(vm)

            tapPedal()

            assertTrue(taps.isEmpty())
            assertFalse(vm.pedalHint.value)
            vm.releasePiano()
        }
}

private const val TIMED_BPM = 72

private const val OPEN_MS = 50L
