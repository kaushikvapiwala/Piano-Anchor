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
import pianoanchor.core.model.Band
import pianoanchor.core.model.MidiNote
import pianoanchor.core.model.Passage
import pianoanchor.core.model.RhythmPrep
import pianoanchor.core.model.RunMode
import pianoanchor.core.model.ScoreNote
import pianoanchor.core.model.ScoreNoteRef
import pianoanchor.core.model.Step
import pianoanchor.core.model.TICKS_PER_QUARTER
import pianoanchor.core.model.TimeSignature
import pianoanchor.engine.Tunables
import pianoanchor.engine.content.Curriculum
import pianoanchor.engine.content.Passages
import pianoanchor.engine.learner.LearnerModel
import pianoanchor.engine.lesson.NoteLabelsUseCase
import pianoanchor.engine.matcher.TempoRung
import pianoanchor.testing.FakeAttemptRepository
import pianoanchor.testing.FakeCalibrationRepository
import pianoanchor.testing.FakeClock
import pianoanchor.testing.FakeLearnerRepository
import pianoanchor.testing.FakeMetronome
import pianoanchor.testing.FakePiano
import pianoanchor.testing.FakeSettingsRepository
import pianoanchor.testing.FakeTone
import pianoanchor.testing.FakeWallClock
import pianoanchor.testing.TEST_RIGHTS
import pianoanchor.testing.TEST_SKILL_ID
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

