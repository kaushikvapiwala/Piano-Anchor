package pianoanchor.engine.progress

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import pianoanchor.core.model.Attempt
import pianoanchor.core.model.Band
import pianoanchor.core.model.BarRange
import pianoanchor.core.model.MidiNote
import pianoanchor.core.model.Passage
import pianoanchor.core.model.PassageComplete
import pianoanchor.core.model.PlayedNote
import pianoanchor.core.model.Settings
import pianoanchor.engine.content.Curriculum
import pianoanchor.engine.content.Skills
import pianoanchor.engine.learner.LearnerModel
import pianoanchor.engine.lesson.CourseProgress
import pianoanchor.engine.session.PassageHistory
import pianoanchor.engine.session.WeekStatusUseCase
import pianoanchor.testing.FakeAttemptRepository
import pianoanchor.testing.FakeLearnerRepository
import pianoanchor.testing.FakeSettingsRepository
import pianoanchor.testing.FakeWallClock
import pianoanchor.testing.passageOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.time.Instant

private const val MS = 1_000_000L
private const val STEP_MS = 1_000L

@Suppress("MagicNumber") // Dates and times of the scenarios.
class WeekHighlightsTest {
    // Wednesday 2026-11-18; the week started on Monday the 16th.
    private val monday = LocalDate(2026, 11, 16)
    private val lastMonday = LocalDate(2026, 11, 9)
    private val attempts = FakeAttemptRepository()
    private val learner = LearnerModel(Curriculum.graph, FakeLearnerRepository())
    private val settings = FakeSettingsRepository(Settings(weeklyGoalDays = 7))
    private val clock = FakeWallClock(Instant.parse("2026-11-18T10:00:00Z"))
    private val zone = TimeZone.UTC
    private val pieces = Curriculum.passages.filter { it.piece }
    private val piece = pieces[0]
    private val other = pieces[1]

    private fun highlights(pieces: List<Passage> = listOf(piece)) = WeekHighlights(attempts, learner, zone, pieces)

    /** The highlights of the week from [weekStart], with the status loaded as Progress loads it. */
    private suspend fun WeekHighlights.of(
        weekStart: LocalDate,
        pedal: Boolean = true,
    ): WeekHighlightsView {
        val today = clock.now().toLocalDateTime(zone).date
        val stored = settings.settings.first()
        val lastDay = minOf(today, weekStart.plus(6, DateTimeUnit.DAY))
        val status = WeekStatusUseCase(attempts, learner, zone).load(lastDay, stored.weeklyGoalDays, stored.pausedWeeks)
        return if (pedal) of(weekStart, today, status.status) else of(weekStart, today, status.status, pedal = false)
    }

    private var count = 0

    /** A full run of [passage] with the steps in [wrong] played at a wrong pitch. */
    private fun attemptOf(
        passage: Passage,
        at: String,
        wrong: Set<Int> = emptySet(),
        spot: BarRange? = null,
        clean: Boolean = false,
    ): Attempt {
        val notes =
            passage.steps.flatMapIndexed { index, step ->
                step.notes.map {
                    val pitch = if (index in wrong) it.pitch.number + 6 else it.pitch.number
                    val down = index * STEP_MS * MS
                    PlayedNote(MidiNote(pitch), 64, down, down + 100 * MS, down + 100 * MS)
                }
            }
        return Attempt(
            id = "a-${count++}",
            passageId = passage.id,
            deviceId = "d",
            startedAt = Instant.parse(at),
            durationNanos = 1,
            stepCount = passage.steps.size,
            wrongNotes = 0,
            incompleteChords = 0,
            accuracy = 1.0,
            band = if (clean) Band.CLEAN else Band.KEEP_PRACTISING,
            events = listOf(PassageComplete(0, passage.steps.lastIndex)),
            tempoBpm = null,
            playedNotes = notes,
            hintShown = !clean,
            spot = spot,
        )
    }

    private suspend fun run(
        passage: Passage,
        at: String,
        wrong: Int = 0,
        spot: BarRange? = null,
        clean: Boolean = false,
    ) = attempts.save(attemptOf(passage, at, (0 until wrong).toSet(), spot, clean))

    /** A piece of [notes] single-note steps, so that each wrong one costs 100 / [notes] points. */
    private fun scorePiece(
        id: String,
        notes: Int,
    ) = passageOf(*Array(notes) { setOf(MidiNote(50 + it)) }, id = id, title = id)

