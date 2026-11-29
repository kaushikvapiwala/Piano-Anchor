package pianoanchor.feature.practice

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.TimeZone
import pianoanchor.core.model.Attempt
import pianoanchor.core.model.Band
import pianoanchor.core.model.MidiNote
import pianoanchor.core.model.ScoreNoteRef
import pianoanchor.core.model.Strictness
import pianoanchor.core.model.TICKS_PER_QUARTER
import pianoanchor.core.ports.AttemptRepositoryPort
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
import pianoanchor.testing.FakeWallClock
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

@OptIn(ExperimentalCoroutinesApi::class)
class PracticeViewModelTempoTest {
    private val dispatcher = StandardTestDispatcher()
    private val clock = FakeClock(5_000_000_000)

    // No MIDI output: a timed run takes the transport default at once instead of measuring the link.
    private val piano = FakePiano(clock).apply { inputOnly = true }
    private val attempts = FakeAttemptRepository()
    private val calibration = FakeCalibrationRepository()
    private val learnerRepository = FakeLearnerRepository()
    private val learner = LearnerModel(Curriculum.graph, learnerRepository)
    private val metronome = FakeMetronome(clock)
    private val settings = FakeSettingsRepository()
    private val openedAt = Instant.parse("2026-11-13T09:00:00Z")
    private val wallClock = FakeWallClock(openedAt)
    private val c4 = MidiNote(60)
    private val d4 = MidiNote(62)
    private val e4 = MidiNote(64)
    private val f4 = MidiNote(65)
    private val ms = 1_000_000L
    private var ids = 0
    private val opened = mutableListOf<PracticeViewModel>()

    @BeforeTest
    fun setUp() = Dispatchers.setMain(dispatcher)

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.practice(repository: AttemptRepositoryPort = attempts): PracticeViewModel =
        PracticeViewModel(
            piano.device,
            Passages.CDE,
            piano,
            piano,
            repository,
            calibration,
            metronome,
            clock,
            wallClock,
            learner,
            TimeZone.UTC,
            settings,
            NoteLabelsUseCase(settings, attempts, learner, TimeZone.UTC),
            climbs = false,
        ) {
            "attempt-${++ids}"
        }.also {
            opened += it
            runCurrent()
        }

    private fun TestScope.playCde() {
        listOf(c4, d4, e4).forEach {
            clock.advanceNanos(300 * ms)
            piano.press(it)
            piano.release(it)
            runCurrent()
        }
    }

    private fun PracticeViewModel.statuses() = state.value.steps.map { it.status }

    // Tempo mode. CDE is written at 80 BPM, so the 60 % rung runs at 48 BPM: a beat lasts 1250 ms, the count-in is two
    // bars (eight beats, below 60 BPM) after the lead, and the three notes sound at 0, 1250 and 2500 ms after tick 0.

    /** Like runTest, but closes every ViewModel afterwards (a run's ticker never ends on a standing fake clock). */
    private fun runPractice(body: suspend TestScope.() -> Unit) =
        runTest(dispatcher) {
            try {
                body()
            } finally {
                opened.forEach { it.close() }
            }
        }

    private val beatMs = 1_250L
    private val leadMs = Tunables.TEMPO_COUNT_IN_LEAD_MS
    private val countInMs = leadMs + 8 * beatMs
    private val runMs = 6_250L

    /** Moves the clock and virtual time together, 50 ms at a time, so the ViewModel's ticker sees every step. */
    private fun TestScope.advance(ms: Long) {
        repeat((ms / 50).toInt()) {
            clock.advanceNanos(50 * this@PracticeViewModelTempoTest.ms)
            advanceTimeBy(50)
            runCurrent()
        }
    }

    private val autoStartMs = Tunables.TEMPO_AUTO_START_DELAY_MS

    /** Selects the 60 % rung and lets it arm: the count-in begins now. Returns the time the count-in began. */
    private fun TestScope.startRun(vm: PracticeViewModel): Long {
        vm.selectRung(TempoRung.P60)
        runCurrent()
        advance(autoStartMs)
        return clock.nowNanos()
    }

    /** Presses [note], holds it [heldMs] (a quarter note's worth) and releases it. */
    private fun TestScope.hold(
        note: MidiNote,
        heldMs: Long = 900,
    ) {
        piano.press(note)
        runCurrent()
        advance(heldMs)
        piano.release(note)
        runCurrent()
    }

