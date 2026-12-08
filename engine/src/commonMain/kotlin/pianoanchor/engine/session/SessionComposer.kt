package pianoanchor.engine.session

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import pianoanchor.core.model.DailyBudget
import pianoanchor.core.model.Passage
import pianoanchor.core.model.RightsStatus
import pianoanchor.core.model.RunMode
import pianoanchor.core.model.Skill
import pianoanchor.core.model.SkillGraph
import pianoanchor.core.model.SkillState
import pianoanchor.core.model.Track
import pianoanchor.engine.Tunables
import pianoanchor.engine.content.Curriculum
import pianoanchor.engine.content.Skills
import pianoanchor.engine.learner.DailyPlan
import pianoanchor.engine.learner.learnerDay
import pianoanchor.engine.lesson.CourseProgress
import pianoanchor.engine.lesson.NoteRound
import pianoanchor.engine.lesson.Quiz
import pianoanchor.engine.lesson.QuizMaker
import pianoanchor.engine.lesson.SkillChecks
import pianoanchor.engine.matcher.TempoRung
import pianoanchor.engine.sight.SightReadingGenerator
import kotlin.random.Random
import kotlin.time.Instant

/** One card of Today, for about [minutes]. */
public sealed interface Card {
    public val minutes: Int

    /** A card that opens Practice on a [passage] at [rung]. */
    public sealed interface PassageCard : Card {
        public val passage: Passage
        public val rung: TempoRung

        /** How the passage is run: PRACTICE, except a cold open performs once a timed run was clean. */
        public val mode: RunMode
    }

    /** A later-day check of [skillId], played unaided as the first warm-up card. */
    public data class SkillCheck(
        val skillId: String,
        override val passage: Passage,
        override val minutes: Int,
    ) : PassageCard {
        override val rung: TempoRung = TempoRung.P70
        override val mode: RunMode = RunMode.PERFORM
    }

    /** Ear skills for today: due ones first (plan order), then new ones. Opened by the ear screen. */
    public data class Ear(
        val skills: List<Skill>,
        override val minutes: Int,
    ) : Card

    /**
     * Quick piano-checked quizzes of the most overdue due skills, opened by the quiz screen. They count as those
     * skills' review of the day, so the cold open skips them.
     */
    public data class Quizzes(
        val quizzes: List<Quiz>,
        override val minutes: Int,
    ) : Card

    /**
     * The most overdue due skill's passage, played cold (no hints): a review. [mode] is PERFORM unless the rung is
     * WAIT (no clean timed run yet), which has no perform mode.
     */
    public data class ColdOpen(
        override val passage: Passage,
        override val rung: TempoRung,
        override val minutes: Int,
        val skill: Skill,
        val lastPlayed: Instant?,
        override val mode: RunMode,
    ) : PassageCard

    /**
     * The first unpassed course concept (`CourseProgress.next`), opened as a five-step lesson; [passage] is the
     * concept's first passage (the lesson's Use step) and [unlockedBy] names its prerequisites ("why now").
     */
    public data class Lesson(
        override val passage: Passage,
        override val rung: TempoRung,
        override val minutes: Int,
        val skill: Skill,
        val unlockedBy: List<Skill>,
    ) : PassageCard {
        override val mode: RunMode = RunMode.PRACTICE
    }

    /**
     * One unseen exercise of the staircase [level] (`docs/algorithms/sight-reading.md`), played in wait mode from the
     * staff alone: no hints, no hear-first.
     */
    public data class SightReading(
        val level: Int,
        override val passage: Passage,
        override val minutes: Int = 0,
    ) : PassageCard {
        override val rung: TempoRung = TempoRung.WAIT
        override val mode: RunMode = RunMode.PRACTICE
    }

    /**
     * The piece in progress at its next tempo rung, or a memory-ready piece played at WAIT on a later day. [reason] is
     * the newest taught concept the piece applies, named on the card, or null when that concept is from Unit 0 or
     * Unit 1.
     */
    public data class Song(
        override val passage: Passage,
        override val rung: TempoRung,
        override val minutes: Int,
        override val mode: RunMode = RunMode.PRACTICE,
        val reason: Skill? = null,
        /** An equally good unplayed piece offered instead (own next rung, same minutes); null when none. */
        val alternative: Song? = null,
    ) : PassageCard
}

/**
 * Today's session: the [cards] in order, the minutes of the Review, Lesson, Song, Ear and Sight-reading segments (0
 * for a missing card; they sum to the budget unless there are no cards) and the due skills beyond the cold open,
 * [moreDue], practised from the Review segment in plan order.
 */
public data class Session(
    val cards: List<Card>,
    val reviewMinutes: Int,
    val lessonMinutes: Int,
    val songMinutes: Int,
    val earMinutes: Int,
    val moreDue: List<SkillState>,
    val sightMinutes: Int = 0,
)

