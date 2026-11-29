package pianoanchor.feature.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import pianoanchor.core.model.PROFILE_NAME_MAX_LENGTH
import pianoanchor.feature.settings.resources.Res
import pianoanchor.feature.settings.resources.settings_group_learners
import pianoanchor.feature.settings.resources.settings_learner_active
import pianoanchor.feature.settings.resources.settings_learner_add
import pianoanchor.feature.settings.resources.settings_learner_cancel
import pianoanchor.feature.settings.resources.settings_learner_delete
import pianoanchor.feature.settings.resources.settings_learner_delete_confirm
import pianoanchor.feature.settings.resources.settings_learner_delete_text
import pianoanchor.feature.settings.resources.settings_learner_delete_text_synced
import pianoanchor.feature.settings.resources.settings_learner_name_label
import pianoanchor.feature.settings.resources.settings_learner_rename
import pianoanchor.feature.settings.resources.settings_learner_rename_title
import pianoanchor.feature.settings.resources.settings_learner_save
import pianoanchor.feature.settings.resources.settings_learner_switch

/**
 * The Learners group: the active learner with "Rename" (a dialog), "Switch learner", "Add a learner" and "Delete this
 * learner" (disabled for the last learner; its confirm is [SettingsState.confirmingDelete]).
 */
@Composable
internal fun LearnersGroup(
    state: SettingsState,
    actions: SettingsActions,
) {
    val learner = state.learner ?: return
    var renaming by rememberSaveable { mutableStateOf(false) }
    GroupTitle(Res.string.settings_group_learners)
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = TouchTarget).padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            stringResource(Res.string.settings_learner_active, learner.name),
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = { renaming = true }, modifier = Modifier.heightIn(min = TouchTarget)) {
            Text(stringResource(Res.string.settings_learner_rename))
        }
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    LearnerRow(Res.string.settings_learner_switch, state.learners > 1, actions.onSwitchLearner)
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    LearnerRow(Res.string.settings_learner_add, true, actions.onAddLearner)
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    LearnerRow(Res.string.settings_learner_delete, state.canDeleteLearner, actions.onDeleteLearner)
    if (renaming) {
        RenameDialog(
            current = learner.name,
            onSave = {
                renaming = false
                actions.onRenameLearner(it)
            },
            onCancel = { renaming = false },
        )
    }
    if (state.confirmingDelete) {
        AlertDialog(
            onDismissRequest = actions.onCancelDeleteLearner,
            title = { Text(stringResource(Res.string.settings_learner_delete)) },
            text = {
                val message =
                    if (state.sync.account == null) {
                        Res.string.settings_learner_delete_text
                    } else {
                        Res.string.settings_learner_delete_text_synced
                    }
                Text(stringResource(message, learner.name))
            },
            confirmButton = {
                TextButton(onClick = actions.onConfirmDeleteLearner) {
                    Text(stringResource(Res.string.settings_learner_delete_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = actions.onCancelDeleteLearner) {
                    Text(stringResource(Res.string.settings_learner_cancel))
                }
            },
        )
    }
}

@Composable
private fun LearnerRow(
    label: StringResource,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val color =
        if (enabled) {
            MaterialTheme.colorScheme.onSurface
        } else {
            MaterialTheme.colorScheme.onSurface.copy(
                alpha = 0.38f,
            )
        }
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = TouchTarget)
                .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
                .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(label), style = MaterialTheme.typography.bodyLarge, color = color)
    }
}

/** The rename dialog: [RenameDialogContent] in a dialog window. */
@Composable
private fun RenameDialog(
    current: String,
    onSave: (String) -> Unit,
    onCancel: () -> Unit,
) {
    Dialog(onDismissRequest = onCancel) {
        Surface(shape = AlertDialogDefaults.shape, tonalElevation = AlertDialogDefaults.TonalElevation) {
            RenameDialogContent(current, onSave, onCancel)
        }
    }
}

/**
 * The rename form: a name field capped at [PROFILE_NAME_MAX_LENGTH] characters, Cancel and Save, which waits for a
 * non-blank name. Apart from [RenameDialog] so a test can compose it without a window (a text field in a dialog never
 * goes idle on Robolectric).
 */
@Composable
internal fun RenameDialogContent(
    current: String,
    onSave: (String) -> Unit,
    onCancel: () -> Unit,
) {
    var name by rememberSaveable { mutableStateOf(current) }
    Column(modifier = Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(stringResource(Res.string.settings_learner_rename_title), style = MaterialTheme.typography.headlineSmall)
        OutlinedTextField(
            value = name,
            onValueChange = { name = it.take(PROFILE_NAME_MAX_LENGTH) },
            label = { Text(stringResource(Res.string.settings_learner_name_label)) },
            singleLine = true,
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = onCancel) { Text(stringResource(Res.string.settings_learner_cancel)) }
            TextButton(onClick = { onSave(name) }, enabled = name.isNotBlank()) {
                Text(stringResource(Res.string.settings_learner_save))
            }
        }
    }
}
