package pianoanchor.feature.songs

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import pianoanchor.core.model.Attempt
import pianoanchor.core.model.Band
import pianoanchor.core.model.Instrument
import pianoanchor.core.model.MidiDevice
import pianoanchor.core.model.MidiNote
import pianoanchor.core.model.MidiTransport
import pianoanchor.core.model.PassageComplete
import pianoanchor.core.model.PlayedNote
import pianoanchor.core.model.Rating
import pianoanchor.core.model.RunMode
import pianoanchor.engine.content.Curriculum
import pianoanchor.engine.content.PieceStatus
import pianoanchor.engine.content.PieceView
import pianoanchor.engine.content.Skills
import pianoanchor.engine.learner.LearnerModel
import pianoanchor.engine.lesson.CourseProgress
import pianoanchor.engine.matcher.TempoRung
import pianoanchor.engine.midi.PianoAutoConnect
import pianoanchor.testing.FakeAttemptRepository
import pianoanchor.testing.FakeInstrumentRepository
import pianoanchor.testing.FakeLearnerRepository
import pianoanchor.testing.FakePiano
import pianoanchor.testing.FakeSettingsRepository
import pianoanchor.testing.FakeTone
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
class SongsViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val attempts = FakeAttemptRepository()
    private val learnerRepository = FakeLearnerRepository()
    private val piano = FakePiano(device = MidiDevice("usb:Roland/FP-30X", "FP-30X"))
    private val tone = FakeTone()
    private val instruments = FakeInstrumentRepository()
    private val settings = FakeSettingsRepository()
    private val autoConnect = PianoAutoConnect(piano, piano, settings)

    @BeforeTest
    fun setUp() = Dispatchers.setMain(dispatcher)

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.viewModel(): SongsViewModel {
        autoConnect.start(backgroundScope)
        return SongsViewModel(
            attempts,
            LearnerModel(Curriculum.graph, learnerRepository),
            autoConnect,
            tone,
            TimeZone.UTC,
            instruments,
        ).also { runCurrent() }
    }

    @Test
    fun `piano is the Ready piano, not the first listed`() =
        runTest(dispatcher) {
            val bonded = MidiDevice("ble:AA:BB:CC:DD:EE:01", "Casio CDP-S160", MidiTransport.BLUETOOTH)
            piano.bonded = listOf(bonded)
            piano.connect(bonded)
            settings.update { it.copy(lastPiano = bonded) }

            val vm = viewModel()
            advanceUntilIdle()

            assertEquals(bonded, vm.state.value.piano)
        }

    @Test
    fun `next follows the Ready piano's pedal`() =
        runTest(dispatcher) {
            CourseProgress
                .skills(Curriculum)
                .takeWhile { it != Skills.SUSTAIN_PEDAL }
                .forEach { playClean("a-${it.id}", Curriculum.passages.first { p -> it.id in p.skills }.id, null) }
            val seen = Instant.parse("2026-11-15T09:00:00Z")
            instruments.upsert(Instrument(piano.device.id, "FP-30X", null, seen, seen))

            assertEquals(Skills.SUSTAIN_PEDAL.id, viewModel().state.value.next)

            instruments.setSustainPedal(piano.device.id, false, seen)
            assertEquals(Skills.LEGATO_SONG.id, viewModel().state.value.next)
        }

    @Test
    fun `no Ready piano gives null`() =
        runTest(dispatcher) {
            val vm = viewModel()
            advanceUntilIdle()
            assertEquals(piano.device, vm.state.value.piano) // one listed, none remembered: Ready

            piano.unplug() // nothing listed: no Ready piano
            runCurrent()

            assertNull(vm.state.value.piano)
        }

    private suspend fun playClean(
        id: String,
        passageId: String,
        rung: TempoRung?,
        hintShown: Boolean = false,
        mode: RunMode = RunMode.PRACTICE,
        startedAt: Instant = Instant.parse("2026-11-15T09:00:00Z"),
    ) {
        val passage = checkNotNull(Curriculum.passage(passageId))
        attempts.save(
            Attempt(
                id = id,
                passageId = passageId,
                deviceId = "usb-1",
                startedAt = startedAt,
                durationNanos = 1,
                stepCount = 1,
                wrongNotes = 0,
                incompleteChords = 0,
                accuracy = 1.0,
                band = Band.CLEAN,
                events = emptyList(),
                tempoBpm = rung?.bpm(passage),
                playedNotes = emptyList(),
                hintShown = hintShown,
                mode = mode,
            ),
        )
    }

    private fun SongsViewModel.piece(id: String): PieceView =
        checkNotNull(state.value.pieces).first { it.passage.id == "builtin:$id" }

    @Test
    fun aPlacedLearnersNextMarkerIsTheStartUnitsFirstConcept() =
        runTest(dispatcher) {
            val unit0 =
                Curriculum.units
                    .first()
                    .skills
                    .toSet()
            LearnerModel(Curriculum.graph, learnerRepository).place(unit0, LocalDate(2026, 11, 15))
            val vm = viewModel()

            assertEquals(Skills.RH_C_POSITION.id, vm.state.value.next)
            assertEquals(unit0, vm.state.value.passed)
        }

    @Test
    fun listsPiecesWithStatus() =
        runTest(dispatcher) {
            playClean("a", "builtin:lightly-row", TempoRung.P60)
            val vm = viewModel()

            assertEquals(PieceStatus.IN_PROGRESS, vm.piece("lightly-row").status)
            assertEquals(PieceStatus.NEW, vm.piece("hot-cross-buns").status)
            assertEquals(PieceStatus.NEW, vm.piece("when-the-saints-go-marching-in").status)
            // Nothing is learned, yet the last piece is as open as the first.
            assertEquals(PieceStatus.NEW, vm.piece("four-chord-walk").status)
            assertEquals(PieceStatus.NEW, vm.piece("jingle-bells").status)
            assertEquals(PieceStatus.NEW, vm.piece("go-tell-aunt-rhody").status)
            assertEquals(21, checkNotNull(vm.state.value.pieces).size)
            assertFalse(vm.state.value.storageFailed)
        }

    @Test
    fun aPieceCleanAtFullTempoWithUnstarredSkillsIsMemoryReady() =
        runTest(dispatcher) {
            playClean("a", "builtin:ode-to-joy", TempoRung.P100)
            playClean("b", "builtin:au-clair-de-la-lune", TempoRung.P60)
            val vm = viewModel()

            assertTrue(vm.piece("ode-to-joy").memoryReady)
            assertFalse(vm.piece("au-clair-de-la-lune").memoryReady)
        }

    @Test
    fun aTapOpensPracticeWithPassageAndRung() =
        runTest(dispatcher) {
            playClean("a", "builtin:ode-to-joy", TempoRung.P70)
            playClean("b", "builtin:au-clair-de-la-lune", TempoRung.P100)
            val vm = viewModel()

            assertEquals(
                SongsTarget.Practice(piano.device, "builtin:ode-to-joy", TempoRung.P85),
                vm.target(vm.piece("ode-to-joy")),
            )
            assertEquals(
                SongsTarget.Practice(piano.device, "builtin:hot-cross-buns", TempoRung.WAIT),
                vm.target(vm.piece("hot-cross-buns")),
            )
            assertEquals(
                SongsTarget.Practice(piano.device, "builtin:au-clair-de-la-lune", TempoRung.WAIT, RunMode.MEMORY),
                vm.target(vm.piece("au-clair-de-la-lune")),
            )

            playClean(
                "recall",
                "builtin:au-clair-de-la-lune",
                TempoRung.P60,
                mode = RunMode.MEMORY,
                startedAt = Instant.parse("2026-11-16T09:00:00Z"),
            )
            vm.refresh()
            runCurrent()
            val memorised = vm.piece("au-clair-de-la-lune")
            assertTrue(memorised.memorised)
            assertEquals(SongsTarget.Practice(piano.device, memorised.passage.id, TempoRung.P100), vm.target(memorised))

            piano.unplug()
            runCurrent()
            assertEquals(SongsTarget.Pianos, vm.target(vm.piece("ode-to-joy")))
        }

    @Test
    fun everyPieceOpensPracticeWhateverIsLearned() =
        runTest(dispatcher) {
            val vm = viewModel()

            val pieces = checkNotNull(vm.state.value.pieces)
            assertTrue(pieces.isNotEmpty())
            pieces.forEach { assertIs<SongsTarget.Practice>(vm.target(it), it.passage.id) }
        }

    @Test
    fun refreshesAfterReturningFromPractice() =
        runTest(dispatcher) {
            val vm = viewModel()
            assertEquals(PieceStatus.NEW, vm.piece("lightly-row").status)

            playClean("a", "builtin:lightly-row", TempoRung.P60)
            vm.refresh()
            runCurrent()

            val piece = vm.piece("lightly-row")
            assertEquals(PieceStatus.IN_PROGRESS, piece.status)
            assertEquals(1, piece.cleanRungs)
        }

    @Test
    fun aConceptPassesOnACleanUnaidedWaitRunAndTheFirstUnpassedIsNext() =
        runTest(dispatcher) {
            val vm = viewModel()
            assertEquals(emptySet(), vm.state.value.passed)
            assertEquals(Skills.HAND_SHAPE.id, vm.state.value.next)

            // A clean wait-mode run of Middle C march passes middle-c; hand-shape stays next (map order).
            playClean("a", "builtin:middle-c-march", null)
            vm.refresh()
            runCurrent()

            assertEquals(setOf(Skills.MIDDLE_C.id), vm.state.value.passed)
            assertEquals(Skills.HAND_SHAPE.id, vm.state.value.next)
        }

    @Test
    fun aCleanRunWithHintsDoesNotPassTheConcept() =
        runTest(dispatcher) {
            playClean("a", "builtin:middle-c-march", null, hintShown = true)
            val vm = viewModel()
            assertEquals(emptySet(), vm.state.value.passed)
            assertEquals(Skills.HAND_SHAPE.id, vm.state.value.next)
        }

    @Test
    fun aPassedConceptIsLearnedOnceAQuizOnALaterDayIsPassed() =
        runTest(dispatcher) {
            val hot = checkNotNull(Curriculum.passage("builtin:hot-cross-buns"))
            val concepts = hot.skills.filter { id -> CourseProgress.skills(Curriculum).any { it.id == id } }
            playClean("a", hot.id, null)
            val model = LearnerModel(Curriculum.graph, learnerRepository)
            // The run was on 2026-11-15; a quiz the same day doesn't count, one the next day does.
            concepts.forEach { model.recordQuiz(it, Rating.GOOD, LocalDate(2026, 11, 15), "q1") }
            val vm = viewModel()
            // Everything the piece trains but its own concepts stays unpassed, so only the piece's row is checked.
            assertEquals(emptySet(), vm.state.value.learned)
            assertEquals(concepts.toSet(), vm.state.value.passed)
            assertFalse(vm.state.value.isLearned(vm.piece("hot-cross-buns")))

            concepts.forEach { model.recordQuiz(it, Rating.GOOD, LocalDate(2026, 11, 16), "q2") }
            vm.refresh()
            runCurrent()

            assertEquals(concepts.toSet(), vm.state.value.learned)
            assertTrue(vm.state.value.isPassed(vm.piece("hot-cross-buns")))
            assertTrue(vm.state.value.isLearned(vm.piece("hot-cross-buns")))
        }

    @Test
    fun aPieceIsPassedWhenItsConceptsAreAndMarksTheNextConcept() =
        runTest(dispatcher) {
            // The concepts before the first tunes are passed through their first passages.
            CourseProgress
                .skills(Curriculum)
                .takeWhile { it != Skills.FINGER_NUMBER_TUNES }
                .forEach { skill ->
                    val passage = Curriculum.passages.first { skill.id in it.skills }
                    playClean("p-${passage.id}", passage.id, null)
                }
            val vm = viewModel()

            val hot = vm.piece("hot-cross-buns")
            assertEquals(Skills.FINGER_NUMBER_TUNES.id, vm.state.value.next)
            assertTrue(vm.state.value.isNext(hot))
            assertFalse(vm.state.value.isPassed(hot))

            playClean("hot", hot.passage.id, null)
            vm.refresh()
            runCurrent()

            assertTrue(vm.state.value.isPassed(vm.piece("hot-cross-buns")))
            assertFalse(vm.state.value.isNext(vm.piece("hot-cross-buns")))
            // A piece of the More songs unit has no course concept: no tick, no chip.
            val saints = vm.piece("when-the-saints-go-marching-in")
            assertFalse(vm.state.value.isPassed(saints))
            assertFalse(vm.state.value.isNext(saints))
        }

    @Test
    fun aFailedReadClearsThePasses() =
        runTest(dispatcher) {
            playClean("a", "builtin:middle-c-march", null)
            val vm = viewModel()
            assertEquals(setOf(Skills.MIDDLE_C.id), vm.state.value.passed)

            attempts.failing = true
            vm.refresh()
            runCurrent()

            assertEquals(emptySet(), vm.state.value.passed)
            assertNull(vm.state.value.next)
        }

    @Test
    fun anUnreadableStoreShowsAnErrorUntilRefreshed() =
        runTest(dispatcher) {
            attempts.failing = true
            val vm = viewModel()
            assertTrue(vm.state.value.storageFailed)
            assertNull(vm.state.value.pieces)

            attempts.failing = false
            vm.refresh()
            runCurrent()
            assertFalse(vm.state.value.storageFailed)
            assertNotNull(vm.state.value.pieces)
        }

    private val ode = "builtin:ode-to-joy"

    private suspend fun fullRun(
        id: String,
        at: String,
        complete: Boolean = true,
        tempoBpm: Int? = null,
        pitches: List<Int> = listOf(60, 62),
    ) = attempts.save(
        Attempt(
            id = id,
            passageId = ode,
            deviceId = "usb-1",
            startedAt = Instant.parse(at),
            durationNanos = 1,
            stepCount = 1,
            wrongNotes = 0,
            incompleteChords = 0,
            accuracy = 1.0,
            band = Band.GOOD,
            events = if (complete) listOf(PassageComplete(0, 0)) else emptyList(),
            tempoBpm = tempoBpm,
            playedNotes =
                pitches.mapIndexed { i, pitch ->
                    PlayedNote(MidiNote(pitch), 70, i * 500 * MS, (i * 500 + 200) * MS, (i * 500 + 200) * MS)
                },
        ),
    )

    private fun SongsViewModel.rows() = checkNotNull(checkNotNull(state.value.takes).rows)

    @Test
    fun takesButtonOnlyForPiecesWithAFullRun() =
        runTest(dispatcher) {
            fullRun("a", "2026-11-10T09:00:00Z")
            // An unfinished run of another piece is no full run.
            playClean("b", "builtin:lightly-row", TempoRung.P60)
            val vm = viewModel()

            assertEquals(setOf(ode), vm.state.value.withTakes)
        }

    @Test
    fun sheetListsNewestFirstWithDay1Pinned() =
        runTest(dispatcher) {
            fullRun("a", "2026-11-10T09:00:00Z", tempoBpm = 60)
            fullRun("b", "2026-11-12T09:00:00Z")
            fullRun("c", "2026-11-14T09:00:00Z")
            val vm = viewModel()

            vm.openTakes(ode)
            assertEquals(
                "Ode to Joy",
                vm.state.value.takes
                    ?.title,
            )
            assertNull(
                vm.state.value.takes
                    ?.rows,
            )
            runCurrent()

            assertEquals(listOf("a", "c", "b"), vm.rows().map { it.attemptId })
            assertEquals(LocalDate(2026, 11, 10), vm.rows().first().date)
            assertEquals(60, vm.rows().first().tempoBpm)
            assertNull(vm.rows().last().tempoBpm)
            assertEquals(Band.GOOD, vm.rows().first().band)
            assertEquals(
                2,
                vm
                    .rows()
                    .first()
                    .dots.size,
            )
        }

    @Test
    fun day1IsNotRepeated() =
        runTest(dispatcher) {
            fullRun("a", "2026-11-10T09:00:00Z")
            fullRun("b", "2026-11-12T09:00:00Z")
            val vm = viewModel()

            vm.openTakes(ode)
            runCurrent()

            assertEquals(listOf("a", "b"), vm.rows().map { it.attemptId })
        }

    @Test
    fun theListHoldsTheLatestTenAndDay1() =
        runTest(dispatcher) {
            fullRun("day1", "2026-10-01T09:00:00Z")
            (1..12).forEach { fullRun("r$it", "2026-11-%02dT09:00:00Z".format(it)) }
            val vm = viewModel()

            vm.openTakes(ode)
            runCurrent()

            assertEquals(listOf("day1") + (12 downTo 3).map { "r$it" }, vm.rows().map { it.attemptId })
        }

    @Test
    fun unfinishedRunsAreLeftOut() =
        runTest(dispatcher) {
            fullRun("a", "2026-11-10T09:00:00Z")
            fullRun("b", "2026-11-12T09:00:00Z", complete = false)
            val vm = viewModel()

            vm.openTakes(ode)
            runCurrent()

            assertEquals(listOf("a"), vm.rows().map { it.attemptId })
        }

    @Test
    fun anUnknownPieceOpensNoSheet() =
        runTest(dispatcher) {
            val vm = viewModel()

            vm.openTakes("builtin:nope")
            vm.play("nope")

            assertNull(vm.state.value.takes)
            assertTrue(tone.played.isEmpty())
        }

    @Test
    fun playSoundsTheTakeAndStopsTheOtherOne() =
        runTest(dispatcher) {
            fullRun("a", "2026-11-10T09:00:00Z", pitches = listOf(60, 64))
            fullRun("b", "2026-11-12T09:00:00Z", pitches = listOf(67))
            val vm = viewModel()
            vm.openTakes(ode)
            runCurrent()

            vm.play("a")
            runCurrent()
            assertEquals(
                "a",
                vm.state.value.takes
                    ?.playing,
            )
            assertEquals(listOf(listOf(60, 64)), tone.played.map { tones -> tones.map { it.note.number } })

            vm.play("b")
            runCurrent()
            assertEquals(
                "b",
                vm.state.value.takes
                    ?.playing,
            )
            assertEquals(2, tone.played.size)
            assertTrue(tone.playing)

            // It ends by itself.
            advanceUntilIdle()
            assertNull(
                vm.state.value.takes
                    ?.playing,
            )
            assertFalse(tone.playing)
        }

    @Test
    fun stopSilencesTheTake() =
        runTest(dispatcher) {
            fullRun("a", "2026-11-10T09:00:00Z")
            val vm = viewModel()
            vm.openTakes(ode)
            runCurrent()
            vm.play("a")
            runCurrent()

            vm.stop()
            runCurrent()

            assertNull(
                vm.state.value.takes
                    ?.playing,
            )
            assertFalse(tone.playing)
        }

    @Test
    fun closingTheSheetStopsPlayback() =
        runTest(dispatcher) {
            fullRun("a", "2026-11-10T09:00:00Z")
            val vm = viewModel()
            vm.openTakes(ode)
            runCurrent()
            vm.play("a")
            runCurrent()
            assertTrue(tone.playing)

            vm.closeTakes()
            runCurrent()

            assertNull(vm.state.value.takes)
            assertFalse(tone.playing)
            // A closed sheet has nothing to play.
            vm.play("a")
            runCurrent()
            assertEquals(1, tone.played.size)
        }

    @Test
    fun openingPracticeStopsPlayback() =
        runTest(dispatcher) {
            fullRun("a", "2026-11-10T09:00:00Z")
            val vm = viewModel()
            vm.openTakes(ode)
            runCurrent()
            vm.play("a")
            runCurrent()

            assertIs<SongsTarget.Practice>(vm.target(vm.piece("ode-to-joy")))
            runCurrent()

            assertNull(vm.state.value.takes)
            assertFalse(tone.playing)
        }

    @Test
    fun storageErrorShowsRetry() =
        runTest(dispatcher) {
            fullRun("a", "2026-11-10T09:00:00Z")
            val vm = viewModel()
            attempts.failing = true

            vm.openTakes(ode)
            runCurrent()
            assertTrue(checkNotNull(vm.state.value.takes).failed)
            assertNull(
                vm.state.value.takes
                    ?.rows,
            )

            attempts.failing = false
            vm.retryTakes()
            runCurrent()

            assertFalse(checkNotNull(vm.state.value.takes).failed)
            assertEquals(listOf("a"), vm.rows().map { it.attemptId })
        }

    @Test
    fun retryWithoutASheetDoesNothing() =
        runTest(dispatcher) {
            val vm = viewModel()

            vm.retryTakes()

            assertNull(vm.state.value.takes)
        }
}

private const val MS = 1_000_000L