private const val SEED_PRIME = 31L
private const val SECONDS_PER_MINUTE = 60
private const val NOTE_ROUND_SEED_ID = "note-round"

/** The indices of the Sight-reading and Ear segments among the shares. */
private const val SIGHT_SEGMENT = 3
private const val EAR_SEGMENT = 4

/** Turns a daily plan into Today's cards and session bar (`docs/algorithms/session-composer.md`). Pure. */
public object SessionComposer {
    /**
     * Composes the session for [plan] over [curriculum], splitting [budget] by the SESSION_SHARE tunables.
     * [history] is keyed by passage id; a passage missing from it was never played. [learned] are the ids of every
     * learned skill (the plan lists only due and new ones); [graph] gives each skill its track. The cold open uses only
     * passages whose skills are all learned, never the lesson's passage. The lesson is the first course
     * concept not passed (`CourseProgress.passed`, from [history]); the plan's new skills play no part. Up to
     * QUIZ_MAX_PER_DAY of the due core skills that have a quiz (fewer by [quizzesDone], the quizzes already recorded
     * that day) come first as a Quizzes card (seeded by [day] and the skill id, so a day's quiz is stable); the cold
     * open takes the other due skills.
     * The quizzes and optional [skillCheck] take their minutes from the Review segment. The check comes first.
     * The song is a taught piece (every skill passed or placed) applying the newest taught concept; then memory-ready,
     * played before new, public domain before original, curriculum order.
     * A Sight-reading card follows the song when [sightLevel] is at least 1 (0 means closed) and [sightDoneToday] is
     * false: the exercise of that level seeded by [day]'s epoch day. The skills in [placed] (the onboarding's placement
     * test) count as taught: their concepts count as passed, so the lesson is the first concept after them.
     * A note round of staff-note cards ends the Quizzes card when [noteRoundDays] (the days of earlier rounds; null
     * for none offered) say one is due (`docs/algorithms/quizzes.md`).
     * A memory-ready piece last played on a learner day ([zone]) before [day] can be the Song card at WAIT. A Memory
     * run yesterday gives another piece a turn today. On a piano without a sustain pedal ([pedal] false) the lesson
     * skips the pedal concepts (`CourseProgress.next`).
     */
    public fun compose(
        plan: DailyPlan,
        curriculum: Curriculum,
        budget: DailyBudget,
        history: Map<String, PassageHistory>,
        learned: Set<String>,
        day: LocalDate,
        graph: SkillGraph = curriculum.graph,
        quizzesDone: Int = 0,
        sightLevel: Int = 0,
        sightDoneToday: Boolean = false,
        placed: Set<String> = emptySet(),
        zone: TimeZone = TimeZone.UTC,
        skillCheck: Passage? = null,
        pedal: Boolean = true,
        noteRoundDays: List<LocalDate>? = null,
    ): Session {
        val (dueEar, dueNotEar) = plan.due.partition { graph.byId(it.skillId)?.track == Track.EAR }
        val taught = CourseProgress.passed(curriculum, history, placed)
        val round = noteRoundDays?.let { noteRound(plan, taught, day, it) }
        // The round reviews the treble clef itself, so its concept quiz would only repeat it.
        val roundSkills = listOfNotNull(round?.let { Skills.TREBLE_CLEF.id })
        val conceptDue = dueNotEar.filter { it.skillId !in roundSkills }
        val conceptQuizzes = quizzes(conceptDue, graph, taught, day, Tunables.QUIZ_MAX_PER_DAY - quizzesDone)
        val quizzes = conceptQuizzes + round?.quizzes().orEmpty()
        // A skill reviewed by a quiz or the round is not reviewed again by the cold open or the Review segment.
        val dueOther = conceptDue.filter { due -> conceptQuizzes.none { it.skillId == due.skillId } }
        val lesson = lesson(curriculum, history, graph, placed, pedal)
        val cold = coldOpen(dueOther, curriculum, history, learned, lesson?.let { it.passage.id })
        val earSkills = dueEar.mapNotNull { graph.byId(it.skillId) } + plan.new.filter { it.track == Track.EAR }
        val used = listOfNotNull(cold?.passage, lesson?.passage).map { it.id }
        val song = song(curriculum, history, learned, taught, MemoryContext(day, zone), used)
        val sight =
            if (sightLevel >= 1 && !sightDoneToday) {
                Card.SightReading(sightLevel, SightReadingGenerator.passage(sightLevel, day.toEpochDays()))
            } else {
                null
            }
        val shares =
            listOf(
                Tunables.SESSION_SHARE_REVIEW.takeIf { cold != null } ?: 0.0,
                Tunables.SESSION_SHARE_LESSON.takeIf { lesson != null } ?: 0.0,
                Tunables.SESSION_SHARE_SONG.takeIf { song != null } ?: 0.0,
                Tunables.SESSION_SHARE_SIGHT.takeIf { sight != null } ?: 0.0,
                Tunables.SESSION_SHARE_EAR.takeIf { earSkills.isNotEmpty() } ?: 0.0,
            )
        val check = skillCheck?.asSkillCheckCard()
        val checkMinutes = check?.minutes ?: 0
        val quizMinutes = quizMinutes(conceptQuizzes.size + roundSkills.size)
        val minutes = split((budget.minutes - quizMinutes - checkMinutes).coerceAtLeast(0), shares)
        val (coldMinutes, lessonMinutes, songMinutes) = minutes
        val review = coldMinutes + quizMinutes + checkMinutes
        val sightMinutes = minutes[SIGHT_SEGMENT]
        val earMinutes = minutes[EAR_SEGMENT]
        val ear =
            Card
                .Ear(earSkills.take(maxOf(1, earMinutes / Tunables.EAR_MINUTES_PER_SKILL)), earMinutes)
                .takeIf { earSkills.isNotEmpty() }
        val cards =
            listOfNotNull(
                check,
                Card.Quizzes(quizzes, quizMinutes).takeIf { quizzes.isNotEmpty() },
                cold?.copy(minutes = coldMinutes),
                lesson?.copy(minutes = lessonMinutes),
                song?.copy(minutes = songMinutes, alternative = song.alternative?.copy(minutes = songMinutes)),
                sight?.copy(minutes = sightMinutes),
                ear,
            )
        return Session(
            cards,
            review,
            lessonMinutes,
            songMinutes,
            earMinutes,
            dueOther.filter { state -> state.skillId != cold?.let { it.skill.id } },
            sightMinutes,
        )
    }

