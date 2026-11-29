package pianoanchor.feature.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import pianoanchor.core.model.LearnerProfile
import pianoanchor.engine.sync.MatchProposal
import pianoanchor.feature.settings.resources.Res
import pianoanchor.feature.settings.resources.settings_group_sync
import pianoanchor.feature.settings.resources.settings_learner_delete_confirm
import pianoanchor.feature.settings.resources.settings_sync_account
import pianoanchor.feature.settings.resources.settings_sync_cancel
import pianoanchor.feature.settings.resources.settings_sync_delete
import pianoanchor.feature.settings.resources.settings_sync_delete_offline
import pianoanchor.feature.settings.resources.settings_sync_delete_text
import pianoanchor.feature.settings.resources.settings_sync_failed
import pianoanchor.feature.settings.resources.settings_sync_match_continue
import pianoanchor.feature.settings.resources.settings_sync_match_new
import pianoanchor.feature.settings.resources.settings_sync_match_row
import pianoanchor.feature.settings.resources.settings_sync_match_title
import pianoanchor.feature.settings.resources.settings_sync_note
import pianoanchor.feature.settings.resources.settings_sync_paused
import pianoanchor.feature.settings.resources.settings_sync_paused_full
import pianoanchor.feature.settings.resources.settings_sync_paused_sign_in
import pianoanchor.feature.settings.resources.settings_sync_paused_update
import pianoanchor.feature.settings.resources.settings_sync_sign_in
import pianoanchor.feature.settings.resources.settings_sync_sign_out
import pianoanchor.feature.settings.resources.settings_sync_sign_out_text
import pianoanchor.feature.settings.resources.settings_sync_unavailable

/**
 * The Sync group. Signed out: "Sign in with Google" with what it keeps and where, disabled with the reason when this
 * phone or build can't sign in. Signed in: the account, the "Sync paused: …" line when the learner must act, "Sign out"
 * and "Delete my data in Drive", each behind a confirm. There is no "Sync now": sync runs on its own.
 */
@Composable
internal fun SyncGroup(
    state: SyncState,
    actions: SettingsActions,
) {
    GroupTitle(Res.string.settings_group_sync)
    if (state.account == null) {
        SignedOutRows(state, actions)
    } else {
        SignedInRows(state, state.account.email, actions)
    }
    if (state.confirmingSignOut) {
        ConfirmDialog(
            title = Res.string.settings_sync_sign_out,
            text = stringResource(Res.string.settings_sync_sign_out_text),
            confirm = Res.string.settings_sync_sign_out,
            onConfirm = actions.onConfirmSignOut,
            onCancel = actions.onCancelSignOut,
        )
    }
    if (state.confirmingDeleteRemote) {
        ConfirmDialog(
            title = Res.string.settings_sync_delete,
            text = stringResource(Res.string.settings_sync_delete_text),
            confirm = Res.string.settings_learner_delete_confirm,
            onConfirm = actions.onConfirmDeleteRemote,
            onCancel = actions.onCancelDeleteRemote,
        )
    }
    state.matching?.let { MatchDialogWindow(it, actions) }
}

@Composable
private fun SignedOutRows(
    state: SyncState,
    actions: SettingsActions,
) {
    ActionRow(Res.string.settings_sync_sign_in, state.available, actions.onSignIn)
    val note = if (state.available) Res.string.settings_sync_note else Res.string.settings_sync_unavailable
    NoteText(stringResource(note))
    if (state.signInFailed) NoteText(stringResource(Res.string.settings_sync_failed), isError = true)
}

@Composable
private fun SignedInRows(
    state: SyncState,
    email: String,
    actions: SettingsActions,
) {
    Text(
        stringResource(Res.string.settings_sync_account, email),
        style = MaterialTheme.typography.bodyLarge,
        modifier = Modifier.heightIn(min = TouchTarget).padding(vertical = 4.dp),
    )
    state.paused?.let { pause ->
        val reason =
            when (pause) {
                SyncPause.SIGN_IN_AGAIN -> Res.string.settings_sync_paused_sign_in
                SyncPause.DRIVE_FULL -> Res.string.settings_sync_paused_full
                SyncPause.UPDATE_APP -> Res.string.settings_sync_paused_update
            }
        NoteText(stringResource(Res.string.settings_sync_paused, stringResource(reason)), isError = true)
        if (pause == SyncPause.SIGN_IN_AGAIN) ActionRow(Res.string.settings_sync_paused_sign_in, true, actions.onSignIn)
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    ActionRow(Res.string.settings_sync_sign_out, true, actions.onSignOut)
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    ActionRow(Res.string.settings_sync_delete, true, actions.onDeleteRemote)
    if (state.deleteOffline) NoteText(stringResource(Res.string.settings_sync_delete_offline), isError = true)
}

@Composable
private fun NoteText(
    text: String,
    isError: Boolean = false,
) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun ActionRow(
    label: StringResource,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val color =
        if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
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

@Composable
private fun ConfirmDialog(
    title: StringResource,
    text: String,
    confirm: StringResource,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(stringResource(title)) },
        text = { Text(text) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(stringResource(confirm)) } },
        dismissButton = { TextButton(onClick = onCancel) { Text(stringResource(Res.string.settings_sync_cancel)) } },
    )
}

/** The "same learner?" dialog: [MatchDialogContent] in a dialog window. */
@Composable
private fun MatchDialogWindow(
    dialog: MatchDialog,
    actions: SettingsActions,
) {
    Dialog(onDismissRequest = actions.onCancelMatches) {
        Surface(shape = AlertDialogDefaults.shape, tonalElevation = AlertDialogDefaults.TonalElevation) {
            MatchDialogContent(dialog, actions)
        }
    }
}

/**
 * One row per learner of this phone that Drive doesn't know: "<name> on this phone is…" with a choice of each Drive
 * learner by name or "A new learner", then Cancel (signs out again) and Continue. Apart from [MatchDialogWindow] so a
 * test can compose it without a window.
 */
@Composable
internal fun MatchDialogContent(
    dialog: MatchDialog,
    actions: SettingsActions,
) {
    Column(modifier = Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(Res.string.settings_sync_match_title), style = MaterialTheme.typography.headlineSmall)
        Column(
            modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            dialog.rows.forEach { row -> MatchRow(row, dialog.remote, actions.onChooseMatch) }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = actions.onCancelMatches) { Text(stringResource(Res.string.settings_sync_cancel)) }
            TextButton(onClick = actions.onConfirmMatches) {
                Text(stringResource(Res.string.settings_sync_match_continue))
            }
        }
    }
}

@Composable
private fun MatchRow(
    row: MatchProposal,
    remote: List<LearnerProfile>,
    onChoose: (localId: String, remoteId: String?) -> Unit,
) {
    Column(modifier = Modifier.selectableGroup()) {
        Text(
            stringResource(Res.string.settings_sync_match_row, row.local.name),
            style = MaterialTheme.typography.titleMedium,
        )
        remote.forEach { choice ->
            ChoiceRow(choice.name, row.remote?.id == choice.id) { onChoose(row.local.id, choice.id) }
        }
        ChoiceRow(
            stringResource(Res.string.settings_sync_match_new),
            row.remote == null,
        ) { onChoose(row.local.id, null) }
    }
}

@Composable
private fun ChoiceRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = TouchTarget)
                .selectable(selected = selected, role = Role.RadioButton, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(start = 12.dp))
    }
}