    /** Plays C, D and E on time, from the first beat on: the take is clean once the clock runs out. */
    private fun TestScope.playCdeOnTime() {
        press(c4)
        advance(beatMs)
        press(d4)
        advance(beatMs)
        press(e4)
    }

    private fun TestScope.press(note: MidiNote) {
        piano.press(note)
        piano.release(note)
        runCurrent()
    }

    @Test
    fun timedRungArmsThenCountsInTwoBarsBelowSixtyBpmWithoutAKey() =
        runPractice {
            val vm = practice()
            vm.selectRung(TempoRung.P60)
            runCurrent()
            advance(autoStartMs - 50)

            assertEquals(RunPhase.READY, vm.state.value.phase)
            assertEquals(TempoRung.P60, vm.state.value.rung)
            assertNull(metronome.running.value)

            advance(50)
            val pressedAt = clock.nowNanos()
            val firstBeat = pressedAt + leadMs * ms
            assertEquals(RunPhase.COUNT_IN, vm.state.value.phase)
            assertEquals(0, vm.state.value.beat)
            assertEquals(
                FakeMetronome.Pattern(firstBeat, beatMs * ms, beatsPerBar = 4),
                metronome.running.value,
            )
            assertEquals(
                StaffScroll.Timed(firstBeat, firstBeat + 8 * beatMs * ms, beatMs * ms),
                vm.state.value.scroll,
            )

            advance(leadMs)
            assertEquals(1, vm.state.value.countInBeat)
            assertEquals(1, vm.state.value.countInElapsedBeat)
            advance(beatMs)
            assertEquals(2, vm.state.value.countInBeat)
            assertEquals(2, vm.state.value.countInElapsedBeat)
            advance(2 * beatMs)
            assertEquals(4, vm.state.value.countInBeat)
            advance(beatMs)
            assertEquals(RunPhase.COUNT_IN, vm.state.value.phase) // the second bar counts from 1 again
            assertEquals(1, vm.state.value.countInBeat)
            assertEquals(5, vm.state.value.countInElapsedBeat) // TalkBack says "1" here, not "Count-in, 1"
            advance(3 * beatMs)
            assertEquals(4, vm.state.value.countInBeat)
            advance(beatMs)
            assertEquals(RunPhase.PLAYING, vm.state.value.phase)
            assertNull(vm.state.value.countInBeat)
            assertEquals(1, vm.state.value.beat)
            assertEquals(0, vm.state.value.currentStep)
            // Both bars clicked with their accent on 1.
            val clicks = metronome.clicksUntil(firstBeat + 7 * beatMs * ms)
            assertEquals(listOf(true, false, false, false, true, false, false, false), clicks.map { it.accent })
        }

    @Test
    fun theJudgeStartsAfterTwoBarsAtFortyEightBpm() =
        runPractice {
            val vm = practice()
            startRun(vm)
            advance(leadMs + 4 * beatMs + 100) // on the second bar's first click: still counting in
            piano.press(c4)
            runCurrent()
            piano.release(c4)
            runCurrent()

            assertEquals(RunPhase.COUNT_IN, vm.state.value.phase)
            assertTrue(
                vm.state.value.liveMarks
                    .isEmpty(),
            ) // a key one bar early is not judged
        }

    @Test
    fun aRungFromSixtyBpmCountsInOneBar() =
        runPractice {
            val vm = practice()
            vm.selectRung(TempoRung.P100) // 80 BPM: a beat lasts 750 ms
            runCurrent()
            advance(autoStartMs)
            val firstBeat = clock.nowNanos() + leadMs * ms

            assertEquals(4, vm.state.value.countInBeats)
            assertEquals(StaffScroll.Timed(firstBeat, firstBeat + 4 * 750 * ms, 750 * ms), vm.state.value.scroll)
        }

    @Test
    fun keysDuringTheCountInAreNotGraded() =
        runPractice {
            val vm = practice()
            startRun(vm)
            advance(2 * beatMs)
            press(c4) // two beats into the count-in: sounds, is not judged

            assertEquals(emptyMap(), vm.state.value.liveMarks)
            advance(countInMs - 2 * beatMs)
            press(c4) // on the first beat: Correct for step 0
            assertEquals(mapOf(ScoreNoteRef(0, c4) to LiveMark.Correct), vm.state.value.liveMarks)
            advance(beatMs)
            press(d4)
            advance(beatMs)
            press(e4)

            advance(runMs)
            val attempt = assertNotNull(attempts.get("attempt-1"))
            assertEquals(listOf(c4, d4, e4), attempt.playedNotes.map { it.pitch })
            // The staff stays where the run ended (one beat after the half note's end, tick 5 beats), not back at rest.
            val ended = assertIs<StaffScroll.Ended>(vm.state.value.scroll)
            assertTrue(ended.tick >= 5.0 * TICKS_PER_QUARTER)
        }