/**
 * Listen-and-tap step before the first timed take (`docs/algorithms/tempo-judge.md`, "Tap runs").
 * Uneven passage at 60 BPM (100% = 60 BPM, 1 beat = 1000 ms; at 60% = 36 BPM, 1 beat = 1667 ms).
 * Wait: written tempo 100 BPM -> 60% is 60 BPM (1 beat = 1000 ms, 1 bar count-in = 4000 ms).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class PracticeViewModelTapTest {
    private val dispatcher = StandardTestDispatcher()
    private val clock = FakeClock(5_000_000_000)
    private val piano = FakePiano(clock).apply { inputOnly = true }
    private val attempts = FakeAttemptRepository()
    private val settings = FakeSettingsRepository()
    private val metronome = FakeMetronome(clock)
    private val tone = FakeTone()
    private val learner = LearnerModel(Curriculum.graph, FakeLearnerRepository())
    private val c4 = MidiNote(60)
    private val d4 = MidiNote(62)
    private val e4 = MidiNote(64)
    private val f4 = MidiNote(65)
    private val ms = 1_000_000L
    private val q = TICKS_PER_QUARTER
    private var ids = 0
    private val opened = mutableListOf<PracticeViewModel>()

    // 100 BPM: at P60 (60 BPM), quarter = 1000 ms, dotted quarter = 1500 ms, eighth = 500 ms, half = 2000 ms.
    // Count-in at 60 BPM is 1 bar (4 beats = 4000 ms) + lead (200 ms) = 4200 ms.
    private val uneven =
        Passage(
            id = "test:uneven",
            title = "Uneven",
            steps =
                listOf(
                    Step(0, setOf(ScoreNote(c4, q + q / 2))),
                    Step(q + q / 2, setOf(ScoreNote(d4, q / 2))),
                    Step(2 * q, setOf(ScoreNote(e4, 2 * q))),
                ),
            timeSignature = TimeSignature(4, 4),
            tempoBpm = 100,
            rights = TEST_RIGHTS,
            skills = setOf(TEST_SKILL_ID),
        )

    private val beatMs = 1_000L
    private val countInMs = Tunables.TEMPO_COUNT_IN_LEAD_MS + 4 * beatMs

    @BeforeTest
    fun setUp() = Dispatchers.setMain(dispatcher)

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private fun runTap(body: suspend TestScope.() -> Unit) =
        runTest(dispatcher) {
            try {
                body()
            } finally {
                opened.forEach { it.close() }
            }
        }

    private fun TestScope.practice(
        passage: Passage = uneven,
        rung: TempoRung = TempoRung.P60,
        player: PassagePlayer? = PassagePlayer(piano.device, piano, tone),
        guidedStep: Boolean = false,
        rhythmPrep: RhythmPrep = RhythmPrep.NONE,
        tapFirst: Boolean = false,
    ): PracticeViewModel =
        PracticeViewModel(
            piano.device,
            passage,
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
            initialRung = rung,
            player = player,
            guidedStep = guidedStep,
            rhythmPrep = rhythmPrep,
            tapFirst = tapFirst,
            lessonTry = tapFirst,
            analysisDispatcher = dispatcher,
        ) {
            "attempt-${++ids}"
        }.also {
            opened += it
            runCurrent()
        }

    private fun TestScope.advance(millis: Long) {
        val step = 50L
        repeat((millis / step).toInt()) {
            clock.advanceNanos(step * ms)
            advanceTimeBy(step)
            runCurrent()
        }
        val rem = millis % step
        if (rem > 0) {
            clock.advanceNanos(rem * ms)
            advanceTimeBy(rem)
            runCurrent()
        }
    }

    private fun TestScope.pressAny(note: MidiNote = f4) {
        piano.press(note)
        piano.release(note)
        runCurrent()
    }

    @Test
    fun `an uneven phrase offers Tap before its first timed take`() =
        runTap {
            val vm = practice()

            assertEquals(TapPhase.Cue(), vm.state.value.tap)
            assertNull(metronome.running.value)
            assertEquals(RunPhase.READY, vm.state.value.phase)
        }

    @Test
    fun `Skip goes to the normal count-in`() =
        runTap {
            val vm = practice()
            assertEquals(TapPhase.Cue(), vm.state.value.tap)

            vm.skipTap()
            runCurrent()

            assertNull(vm.state.value.tap)
            advance(Tunables.TEMPO_AUTO_START_DELAY_MS)
            assertEquals(RunPhase.COUNT_IN, vm.state.value.phase)
            assertNotNull(metronome.running.value)
        }

    @Test
    fun `a clean tap prepares the pitched run at the same rung`() =
        runTap {
            val vm = practice()
            vm.startTap()
            advance(Tunables.TEMPO_COUNT_IN_LEAD_MS)

            // Listen first: plays single-pitch rhythm with click.
            assertEquals(TapPhase.Listening, vm.state.value.tap)
            assertNotNull(metronome.running.value)
            assertEquals(1, tone.played.size)
            var waited = 0L
            while (vm.state.value.phase != RunPhase.PLAYING && waited < 20_000L) {
                advance(50)
                waited += 50
            }
            assertEquals(RunPhase.PLAYING, vm.state.value.phase)
            assertEquals(TapPhase.Tapping(), vm.state.value.tap)

            // Tap the three onsets on any key (f4) at 0 ms, 1500 ms, 2000 ms.
            pressAny(f4)
            advance(1_500)
            pressAny(f4)
            advance(500)
            pressAny(f4)
            // End of run: 1 beat after last note end (2000 + 2000 + 1000 = 5000 ms from tick 0 -> 3000 ms more).
            advance(3_050)

            assertEquals(TempoRung.P60, vm.state.value.rung)
            assertEquals(RunPhase.PREPARED, vm.state.value.phase)
            assertNull(vm.state.value.tap)
            assertNull(vm.state.value.finishedAttemptId)
            assertNull(metronome.running.value)
        }

    @Test
    fun aCleanLessonTapMovesToPitchedWaitThenPreparesSeventyPercent() =
        runTap {
            val vm = practice(guidedStep = true, tapFirst = true)
            assertEquals(TapPhase.Cue(), vm.state.value.tap)
            vm.skipTap()
            assertEquals(TapPhase.Cue(), vm.state.value.tap)
            vm.startTap()
            runCurrent()
            var waited = 0L
            while (vm.state.value.phase != RunPhase.PLAYING && waited < 20_000L) {
                advance(50)
                waited += 50
            }
            assertEquals(RunPhase.PLAYING, vm.state.value.phase)
            pressAny()
            advance(1_500)
            pressAny()
            advance(500)
            pressAny()
            advance(3_050)
            assertEquals(TempoRung.WAIT, vm.state.value.rung)
            assertNull(vm.state.value.tap)
            for (step in uneven.steps) {
                advance(200)
                pressAny(step.pitches.single())
            }
            assertEquals(RunPhase.PREPARED, vm.state.value.phase)
            assertEquals(TempoRung.P70, vm.state.value.rung)
        }

    @Test
    fun `a tap take with slips offers Tap again and Play anyway`() =
        runTap {
            val vm = practice()
            vm.startTap()
            runCurrent()

            var waited = 0L
            while (vm.state.value.phase != RunPhase.PLAYING && waited < 20_000L) {
                advance(50)
                waited += 50
            }
            assertEquals(RunPhase.PLAYING, vm.state.value.phase)

            // Tap step 0 late (+250 ms), miss step 1 and step 2.
            advance(250)
            pressAny(f4)
            advance(4_800)

            val slips = vm.state.value.tap as? TapPhase.Slips
            assertNotNull(slips)
            assertNull(vm.state.value.finishedAttemptId)
            assertTrue(slips.missed > 0)
            assertNotNull(slips.firstTimingOff)

            // Play anyway goes to prepared pitched run at the same rung.
            vm.skipTap()
            runCurrent()
            assertNull(vm.state.value.tap)
            assertEquals(TempoRung.P60, vm.state.value.rung)
            assertEquals(RunPhase.PREPARED, vm.state.value.phase)
        }

    @Test
    fun `the tap run is saved as TAP and gives no clean tempo`() =
        runTap {
            val vm = practice()
            vm.startTap()
            runCurrent()

            var waited = 0L
            while (vm.state.value.phase != RunPhase.PLAYING && waited < 20_000L) {
                advance(50)
                waited += 50
            }
            pressAny(f4)
            advance(1_500)
            pressAny(f4)
            advance(500)
            pressAny(f4)
            advance(3_050)

            val saved = assertNotNull(attempts.get("attempt-1"))
            assertEquals(RunMode.TAP, saved.mode)
            assertEquals(Band.CLEAN, saved.band)
            assertEquals(emptySet(), attempts.cleanTempos(uneven.id))
            assertNull(vm.state.value.finishedAttemptId)
        }

    @Test
    fun `holdFirst runs tap and hold and saves TAP_HOLD`() =
        runTap {
            // Opening at WAIT with RhythmPrep.HOLD moves to P60 and offers the hold cue even on steady pulses.
            val vm = practice(Passages.CDE, rung = TempoRung.WAIT, rhythmPrep = RhythmPrep.HOLD)
            assertEquals(TempoRung.P60, vm.state.value.rung)
            assertEquals(TapPhase.Cue(hold = true), vm.state.value.tap)

            vm.startTap()
            runCurrent()
            var waited = 0L
            while (vm.state.value.phase != RunPhase.PLAYING && waited < 20_000L) {
                advance(50)
                waited += 50
            }
            assertEquals(TapPhase.Tapping(hold = true), vm.state.value.tap)

            // Passages.CDE is 80 BPM -> P60 is 48 BPM (1 quarter beat = 1250 ms; step 2 half = 2500 ms).
            val beatMs = 1_250L
            piano.press(f4)
            runCurrent()
            advance(beatMs)
            piano.release(f4)
            runCurrent()
            assertEquals(LiveMark.Release(ReleaseKind.HELD), vm.state.value.liveMarks[ScoreNoteRef(0, c4)])

            piano.press(f4)
            runCurrent()
            advance(beatMs)
            piano.release(f4)
            runCurrent()

            piano.press(f4)
            runCurrent()
            advance(2 * beatMs)
            piano.release(f4)
            runCurrent()

            advance(beatMs + 100)
            val saved = assertNotNull(attempts.get("attempt-1"))
            assertEquals(RunMode.TAP_HOLD, saved.mode)
            assertEquals(Band.CLEAN, saved.band)
            assertEquals(RunPhase.PREPARED, vm.state.value.phase)
            assertNull(vm.state.value.tap)
        }

    @Test
    fun `tap and hold slips record short and long releases and LiveMarks`() =
        runTap {
            val vm = practice(uneven, rung = TempoRung.P60, rhythmPrep = RhythmPrep.HOLD)
            vm.startTap()
            runCurrent()
            var waited = 0L
            while (vm.state.value.phase != RunPhase.PLAYING && waited < 20_000L) {
                advance(50)
                waited += 50
            }

            // Step 0 (dotted quarter = 1500 ms): release after 300 ms -> SHORT.
            piano.press(f4)
            runCurrent()
            advance(300)
            piano.release(f4)
            runCurrent()
            assertEquals(LiveMark.Release(ReleaseKind.SHORT), vm.state.value.liveMarks[ScoreNoteRef(0, c4)])

            // Step 1 at 1500 ms (eighth = 500 ms): tap late (+200 ms -> 1700 ms) and hold 900 ms (to 2600 ms -> LONG).
            advance(1_400)
            piano.press(f4)
            runCurrent()
            assertEquals(LiveMark.TimingOff(200), vm.state.value.liveMarks[ScoreNoteRef(1, d4)])
            advance(900)
            piano.release(f4)
            runCurrent()
            assertEquals(
                LiveMark.Release(ReleaseKind.LONG, onsetOff = true),
                vm.state.value.liveMarks[ScoreNoteRef(1, d4)],
            )

            // Let step 2 expire -> missed onset, run ends.
            advance(3_000)

            val slips = vm.state.value.tap as? TapPhase.Slips
            assertNotNull(slips)
            assertTrue(slips.hold)
            assertEquals(TapReleaseOff(0, short = true), slips.firstReleaseOff)
            assertEquals(TapTimingOff(1, 200), slips.firstTimingOff)
            assertEquals(1, slips.missed)
        }

    @Test
    fun `RhythmPrep TAP opens the plain tap cue even on steady pulses`() =
        runTap {
            val vm = practice(Passages.CDE, rung = TempoRung.WAIT, rhythmPrep = RhythmPrep.TAP)

            assertEquals(TempoRung.P60, vm.state.value.rung)
            assertEquals(TapPhase.Cue(hold = false), vm.state.value.tap)
        }
}