    /**
     * Today's note round, or null: before the treble clef is passed, once one was played on [day], and when the clef
     * is neither due nor NOTE_ROUND_GAP_DAYS or more days since the last round ([played] are the days of earlier ones).
     */
    private fun noteRound(
        plan: DailyPlan,
        taught: Set<String>,
        day: LocalDate,
        played: List<LocalDate>,
    ): NoteRound? {
        val last = played.maxOrNull()
        if (last == day) return null
        val due =
            last == null || plan.due.any { it.skillId == Skills.TREBLE_CLEF.id } ||
                day.toEpochDays() - last.toEpochDays() >= Tunables.NOTE_ROUND_GAP_DAYS
        return if (due) QuizMaker.noteRound(taught, played.size, Random(seed(day, NOTE_ROUND_SEED_ID))) else null
    }

    /** The quizzes of the most overdue due core skills that have one, at most [allowance]. */
    private fun quizzes(
        due: List<SkillState>,
        graph: SkillGraph,
        taught: Set<String>,
        day: LocalDate,
        allowance: Int,
    ): List<Quiz> =
        due
            .filter { graph.byId(it.skillId)?.track == Track.CORE }
            .mapNotNull { QuizMaker.make(it.skillId, taught, Random(seed(day, it.skillId))) }
            .take(allowance.coerceAtLeast(0))

    internal fun seed(
        day: LocalDate,
        skillId: String,
    ): Long = day.toEpochDays() * SEED_PRIME + skillId.hashCode()

    /** Whole minutes for [count] quizzes, rounded up. */
    private fun quizMinutes(count: Int): Int =
        (count * Tunables.QUIZ_SECONDS + SECONDS_PER_MINUTE - 1) / SECONDS_PER_MINUTE

    private fun coldOpen(
        due: List<SkillState>,
        curriculum: Curriculum,
        history: Map<String, PassageHistory>,
        learned: Set<String>,
        lessonPassageId: String?,
    ): Card.ColdOpen? =
        due.firstNotNullOfOrNull { state ->
            curriculum.passages
                .filter { passage ->
                    passage.id != lessonPassageId &&
                        state.skillId in passage.skills &&
                        passage.skills.all { it in learned || it == state.skillId }
                }.minWithOrNull(compareBy(nullsFirst()) { history[it.id]?.lastPlayed })
                ?.let { passage ->
                    // A passage lists only skills of the graph (checked by the content tests).
                    val skill = curriculum.graph.skills.first { it.id == state.skillId }
                    val played = history[passage.id]
                    val rung = highestClean(passage, played) ?: TempoRung.WAIT
                    val mode = if (rung.canPerform) RunMode.PERFORM else RunMode.PRACTICE
                    Card.ColdOpen(passage, rung, 0, skill, played?.lastPlayed, mode)
                }
        }