    @Test
    fun cursorAdvancesWithTheClockWithoutInput() =
        runPractice {
            val vm = practice()
            startRun(vm)

            advance(countInMs)
            press(c4)
            advance(beatMs - 50)
            assertEquals(0, vm.state.value.currentStep)
            advance(50)
            press(d4)
            assertEquals(1, vm.state.value.currentStep)
            assertEquals(listOf(StepStatus.UPCOMING, StepStatus.WAITING, StepStatus.UPCOMING), vm.statuses())
            advance(beatMs)
            assertEquals(2, vm.state.value.currentStep)
        }

    @Test
    fun liveVerdictsMarkNotes() =
        runPractice {
            val vm = practice()
            startRun(vm)
            advance(countInMs)

            press(c4)
            assertEquals(KeyFlash(c4, correct = true), vm.state.value.flash)
            advance(beatMs + 300)
            press(d4)
            assertEquals(KeyFlash(d4, correct = true, deviationMs = 300), vm.state.value.flash)
            piano.press(f4)
            runCurrent()

            assertEquals(
                mapOf(ScoreNoteRef(0, c4) to LiveMark.Correct, ScoreNoteRef(1, d4) to LiveMark.TimingOff(300)),
                vm.state.value.liveMarks,
            )
            assertEquals(KeyFlash(f4, correct = false), vm.state.value.lastKey)
            assertEquals(setOf(f4), vm.state.value.wrongKeys)
            assertEquals(RunPhase.PLAYING, vm.state.value.phase)
        }

    /** The live mark of D, played [lateMs] late, with [strictness] stored; the band is 156 ms on Standard. */
    private suspend fun TestScope.liveMarkOfD4(
        strictness: Strictness,
        lateMs: Long,
    ): LiveMark? {
        settings.update { it.copy(strictness = strictness) }
        val vm = practice()
        startRun(vm)
        advance(countInMs)
        press(c4)
        advance(beatMs + lateMs)
        press(d4)
        return vm.state.value.liveMarks[ScoreNoteRef(1, d4)]
    }

    @Test
    fun aGentleStrictnessWidensTheLiveTolerance() =
        runPractice {
            // At 48 BPM the early/late band is 234 ms on Gentle: 200 ms late is on time.
            assertEquals(LiveMark.Correct, liveMarkOfD4(Strictness.GENTLE, 200))
        }

    @Test
    fun aStrictStrictnessNarrowsTheLiveTolerance() =
        runPractice {
            // The band is 104 ms on Strict: 150 ms late is off, though Standard (156 ms) allows it.
            assertEquals(LiveMark.TimingOff(150), liveMarkOfD4(Strictness.STRICT, 150))
        }

    @Test
    fun runEndsAtEndNanosAndSavesATimedAttempt() =
        runPractice {
            val vm = practice()
            startRun(vm)
            advance(countInMs)
            hold(c4)
            advance(beatMs - 900)
            hold(d4)
            advance(beatMs - 900)
            hold(e4, heldMs = 2 * beatMs) // a half note

            advance(runMs - 4 * beatMs - 50)
            assertNull(vm.state.value.finishedAttemptId)
            advance(50)

            assertEquals("attempt-1", vm.state.value.finishedAttemptId)
            assertEquals(RunPhase.FINISHED, vm.state.value.phase)
            val attempt = assertNotNull(attempts.get("attempt-1"))
            assertEquals(48, attempt.tempoBpm)
            assertEquals(Band.CLEAN, attempt.band)
            assertEquals(emptyList(), attempt.events)
            assertEquals(listOf(c4, d4, e4), attempt.playedNotes.map { it.pitch })
            assertEquals(listOf(0L, beatMs * ms, 2 * beatMs * ms), attempt.playedNotes.map { it.downNanos })
            assertEquals(setOf(TempoRung.P60), vm.state.value.doneRungs)
        }

