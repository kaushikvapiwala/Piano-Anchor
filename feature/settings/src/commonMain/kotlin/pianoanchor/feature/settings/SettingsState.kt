package pianoanchor.feature.settings

import pianoanchor.core.model.LearnerProfile
import pianoanchor.core.model.Settings

/**
 * What the settings screen shows: the stored [settings] (the defaults until they are read) and whether the store
 * failed ([storageFailed]), which puts the error card at the top. [learner] is the active learner (null before there is
 * one) among [learners]; [confirmingDelete] shows "Delete <name>?"; [learnerDeleted] is true once the learner was
 * deleted and the app can open the picker (or Today, when [learners] is down to one).
 */
public data class SettingsState(
    val settings: Settings = Settings(),
    val storageFailed: Boolean = false,
    val learner: LearnerProfile? = null,
    val learners: Int = 0,
    val confirmingDelete: Boolean = false,
    val learnerDeleted: Boolean = false,
) {
    /** The last learner can't be deleted. */
    val canDeleteLearner: Boolean get() = learner != null && learners > 1
}
