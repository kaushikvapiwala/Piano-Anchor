package pianoanchor.feature.today

import pianoanchor.core.model.LearnerProfile

/**
 * What "Who's practising?" shows: the [learners], the one who practised last first. [chosen] is true once a tap made
 * a learner active and the app can open Today; [storageFailed] when the learners can't be read or the choice not
 * stored.
 */
public data class ProfilePickerState(
    val learners: List<LearnerProfile> = emptyList(),
    val chosen: Boolean = false,
    val storageFailed: Boolean = false,
)