    /** Course passages that teach exactly one course concept each, for different concepts. */
    private fun singleConceptPassages(): List<Passage> {
        val course = CourseProgress.skills(Curriculum).map { it.id }.toSet()
        return Curriculum.passages
            .filter { !it.piece && (it.skills intersect course).size == 1 }
            .distinctBy { (it.skills intersect course).single() }
    }

    private fun conceptOf(passage: Passage) = CourseProgress.skills(Curriculum).first { it.id in passage.skills }

    @Test
    fun `concept passed this week is listed`() =
        runTest {
            val passage = singleConceptPassages().first()
            run(passage, "2026-11-17T10:00:00Z", clean = true)
            assertEquals(listOf(Highlight.NewConcept(conceptOf(passage))), highlights().of(monday).items)
        }

    @Test
    fun `concept passed last week is not`() =
        runTest {
            val passage = singleConceptPassages().first()
            run(passage, "2026-11-10T10:00:00Z", clean = true)
            assertEquals(emptyList(), highlights().of(monday).items)
            assertEquals(listOf(Highlight.NewConcept(conceptOf(passage))), highlights().of(lastMonday).items)
        }

    @Test
    fun `concept passed again this week is not new`() =
        runTest {
            val passage = singleConceptPassages().first()
            run(passage, "2026-11-10T10:00:00Z", clean = true)
            run(passage, "2026-11-17T10:00:00Z", clean = true)
            assertEquals(emptyList(), highlights().of(monday).items)
        }

    @Test
    fun `placed concept is not new`() =
        runTest {
            val passage = singleConceptPassages().first()
            learner.place(setOf(conceptOf(passage).id), LocalDate(2026, 11, 1))
            run(passage, "2026-11-17T10:00:00Z", clean = true)
            assertEquals(emptyList(), highlights().of(monday).items)
        }

    @Test
    fun `earliest passed concept comes first`() =
        runTest {
            val (first, second) = singleConceptPassages().take(2)
            run(second, "2026-11-16T10:00:00Z", clean = true)
            run(first, "2026-11-17T10:00:00Z", clean = true)
            val expected = listOf(second, first).map { Highlight.NewConcept(conceptOf(it)) }
            assertEquals(expected, highlights().of(monday).items)
        }

    @Test
    fun `piece gain needs an earlier run`() =
        runTest {
            run(piece, "2026-11-17T10:00:00Z")
            assertEquals(emptyList(), highlights().of(monday).items)
        }

    @Test
    fun `piece with only earlier runs has no gain`() =
        runTest {
            run(piece, "2026-11-10T10:00:00Z", wrong = 1)
            assertEquals(emptyList(), highlights().of(monday).items)
        }

    @Test
    fun `gain of exactly the minimum is shown`() =
        runTest {
            val twenty = scorePiece("test:twenty", 20)
            run(twenty, "2026-11-10T10:00:00Z", wrong = 1)
            run(twenty, "2026-11-17T10:00:00Z")
            assertEquals(listOf(Highlight.PieceGain(twenty, 100, 95)), highlights(listOf(twenty)).of(monday).items)
        }

    @Test
    fun `gain below 5 points is hidden`() =
        runTest {
            val many = scorePiece("test:many", 25)
            run(many, "2026-11-10T10:00:00Z", wrong = 1)
            run(many, "2026-11-17T10:00:00Z")
            assertEquals(emptyList(), highlights(listOf(many)).of(monday).items)
        }

    @Test
    fun `best run of each period is compared`() =
        runTest {
            val twenty = scorePiece("test:twenty", 20)
            run(twenty, "2026-11-01T10:00:00Z", wrong = 4)
            run(twenty, "2026-11-10T10:00:00Z", wrong = 2)
            run(twenty, "2026-11-16T10:00:00Z", wrong = 5)
            run(twenty, "2026-11-17T10:00:00Z", wrong = 1)
            run(twenty, "2026-11-18T10:00:00Z", wrong = 3, spot = BarRange(1, 1))
            assertEquals(listOf(Highlight.PieceGain(twenty, 95, 90)), highlights(listOf(twenty)).of(monday).items)
        }

