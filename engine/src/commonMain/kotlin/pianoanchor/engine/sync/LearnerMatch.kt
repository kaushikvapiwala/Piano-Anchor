package pianoanchor.engine.sync

import pianoanchor.core.model.LearnerProfile

/** The suggestion for one "same learner?" row: [local] is the Drive learner [remote], or (null) their own learner. */
public data class MatchProposal(
    val local: LearnerProfile,
    val remote: LearnerProfile?,
)

/** Proposes which learner on a new phone is which learner in Google Drive (`docs/algorithms/sync-merge.md`). */
public object LearnerMatch {
    /**
     * One proposal per [local] learner, in order: the [remote] learner with the same name (trimmed, case-insensitive),
     * if exactly one has it and no earlier local learner took it; else null (kept separate). The learner decides in the
     * dialog, so this is only the preselection.
     */
    public fun propose(
        local: List<LearnerProfile>,
        remote: List<LearnerProfile>,
    ): List<MatchProposal> {
        val taken = mutableSetOf<String>()
        return local.map { learner ->
            val key = learner.name.key()
            val candidate = remote.filter { it.name.key() == key }.singleOrNull()
            val match = candidate?.takeIf { taken.add(it.id) }
            MatchProposal(learner, match)
        }
    }
}

private fun String.key(): String = trim().lowercase()
