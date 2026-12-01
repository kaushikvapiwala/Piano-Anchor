package pianoanchor.engine.progress

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.plus
import pianoanchor.core.model.Passage
import pianoanchor.core.model.Skill
import pianoanchor.core.ports.AttemptRepositoryPort
import pianoanchor.engine.Tunables
import pianoanchor.engine.content.Curriculum
import pianoanchor.engine.learner.LearnerModel
import pianoanchor.engine.lesson.CourseProgress
import pianoanchor.engine.session.PassageHistory
import pianoanchor.engine.session.WeekPause
import pianoanchor.engine.session.WeekStatus
import pianoanchor.engine.session.passageHistories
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
 * piece gain, then the streak, cut to [Tunables.HIGHLIGHT_MAX_ITEMS]. Days follow [zone]. [pieces] are the
 * passages whose best runs are compared.
 */
public class WeekHighlights(
    private val attempts: AttemptRepositoryPort,
    private val learner: LearnerModel,
    private val zone: TimeZone,
    private val pieces: List<Passage> = Curriculum.passages.filter { it.piece },
) {
    /**
     * The highlights of the week starting on [weekStart] (a Monday) as of [today]; [week] is that week's status as of
     * its last day that has happened (the caller loaded it for the week screen). [WeekHighlightsView.nextConcept] is
     * set for the current week only; null too when the course is complete. On a piano without a sustain pedal
     * ([pedal] false) it skips the pedal concepts, as Today does (`CourseProgress.next`).
     *
     * @throws pianoanchor.core.model.StorageUnavailableException when the store can't be read.
     */
    public suspend fun of(
        weekStart: LocalDate,
        today: LocalDate,
        week: WeekStatus,
        pedal: Boolean = true,
    ): WeekHighlightsView {
        val history = attempts.passageHistories(Curriculum.passages)
        val placed = learner.placedSkills()
        val items =
            newConcepts(weekStart, history, placed) + listOfNotNull(pieceGain(weekStart)) +
                listOfNotNull(streak(week))
        val next =
            if (weekStart == WeekPause.mondayOf(today)) {
                CourseProgress.next(Curriculum, CourseProgress.passed(Curriculum, history, placed), pedal)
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
    private fun streak(week: WeekStatus): Highlight.Streak? =
        if (week.streakWeeks >= 1) Highlight.Streak(week.streakWeeks, week.goalDays) else null
}
