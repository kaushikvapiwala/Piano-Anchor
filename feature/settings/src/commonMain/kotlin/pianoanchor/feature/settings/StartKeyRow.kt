package pianoanchor.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import pianoanchor.feature.settings.resources.Res
import pianoanchor.feature.settings.resources.settings_start_key
import pianoanchor.feature.settings.resources.settings_start_key_cancel
import pianoanchor.feature.settings.resources.settings_start_key_needs_piano
import pianoanchor.feature.settings.resources.settings_start_key_off
import pianoanchor.feature.settings.resources.settings_start_key_prompt
import pianoanchor.feature.settings.resources.settings_start_key_set
import pianoanchor.feature.settings.resources.settings_start_key_status
import pianoanchor.ui.shell.keyNameWithOctaveText

@Composable
internal fun StartKeyRow(
    state: SettingsState,
    actions: SettingsActions,
) {
    val value = state.startKey?.let { keyNameWithOctaveText(it) } ?: stringResource(Res.string.settings_start_key_off)
    val spoken = stringResource(Res.string.settings_start_key_status, value)
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f).clearAndSetSemantics { contentDescription = spoken }) {
                Text(stringResource(Res.string.settings_start_key), style = MaterialTheme.typography.bodyLarge)
                Text(value, style = MaterialTheme.typography.bodyMedium)
            }
            if (state.capturingStartKey) {
                TextButton(
                    onClick = actions.onCancelStartKey,
                ) { Text(stringResource(Res.string.settings_start_key_cancel)) }
            } else {
                TextButton(
                    onClick = actions.onCaptureStartKey,
                ) { Text(stringResource(Res.string.settings_start_key_set)) }
                if (state.startKey != null) {
                    TextButton(
                        onClick = actions.onClearStartKey,
                    ) { Text(stringResource(Res.string.settings_start_key_off)) }
                }
            }
        }
        if (state.capturingStartKey) {
            Text(stringResource(Res.string.settings_start_key_prompt), style = MaterialTheme.typography.bodyMedium)
        } else if (state.startKeyNeedsPiano) {
            Text(stringResource(Res.string.settings_start_key_needs_piano), style = MaterialTheme.typography.bodyMedium)
        }
    }
}
