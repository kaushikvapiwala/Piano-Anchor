package pianoanchor.feature.practice

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import pianoanchor.core.model.Attempt
import pianoanchor.core.model.Band
import pianoanchor.core.model.BarRange
import pianoanchor.core.model.MidiNote
import pianoanchor.core.model.PlayedNote
import pianoanchor.core.model.RunMode
import pianoanchor.core.model.StorageUnavailableException
import pianoanchor.core.ports.AttemptRepositoryPort
import pianoanchor.engine.content.Curriculum
import pianoanchor.engine.content.Passages
import pianoanchor.engine.guidance.HeatLevel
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
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.time.Instant

private const val MS = 1_000_000L

/** The store of [inner] whose `recent` records its arguments and, with [failRecent], fails. */
private class RecordingAttempts(
    private val inner: FakeAttemptRepository,
) : AttemptRepositoryPort by inner {
    var failRecent = false
    val recentCalls = mutableListOf<Pair<String, Int>>()

    override fun recent(
        passageId: String,
        limit: Int,
    ): Flow<List<Attempt>> {
        recentCalls += passageId to limit
        return if (failRecent) flow { throw StorageUnavailableException("recent") } else inner.recent(passageId, limit)
    }
}

/** The bar heat of Results (`ResultsState.Ready.heat`). */
@OptIn(ExperimentalCoroutinesApi::class)
class ResultsViewModelHeatTest {
    private val dispatcher = StandardTestDispatcher()
    private val piano = FakePiano()
    private val instruments = FakeInstrumentRepository()
    private val store = FakeAttemptRepository()
    private val attempts = RecordingAttempts(store)
    private val learner = LearnerModel(Curriculum.graph, FakeLearnerRepository())

    @BeforeTest
    fun setUp() = Dispatchers.setMain(dispatcher)

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    /** A wait-mode run of C-D-E that plays the notes in [pitches] one per second. */
    private fun run(
        id: String,
        seconds: Long,
        pitches: List<Int> = listOf(60, 62, 64),
        passageId: String = Passages.CDE.id,
        mode: RunMode = RunMode.PRACTICE,
        spot: BarRange? = null,
    ) = Attempt(
        id = id,
        passageId = passageId,
        deviceId = "usb-1",
        startedAt = Instant.fromEpochSeconds(seconds),
        durationNanos = 2_000_000_000,
        stepCount = 3,
        wrongNotes = 0,
        incompleteChords = 0,
        accuracy = 1.0,
        band = Band.GOOD,
        events = emptyList(),
        tempoBpm = null,
        playedNotes =
            pitches.mapIndexed { i, p ->
                PlayedNote(
                    MidiNote(p),
                    70,
                    i * 1000 * MS,
                    i * 1000 * MS + 500 * MS,
                    i * 1000 * MS + 500 * MS,
                )
            },
        mode = mode,
        spot = spot,
    )

    private suspend fun TestScope.results(
        id: String,
        vararg saved: Attempt,
    ): ResultsViewModel {
        saved.forEach { store.save(it) }
        return ResultsViewModel(
            id,
            TempoRung.WAIT,
            attempts,
            FakeSettingsRepository(),
            learner,
            instruments,
            piano.device,
            piano,
            dispatcher,
        ).also { runCurrent() }
    }

    private fun ready(vm: ResultsViewModel) = assertIs<ResultsState.Ready>(vm.state.value)

    @Test
    fun `a practice run shows the heat with the run count`() =
        runTest(dispatcher) {
            val state = ready(results("a-2", run("a-1", 100, pitches = listOf(60, 62)), run("a-2", 200)))

            val heat = assertNotNull(state.heat)
            assertEquals(2, heat.heat.runs)
            assertEquals(Passages.CDE, heat.passage)
            assertEquals(
                HeatLevel.SOME,
                heat.heat.bars
                    .single()
                    .level,
            )
            assertEquals(0, heat.heat.worstBar)
        }

    @Test
    fun `the heat reads the newest five runs of the passage`() =
        runTest(dispatcher) {
            ready(results("a-1", run("a-1", 100)))

            assertEquals(listOf(Passages.CDE.id to 5), attempts.recentCalls)
        }

    @Test
    fun `a perform take shows no heat`() =
        runTest(dispatcher) {
            assertNull(ready(results("a-1", run("a-1", 100, mode = RunMode.PERFORM))).heat)
        }

    @Test
    fun `a sight-reading exercise shows no heat`() =
        runTest(dispatcher) {
            assertNull(ready(results("a-1", run("a-1", 100, passageId = "sight:1:7"))).heat)
        }

    @Test
    fun `a spot-loop run shows no heat`() =
        runTest(dispatcher) {
            assertNull(ready(results("a-1", run("a-1", 100, spot = BarRange(1, 1)))).heat)
        }

    @Test
    fun `an unreadable recent list leaves the results without heat`() =
        runTest(dispatcher) {
            attempts.failRecent = true
            val state = ready(results("a-1", run("a-1", 100)))

            assertNull(state.heat)
            assertEquals(Band.GOOD, state.band)
        }
}
