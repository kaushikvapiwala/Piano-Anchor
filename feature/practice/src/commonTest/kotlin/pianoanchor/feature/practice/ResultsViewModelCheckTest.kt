package pianoanchor.feature.practice

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.LocalDate
import pianoanchor.core.model.Attempt
import pianoanchor.core.model.AttemptSummary
import pianoanchor.core.model.Band
import pianoanchor.core.model.BarRange
import pianoanchor.core.model.PlayedNote
import pianoanchor.core.model.RunMode
import pianoanchor.core.model.StorageUnavailableException
import pianoanchor.core.model.Strictness
import pianoanchor.core.ports.AttemptRepositoryPort
import pianoanchor.engine.analysis.PerformanceAnalyser
import pianoanchor.engine.analysis.TempoReference
import pianoanchor.engine.content.Curriculum
import pianoanchor.engine.content.Skills
import pianoanchor.engine.learner.LearnerModel
import pianoanchor.engine.lesson.EntrySlip
import pianoanchor.engine.lesson.RestEntries
import pianoanchor.engine.lesson.SkillCheckGenerator
import pianoanchor.engine.matcher.RunTimebase
import pianoanchor.engine.matcher.TempoRung
import pianoanchor.engine.profile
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
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

private const val EARLY_NANOS = 200_000_000L

/** What Results say about a later-day rest check (`ResultsState.Ready.check`). */
@OptIn(ExperimentalCoroutinesApi::class)
class ResultsViewModelCheckTest {
    private val dispatcher = StandardTestDispatcher()
    private val piano = FakePiano()
    private val attempts = FakeAttemptRepository()
    private val skill = Skills.GRAND_STAFF_TURNS_RESTS.id
    private val day = LocalDate(2026, 12, 2)
    private val passage = checkNotNull(SkillCheckGenerator.passage(skill, day))
    private val bpm = checkNotNull(TempoRung.P70.bpm(passage))

    @BeforeTest
    fun setUp() = Dispatchers.setMain(dispatcher)

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    /** Every step played on time except step [shifted], [shift] nanoseconds off, and step [missed], not played. */
    private fun notes(
        shifted: Int? = null,
        shift: Long = 0,
        missed: Int? = null,
    ): List<PlayedNote> {
        val base = RunTimebase(passage.timeSignature, bpm, 0, countInBars = 0)
        return passage.steps.withIndex().filter { it.index != missed }.flatMap { (i, step) ->
            val down = base.nanosAt(step.onsetTicks) + if (i == shifted) shift else 0L
            val up = down + HELD_NANOS
            step.pitches.map { PlayedNote(it, 70, down, up, up) }
        }
    }

    private fun attempt(
        id: String,
        played: List<PlayedNote> = notes(),
        band: Band = Band.CLEAN,
        hintShown: Boolean = false,
        startedAt: String = "2026-12-02T09:00:00Z",
        spot: BarRange? = null,
    ) = Attempt(
        id = id,
        passageId = passage.id,
        deviceId = "usb-1",
        startedAt = Instant.parse(startedAt),
        durationNanos = 20_000_000_000,
        stepCount = passage.steps.size,
        wrongNotes = 0,
        incompleteChords = 0,
        accuracy = 1.0,
        band = band,
        events = emptyList(),
        tempoBpm = bpm,
        playedNotes = played,
        mode = RunMode.PERFORM,
        hintShown = hintShown,
        spot = spot,
    )

    private suspend fun TestScope.results(vararg saved: Attempt): ResultsViewModel {
        saved.forEach { attempts.save(it) }
        val learner = LearnerModel(Curriculum.graph, FakeLearnerRepository())
        return ResultsViewModel(
            saved.last().id,
            TempoRung.P70,
            attempts,
            FakeSettingsRepository(),
            learner,
            FakeInstrumentRepository(),
            piano.device,
            piano,
            dispatcher,
        ).also { runCurrent() }
    }

    private fun ResultsViewModel.ready() = assertIs<ResultsState.Ready>(state.value)

    /** The step whose [shift] (or absence) makes the first rest-entry slip of [expected] kind. */
    private fun slipStep(
        expected: EntrySlip,
        shift: Long = 0,
    ): Int =
        passage.steps.indices.first { i ->
            val played = if (expected == EntrySlip.MISSED) notes(missed = i) else notes(i, shift)
            val analysis =
                PerformanceAnalyser.analyse(
                    passage,
                    played,
                    TempoReference.Target(bpm, 0),
                    Strictness.STANDARD.profile(),
                )
            RestEntries.firstSlip(passage, analysis)?.slip == expected
        }