    @Test
    fun aKeyStillDownWhenTheRunEndsEndsWithTheRun() =
        runPractice {
            val vm = practice()
            startRun(vm)
            advance(countInMs)
            press(c4)
            advance(beatMs)
            press(d4)
            advance(beatMs)
            piano.press(e4) // held past the end: its NoteOff never reaches the take
            runCurrent()
            advance(runMs - 2 * beatMs)

            val e = assertNotNull(attempts.get("attempt-1")).playedNotes.last()
            assertEquals(2 * beatMs * ms, e.downNanos)
            assertEquals(runMs * ms, e.upNanos)
            vm.close()
            piano.release(e4)
        }

    @Test
    fun aPedalDownWhileArmingHoldsTheTakesNotes() =
        runPractice {
            val vm = practice()
            vm.selectRung(TempoRung.P60)
            runCurrent()
            piano.play(byteArrayOf(0xB0.toByte(), 64, 127)) // sustain pedal down before the count-in
            runCurrent()
            advance(autoStartMs)
            advance(countInMs)
            playCdeOnTime()
            advance(runMs)

            val c = assertNotNull(attempts.get("attempt-1")).playedNotes.first()
            assertEquals(runMs * ms, c.soundingEndNanos)
        }

    @Test
    fun selectingARungMidRunDiscardsIt() =
        runPractice {
            val vm = practice()
            startRun(vm)
            advance(countInMs)
            press(c4)

            vm.selectRung(TempoRung.P70)
            runCurrent()

            assertEquals(RunPhase.READY, vm.state.value.phase)
            assertEquals(TempoRung.P70, vm.state.value.rung)
            assertEquals(emptyMap(), vm.state.value.liveMarks)
            assertNull(metronome.running.value)
            advance(runMs)
            assertNull(attempts.get("attempt-1"))
            assertNull(vm.state.value.finishedAttemptId)
        }

    @Test
    fun aResumedLinkDuringThePlayStartsTheRunOverAndSaysWhy() =
        runPractice {
            val vm = practice()
            startRun(vm)
            advance(countInMs)
            press(c4)
            assertEquals(RunPhase.PLAYING, vm.state.value.phase)

            piano.dropLink()
            runCurrent()

            assertEquals(RunPhase.READY, vm.state.value.phase) // like restart(): arms itself again
            assertEquals(TempoRung.P60, vm.state.value.rung)
            assertTrue(vm.state.value.linkResumed)
            assertEquals(emptyMap(), vm.state.value.liveMarks)
            assertNull(metronome.running.value)
            advance(autoStartMs)
            assertEquals(RunPhase.COUNT_IN, vm.state.value.phase) // no key needed
            assertNull(attempts.get("attempt-1"))
            assertNull(vm.state.value.finishedAttemptId)

            press(c4)
            assertFalse(vm.state.value.linkResumed)
        }

    @Test
    fun aResumedLinkDuringTheCountInStartsTheRunOver() =
        runPractice {
            val vm = practice()
            startRun(vm)
            advance(leadMs)
            assertEquals(RunPhase.COUNT_IN, vm.state.value.phase)

            piano.dropLink()
            runCurrent()

            assertEquals(RunPhase.READY, vm.state.value.phase)
            assertTrue(vm.state.value.linkResumed)
            assertNull(metronome.running.value)
        }

    @Test
    fun aResumedLinkWhileArmingIsIgnored() =
        runPractice {
            val vm = practice()
            vm.selectRung(TempoRung.P60)
            runCurrent()

            piano.dropLink()
            runCurrent()

            assertEquals(RunPhase.READY, vm.state.value.phase)
            assertEquals(TempoRung.P60, vm.state.value.rung)
            assertFalse(vm.state.value.linkResumed)
        }

    @Test
    fun notesBufferedBehindAResumedLinkDoNotTouchTheNewRun() =
        runPractice {
            val vm = practice()
            startRun(vm)
            advance(countInMs)
            press(c4)

            piano.dropLink()
            piano.press(d4) // delivered in the same batch as the resumed link
            runCurrent()

            assertEquals(RunPhase.READY, vm.state.value.phase)
            assertTrue(vm.state.value.linkResumed)
            assertNull(metronome.running.value)
            assertEquals(emptyMap(), vm.state.value.liveMarks)
        }

