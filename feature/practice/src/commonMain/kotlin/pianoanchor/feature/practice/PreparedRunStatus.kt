package pianoanchor.feature.practice

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import pianoanchor.engine.matcher.TempoRung
import pianoanchor.feature.practice.resources.Res
import pianoanchor.feature.practice.resources.practice_pedal_when_ready
import pianoanchor.feature.practice.resources.practice_start_count_in
import pianoanchor.feature.practice.resources.practice_tempo_percent
import pianoanchor.feature.practice.resources.practice_wait_passed

@Composable
internal fun PreparedRunStatus(
    rung: TempoRung,
    onStart: () -> Unit,
    pedalHint: Boolean,
    modifier: Modifier,
) {
    val tempo = stringResource(Res.string.practice_tempo_percent, checkNotNull(rung.percent).toString())
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite }) {
            Text(stringResource(Res.string.practice_wait_passed, tempo), style = MaterialTheme.typography.labelLarge)
            if (pedalHint) {
                Text(
                    stringResource(Res.string.practice_pedal_when_ready),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Button(onClick = onStart) {
            Text(stringResource(Res.string.practice_start_count_in))
        }
    }
}
