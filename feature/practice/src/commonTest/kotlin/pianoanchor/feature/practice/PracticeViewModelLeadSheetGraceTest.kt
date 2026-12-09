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
import pianoanchor.core.model.ChordMark
import pianoanchor.core.model.ChordQuality
import pianoanchor.core.model.MidiNote
import pianoanchor.engine.Tunables
import pianoanchor.engine.content.Curriculum
import pianoanchor.engine.content.NoteText
import pianoanchor.engine.content.Passages
import pianoanchor.engine.learner.LearnerModel
import pianoanchor.engine.lesson.NoteLabelsUseCase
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
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

/**
 * The grace for the last chord of a lead sheet in wait mode (`docs/algorithms/chord-fit.md`): a bass note up to
 * `CHORD_CLUSTER_MS` after the last melody note still counts, and the run ends no later than that.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class PracticeViewModelLeadSheetGraceTest {
    private val dispatcher = StandardTestDispatcher()
    private val clock = FakeClock(5_000_000_000)
    private val piano = FakePiano(clock).apply { inputOnly = true }
    private val attempts = FakeAttemptRepository()
    private val settings = FakeSettingsRepository()
    private val learner = LearnerModel(Curriculum.graph, FakeLearnerRepository())
    private val opened = mutableListOf<PracticeViewModel>()
    private val graceMs = Tunables.CHORD_CLUSTER_MS.toLong()
    private val c3 = MidiNote(48)
    private val f3 = MidiNote(53)
    private val c4 = MidiNote(60)
    private val d4 = MidiNote(62)
    private val e4 = MidiNote(64)

    /** C D E with C under the first two steps and F under the last. */
    private val lead =
        Passages.CDE.copy(
            steps = NoteText.parse("C4q D4q E4h", Passages.CDE.timeSignature),
            chords = listOf(ChordMark(0, 0, ChordQuality.MAJOR), ChordMark(1_920, 5, ChordQuality.MAJOR)),
            freeLeftHand = true,
        )

    @BeforeTest
    fun setUp() = Dispatchers.setMain(dispatcher)

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private fun run(body: suspend TestScope.() -> Unit) =
        runTest(dispatcher) {
            try {
                body()
            } finally {
                opened.forEach { it.close() }
            }
        }

    private fun TestScope.practice(): PracticeViewModel =
        PracticeViewModel(
            piano.device,
            lead,
            piano,
            piano,
            attempts,
            FakeCalibrationRepository(),
            FakeMetronome(clock),
            clock,
            FakeWallClock(Instant.parse("2026-11-13T09:00:00Z")),
            learner,
            TimeZone.UTC,
            settings,
            NoteLabelsUseCase(settings, attempts, learner, TimeZone.UTC),
            analysisDispatcher = dispatcher,
        ) {
            "attempt-1"
        }.also {
            opened += it
            runCurrent()
        }

    private fun TestScope.advance(ms: Long) {
        clock.advanceNanos(ms * 1_000_000L)
        advanceTimeBy(ms)
        runCurrent()
    }

    private fun TestScope.tap(note: MidiNote) {
        piano.press(note)
        piano.release(note)
        runCurrent()
    }

    /** The bass under the first chord and the melody C D E; the last note is pressed and released. */
    private fun TestScope.playMelody() {
        advance(300)
        tap(c3)
        listOf(c4, d4, e4).forEach {
            advance(300)
            tap(it)
        }
    }

    @Test
    fun `a lead sheet with no bass under its last chord saves after the grace`() =
        run {
            practice()
            playMelody()

            advance(graceMs - 10)
            assertNull(attempts.get("attempt-1"))
            advance(20)
            assertEquals(1, assertNotNull(attempts.get("attempt-1")).incompleteChords)
        }

    @Test
    fun `a bass note just after the last melody note counts`() =
        run {
            practice()
            playMelody()
            advance(40)
            tap(f3)

            advance(10)
            assertEquals(0, assertNotNull(attempts.get("attempt-1")).incompleteChords)
        }

    @Test
    fun `hints stop at the last melody note`() =
        run {
            val vm = practice()
            playMelody()
            advance(30)

            assertTrue(
                vm.state.value.hintGlow
                    .isEmpty(),
            )
            assertTrue(
                vm.state.value.steps
                    .all { it.status == StepStatus.DONE },
            )
        }

    @Test
    fun `a drop during the grace saves the take`() =
        run {
            practice()
            playMelody()
            advance(30)
            piano.drop(piano.device, backgroundScope)
            runCurrent()

            assertEquals(1, assertNotNull(attempts.get("attempt-1")).incompleteChords)
        }

    @Test
    fun `a key after the deadline ends the grace and is not part of the take`() =
        run {
            practice()
            playMelody()
            clock.advanceNanos((graceMs + 60) * 1_000_000L) // the clock moved, the timer has not fired yet
            tap(f3)
            runCurrent()

            assertEquals(1, assertNotNull(attempts.get("attempt-1")).incompleteChords)
        }

    @Test
    fun `a last key still held at the deadline ends the take when it comes up`() =
        run {
            practice()
            advance(300)
            tap(c3)
            listOf(c4, d4).forEach {
                advance(300)
                tap(it)
            }
            advance(300)
            piano.press(e4)
            runCurrent()
            advance(graceMs + 10)
            assertNull(attempts.get("attempt-1"))
            piano.release(e4)
            runCurrent()

            assertEquals(1, assertNotNull(attempts.get("attempt-1")).incompleteChords)
        }

    @Test
    fun `a key after the deadline ends the take even while the last key is held`() =
        run {
            practice()
            advance(300)
            tap(c3)
            listOf(c4, d4).forEach {
                advance(300)
                tap(it)
            }
            advance(300)
            piano.press(e4)
            runCurrent()
            clock.advanceNanos((graceMs + 60) * 1_000_000L) // the clock moved, the timer has not fired yet
            tap(f3)

            assertEquals(1, assertNotNull(attempts.get("attempt-1")).incompleteChords)
        }
}