    @Test
    fun selectingWaitGoesBackToWaitMode() =
        runPractice {
            val vm = practice()
            startRun(vm)

            vm.selectRung(TempoRung.WAIT)
            runCurrent()
            playCde()

            assertEquals("attempt-1", vm.state.value.finishedAttemptId)
            assertNull(assertNotNull(attempts.get("attempt-1")).tempoBpm)
        }

    @Test
    fun disconnectDuringATimedRunDiscardsIt() =
        runPractice {
            val vm = practice()
            startRun(vm)
            advance(countInMs)
            press(c4)

            piano.unplug()
            runCurrent()

            assertEquals(PracticeConnection.DISCONNECTED, vm.state.value.connection)
            assertEquals(RunPhase.READY, vm.state.value.phase)
            assertEquals(emptyMap(), vm.state.value.liveMarks)
            assertNull(metronome.running.value)
            advance(runMs)
            assertNull(attempts.get("attempt-1"))
        }

    @Test
    fun disconnectBeforeTheCountInStartsIsADisconnect() =
        runPractice {
            val vm = practice()
            vm.selectRung(TempoRung.P85)
            runCurrent()

            piano.unplug()
            runCurrent()

            assertEquals(PracticeConnection.DISCONNECTED, vm.state.value.connection)
        }

    @Test
    fun keysAndPedalBeforeAndDuringARunAreHandled() =
        runPractice {
            val vm = practice()
            vm.selectRung(TempoRung.P60)
            runCurrent()
            piano.press(f4) // while arming: lights, is not judged
            runCurrent()
            assertEquals(setOf(f4), vm.state.value.keysDown)
            assertEquals(emptyMap(), vm.state.value.liveMarks)
            piano.release(f4)
            runCurrent()
            assertEquals(emptySet(), vm.state.value.keysDown)

            advance(autoStartMs)
            advance(countInMs)
            piano.play(byteArrayOf(0xB0.toByte(), 64, 127)) // sustain pedal down
            runCurrent()
            playCdeOnTime()
            advance(runMs)

            assertNotNull(attempts.get("attempt-1"))
        }

    @Test
    fun allNotesOffClearsAKeyPressedWhileArming() =
        runPractice {
            val vm = practice()
            vm.selectRung(TempoRung.P60)
            runCurrent()
            piano.press(f4)
            runCurrent()
            assertEquals(setOf(f4), vm.state.value.keysDown)

            piano.play(byteArrayOf(0xB0.toByte(), 123, 0))
            runCurrent()

            assertEquals(emptySet(), vm.state.value.keysDown)
        }

    @Test
    fun allNotesOffClearsKeysDuringTheTimedRun() =
        runPractice {
            val vm = practice()
            startRun(vm)
            advance(countInMs)
            piano.press(c4)
            runCurrent()
            assertEquals(setOf(c4), vm.state.value.keysDown)

            piano.play(byteArrayOf(0xB0.toByte(), 123, 0))
            runCurrent()

            assertEquals(emptySet(), vm.state.value.keysDown)
            assertEquals(emptySet(), vm.state.value.wrongKeys)
        }

    @Test
    fun doneRungsComeFromCleanTempos() =
        runPractice {
            attempts.save(timedAttempt("old-1", tempoBpm = 48, band = Band.CLEAN))
            attempts.save(timedAttempt("old-2", tempoBpm = 56, band = Band.GOOD))
            attempts.save(timedAttempt("old-3", tempoBpm = 68, band = Band.CLEAN))

            val vm = practice()
            assertEquals(setOf(TempoRung.P60, TempoRung.P85), vm.state.value.doneRungs)

            vm.selectRung(TempoRung.P70)
            runCurrent()
            assertEquals(setOf(TempoRung.P60, TempoRung.P85), vm.state.value.doneRungs)
        }

    @Test
    fun anUnreadableStoreLeavesNoRungDone() =
        runPractice {
            attempts.failing = true

            assertEquals(emptySet(), practice().state.value.doneRungs)
        }

    private fun timedAttempt(
        id: String,
        tempoBpm: Int,
        band: Band,
    ) = Attempt(
        id = id,
        passageId = Passages.CDE.id,
        deviceId = piano.device.id,
        startedAt = openedAt,
        durationNanos = 0,
        stepCount = 3,
        wrongNotes = 0,
        incompleteChords = 0,
        accuracy = 1.0,
        band = band,
        events = emptyList(),
        tempoBpm = tempoBpm,
        playedNotes = emptyList(),
    )
}
