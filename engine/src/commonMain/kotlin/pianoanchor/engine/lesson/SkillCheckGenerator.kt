package pianoanchor.engine.lesson

import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import pianoanchor.core.model.AttemptSummary
import pianoanchor.core.model.Passage
import pianoanchor.engine.Tunables
import pianoanchor.engine.content.Skills
import pianoanchor.engine.learner.learnerDay
import pianoanchor.engine.session.SessionComposer
import pianoanchor.engine.sight.SightReadingGenerator

/** Unfamiliar phrases and eligibility for later-day course checks. */
public object SkillCheckGenerator {
    /** The skills that have a later-day check. */
    public val checkable: List<String> = listOf(Skills.GRAND_STAFF_TURNS_RESTS.id)

    /** The stable check for [skillId] and [day], when a suitable phrase is available. */
    public fun passage(
        skillId: String,
        day: LocalDate,
    ): Passage? {
        if (skillId !in checkable) return null
        val id = SkillChecks.idOf(skillId, day.toString())
        return firstRestPhrase(SessionComposer.seed(day, skillId)) { seed ->
            SightReadingGenerator.restCheck(seed).copy(
                id = id,
                title = "Keep the beat through a rest",
                skills = setOf(skillId),
            )
        }
    }

    /** The first checkable skill passed before [day], still without transfer evidence or two takes that day. */
    public fun due(
        passedOn: Map<String, LocalDate>,
        transferred: Set<String>,
        checks: List<AttemptSummary>,
        day: LocalDate,
        zone: TimeZone,
    ): String? =
        checkable.firstOrNull { skillId ->
            val passed = passedOn[skillId]
            passed != null && passed < day && skillId !in transferred &&
                checks.count {
                    SkillChecks
                        .parse(
                            it.passageId,
                        )?.skillId == skillId && learnerDay(it.startedAt, zone) == day
                } <
                Tunables.SKILL_CHECK_TAKES_PER_DAY
        }
}

/** Tries consecutive phrase seeds up to the configured limit. */
internal fun firstRestPhrase(
    seed: Long,
    generate: (Long) -> Passage,
): Passage? {
    for (offset in 0 until Tunables.SKILL_CHECK_SEED_TRIES) {
        val phrase = generate(seed + offset)
        val entries = restEntryOnsets(phrase)
        if (phrase.steps.any { it.onsetTicks in entries }) return phrase
    }
    return null
}
