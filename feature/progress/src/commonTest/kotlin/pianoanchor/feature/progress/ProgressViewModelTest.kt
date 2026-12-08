package pianoanchor.feature.progress

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import pianoanchor.core.model.Attempt
import pianoanchor.core.model.Band
import pianoanchor.core.model.BarRange
import pianoanchor.core.model.Instrument
import pianoanchor.core.model.MidiNote
import pianoanchor.core.model.PassageComplete
import pianoanchor.core.model.PlayedNote
import pianoanchor.core.model.RunMode
import pianoanchor.core.model.Settings
import pianoanchor.core.model.Skill
import pianoanchor.engine.content.Curriculum
import pianoanchor.engine.content.Skills
import pianoanchor.engine.learner.LearnerModel
import pianoanchor.engine.lesson.CourseProgress
import pianoanchor.engine.progress.Highlight
import pianoanchor.testing.FakeAttemptRepository
import pianoanchor.testing.FakeInstrumentRepository
import pianoanchor.testing.FakeLearnerRepository
import pianoanchor.testing.FakeSettingsRepository
import pianoanchor.testing.FakeTone
import pianoanchor.testing.FakeWallClock
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

private const val MS = 1_000_000L

@OptIn(ExperimentalCoroutinesApi::class)
@Suppress("MagicNumber") // Dates and timestamps of the scenarios.
class ProgressViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    // Wednesday 2026-11-18; the week started on Monday the 16th.
    private val now = Instant.parse("2026-11-18T10:00:00Z")
    private val attempts = FakeAttemptRepository()
    private val learnerRepository = FakeLearnerRepository()
    private val learner = LearnerModel(Curriculum.graph, learnerRepository)
    private val settings = FakeSettingsRepository(Settings(weeklyGoalDays = 4))
    private val tone = FakeTone()
    private val instruments = FakeInstrumentRepository()
    private val clock = FakeWallClock(now)
    private val piece = Curriculum.passages.first { it.piece }
    private val other = Curriculum.passages.first { it.piece && it.id != piece.id }
    private val opened = mutableListOf<ProgressViewModel>()

    @BeforeTest
    fun setUp() = Dispatchers.setMain(dispatcher)

    @AfterTest
    fun tearDown() {
        opened.forEach { it.stop() }
        Dispatchers.resetMain()
    }

    private fun TestScope.viewModel(): ProgressViewModel =
        ProgressViewModel(attempts, learner, settings, tone, clock, TimeZone.UTC, instruments, dispatcher)
            .also {
                opened += it
                runCurrent()
            }

    private suspend fun played(
        id: String,
        at: String,
        passageId: String = piece.id,
        durationMinutes: Long = 1,
        spot: BarRange? = null,
        notes: List<PlayedNote> = emptyList(),
        tempoBpm: Int? = null,
    ) = attempts.save(
        Attempt(
            id = id,
            passageId = passageId,
            deviceId = "usb-1",
            startedAt = Instant.parse(at),
            durationNanos = durationMinutes * 60_000_000_000L,
            stepCount = 1,
            wrongNotes = 0,
            incompleteChords = 0,
            accuracy = 1.0,
            band = Band.CLEAN,
            events = listOf(PassageComplete(0, 0)),
            tempoBpm = tempoBpm,
            playedNotes = notes,
            spot = spot,
        ),
    )

    private fun note(
        pitch: Int,
        downMs: Long,
    ) = PlayedNote(MidiNote(pitch), 70, downMs * MS, (downMs + 200) * MS, (downMs + 200) * MS)

    @Test
    fun weekStatusFollowsTheGoalAndThePlayedDays() =
        runTest {
            played("a-1", "2026-11-16T09:00:00Z")
            played("a-2", "2026-11-17T09:00:00Z")

            val week = assertNotNull(viewModel().state.value.week)

            assertEquals(LocalDate(2026, 11, 16), week.weekStart)
            assertEquals(2, week.daysPlayed)
            assertEquals(4, week.goalDays)
            assertTrue(week.canPause)
        }

    @Test
    fun minutesRunMondayToSundayWithTodayMarked() =
        runTest {
            played("a-1", "2026-11-16T09:00:00Z", durationMinutes = 12)
            played("a-2", "2026-11-18T09:00:00Z", durationMinutes = 5, passageId = other.id)
            played("a-3", "2026-11-18T10:00:00Z", durationMinutes = 2)
            played("a-old", "2026-11-15T09:00:00Z", durationMinutes = 30)

            val state = viewModel().state.value

            assertEquals(listOf(12, 0, 7, 0, 0, 0, 0), state.minutesByDay)
            assertEquals(2, state.todayIndex)
        }

    /** A clean wait-mode run with no hint of a passage that teaches [skill], started at [at]: it passes the concept. */
    private suspend fun passConcept(
        skill: Skill,
        at: String,
    ) {
        val passage = Curriculum.passages.first { skill.id in it.skills }
        attempts.save(attempt("p-$at", passage.id).copy(startedAt = Instant.parse(at), tempoBpm = null))
    }

    @Test
    fun `highlights list this week's new concept and the next one`() =
        runTest {
            passConcept(Skills.HAND_SHAPE, "2026-11-17T09:00:00Z")

            val highlights = assertNotNull(viewModel().state.value.highlights)

            assertTrue(Highlight.NewConcept(Skills.HAND_SHAPE) in highlights.items)
            assertNotNull(highlights.nextConcept)
        }

    @Test
    fun `a last piano without a pedal gives the legato song as next`() =
        runTest {
            CourseProgress
                .skills(Curriculum)
                .takeWhile { it != Skills.SUSTAIN_PEDAL }
                .forEachIndexed { i, skill -> passConcept(skill, "2026-11-10T09:%02d:00Z".format(i)) }
            val seen = Instant.parse("2026-11-12T09:00:00Z")
            instruments.upsert(Instrument("usb-1", "Piano", null, seen, seen))

            assertEquals(Skills.SUSTAIN_PEDAL, assertNotNull(viewModel().state.value.highlights).nextConcept)

            instruments.setSustainPedal("usb-1", false, seen)
            assertEquals(Skills.LEGATO_SONG, assertNotNull(viewModel().state.value.highlights).nextConcept)
        }

    @Test
    fun `highlights of a browsed week have no next concept`() =
        runTest {
            passConcept(Skills.HAND_SHAPE, "2026-11-10T09:00:00Z")
            val viewModel = viewModel()
            assertFalse(
                Highlight.NewConcept(Skills.HAND_SHAPE) in assertNotNull(viewModel.state.value.highlights).items,
            )

            viewModel.onPreviousWeek()
            runCurrent()

            val highlights = assertNotNull(viewModel.state.value.highlights)
            assertTrue(Highlight.NewConcept(Skills.HAND_SHAPE) in highlights.items)
            assertNull(highlights.nextConcept)
        }

    private fun attempt(
        id: String,
        passageId: String,
    ) = Attempt(
        id = id,
        passageId = passageId,
        deviceId = "usb-1",
        startedAt = now,
        durationNanos = 1,
        stepCount = 1,
        wrongNotes = 0,
        incompleteChords = 0,
        accuracy = 1.0,
        band = Band.CLEAN,
        events = listOf(PassageComplete(0, 0)),
        tempoBpm = 60,
        playedNotes = emptyList(),
        mode = RunMode.PERFORM,
        hintShown = false,
    )

    @Test
    fun compareShowsTheFirstAndLatestRunsOnDifferentDays() =
        runTest {
            played("a-1", "2026-11-10T09:00:00Z", notes = listOf(note(60, 0)))
            played("a-2", "2026-11-12T09:00:00Z")
            played("a-3", "2026-11-18T09:00:00Z", notes = listOf(note(62, 0)))

            val compare = assertNotNull(viewModel().state.value.compare)

            assertEquals(piece, compare.passage)
            assertEquals("a-1", compare.day1.id)
            assertEquals("a-3", compare.today.id)
            assertEquals(LocalDate(2026, 11, 10), compare.day1Date)
            assertEquals(LocalDate(2026, 11, 18), compare.todayDate)
            assertEquals(1, compare.day1Lane.size)
        }

    @Test
    fun compareIsHiddenWhenBothTakesAreFromTheSameDay() =
        runTest {
            played("a-1", "2026-11-18T08:00:00Z")
            played("a-2", "2026-11-18T09:00:00Z")

            assertNull(viewModel().state.value.compare)
        }

    @Test
    fun compareIsHiddenWithOneTakeAndWithOnlySpotLoops() =
        runTest {
            played("a-1", "2026-11-10T09:00:00Z")
            played("a-2", "2026-11-12T09:00:00Z", passageId = other.id, spot = BarRange(1, 2))

            assertNull(viewModel().state.value.compare)
        }

    @Test
    fun `one full take shows the milestone`() =
        runTest {
            played("a-1", "2026-11-10T09:00:00Z")

            val state = viewModel().state.value

            assertNull(state.compare)
            val first = assertNotNull(state.firstTake)
            assertEquals(piece, first.passage)
            assertEquals("a-1", first.take.id)
            assertEquals(LocalDate(2026, 11, 10), first.date)
        }

    @Test
    fun `two takes on the same day keep the milestone`() =
        runTest {
            played("a-1", "2026-11-18T08:00:00Z")
            played("a-2", "2026-11-18T09:00:00Z")

            val state = viewModel().state.value

            assertNull(state.compare)
            assertEquals("a-1", assertNotNull(state.firstTake).take.id)
        }

    @Test
    fun `a take on a later day shows the comparison, not the milestone`() =
        runTest {
            played("a-1", "2026-11-10T09:00:00Z")
            played("a-2", "2026-11-18T09:00:00Z")

            val state = viewModel().state.value

            assertNotNull(state.compare)
            assertNull(state.firstTake)
        }

    @Test
    fun `no full take shows neither`() =
        runTest {
            played("a-1", "2026-11-10T09:00:00Z", passageId = other.id, spot = BarRange(1, 2))

            val state = viewModel().state.value

            assertNull(state.compare)
            assertNull(state.firstTake)
        }

    @Test
    fun `the milestone plays its take as Day 1 and ignores Today`() =
        runTest {
            played("a-1", "2026-11-10T09:00:00Z", notes = listOf(note(60, 0), note(64, 500)))
            val viewModel = viewModel()

            viewModel.play(Take.TODAY)
            runCurrent()
            assertNull(viewModel.state.value.playing)
            viewModel.play(Take.DAY_1)
            runCurrent()
            assertEquals(Take.DAY_1, viewModel.state.value.playing)
            assertEquals(listOf(listOf(60, 64)), tone.played.map { tones -> tones.map { it.note.number } })
            advanceTimeBy(10_000)
            runCurrent()
            assertNull(viewModel.state.value.playing)
        }

    @Test
    fun compareSkipsAPieceWithTakesOnOneDayForAnotherWithTwo() =
        runTest {
            played("a-1", "2026-11-10T09:00:00Z", passageId = other.id)
            played("a-2", "2026-11-12T09:00:00Z", passageId = other.id)
            played("a-3", "2026-11-18T08:00:00Z")
            played("a-4", "2026-11-18T09:00:00Z")

            assertEquals(
                other,
                viewModel()
                    .state.value.compare
                    ?.passage,
            )
        }

    @Test
    fun playDay1SendsItsTonesToTheSpeaker() =
        runTest {
            played("a-1", "2026-11-10T09:00:00Z", notes = listOf(note(60, 0), note(64, 500)))
            played("a-3", "2026-11-18T09:00:00Z", notes = listOf(note(62, 0)))
            val viewModel = viewModel()

            viewModel.play(Take.DAY_1)
            runCurrent()

            assertEquals(Take.DAY_1, viewModel.state.value.playing)
            assertEquals(listOf(listOf(60, 64)), tone.played.map { tones -> tones.map { it.note.number } })
            advanceTimeBy(10_000)
            runCurrent()
            assertNull(viewModel.state.value.playing)
        }

    @Test
    fun playingTheOtherTakeStopsTheFirst() =
        runTest {
            played("a-1", "2026-11-10T09:00:00Z", notes = listOf(note(60, 0), note(64, 5_000)))
            played("a-3", "2026-11-18T09:00:00Z", notes = listOf(note(62, 0)))
            val viewModel = viewModel()
            viewModel.play(Take.DAY_1)
            runCurrent()

            viewModel.play(Take.TODAY)
            runCurrent()

            assertEquals(Take.TODAY, viewModel.state.value.playing)
            assertEquals(2, tone.played.size)
            assertTrue(tone.playing)
            advanceTimeBy(1_000)
            runCurrent()
            assertNull(viewModel.state.value.playing)
            assertFalse(tone.playing)
        }

    @Test
    fun stopSilencesTheTake() =
        runTest {
            played("a-1", "2026-11-10T09:00:00Z", notes = listOf(note(60, 0)))
            played("a-3", "2026-11-18T09:00:00Z", notes = listOf(note(62, 0)))
            val viewModel = viewModel()
            viewModel.play(Take.TODAY)
            runCurrent()

            viewModel.stop()
            runCurrent()

            assertNull(viewModel.state.value.playing)
            assertFalse(tone.playing)
        }

    @Test
    fun playDoesNothingWithoutAComparison() =
        runTest {
            val viewModel = viewModel()

            viewModel.play(Take.DAY_1)
            runCurrent()

            assertNull(viewModel.state.value.playing)
            assertEquals(emptyList(), tone.played)
        }

    @Test
    fun aStoreThatCantBeReadSetsStorageFailedUntilRefresh() =
        runTest {
            attempts.failing = true
            val viewModel = viewModel()
            assertTrue(viewModel.state.value.storageFailed)
            assertNull(viewModel.state.value.week)

            attempts.failing = false
            viewModel.refresh()
            runCurrent()

            assertFalse(viewModel.state.value.storageFailed)
            assertNotNull(viewModel.state.value.week)
        }

    private fun firstNote(downMs: Long) =
        note(
            piece.steps
                .first()
                .notes
                .first()
                .pitch.number,
            downMs,
        )

    @Test
    fun `opens on this week with last week as ghosts`() =
        runTest {
            played("a-1", "2026-11-16T09:00:00Z", durationMinutes = 12)
            played("a-2", "2026-11-09T09:00:00Z", durationMinutes = 20)
            played("a-3", "2026-11-11T09:00:00Z", durationMinutes = 5)

            val state = viewModel().state.value

            assertTrue(state.isThisWeek)
            assertEquals(listOf(12, 0, 0, 0, 0, 0, 0), state.minutesByDay)
            assertEquals(listOf(20, 0, 5, 0, 0, 0, 0), state.lastWeekMinutes)
            assertTrue(state.canGoBack)
        }

    @Test
    fun `previous week shows that week's minutes and days`() =
        runTest {
            played("a-1", "2026-11-16T09:00:00Z", durationMinutes = 12)
            played("a-2", "2026-11-09T09:00:00Z", durationMinutes = 20)
            played("a-3", "2026-11-10T09:00:00Z", durationMinutes = 5)
            played("a-4", "2026-11-02T09:00:00Z", durationMinutes = 7)
            val viewModel = viewModel()

            viewModel.onPreviousWeek()
            runCurrent()

            val state = viewModel.state.value
            assertFalse(state.isThisWeek)
            assertEquals(LocalDate(2026, 11, 9), state.week?.weekStart)
            assertEquals(2, state.week?.daysPlayed)
            assertEquals(listOf(20, 5, 0, 0, 0, 0, 0), state.minutesByDay)
            assertEquals(listOf(7, 0, 0, 0, 0, 0, 0), state.lastWeekMinutes)
            assertEquals(-1, state.todayIndex)
        }

    @Test
    fun `this week returns`() =
        runTest {
            played("a-1", "2026-11-09T09:00:00Z")
            val viewModel = viewModel()
            viewModel.onPreviousWeek()
            runCurrent()

            viewModel.onThisWeek()
            runCurrent()

            assertTrue(viewModel.state.value.isThisWeek)
            assertEquals(
                LocalDate(2026, 11, 16),
                viewModel.state.value.week
                    ?.weekStart,
            )
            assertEquals(2, viewModel.state.value.todayIndex)
        }

    @Test
    fun `back stops at the first attempt's week`() =
        runTest {
            played("a-1", "2026-11-04T09:00:00Z")
            val viewModel = viewModel()
            assertTrue(viewModel.state.value.canGoBack)

            viewModel.onPreviousWeek()
            runCurrent()
            assertEquals(
                LocalDate(2026, 11, 9),
                viewModel.state.value.week
                    ?.weekStart,
            )
            assertTrue(viewModel.state.value.canGoBack)

            viewModel.onPreviousWeek()
            runCurrent()
            assertEquals(
                LocalDate(2026, 11, 2),
                viewModel.state.value.week
                    ?.weekStart,
            )
            assertFalse(viewModel.state.value.canGoBack)

            viewModel.onPreviousWeek()
            runCurrent()
            assertEquals(
                LocalDate(2026, 11, 2),
                viewModel.state.value.week
                    ?.weekStart,
            )
        }

    @Test
    fun `back is unavailable without attempts`() =
        runTest {
            assertFalse(viewModel().state.value.canGoBack)
        }

    @Test
    fun `reopening the tab resets to this week`() =
        runTest {
            played("a-1", "2026-11-09T09:00:00Z")
            val first = viewModel()
            first.onPreviousWeek()
            runCurrent()
            assertFalse(first.state.value.isThisWeek)

            assertTrue(viewModel().state.value.isThisWeek)
        }

    @Test
    fun `timing miss shown for two timed takes`() =
        runTest {
            played("a-1", "2026-11-10T09:00:00Z", notes = listOf(firstNote(140)), tempoBpm = piece.tempoBpm)
            played("a-2", "2026-11-18T09:00:00Z", notes = listOf(firstNote(35)), tempoBpm = piece.tempoBpm)

            assertEquals(
                140 to 35,
                viewModel()
                    .state.value.compare
                    ?.timingMiss,
            )
        }

    @Test
    fun `timing miss hidden when a take is wait mode`() =
        runTest {
            played("a-1", "2026-11-10T09:00:00Z", notes = listOf(firstNote(140)))
            played("a-2", "2026-11-18T09:00:00Z", notes = listOf(firstNote(35)), tempoBpm = piece.tempoBpm)

            val state = viewModel().state.value

            assertNull(assertNotNull(state.compare).timingMiss)
        }

    @Test
    fun `storage error keeps the existing error card`() =
        runTest {
            played("a-1", "2026-11-09T09:00:00Z")
            val viewModel = viewModel()
            viewModel.onPreviousWeek()
            runCurrent()
            attempts.failing = true
            viewModel.refresh()
            runCurrent()

            val state = viewModel.state.value
            assertTrue(state.storageFailed)
            assertFalse(state.canGoBack)
            assertFalse(state.isThisWeek)
            assertNull(state.compare)
            assertNull(state.highlights)
            assertEquals(emptyList(), state.lastWeekMinutes)
        }
}
