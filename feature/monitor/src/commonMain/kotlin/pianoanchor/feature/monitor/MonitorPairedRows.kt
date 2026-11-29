package pianoanchor.feature.monitor

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import pianoanchor.core.model.MidiDevice
import pianoanchor.feature.monitor.resources.Res
import pianoanchor.feature.monitor.resources.monitor_action_bluetooth_settings
import pianoanchor.feature.monitor.resources.monitor_cant_reach
import pianoanchor.feature.monitor.resources.monitor_connect
import pianoanchor.feature.monitor.resources.monitor_connect_device
import pianoanchor.feature.monitor.resources.monitor_connecting
import pianoanchor.feature.monitor.resources.monitor_forget
import pianoanchor.feature.monitor.resources.monitor_forget_device

/** A Bluetooth piano that is not listed (paired or scanned): Connect or "Connecting…", and Forget when remembered. */
@Composable
internal fun ScannedRow(
    device: MidiDevice,
    connecting: Boolean,
    onConnect: () -> Unit,
    onForget: (() -> Unit)?,
) {
    val description = stringResource(Res.string.monitor_connect_device, device.name)
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(device.name, modifier = Modifier.weight(1f))
        if (connecting) {
            Text(stringResource(Res.string.monitor_connecting), style = MaterialTheme.typography.bodyMedium)
        } else {
            TextButton(onClick = onConnect, modifier = Modifier.semantics { contentDescription = description }) {
                Text(stringResource(Res.string.monitor_connect))
            }
        }
        if (onForget != null) {
            val forgetDescription = stringResource(Res.string.monitor_forget_device, device.name)
            TextButton(onClick = onForget, modifier = Modifier.semantics { contentDescription = forgetDescription }) {
                Text(stringResource(Res.string.monitor_forget))
            }
        }
    }
}

/** Why a paired piano can't be reached, and the way to the system's Bluetooth settings to remove a stale pairing. */
@Composable
internal fun CantReachCard(
    device: MidiDevice,
    onOpenBluetoothSettings: () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(Res.string.monitor_cant_reach, device.name), modifier = Modifier.padding(16.dp))
        TextButton(onClick = onOpenBluetoothSettings, modifier = Modifier.padding(horizontal = 8.dp)) {
            Text(stringResource(Res.string.monitor_action_bluetooth_settings))
        }
    }
}
