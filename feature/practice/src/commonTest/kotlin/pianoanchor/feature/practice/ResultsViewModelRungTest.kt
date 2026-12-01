package pianoanchor.feature.practice

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import pianoanchor.core.model.Attempt
import pianoanchor.core.model.Band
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
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.time.Instant

/** The rungs Results offer after a run: "Next" after a clean one, "Slower" after one that needs practice. */
@OptIn(ExperimentalCoroutinesApi::class)
class ResultsViewModelRungTest {
    private val dispatcher = StandardTestDispatcher()
    private val piano = FakePiano()
    private val instruments = FakeInstrumentRepository()
    private val attempts = FakeAttemptRepository()
    private var saved = 0

    @BeforeTest
    fun setUp() = Dispatchers.setMain(dispatcher)

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private suspend fun TestScope.ready(
        band: Band,
        rung: TempoRung,
        passageId: String = Passages.CDE.id,
        ladderDone: Boolean = false,
    ): ResultsState.Ready {
        val id = "a-${++saved}"
        attempts.save(
            Attempt(
                id = id,
                passageId = passageId,
                deviceId = "usb-1",
                startedAt = Instant.fromEpochSeconds(100),
                durationNanos = 2_000_000_000,
                stepCount = 3,
                wrongNotes = 0,
                incompleteChords = 0,
                accuracy = 1.0,
                band = band,
                events = emptyList(),
                tempoBpm = rung.percent,
                playedNotes = emptyList(),
            ),
        )
        val vm =
            ResultsViewModel(
                id,
                rung,
                attempts,
                FakeSettingsRepository(),
                LearnerModel(Curriculum.graph, FakeLearnerRepository()),
                instruments,
                piano.device,
                piano,
                dispatcher,
                ladderDone = ladderDone,
            )
        runCurrent()
        return assertIs<ResultsState.Ready>(vm.state.value)
    }

    @Test
    fun `a clean run offers the next rung`() =
        runTest(dispatcher) {
            assertEquals(TempoRung.P60, ready(Band.CLEAN, TempoRung.WAIT).nextRung)
            assertEquals(TempoRung.P85, ready(Band.CLEAN, TempoRung.P70).nextRung)
        }

    @Test
    fun `no next rung at the top or after a run with slips`() =
        runTest(dispatcher) {
            val top = ready(Band.CLEAN, TempoRung.P100)
            assertNull(top.nextRung)
            assertNull(ready(Band.GOOD, TempoRung.P70).nextRung)
            assertNull(ready(Band.KEEP_PRACTISING, TempoRung.P70).nextRung)
        }

    @Test
    fun `ladder done is what the practice screen said, not derived from the rung`() =
        runTest(dispatcher) {
            assertEquals(false, ready(Band.CLEAN, TempoRung.P100).ladderDone)
            assertEquals(true, ready(Band.CLEAN, TempoRung.P100, ladderDone = true).ladderDone)
        }

    @Test
    fun `a run that needs practice offers the rung below, never from Wait`() =
        runTest(dispatcher) {
            assertEquals(TempoRung.P60, ready(Band.KEEP_PRACTISING, TempoRung.P70).slowerRung)
            assertEquals(TempoRung.WAIT, ready(Band.KEEP_PRACTISING, TempoRung.P60).slowerRung)
            assertNull(ready(Band.KEEP_PRACTISING, TempoRung.WAIT).slowerRung)
            assertNull(ready(Band.GOOD, TempoRung.P70).slowerRung)
            assertNull(ready(Band.CLEAN, TempoRung.P70).slowerRung)
        }

    @Test
    fun `a sight-reading run has no tempo rungs to offer`() =
        runTest(dispatcher) {
            val clean = ready(Band.CLEAN, TempoRung.WAIT, passageId = "sight:1:7")
            assertNull(clean.nextRung)
            assertNull(ready(Band.KEEP_PRACTISING, TempoRung.P60, passageId = "sight:1:7").slowerRung)
        }
}
