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
import pianoanchor.engine.sight.ledgerWalk
import pianoanchor.engine.sight.pulseCheck

/** Unfamiliar phrases and eligibility for later-day course checks. */
public object SkillCheckGenerator {
    /** The skills that have a later-day check. */
    public val checkable: List<String> =
        listOf(
            Skills.GRAND_STAFF_TURNS_RESTS.id,
            Skills.HANDS_TOGETHER_HELD.id,
            Skills.G_AND_F_CHORDS.id,
            Skills.HIGH_LEDGER_NOTES.id,
            Skills.CHORD_SYMBOLS.id,
            Skills.C_ARPEGGIO.id,
            Skills.KEY_OF_D.id,
        )

    /** The stable check for [skillId] and [day], when a suitable phrase is available. */
    public fun passage(
        skillId: String,
        day: LocalDate,
    ): Passage? {
        if (skillId !in checkable) return null
        val id = SkillChecks.idOf(skillId, day.toString())
        val seed = SessionComposer.seed(day, skillId)
        return when (skillId) {
            Skills.HIGH_LEDGER_NOTES.id -> {
                ledgerWalk(seed).asCheck(id, "Read notes above the treble staff", skillId)
            }

            Skills.CHORD_SYMBOLS.id -> {
                firstLeadSheetPhrase(seed) {
                    SightReadingGenerator
                        .passage(LEAD_SHEET_SIGHT_LEVEL, it)
                        .asCheck(id, "Play chords from symbols", skillId)
                }
            }

            Skills.G_AND_F_CHORDS.id -> {
                firstChordPhrase(seed) {
                    SightReadingGenerator
                        .passage(CHORD_SIGHT_LEVEL, it)
                        .asCheck(id, "Change chords on the beat", skillId)
                }
            }

            Skills.HANDS_TOGETHER_HELD.id -> {
                pulseCheck(seed).asCheck(id, "Keep a steady left hand", skillId)
            }

            Skills.C_ARPEGGIO.id -> {
                arpeggioCheck(seed).asCheck(id, "Play an arpeggio over two octaves", skillId)
            }

            Skills.KEY_OF_D.id -> {
                firstKeyOfDPhrase(seed) { keyOfDCheck(it).asCheck(id, "Read in the key of D", skillId) }
            }

            else -> {
                firstRestPhrase(seed) {
                    SightReadingGenerator.restCheck(it).asCheck(id, "Keep the beat through a rest", skillId)
                }
            }
        }
    }

    private fun Passage.asCheck(
        id: String,
        title: String,
        skillId: String,
    ): Passage = copy(id = id, title = title, skills = setOf(skillId))

    /** The phrase a stored check [passageId] names, or null for any other id, an unknown skill or a bad day. */
    public fun passageOf(passageId: String): Passage? {
        val check = SkillChecks.parse(passageId)
        val day = check?.let { runCatching { LocalDate.parse(it.variant) }.getOrNull() }
        return if (check != null && day != null) passage(check.skillId, day) else null
    }

    /** Whether [skillId] has fewer than `SKILL_CHECK_TAKES_PER_DAY` takes in [checks] on learner day [day]. */
    public fun takesLeft(
        checks: List<AttemptSummary>,
        skillId: String,
        day: LocalDate,
        zone: TimeZone,
    ): Boolean =
        checks.count { SkillChecks.parse(it.passageId)?.skillId == skillId && learnerDay(it.startedAt, zone) == day } <
            Tunables.SKILL_CHECK_TAKES_PER_DAY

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
            passed != null && passed < day && skillId !in transferred && takesLeft(checks, skillId, day, zone)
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

private const val CHORD_SIGHT_LEVEL = 8
private const val LEAD_SHEET_SIGHT_LEVEL = 18
private const val PITCH_CLASS_F = 5
private const val PITCH_CLASS_G = 7

internal fun firstChordPhrase(
    seed: Long,
    generate: (Long) -> Passage,
): Passage? =
    (0 until Tunables.SKILL_CHECK_SEED_TRIES).firstNotNullOfOrNull { offset ->
        generate(seed + offset).takeIf(ChordChange::hasDownbeatChange)
    }

internal fun firstLeadSheetPhrase(
    seed: Long,
    generate: (Long) -> Passage,
): Passage? =
    (0 until Tunables.SKILL_CHECK_SEED_TRIES).firstNotNullOfOrNull { offset ->
        generate(seed + offset).takeIf { phrase ->
            val roots = phrase.chords.map { it.root }.toSet()
            PITCH_CLASS_F in roots && PITCH_CLASS_G in roots
        }
    }