    private fun lesson(
        curriculum: Curriculum,
        history: Map<String, PassageHistory>,
        graph: SkillGraph,
        placed: Set<String>,
        pedal: Boolean,
    ): Card.Lesson? {
        val skill =
            CourseProgress.next(curriculum, CourseProgress.passed(curriculum, history, placed), pedal) ?: return null
        // Every course concept has a passage (checked by the content tests).
        val passage = curriculum.passages.first { skill.id in it.skills }
        return Card.Lesson(passage, TempoRung.WAIT, 0, skill, graph.skills.filter { it.id in skill.prerequisites })
    }

    /** The current learner [day] and its [zone]. */
    private class MemoryContext(
        val day: LocalDate,
        val zone: TimeZone,
    )

    private fun song(
        curriculum: Curriculum,
        history: Map<String, PassageHistory>,
        learned: Set<String>,
        taught: Set<String>,
        memory: MemoryContext,
        used: List<String>,
    ): Card.Song? {
        if (learned.isEmpty()) return null
        val course = CourseProgress.skills(curriculum)
        val order = course.withIndex().associate { (index, skill) -> skill.id to index }

        // The index in the course of the newest concept a piece applies: pieces apply only taught concepts.
        fun newest(passage: Passage): Int = passage.skills.fold(0) { top, id -> maxOf(top, order.getValue(id)) }
        return curriculum.passages
            .filter { passage ->
                // Every skill taught, and at least one (a piece with no skills applies nothing).
                val known = passage.skills.count { it in taught }
                passage.piece && passage.id !in used && known > 0 && known == passage.skills.size
            }.mapNotNull { passage ->
                val played = history[passage.id]
                if (fromMemory(passage, played, memory)) {
                    Card.Song(passage, TempoRung.WAIT, 0, RunMode.MEMORY)
                } else {
                    nextRung(highestClean(passage, played))?.let { Card.Song(passage, it, 0) }
                }
            }.sortedWith(
                compareBy(
                    { -newest(it.passage) },
                    { it.mode != RunMode.MEMORY },
                    { history[it.passage.id]?.lastPlayed == null },
                    { it.passage.rights.status != RightsStatus.PUBLIC_DOMAIN },
                ),
            ).let { ranked ->
                fun reasonOf(card: Card.Song) = course[newest(card.passage)].takeIf { it.id !in basics(curriculum) }

                val second = ranked.getOrNull(1)
                ranked.firstOrNull()?.let { first ->
                    // Two unplayed pieces tied on the newest concept: the second is offered between the steps.
                    val tied =
                        second != null && newest(second.passage) == newest(first.passage) &&
                            listOf(first, second).all { history[it.passage.id]?.lastPlayed == null }
                    val alternative = second?.takeIf { tied }?.let { it.copy(reason = reasonOf(it)) }
                    first.copy(reason = reasonOf(first), alternative = alternative)
                }
            }
    }

    /** The skills of the first [BASIC_UNITS] units, which every early piece uses. */
    private fun basics(curriculum: Curriculum): Set<String> =
        curriculum.units
            .take(Tunables.BASIC_UNITS)
            .flatMap { it.skills }
            .toSet()

    /**
     * Whether [passage] is memory-ready and was last played on an earlier learner day than today. Memory follows a
     * clean run with the notes: a piece with none has nothing yet to be recalled.
     */
    private fun fromMemory(
        passage: Passage,
        history: PassageHistory?,
        memory: MemoryContext,
    ): Boolean {
        val lastPlayed = history?.lastPlayed ?: return false
        val lastMemoryDay = history.lastMemoryRun?.let { learnerDay(it, memory.zone) }
        return memoryReady(passage, history, memory.zone) &&
            learnerDay(lastPlayed, memory.zone) < memory.day &&
            lastMemoryDay != memory.day.minus(1, DateTimeUnit.DAY)
    }

    /** [total] split in proportion to [shares] in whole numbers (largest remainders first, ties in order). */
    private fun split(
        total: Int,
        shares: List<Double>,
    ): List<Int> {
        val sum = shares.sum()
        if (sum == 0.0) return shares.map { 0 }
        val exact = shares.map { it / sum * total }
        val result = exact.mapTo(ArrayList()) { it.toInt() }
        val byRemainder = exact.indices.sortedByDescending { exact[it] - result[it] }
        byRemainder.take(total - result.sum()).forEach { result[it]++ }
        return result
    }
}

private fun Passage.asSkillCheckCard(): Card.SkillCheck {
    val check = requireNotNull(SkillChecks.parse(id)) { "Expected a skill-check passage: $id" }
    return Card.SkillCheck(check.skillId, this, Tunables.SKILL_CHECK_MINUTES)
}
