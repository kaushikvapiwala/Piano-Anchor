package pianoanchor.engine.progress

import kotlinx.coroutines.flow.first
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import pianoanchor.core.model.Passage
import pianoanchor.core.model.Skill
import pianoanchor.core.ports.AttemptRepositoryPort
import pianoanchor.core.ports.SettingsRepositoryPort
import pianoanchor.engine.Tunables
import pianoanchor.engine.content.Curriculum
import pianoanchor.engine.learner.LearnerModel
import pianoanchor.engine.lesson.CourseProgress
import pianoanchor.engine.session.PassageHistory
import pianoanchor.engine.session.WeekPause
import pianoanchor.engine.session.WeekStatusUseCase
import pianoanchor.engine.session.passageHistories
import pianoanchor.engine.sight.SightReadingGenerator
import kotlin.time.Clock
import kotlin.time.Instant

private const val DAYS_PER_WEEK = 7

/** One line of the Progress highlights card. */
public sealed interface Highlight {
    /** [skill], a course concept first passed in the week. */
    public data class NewConcept(
        val skill: Skill,
    ) : Highlight

    /** [passage] scored [nowPercent] in its best full run of the week, up from [beforePercent] before the week. */
    public data class PieceGain(
        val passage: Passage,
        val nowPercent: Int,
        val beforePercent: Int,
    ) : Highlight

    /** The streak of [weeks] weeks (at least 1) against a goal of [goalDays] days a week. */
    public data class Streak(
        val weeks: Int,
        val goalDays: Int,
    ) : Highlight
}

/**
 * The shown week's highlight [items] (at most [Tunables.HIGHLIGHT_MAX_ITEMS]) and the concept to learn
 * [nextConcept].
 */
public data class WeekHighlightsView(
    val items: List<Highlight>,
    val nextConcept: Skill?,
)

/**
 * What went well in a week and what comes next (`docs/algorithms/week-highlights.md`): new concepts, then at most one
 * piece gain, then the streak, cut to [Tunables.HIGHLIGHT_MAX_ITEMS]. Days follow [clock] in [zone]. [pieces] are the
 * passages whose best runs are compared (sight-reading exercises never count).
 */
public class WeekHighlights(
    private val attempts: AttemptRepositoryPort,
    private val learner: LearnerModel,
    private val weekStatus: WeekStatusUseCase,
    private val settings: SettingsRepositoryPort,
    private val clock: Clock,
    private val zone: TimeZone,
    private val pieces: List<Passage> = Curriculum.passages.filter { it.piece },
) {
    /**
     * The highlights of the week starting on [weekStart] (a Monday). [WeekHighlightsView.nextConcept] is set for the
     * current week only; null too when the course is complete.
     *
     * @throws pianoanchor.core.model.StorageUnavailableException when the store can't be read.
     */
    public suspend fun of(weekStart: LocalDate): WeekHighlightsView {
        val today = clock.now().toLocalDateTime(zone).date
        val history = attempts.passageHistories(Curriculum.passages)
        val placed = learner.placedSkills()
        val items =
            newConcepts(weekStart, history, placed) + listOfNotNull(pieceGain(weekStart)) +
                listOfNotNull(streak(weekStart, today))
        val next =
            if (weekStart == WeekPause.mondayOf(today)) {
                CourseProgress.next(Curriculum, CourseProgress.passed(Curriculum, history, placed))
            } else {
                null
            }
        return WeekHighlightsView(items.take(Tunables.HIGHLIGHT_MAX_ITEMS), next)
    }

    /** The course concepts first passed by a played run during the week, earliest first (map order within a day). */
    private fun newConcepts(
        weekStart: LocalDate,
        history: Map<String, PassageHistory>,
        placed: Set<String>,
    ): List<Highlight> {
        val week = weekStart..weekStart.plus(DAYS_PER_WEEK - 1, DateTimeUnit.DAY)
        val passedOn = CourseProgress.passedOn(Curriculum, history, zone)
        return CourseProgress
            .skills(Curriculum)
            .filter { it.id !in placed && passedOn[it.id]?.let { day -> day in week } == true }
            .sortedBy { passedOn.getValue(it.id) }
            .map { Highlight.NewConcept(it) }
    }

    /** The piece with the biggest gain of its best full run of the week over its best before, at least the minimum. */
    private suspend fun pieceGain(weekStart: LocalDate): Highlight.PieceGain? {
        val from = weekStart.atStartOfDayIn(zone)
        val until = weekStart.plus(1, DateTimeUnit.WEEK).atStartOfDayIn(zone)
        val gains =
            pieces
                .filter { SightReadingGenerator.parse(it.id) == null }
                .mapNotNull { piece ->
                    val now = bestPercent(piece, from, until) ?: return@mapNotNull null
                    val before = bestPercent(piece, Instant.fromEpochSeconds(0), from) ?: return@mapNotNull null
                    Highlight.PieceGain(piece, now, before)
                }
        return gains
            .filter { it.nowPercent - it.beforePercent >= Tunables.HIGHLIGHT_MIN_GAIN_POINTS }
            .maxByOrNull { it.nowPercent - it.beforePercent }
    }

    private suspend fun bestPercent(
        piece: Passage,
        from: Instant,
        until: Instant,
    ): Int? = attempts.fullRunsBetween(piece.id, from, until).mapNotNull { PieceScore.percent(piece, it) }.maxOrNull()

    /** The streak as of the week's last day that has happened, when it is at least one week. */
    private suspend fun streak(
        weekStart: LocalDate,
        today: LocalDate,
    ): Highlight.Streak? {
        val stored = settings.settings.first()
        val lastDay = minOf(today, weekStart.plus(DAYS_PER_WEEK - 1, DateTimeUnit.DAY))
        val status = weekStatus.load(lastDay, stored.weeklyGoalDays, stored.pausedWeeks).status
        return if (status.streakWeeks >= 1) Highlight.Streak(status.streakWeeks, status.goalDays) else null
    }
}
