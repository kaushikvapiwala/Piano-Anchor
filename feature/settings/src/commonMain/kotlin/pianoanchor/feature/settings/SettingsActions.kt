package pianoanchor.feature.settings

import pianoanchor.core.model.DailyBudget
import pianoanchor.core.model.NoteNames
import pianoanchor.core.model.Strictness

/** What the user can do on the [SettingsScreen]; the composition root wires these to the ViewModel and navigation. */
public data class SettingsActions(
    val onBack: () -> Unit = {},
    val onDailyBudget: (DailyBudget) -> Unit = {},
    /** Receives -1 (fewer days) or +1 (more days). */
    val onWeeklyGoalStep: (Int) -> Unit = {},
    val onClickOn: (Boolean) -> Unit = {},
    val onPedalControlOn: (Boolean) -> Unit = {},
    val onNoteNames: (NoteNames) -> Unit = {},
    val onStrictness: (Strictness) -> Unit = {},
    val onUpdateCheckOn: (Boolean) -> Unit = {},
    val onDismissError: () -> Unit = {},
    val onRetentionReport: () -> Unit = {},
    val onRenameLearner: (String) -> Unit = {},
    /** Opens the "Who's practising?" picker. */
    val onSwitchLearner: () -> Unit = {},
    /** Opens the onboarding for a new learner, whose first step asks the name. */
    val onAddLearner: () -> Unit = {},
    val onDeleteLearner: () -> Unit = {},
    val onConfirmDeleteLearner: () -> Unit = {},
    val onCancelDeleteLearner: () -> Unit = {},
    val onSignIn: () -> Unit = {},
    val onSignOut: () -> Unit = {},
    val onConfirmSignOut: () -> Unit = {},
    val onCancelSignOut: () -> Unit = {},
    val onDeleteRemote: () -> Unit = {},
    val onConfirmDeleteRemote: () -> Unit = {},
    val onCancelDeleteRemote: () -> Unit = {},
    /** Picks the Drive learner (by id; null: "A new learner") for the local learner in the match dialog. */
    val onChooseMatch: (localId: String, remoteId: String?) -> Unit = { _, _ -> },
    val onConfirmMatches: () -> Unit = {},
    val onCancelMatches: () -> Unit = {},
    val onCaptureStartKey: () -> Unit = {},
    val onCancelStartKey: () -> Unit = {},
    val onClearStartKey: () -> Unit = {},
)
