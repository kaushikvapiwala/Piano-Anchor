package pianoanchor.feature.monitor

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import pianoanchor.feature.monitor.resources.Res
import pianoanchor.feature.monitor.resources.pianos_sustain_pedal
import pianoanchor.feature.monitor.resources.pianos_sustain_pedal_hint

private val TouchTarget = 48.dp

/** A row with a [Switch] saying whether the selected piano has a sustain pedal; the whole row toggles. */
@Composable
internal fun SustainPedalSwitch(
    has: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = TouchTarget)
                .toggleable(value = has, onValueChange = onChange, role = Role.Switch)
                .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 16.dp)) {
            Text(stringResource(Res.string.pianos_sustain_pedal), style = MaterialTheme.typography.bodyLarge)
            Text(
                stringResource(Res.string.pianos_sustain_pedal_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = has, onCheckedChange = null)
    }
}
