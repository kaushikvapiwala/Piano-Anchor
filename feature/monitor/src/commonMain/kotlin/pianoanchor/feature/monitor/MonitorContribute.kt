package pianoanchor.feature.monitor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import pianoanchor.feature.monitor.resources.Res
import pianoanchor.feature.monitor.resources.monitor_advanced_collapsed
import pianoanchor.feature.monitor.resources.monitor_advanced_collapsed_description
import pianoanchor.feature.monitor.resources.monitor_advanced_expanded
import pianoanchor.feature.monitor.resources.monitor_advanced_expanded_description
import pianoanchor.feature.monitor.resources.monitor_contribute_help
import pianoanchor.feature.monitor.resources.monitor_contribute_title
import pianoanchor.feature.monitor.resources.monitor_save_kit

/** The "Contribute this piano" block under the recording controls: help text and the save-kit button. */
@Composable
internal fun ContributeBlock(
    state: MonitorState,
    actions: MonitorActions,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(Res.string.monitor_contribute_title), style = MaterialTheme.typography.titleMedium)
        Text(stringResource(Res.string.monitor_contribute_help), style = MaterialTheme.typography.bodyMedium)
        OutlinedButton(onClick = actions.onSaveKit, enabled = !state.recording && state.recordedCount > 0) {
            Text(stringResource(Res.string.monitor_save_kit))
        }
    }
}

/**
 * "Advanced": the developer tools (fine-tune timing, recording and export, contribute a piano), collapsed each time
 * the screen opens; the state is not saved. TalkBack says whether it is collapsed or expanded.
 */
@Composable
internal fun AdvancedSection(
    state: MonitorState,
    actions: MonitorActions,
) {
    var open by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val label = if (open) Res.string.monitor_advanced_expanded else Res.string.monitor_advanced_collapsed
        val description =
            stringResource(
                if (open) {
                    Res.string.monitor_advanced_expanded_description
                } else {
                    Res.string.monitor_advanced_collapsed_description
                },
            )
        TextButton(onClick = { open = !open }, modifier = Modifier.semantics { contentDescription = description }) {
            Text(stringResource(label))
        }
        if (open) {
            CalibrateButton(state, actions)
            RecordingControls(state, actions)
            ContributeBlock(state, actions)
        }
    }
}
