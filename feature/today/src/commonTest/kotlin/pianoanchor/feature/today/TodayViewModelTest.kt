package pianoanchor.feature.today

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import pianoanchor.core.model.Band
import pianoanchor.core.model.BluetoothUnavailableException
import pianoanchor.core.model.DailyBudget
import pianoanchor.core.model.MidiDevice
import pianoanchor.core.model.MidiTransport
import pianoanchor.core.model.Rating
import pianoanchor.core.model.RunMode
import pianoanchor.core.ports.MidiDiscoveryPort
import pianoanchor.engine.Tunables
import pianoanchor.engine.content.Curriculum
import pianoanchor.engine.content.EarSkills
import pianoanchor.engine.content.Skills
import pianoanchor.engine.learner.LearnerModel
import pianoanchor.engine.lesson.SkillCheckGenerator
import pianoanchor.engine.lesson.SkillChecks
import pianoanchor.engine.lesson.skillCheckAttempts
import pianoanchor.engine.matcher.TempoRung
import pianoanchor.engine.midi.AutoConnectState
import pianoanchor.engine.midi.PianoAutoConnect
import pianoanchor.engine.session.Card
import pianoanchor.engine.session.SessionRunner
import pianoanchor.engine.sight.SightReadingGenerator
import pianoanchor.testing.FakeInstrumentRepository
import pianoanchor.testing.FakePiano
import pianoanchor.testing.FakeWallClock
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class TodayViewModelTest : TodayViewModelFixture() {
    /** A clean unaided wait-mode run of every passage: every course concept is passed and no Lesson card is offered. */
    private suspend fun passTheWholeCourse(date: String = "2026-11-10") =
        Curriculum.passages.forEachIndexed { i, passage ->
            playedOn(date, "tick-$i", Band.CLEAN, null, passage.id, pedalPresses = passage.pedal.size)
        }

    private val restSkill = Skills.GRAND_STAFF_TURNS_RESTS.id

    private fun firstCard(vm: TodayViewModel) = assertNotNull(vm.state.value.session).cards.first()

    private suspend fun takeCheck(
        id: String,
        hour: String,
    ) = playedOn(
        "2026-11-18",
        id,
        Band.GOOD,
        tempoBpm = 60,
        passageId = SkillChecks.idOf(restSkill, "2026-11-18"),
        hour = hour,
    )

    @Test
    fun `a due check adds the warm-up card first`() =
        runTest(dispatcher) {
            passTheWholeCourse()
            val vm = viewModel()

            val check = assertIs<Card.SkillCheck>(firstCard(vm))
            assertEquals(restSkill, check.skillId)
            assertEquals(SkillCheckGenerator.passage(restSkill, today), check.passage)
            assertEquals(
                TodayTarget.Practice(piano.device, check.passage.id, TempoRung.P70, RunMode.PERFORM, check = true),
                targetOf(check, piano.device),
            )
        }

    @Test
    fun `no card on the day it was passed`() =
        runTest(dispatcher) {
            Curriculum.passages.forEachIndexed { i, passage ->
                playedOn("2026-11-18", "tick-$i", Band.CLEAN, null, passage.id, pedalPresses = passage.pedal.size)
            }
            val vm = viewModel()

            assertTrue(assertNotNull(vm.state.value.session).cards.none { it is Card.SkillCheck })
        }

    @Test
    fun `the card goes after two takes today`() =
        runTest(dispatcher) {
            passTheWholeCourse()
            takeCheck("check-1", "09")
            assertIs<Card.SkillCheck>(firstCard(viewModel()))
            takeCheck("check-2", "10")

            assertTrue(assertNotNull(viewModel().state.value.session).cards.none { it is Card.SkillCheck })
        }

    @Test
    fun `no card once the skill is transferred`() =
        runTest(dispatcher) {
            passTheWholeCourse()
            playedOn(
                "2026-11-12",
                "clean-check",
                Band.CLEAN,
                tempoBpm = 60,
                passageId = SkillChecks.idOf(restSkill, "2026-11-12"),
            )

            assertTrue(assertNotNull(viewModel().state.value.session).cards.none { it is Card.SkillCheck })
        }

    @Test
    fun `skip changes nothing`() =
        runTest(dispatcher) {
            passTheWholeCourse()
            val vm = viewModel()
            val session = assertNotNull(vm.state.value.session)

            val steps = SessionRunner.steps(session, setOf(0))

            assertTrue(steps.none { it.card is Card.SkillCheck })
            assertTrue(attempts.skillCheckAttempts().isEmpty())
            vm.refresh()
            runCurrent()
            assertIs<Card.SkillCheck>(firstCard(vm))
        }

    @Test
    fun cardsOpenPracticeWithPassageAndRung() =
        runTest(dispatcher) {
            // Three more due quiz skills sort ahead of middle C by id: they get the quizzes, it gets the cold open.
            givenStates(
                skillState(Skills.BARS_AND_COUNTING.id),
                skillState(Skills.BASS_CLEF_WHOLE_NOTE.id),
                skillState(Skills.BLACK_KEY_GROUPS.id),
                skillState(Skills.MIDDLE_C.id),
                skillState(Skills.FINGER_NUMBER_TUNES.id, dueDay = LocalDate(2026, 12, 1), learned = true),
                skillState(Skills.RH_C_POSITION.id, dueDay = LocalDate(2026, 12, 1), learned = true),
                skillState(Skills.STEADY_BEAT.id, dueDay = LocalDate(2026, 12, 1), learned = true),
            )
            val march = checkNotNull(Curriculum.passage("builtin:middle-c-march"))
            playedOn("2026-11-10", tempoBpm = TempoRung.P60.bpm(march), band = Band.CLEAN)
            playedOn("2026-11-12", id = "other", passageId = "builtin:which-c-is-middle")
            val vm = viewModel()

            val session = assertNotNull(vm.state.value.session)
            val quizzes = assertIs<Card.Quizzes>(session.cards.first())
            assertEquals(3, quizzes.quizzes.size)
            assertEquals(TodayTarget.Quizzes(piano.device, quizzes.quizzes), targetOf(quizzes, piano.device))
            val cold = session.cards.filterIsInstance<Card.ColdOpen>().single()
            assertEquals(
                TodayTarget.Practice(piano.device, cold.passage.id, cold.rung, RunMode.PERFORM),
                targetOf(cold, piano.device),
            )
            val waitingColdOpen = cold.copy(rung = TempoRung.WAIT, mode = RunMode.PRACTICE)
            assertEquals(
                TodayTarget.Practice(piano.device, waitingColdOpen.passage.id, TempoRung.WAIT),
                targetOf(waitingColdOpen, piano.device),
            )
            // The march was played least recently, and cleanly at 60%.
            assertEquals("builtin:middle-c-march", cold.passage.id)
            assertEquals(TempoRung.P60, cold.rung)
            val song = session.cards.filterIsInstance<Card.Song>().single()
            assertEquals(
                TodayTarget.Practice(piano.device, song.passage.id, song.rung, guidedStep = true),
                targetOf(song, piano.device),
            )
            assertEquals(
                "Middle C",
                vm.state.value.coldOpen
                    ?.skill
                    ?.title,
            )
        }

    @Test
    fun theEarCardOpensTheEarScreenWithItsSkills() =
        runTest(dispatcher) {
            givenStates(skillState(EarSkills.ECHO_NOTE.id, learned = true))
            val vm = viewModel()

            val ear = assertIs<Card.Ear>(assertNotNull(vm.state.value.session).cards.first { it is Card.Ear })
            assertEquals(TodayTarget.Ear(piano.device, ear.skills), targetOf(ear, piano.device))
            assertEquals(EarSkills.ECHO_NOTE, ear.skills.first())
        }

    @Test
    fun weeklyDotsCountPracticeDaysThisWeek() =
        runTest(dispatcher) {
            // Sunday the 15th belongs to last week; Monday, Wednesday (two runs) count once each.
            playedOn("2026-11-15")
            playedOn("2026-11-16")
            playedOn("2026-11-18")
            playedOn("2026-11-18", id = "second")
            val vm = viewModel()

            assertEquals(
                2,
                vm.state.value.week
                    ?.daysPlayed,
            )
            assertEquals(
                4,
                vm.state.value.week
                    ?.goalDays,
            )
        }

    private suspend fun earReviewOn(date: LocalDate) =
        LearnerModel(Curriculum.graph, learnerRepository)
            .recordEarSet(EarSkills.ECHO_NOTE.id, Band.GOOD, date, "$date")

    @Test
    fun aDayWithOnlyAnEarReviewCountsAsAPracticeDay() =
        runTest(dispatcher) {
            earReviewOn(today)
            val vm = viewModel()

            assertEquals(
                1,
                vm.state.value.week
                    ?.daysPlayed,
            )
            assertEquals(1, vm.state.value.practicedDays)
        }

    @Test
    fun aQuizOnlyDayCountsAsAPracticeDay() =
        runTest(dispatcher) {
            LearnerModel(Curriculum.graph, learnerRepository)
                .recordQuiz(EarSkills.ECHO_NOTE.id, Rating.GOOD, today, "q")
            val vm = viewModel()

            assertEquals(
                1,
                vm.state.value.week
                    ?.daysPlayed,
            )
            assertEquals(1, vm.state.value.practicedDays)
        }

    @Test
    fun aDayWithAnAttemptAndAnEarReviewCountsOnce() =
        runTest(dispatcher) {
            playedOn("2026-11-18")
            earReviewOn(today)
            val vm = viewModel()

            assertEquals(
                1,
                vm.state.value.week
                    ?.daysPlayed,
            )
            assertEquals(1, vm.state.value.practicedDays)
        }

    @Test
    fun anEarReviewOlderThanTheWindowAndTheWeekIsNotCounted() =
        runTest(dispatcher) {
            earReviewOn(LocalDate(2026, 11, 1))
            val vm = viewModel()

            assertEquals(
                0,
                vm.state.value.week
                    ?.daysPlayed,
            )
            assertEquals(0, vm.state.value.practicedDays)
        }

    @Test
    fun aLearnerStoreThatFailsShowsTheError() =
        runTest(dispatcher) {
            learnerRepository.failing = true
            val vm = viewModel()

            assertTrue(vm.state.value.storageFailed)
        }

    @Test
    fun practiceDayLineCountsTheLast16Days() =
        runTest(dispatcher) {
            // The window is the 3rd to the 18th: the 2nd is outside it, and so is a day in the future.
            listOf("2026-11-02", "2026-11-03", "2026-11-09", "2026-11-18", "2026-11-19").forEach { playedOn(it) }
            val vm = viewModel()

            assertEquals(3, vm.state.value.practicedDays)
            assertEquals(16, PRACTICE_WINDOW_DAYS)
        }

    @Test
    fun noPianoShowsTheChipThatOpensPianos() =
        runTest(dispatcher) {
            piano.unplug()
            val vm = viewModel()

            assertNull(vm.state.value.piano)
        }

    @Test
    fun theLessonCardOpensTheFirstUnpassedConceptOnThePiano() =
        runTest(dispatcher) {
            val vm = viewModel()

            val card = assertIs<Card.Lesson>(assertNotNull(vm.state.value.session).cards.first())
            assertEquals(Skills.HAND_SHAPE, card.skill)
            assertEquals(TodayTarget.Lesson(piano.device, Skills.HAND_SHAPE.id), targetOf(card, piano.device))
        }

    @Test
    fun theLessonMovesOnOnceAConceptHasACleanUnaidedWaitRun() =
        runTest(dispatcher) {
            val handShape = checkNotNull(Curriculum.passages.first { Skills.HAND_SHAPE.id in it.skills })
            playedOn("2026-11-10", passageId = handShape.id, band = Band.CLEAN)
            val vm = viewModel()

            val card = assertIs<Card.Lesson>(assertNotNull(vm.state.value.session).cards.first())
            assertEquals(Skills.MIDDLE_C, card.skill)
        }

    @Test
    fun aCleanRunWithHintsKeepsTheLessonOnTheSameConcept() =
        runTest(dispatcher) {
            val handShape = checkNotNull(Curriculum.passages.first { Skills.HAND_SHAPE.id in it.skills })
            playedOn("2026-11-10", passageId = handShape.id, band = Band.CLEAN, hintShown = true)
            val vm = viewModel()

            val card = assertIs<Card.Lesson>(assertNotNull(vm.state.value.session).cards.first())
            assertEquals(Skills.HAND_SHAPE, card.skill)
        }

    @Test
    fun placedLearnerGetsTheStartUnitsFirstLesson() =
        runTest(dispatcher) {
            val unit0 =
                Curriculum.units
                    .first()
                    .skills
                    .toSet()
            LearnerModel(Curriculum.graph, learnerRepository).place(unit0, today)
            val vm = viewModel()

            val card = assertIs<Card.Lesson>(assertNotNull(vm.state.value.session).cards.first())
            assertEquals(Skills.RH_C_POSITION, card.skill)
        }

    private val remembered = MidiDevice("ble:AA:BB:CC:DD:EE:01", "Casio CDP-S160", MidiTransport.BLUETOOTH)

    /** A Today whose wired piano is unplugged, with [remembered] stored and advertising; the helper is started. */
    private suspend fun TestScope.autoConnecting(connect: PianoAutoConnect = autoConnect): TodayViewModel {
        piano.unplug()
        piano.advertised = listOf(remembered)
        settings.update { it.copy(lastPiano = remembered) }
        val vm = viewModel(connect)
        connect.start(backgroundScope)
        runCurrent()
        return vm
    }

    @Test
    fun theChipSaysConnectingWhileTheHelperConnectsTheRememberedPiano() =
        runTest(dispatcher) {
            val gate = CompletableDeferred<Unit>()
            val gated =
                object : MidiDiscoveryPort by piano {
                    override suspend fun connect(device: MidiDevice) {
                        gate.await()
                        piano.connect(device)
                    }
                }
            val vm = autoConnecting(PianoAutoConnect(gated, piano, settings))
            assertEquals(AutoConnectState.Connecting(remembered), vm.state.value.autoConnect)
            assertNull(vm.state.value.piano)

            gate.complete(Unit)
            runCurrent()

            assertEquals(AutoConnectState.Ready(remembered), vm.state.value.autoConnect)
            assertEquals(PianoChip(remembered, Transport.BLE, null), vm.state.value.piano)
        }

    @Test
    fun theChipSaysNoPianoWhenNothingIsTriedAndBluetoothOffWhenOff() =
        runTest(dispatcher) {
            piano.unplug()
            val vm = viewModel()
            assertEquals(AutoConnectState.Idle, vm.state.value.autoConnect)
            piano.bluetoothProblem = BluetoothUnavailableException.Reason.BLUETOOTH_OFF
            autoConnect.stop()
            autoConnect.start(backgroundScope)
            runCurrent()
            assertEquals(AutoConnectState.BluetoothOff, vm.state.value.autoConnect)
            assertNull(vm.state.value.piano)
        }

    @Test
    fun theChipSaysCantReachAfterRepeatedFailures() =
        runTest(dispatcher) {
            piano.unplug()
            settings.update { it.copy(lastPiano = remembered) } // not advertising: every open fails
            val vm = viewModel()
            autoConnect.start(backgroundScope)
            advanceTimeBy(Tunables.AUTO_CONNECT_RETRY_INITIAL_MS * Tunables.AUTO_CONNECT_HINT_ATTEMPTS)
            runCurrent()
            assertEquals(
                AutoConnectState.Failing(remembered, Tunables.AUTO_CONNECT_HINT_ATTEMPTS),
                vm.state.value.autoConnect,
            )
        }

    @Test
    fun theChipAsksForBluetoothWhenThePermissionIsMissing() =
        runTest(dispatcher) {
            piano.bluetoothProblem = BluetoothUnavailableException.Reason.PERMISSION_DENIED
            val vm = autoConnecting()
            assertEquals(AutoConnectState.NeedsPermission, vm.state.value.autoConnect)
            assertEquals(emptyList(), piano.connectCalls)
        }

    @Test
    fun theChipNamesTheConnectedPianoItsTransportAndLatency() =
        runTest(dispatcher) {
            calibration.setLatencyOffsetNanos(piano.device.id, 18_400_000)
            assertEquals(PianoChip(piano.device, Transport.USB, 18), viewModel().state.value.piano)
        }

    @Test
    fun theChipReadsBluetoothAndUncalibratedPianos() =
        runTest(dispatcher) {
            val ble = FakePiano(device = MidiDevice("ble:AA:BB", "Casio", MidiTransport.BLUETOOTH))
            val bleConnect = PianoAutoConnect(ble, ble, settings).apply { start(backgroundScope) }
            val vm =
                TodayViewModel(
                    LearnerModel(Curriculum.graph, learnerRepository),
                    settings,
                    attempts,
                    ble,
                    bleConnect,
                    calibration,
                    clock,
                    TimeZone.UTC,
                    updateCheck,
                    INSTALLED,
                    SessionProgress(settings),
                    FakeInstrumentRepository(),
                )
            runCurrent()
            assertEquals(PianoChip(ble.device, Transport.BLE, null), vm.state.value.piano)
            val other = FakePiano(device = MidiDevice("midi-1", "Other"))
            val otherConnect = PianoAutoConnect(other, other, settings).apply { start(backgroundScope) }
            val vm2 =
                TodayViewModel(
                    LearnerModel(Curriculum.graph, learnerRepository),
                    settings,
                    attempts,
                    other,
                    otherConnect,
                    calibration,
                    clock,
                    TimeZone.UTC,
                    updateCheck,
                    INSTALLED,
                    SessionProgress(settings),
                    FakeInstrumentRepository(),
                )
            runCurrent()
            assertNull(
                vm2.state.value.piano
                    ?.transport,
            )
        }

    @Test
    fun aCalibrationStoreThatFailsLeavesTheLatencyOut() =
        runTest(dispatcher) {
            calibration.failing = true
            assertEquals(PianoChip(piano.device, Transport.USB, null), viewModel().state.value.piano)
        }

    @Test
    fun `chip shows the Ready piano, not the first listed`() =
        runTest(dispatcher) {
            piano.bonded = listOf(remembered)
            piano.connect(remembered) // USB piano.device is first listed; remembered BLE is second
            settings.update { it.copy(lastPiano = remembered) }
            val vm = viewModel()

            assertEquals(PianoChip(remembered, Transport.BLE, null), vm.state.value.piano)
        }

    @Test
    fun `the Use chip opens Pianos with that device to check`() =
        runTest(dispatcher) {
            settings.update { it.copy(lastPiano = remembered) }
            val vm = viewModel()
            assertEquals(AutoConnectState.Unavailable(remembered, piano.device), vm.state.value.autoConnect)
            val checks = mutableListOf<MidiDevice>()
            backgroundScope.launch { vm.pianoChecks.collect { checks += it } }

            vm.use(piano.device)
            runCurrent()

            assertEquals(listOf(piano.device), checks)
            // Nothing is remembered until a note arrives on Pianos.
            assertEquals(remembered, settings.settings.first().lastPiano)
            assertNull(vm.state.value.piano)
        }

    @Test
    fun allCaughtUpState() =
        runTest(dispatcher) {
            // A learner with every skill introduced, nothing due and every concept passed: no cold open, no lesson.
            // The course was passed today, so the later-day check is not due yet.
            passTheWholeCourse("2026-11-18")
            givenStates(
                *Curriculum.graph.skills
                    .map {
                        skillState(it.id, dueDay = LocalDate(2026, 12, 1), learned = true)
                    }.toTypedArray(),
            )
            val vm = viewModel()

            assertTrue(vm.state.value.caughtUp)
            assertNull(vm.state.value.coldOpen)
        }

    @Test
    fun aFreshLearnerHasALessonAndIsNotCaughtUp() =
        runTest(dispatcher) {
            val vm = viewModel()

            assertFalse(vm.state.value.caughtUp)
            assertIs<Card.Lesson>(assertNotNull(vm.state.value.session).cards.single())
        }

    @Test
    fun greetingFollowsTheTimeOfDay() =
        runTest(dispatcher) {
            val vm = viewModel()
            assertEquals(Greeting.MORNING, vm.state.value.greeting)
            clock.advance(kotlin.time.Duration.parse("PT3H"))
            vm.refresh()
            runCurrent()
            assertEquals(Greeting.AFTERNOON, vm.state.value.greeting)
            clock.advance(kotlin.time.Duration.parse("PT6H"))
            vm.refresh()
            runCurrent()
            assertEquals(Greeting.EVENING, vm.state.value.greeting)
        }

    @Test
    fun aStoreThatFailsShowsTheErrorUntilRefreshWorks() =
        runTest(dispatcher) {
            attempts.failing = true
            val vm = viewModel()
            assertTrue(vm.state.value.storageFailed)
            assertNull(vm.state.value.session)
            assertFalse(vm.state.value.caughtUp)

            attempts.failing = false
            vm.refresh()
            runCurrent()
            assertFalse(vm.state.value.storageFailed)
            assertNotNull(vm.state.value.session)
        }

    @Test
    fun aRunAfterMidnightCountsInThisWeeksDots() =
        runTest(dispatcher) {
            // Monday 02:00: the learner day is still Sunday, but a run at 01:00 on Monday is a Monday practice day.
            val monday = FakeWallClock(Instant.parse("2026-11-16T02:00:00Z"))
            playedOn("2026-11-16", id = "early", hour = "01")
            val vm =
                TodayViewModel(
                    LearnerModel(Curriculum.graph, learnerRepository),
                    settings,
                    attempts,
                    piano,
                    autoConnect,
                    calibration,
                    monday,
                    TimeZone.UTC,
                    updateCheck,
                    INSTALLED,
                    SessionProgress(settings),
                    FakeInstrumentRepository(),
                ).also { runCurrent() }

            assertEquals(
                1,
                vm.state.value.week
                    ?.daysPlayed,
            )
            assertEquals(1, vm.state.value.practicedDays)
        }

    @Test
    fun nothingDueOrNewStillOffersTheSongOfALearnedUnit() =
        runTest(dispatcher) {
            passTheWholeCourse("2026-11-18")
            givenStates(
                *Curriculum.graph.skills
                    .map { skillState(it.id, dueDay = LocalDate(2026, 12, 1), learned = true) }
                    .toTypedArray(),
            )
            val vm = viewModel()

            // Everything learned also opens the top sight-reading level: the song shares the day with that card.
            val cards = assertNotNull(vm.state.value.session).cards
            assertEquals(listOf(Card.Song::class, Card.SightReading::class), cards.map { it::class })
            assertEquals(DailyBudget.MIN_20.minutes, cards.sumOf { it.minutes })
            assertEquals(
                0,
                vm.state.value.session
                    ?.lessonMinutes,
            )
        }

    @Test
    fun aCleanWaitRunMovesTheSongToTheNextRung() =
        runTest(dispatcher) {
            givenStates(
                skillState(Skills.FINGER_NUMBER_TUNES.id, dueDay = LocalDate(2026, 12, 1), learned = true),
                skillState(Skills.RH_C_POSITION.id, dueDay = LocalDate(2026, 12, 1), learned = true),
                skillState(Skills.STEADY_BEAT.id, dueDay = LocalDate(2026, 12, 1), learned = true),
            )
            val first =
                assertIs<Card.Song>(
                    assertNotNull(viewModel().state.value.session).cards.filterIsInstance<Card.Song>().single(),
                )
            playedOn("2026-11-10", band = Band.CLEAN, passageId = first.passage.id)
            val vm = viewModel()

            val song = assertNotNull(vm.state.value.session).cards.filterIsInstance<Card.Song>().single()
            assertEquals(first.passage.id, song.passage.id)
            assertEquals(TempoRung.P60, song.rung)
        }

    private fun sightCard(vm: TodayViewModel) =
        assertNotNull(vm.state.value.session).cards.filterIsInstance<Card.SightReading>().singleOrNull()

    @Test
    fun sightLevelFromStoredAttempts() =
        runTest(dispatcher) {
            givenStates(
                skillState(Skills.STAFF_STEPS.id, dueDay = LocalDate(2026, 12, 1), learned = true),
                skillState(Skills.TREBLE_CLEF.id, dueDay = LocalDate(2026, 12, 1), learned = true),
            )
            // Two clean first plays on earlier days move level 1 up to 2; the card is offered at level 2.
            playedOn("2026-11-16", id = "s-1", passageId = "sight:1:1", band = Band.CLEAN)
            playedOn("2026-11-17", id = "s-2", passageId = "sight:1:2", band = Band.CLEAN)
            val vm = viewModel()

            val card = assertNotNull(sightCard(vm))
            assertEquals(2, card.level)
            assertEquals(SightReadingGenerator.idOf(2, today.toEpochDays()), card.passage.id)
            assertEquals(TodayTarget.SightReading(piano.device, card.passage.id), targetOf(card, piano.device))
        }

    @Test
    fun noSightCardUntilTheFirstSightSkillIsLearned() =
        runTest(dispatcher) {
            givenStates(skillState(Skills.MIDDLE_C.id))
            assertNull(sightCard(viewModel()))
        }

    @Test
    fun noSightCardOnceTodaysExerciseWasPlayed() =
        runTest(dispatcher) {
            givenStates(skillState(Skills.STAFF_STEPS.id, dueDay = LocalDate(2026, 12, 1), learned = true))
            playedOn("2026-11-18", id = "s-1", passageId = "sight:1:1", band = Band.GOOD)
            assertNull(sightCard(viewModel()))
        }

    @Test
    fun seedIsTheLearnerDay() =
        runTest(dispatcher) {
            givenStates(skillState(Skills.STAFF_STEPS.id, dueDay = LocalDate(2026, 12, 1), learned = true))
            assertEquals(
                SightReadingGenerator.idOf(1, today.toEpochDays()),
                assertNotNull(sightCard(viewModel())).passage.id,
            )
            // 02:00 UTC is still the previous learner day (the day starts at 04:00).
            val early =
                TodayViewModel(
                    LearnerModel(Curriculum.graph, learnerRepository),
                    settings,
                    attempts,
                    piano,
                    autoConnect,
                    calibration,
                    FakeWallClock(Instant.parse("2026-11-18T02:00:00Z")),
                    TimeZone.UTC,
                    updateCheck,
                    INSTALLED,
                    SessionProgress(settings),
                    FakeInstrumentRepository(),
                ).also { runCurrent() }
            assertEquals(
                SightReadingGenerator.idOf(1, LocalDate(2026, 11, 17).toEpochDays()),
                assertNotNull(sightCard(early)).passage.id,
            )
        }

    @Test
    fun noSightCardAfterMidnightBeforeTheLearnerDayStarts() =
        runTest(dispatcher) {
            givenStates(skillState(Skills.STAFF_STEPS.id, dueDay = LocalDate(2026, 12, 1), learned = true))
            // Played at 23:00 on the 17th; at 01:00 on the 18th it is still the same learner day.
            playedOn("2026-11-17", id = "s-1", passageId = "sight:1:1", hour = "23")
            val vm =
                TodayViewModel(
                    LearnerModel(Curriculum.graph, learnerRepository),
                    settings,
                    attempts,
                    piano,
                    autoConnect,
                    calibration,
                    FakeWallClock(Instant.parse("2026-11-18T01:00:00Z")),
                    TimeZone.UTC,
                    updateCheck,
                    INSTALLED,
                    SessionProgress(settings),
                    FakeInstrumentRepository(),
                ).also { runCurrent() }

            assertNull(sightCard(vm))
        }
}