    @Test
    fun `an early entry after the rest names bar and slip`() =
        runTest(dispatcher) {
            val step = slipStep(EntrySlip.EARLY, -EARLY_NANOS)
            val vm = results(attempt("early", notes(step, -EARLY_NANOS), Band.KEEP_PRACTISING))

            val check = assertNotNull(vm.ready().check)
            assertEquals(skill, check.skillId)
            val slip = assertNotNull(check.slip)
            assertEquals(EntrySlip.EARLY, slip.slip)
            assertEquals(passage.steps[step].onsetTicks / passage.timeSignature.barTicks + 1, slip.bar)
            assertFalse(check.counted)
        }

    @Test
    fun `a missed entry after the rest is named too`() =
        runTest(dispatcher) {
            val step = slipStep(EntrySlip.MISSED)
            val vm = results(attempt("missed", notes(missed = step), Band.KEEP_PRACTISING))

            assertEquals(
                EntrySlip.MISSED,
                vm
                    .ready()
                    .check
                    ?.slip
                    ?.slip,
            )
        }

    @Test
    fun `Try again only while takes remain`() =
        runTest(dispatcher) {
            val first =
                attempt("one", notes(slipStep(EntrySlip.EARLY, -EARLY_NANOS), -EARLY_NANOS), Band.KEEP_PRACTISING)
            assertTrue(assertNotNull(results(first).ready().check).takesLeft)

            val second = attempt("two", band = Band.KEEP_PRACTISING, startedAt = "2026-12-02T09:05:00Z")

            assertFalse(assertNotNull(results(second).ready().check).takesLeft)
        }

    @Test
    fun `a clean check says shown in new music`() =
        runTest(dispatcher) {
            val check = assertNotNull(results(attempt("clean")).ready().check)

            assertNull(check.slip)
            assertTrue(check.counted)
            assertFalse(check.aided)
        }

    @Test
    fun `a clean take with a hint does not count and says so`() =
        runTest(dispatcher) {
            val check = assertNotNull(results(attempt("aided", hintShown = true)).ready().check)

            assertTrue(check.aided)
            assertFalse(check.counted)
        }

    @Test
    fun `an ordinary run has no check words`() =
        runTest(dispatcher) {
            val vm = results(attempt("plain").copy(passageId = "builtin:middle-c-march"))

            assertNull(vm.ready().check)
        }

    @Test
    fun `a check offers no next tempo, slower take or loop`() =
        runTest(dispatcher) {
            val step = slipStep(EntrySlip.EARLY, -EARLY_NANOS)
            val slipped = results(attempt("slip", notes(step, -EARLY_NANOS), Band.KEEP_PRACTISING)).ready()
            assertNull(slipped.slowerRung)
            assertNull(slipped.spot)
            assertNull(slipped.nextRung)
            val clean = results(attempt("clean", startedAt = "2026-12-02T10:00:00Z")).ready()
            assertNull(clean.nextRung)
        }

    @Test
    fun `only the first learner day of a phrase can count`() =
        runTest(dispatcher) {
            attempts.save(attempt("day-one", band = Band.KEEP_PRACTISING, startedAt = "2026-12-01T09:00:00Z"))

            val check = assertNotNull(results(attempt("day-two", startedAt = "2026-12-02T09:00:00Z")).ready().check)

            assertFalse(check.counted)
        }

    @Test
    fun `a spot loop take does not count`() =
        runTest(dispatcher) {
            val check = assertNotNull(results(attempt("loop", spot = BarRange(1, 2))).ready().check)

            assertFalse(check.counted)
        }

    @Test
    fun `a clean band with a named slip does not count`() =
        runTest(dispatcher) {
            val step = slipStep(EntrySlip.EARLY, -EARLY_NANOS)
            val check =
                assertNotNull(results(attempt("slip", notes(step, -EARLY_NANOS), Band.CLEAN)).ready().check)

            assertNotNull(check.slip)
            assertFalse(check.counted)
        }

    @Test
    fun `an unreadable check store gives no outcome so Try again stays`() =
        runTest(dispatcher) {
            val saved = attempt("a-1")
            attempts.save(saved)
            val broken =
                object : AttemptRepositoryPort by attempts {
                    override suspend fun summariesWithPassagePrefix(prefix: String): List<AttemptSummary> =
                        throw StorageUnavailableException("down")
                }
            val vm =
                ResultsViewModel(
                    "a-1",
                    TempoRung.P70,
                    broken,
                    FakeSettingsRepository(),
                    LearnerModel(Curriculum.graph, FakeLearnerRepository()),
                    FakeInstrumentRepository(),
                    piano.device,
                    piano,
                    dispatcher,
                )
            runCurrent()

            val ready = vm.ready()
            assertNull(ready.check)
            assertTrue(ready.offersTryAgain)
        }
}

private const val HELD_NANOS = 300_000_000L
