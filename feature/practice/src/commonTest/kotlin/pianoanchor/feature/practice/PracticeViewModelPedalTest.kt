package pianoanchor.feature.practice

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.TimeZone
import pianoanchor.core.model.MidiNote
import pianoanchor.core.model.RunMode
import pianoanchor.engine.Tunables
import pianoanchor.engine.content.Curriculum
import pianoanchor.engine.content.Passages
import pianoanchor.engine.learner.LearnerModel
import pianoanchor.engine.lesson.NoteLabelsUseCase
import pianoanchor.engine.matcher.TempoRung
import pianoanchor.engine.midi.PianoAutoConnect
import pianoanchor.testing.FakeAttemptRepository
import pianoanchor.testing.FakeCalibrationRepository
import pianoanchor.testing.FakeClock
import pianoanchor.testing.FakeLearnerRepository
import pianoanchor.testing.FakeMetronome
import pianoanchor.testing.FakePiano
import pianoanchor.testing.FakeSettingsRepository
import pianoanchor.testing.FakeWallClock
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.time.Instant

/** A run saves how many times the sustain pedal went down during it. */
@OptIn(ExperimentalCoroutinesApi::class)
class PracticeViewModelPedalTest {
    private val dispatcher = StandardTestDispatcher()
    private val clock = FakeClock(5_000_000_000)
    private val piano = FakePiano(clock).apply { inputOnly = true }
    private val attempts = FakeAttemptRepository()
    private val settings = FakeSettingsRepository()
    private val metronome = FakeMetronome(clock)
    private val learner = LearnerModel(Curriculum.graph, FakeLearnerRepository())
    private val autoConnect = PianoAutoConnect(piano, piano, settings)
    private val c4 = MidiNote(60)
    private val d4 = MidiNote(62)
    private val e4 = MidiNote(64)
    private val ms = 1_000_000L
    private val pedalDown = byteArrayOf(0xB0.toByte(), 64, 127)
    private val pedalUp = byteArrayOf(0xB0.toByte(), 64, 0)
    private val opened = mutableListOf<PracticeViewModel>()

    @BeforeTest
    fun setUp() = Dispatchers.setMain(dispatcher)

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.practice(rung: TempoRung): PracticeViewModel {
        autoConnect.start(backgroundScope)
        runCurrent()
        return PracticeViewModel(
            piano.device,
            Passages.CDE,
            piano,
            piano,
            attempts,
            FakeCalibrationRepository(),
            metronome,
            clock,
            FakeWallClock(Instant.parse("2026-11-13T09:00:00Z")),
            learner,
            TimeZone.UTC,
            settings,
            NoteLabelsUseCase(settings, attempts, learner, TimeZone.UTC),
            rung,
            RunMode.PRACTICE,
            pieceId = Passages.CDE.id,
            climbs = false,
            autoConnect = autoConnect,
            analysisDispatcher = dispatcher,
        ) {
            "attempt-1"
        }.also {
            opened += it
            runCurrent()
        }
    }

    private fun runPedal(body: suspend TestScope.() -> Unit) =
        runTest(dispatcher) {
            try {
                body()
            } finally {
                opened.forEach { it.close() }
            }
        }

    private fun TestScope.advance(millis: Long) {
        repeat((millis / STEP_MS).toInt()) {
            clock.advanceNanos(STEP_MS * ms)
            advanceTimeBy(STEP_MS)
            runCurrent()
        }
    }

    private fun TestScope.pedal(vararg bytes: ByteArray) {
        bytes.forEach {
            piano.play(it)
            runCurrent()
        }
    }

    private fun TestScope.tap(note: MidiNote) {
        advance(300)
        piano.press(note)
        piano.release(note)
        runCurrent()
    }

    @Test
    fun `a Wait run counts pedal presses during the run`() =
        runPedal {
            practice(TempoRung.WAIT)
            pedal(pedalDown, pedalUp)
            tap(c4)
            pedal(pedalDown, pedalUp)
            tap(d4)
            tap(e4)

            assertEquals(2, assertNotNull(attempts.get("attempt-1")).pedalPresses)
        }

    @Test
    fun `a pedal tap that starts a prepared timed run is not counted`() =
        runPedal {
            settings.update { it.copy(pedalControlOn = true) }
            val vm = practice(TempoRung.P85)
            repeat(COUNT_IN_POLL_LIMIT) { if (vm.state.value.phase != RunPhase.COUNT_IN) advance(COUNT_IN_POLL_MS) }
            piano.unplug()
            runCurrent()
            piano.plugIn()
            runCurrent()
            advanceTimeBy(Tunables.RESUME_RETRY_MS + PROBE_MS)
            runCurrent()
            assertEquals(RunPhase.PREPARED, vm.state.value.phase)

            pedal(pedalDown, pedalUp) // the tap that starts the run
            repeat(COUNT_IN_POLL_LIMIT) { if (vm.state.value.phase != RunPhase.COUNT_IN) advance(COUNT_IN_POLL_MS) }
            advance(Tunables.TEMPO_COUNT_IN_LEAD_MS + COUNT_IN_BEATS * BEAT_MS)
            pedal(pedalDown)
            listOf(c4, d4, e4).forEachIndexed { step, note ->
                piano.press(note)
                runCurrent()
                advance(if (note == e4) 2 * BEAT_MS else BEAT_MS * 72 / 100 / STEP_MS * STEP_MS)
                piano.release(note)
                runCurrent()
                advance(BEAT_MS - if (note == e4) 2 * BEAT_MS else BEAT_MS * 72 / 100 / STEP_MS * STEP_MS)
            }
            pedal(pedalUp)
            advance(4 * BEAT_MS)
            repeat(COUNT_IN_POLL_LIMIT) { if (vm.state.value.phase == RunPhase.PLAYING) advance(COUNT_IN_POLL_MS) }
            runCurrent()

            assertEquals(1, assertNotNull(attempts.get("attempt-1")).pedalPresses)
        }

    private companion object {
        const val STEP_MS = 50L
        const val PROBE_MS = 200L
        const val BEAT_MS = 882L
    }
}
