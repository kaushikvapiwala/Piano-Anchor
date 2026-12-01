package pianoanchor.engine.lesson

import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import pianoanchor.core.model.Attempt
import pianoanchor.core.model.AttemptSummary
import pianoanchor.core.model.Band
import pianoanchor.core.ports.AttemptRepositoryPort
import pianoanchor.engine.learner.learnerDay

/** What every skill-check passage id starts with. */
public const val SKILL_CHECK_ID_PREFIX: String = "check:"

/** The skill targeted by a check and the identity of the phrase it uses. */
public data class SkillCheckId(
    val skillId: String,
    val variant: String,
)

/** The identity and later-day evidence of a course skill check. */
public object SkillChecks {
    /** Builds the passage id. Both parts must be non-blank and free of colons. */
    public fun idOf(
        skillId: String,
        variant: String,
    ): String {
        require(
            listOf(skillId, variant).all { it.isNotBlank() && ':' !in it },
        ) { "invalid skill check id: $skillId:$variant" }
        return "$SKILL_CHECK_ID_PREFIX$skillId:$variant"
    }

    /** Reads the check named by [passageId], or returns null for any other id. */
    public fun parse(passageId: String): SkillCheckId? {
        if (!passageId.startsWith(SKILL_CHECK_ID_PREFIX)) return null
        val parts = passageId.removePrefix(SKILL_CHECK_ID_PREFIX).split(':', limit = 3)
        return if (parts.size == 2 && parts.none(String::isBlank)) SkillCheckId(parts[0], parts[1]) else null
    }

    /**
     * Skills from [passedOn] with a clean, timed, unhinted full check on a later learner day in [zone].
     * Only the first learner day of each variant can supply evidence. The result follows the order of [passedOn].
     */
    public fun transferred(
        passedOn: Map<String, LocalDate>,
        checks: List<Attempt>,
        zone: TimeZone,
    ): Set<String> {
        val qualifying = mutableSetOf<String>()
        for ((passageId, takes) in checks.groupBy(Attempt::passageId)) {
            val check = parse(passageId) ?: continue
            val passed = passedOn[check.skillId]
            if (passed != null && qualifiesAfter(takes, passed, zone)) qualifying += check.skillId
        }
        return passedOn.keys.intersect(qualifying)
    }

    /**
     * Whether [attempt] counts as the evidence of its variant: clean, timed, unaided, a whole take, and on the first
     * learner day any of [takesOfVariant] (the stored takes of the same phrase, [attempt] included) was played.
     */
    public fun counts(
        attempt: Attempt,
        takesOfVariant: List<AttemptSummary>,
        zone: TimeZone,
    ): Boolean {
        val firstDay =
            takesOfVariant.fold(learnerDay(attempt.startedAt, zone)) { earliest, take ->
                minOf(earliest, learnerDay(take.startedAt, zone))
            }
        return learnerDay(attempt.startedAt, zone) == firstDay && attempt.qualifies()
    }

    private fun qualifiesAfter(
        takes: List<Attempt>,
        passed: LocalDate,
        zone: TimeZone,
    ): Boolean {
        val firstDay =
            takes.fold(learnerDay(takes.first().startedAt, zone)) { earliest, take ->
                minOf(earliest, learnerDay(take.startedAt, zone))
            }
        return firstDay > passed && takes.any { learnerDay(it.startedAt, zone) == firstDay && it.qualifies() }
    }

    private fun Attempt.qualifies(): Boolean = band == Band.CLEAN && tempoBpm != null && !hintShown && spot == null
}

/**
 * Every stored skill-check attempt, oldest first.
 * @throws pianoanchor.core.model.StorageUnavailableException when the store can't be read.
 */
public suspend fun AttemptRepositoryPort.skillCheckAttempts(): List<Attempt> =
    summariesWithPassagePrefix(SKILL_CHECK_ID_PREFIX).mapNotNull { get(it.id) }