    @Test
    fun `biggest gain wins`() =
        runTest {
            val small = scorePiece("test:small", 20)
            val big = scorePiece("test:big", 20)
            run(small, "2026-11-10T10:00:00Z", wrong = 2)
            run(small, "2026-11-17T10:00:00Z")
            run(big, "2026-11-10T10:00:00Z", wrong = 3)
            run(big, "2026-11-17T10:00:00Z")
            assertEquals(
                listOf(Highlight.PieceGain(big, 100, 85)),
                highlights(listOf(small, big)).of(monday).items,
            )
        }

    @Test
    fun `runs that cannot be scored are skipped`() =
        runTest {
            val twenty = scorePiece("test:twenty", 20)
            run(twenty, "2026-11-10T10:00:00Z", wrong = 2)
            attempts.save(attemptOf(twenty, "2026-11-17T10:00:00Z").copy(playedNotes = emptyList()))
            assertEquals(emptyList(), highlights(listOf(twenty)).of(monday).items)
        }

    @Test
    fun `streak listed from one week`() =
        runTest {
            settings.update { it.copy(weeklyGoalDays = 1) }
            run(piece, "2026-11-10T10:00:00Z")
            assertEquals(listOf(Highlight.Streak(1, 1)), highlights().of(monday).items)
        }

    @Test
    fun `no streak under one week`() =
        runTest {
            assertEquals(emptyList(), highlights().of(monday).items)
        }

    @Test
    fun `at most three items in order`() =
        runTest {
            settings.update { it.copy(weeklyGoalDays = 1) }
            val (first, second) = singleConceptPassages().take(2)
            val twenty = scorePiece("test:twenty", 20)
            run(twenty, "2026-11-10T10:00:00Z", wrong = 2)
            run(first, "2026-11-16T10:00:00Z", clean = true)
            run(second, "2026-11-17T10:00:00Z", clean = true)
            run(twenty, "2026-11-17T11:00:00Z")
            val items = highlights(listOf(twenty)).of(monday).items
            val concepts = listOf(first, second).map { Highlight.NewConcept(conceptOf(it)) }
            assertEquals(concepts + Highlight.PieceGain(twenty, 100, 90), items)
        }

    @Test
    fun `gain and streak follow the concepts when there is room`() =
        runTest {
            settings.update { it.copy(weeklyGoalDays = 1) }
            val twenty = scorePiece("test:twenty", 20)
            run(twenty, "2026-11-10T10:00:00Z", wrong = 2)
            run(twenty, "2026-11-17T11:00:00Z")
            assertEquals(
                listOf(Highlight.PieceGain(twenty, 100, 90), Highlight.Streak(2, 1)),
                highlights(listOf(twenty)).of(monday).items,
            )
        }

    @Test
    fun `quiet week has no items`() =
        runTest {
            assertEquals(
                WeekHighlightsView(emptyList(), CourseProgress.skills(Curriculum).first()),
                highlights().of(monday),
            )
        }

    @Test
    fun `next concept is the first one not passed and only for this week`() =
        runTest {
            val passage = singleConceptPassages().first()
            run(passage, "2026-11-17T10:00:00Z", clean = true)
            val passed =
                CourseProgress.passed(
                    Curriculum,
                    mapOf(passage.id to PassageHistory(null, emptySet(), true, Instant.parse("2026-11-17T10:00:00Z"))),
                )
            assertEquals(CourseProgress.next(Curriculum, passed), highlights().of(monday).nextConcept)
            assertNull(highlights().of(lastMonday).nextConcept)
        }

    @Test
    fun `next skips the pedal concepts without a pedal`() =
        runTest {
            CourseProgress
                .skills(Curriculum)
                .takeWhile { it != Skills.SUSTAIN_PEDAL }
                .forEach {
                    run(
                        Curriculum.passages.first { p ->
                            it.id in p.skills
                        },
                        "2026-11-10T10:00:00Z",
                        clean = true,
                    )
                }

            assertEquals(Skills.SUSTAIN_PEDAL, highlights().of(monday).nextConcept)
            assertEquals(Skills.LEGATO_SONG, highlights().of(monday, pedal = false).nextConcept)
        }

    @Test
    fun `next concept null when course complete`() =
        runTest {
            learner.place(CourseProgress.skills(Curriculum).map { it.id }.toSet(), LocalDate(2026, 11, 1))
            assertNull(highlights().of(monday).nextConcept)
        }
}
