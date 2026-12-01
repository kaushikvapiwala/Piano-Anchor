package pianoanchor.feature.settings

import pianoanchor.core.model.GoogleAccount
import pianoanchor.core.model.LearnerProfile
import pianoanchor.core.model.Settings
import pianoanchor.engine.sync.MatchProposal

/**
 * What the settings screen shows: the stored [settings] (the defaults until they are read) and whether the store
 * failed ([storageFailed]), which puts the error card at the top. [learner] is the active learner (null before there is
 * one) among [learners]; [confirmingDelete] shows "Delete <name>?"; [learnerDeleted] is true once the learner was
 * deleted and the app can open the picker (or Today, when [learners] is down to one). [sync] is the Sync group.
 */
public data class SettingsState(
    val settings: Settings = Settings(),
    val storageFailed: Boolean = false,
    val learner: LearnerProfile? = null,
    val learners: Int = 0,
    val confirmingDelete: Boolean = false,
    val learnerDeleted: Boolean = false,
    val sync: SyncState = SyncState(),
    val capturingStartKey: Boolean = false,
    val startKeyNeedsPiano: Boolean = false,
) {
    /** The saved shortcut, or null when it is off. */
    val startKey: Int? get() = settings.startKey

    /** The last learner can't be deleted. */
    val canDeleteLearner: Boolean get() = learner != null && learners > 1
}

/** Why sync is paused until the learner acts, for the "Sync paused: …" line. Network trouble never is: it retries. */
public enum class SyncPause { SIGN_IN_AGAIN, DRIVE_FULL, UPDATE_APP }

/**
 * The "same learner?" question after a first sign-in: one row per learner of this phone that Drive doesn't know, each
 * with the Drive learner chosen from [remote] (null: "A new learner"), preselected from the name.
 */
public data class MatchDialog(
    val remote: List<LearnerProfile>,
    val rows: List<MatchProposal>,
)

/**
 * The Sync group: [account] is who is signed in (null: signed out); [available] is false when this phone or build
 * can't sign in; [signInFailed] shows that a sign-in broke; [paused] is the reason sync waits for the learner;
 * [matching] is the open "same learner?" dialog; the two confirms are open while they are true; [deleteOffline] says
 * the last "Delete my data in Drive" couldn't reach Google.
 */
public data class SyncState(
    val account: GoogleAccount? = null,
    val available: Boolean = true,
    val signInFailed: Boolean = false,
    val paused: SyncPause? = null,
    val matching: MatchDialog? = null,
    val confirmingSignOut: Boolean = false,
    val confirmingDeleteRemote: Boolean = false,
    val deleteOffline: Boolean = false,
)
