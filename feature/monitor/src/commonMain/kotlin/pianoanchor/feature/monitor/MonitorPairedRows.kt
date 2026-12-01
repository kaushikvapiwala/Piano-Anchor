package pianoanchor.feature.monitor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import pianoanchor.feature.monitor.resources.monitor_action_dismiss
import pianoanchor.feature.monitor.resources.monitor_cant_reach
import pianoanchor.feature.monitor.resources.monitor_connect
import pianoanchor.feature.monitor.resources.monitor_connect_device
import pianoanchor.feature.monitor.resources.monitor_connecting
import pianoanchor.feature.monitor.resources.monitor_forget
import pianoanchor.feature.monitor.resources.monitor_forget_device
import pianoanchor.feature.monitor.resources.monitor_not_midi
import pianoanchor.feature.monitor.resources.monitor_other_paired_collapsed
import pianoanchor.feature.monitor.resources.monitor_other_paired_collapsed_description
import pianoanchor.feature.monitor.resources.monitor_other_paired_expanded
import pianoanchor.feature.monitor.resources.monitor_other_paired_expanded_description
import pianoanchor.feature.monitor.resources.monitor_try_as_piano
import pianoanchor.feature.monitor.resources.monitor_try_as_piano_device

/**
 * A Bluetooth piano that is not listed (paired or scanned): Connect or "Connecting…", and Forget when remembered. With
 * [tryAsPiano] the button reads "Try as piano" (a device the platform has no MIDI service for).
 */
@Composable
internal fun ScannedRow(
    device: MidiDevice,
    connecting: Boolean,
    onConnect: () -> Unit,
    onForget: (() -> Unit)?,
    tryAsPiano: Boolean = false,
) {
    val description =
        stringResource(
            if (tryAsPiano) Res.string.monitor_try_as_piano_device else Res.string.monitor_connect_device,
            device.name,
        )
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(device.name, modifier = Modifier.weight(1f))
        if (connecting) {
            Text(stringResource(Res.string.monitor_connecting), style = MaterialTheme.typography.bodyMedium)
        } else {
            TextButton(onClick = onConnect, modifier = Modifier.semantics { contentDescription = description }) {
                Text(stringResource(if (tryAsPiano) Res.string.monitor_try_as_piano else Res.string.monitor_connect))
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

/** The toggle of the group "Other paired Bluetooth devices"; TalkBack says whether it is collapsed or expanded. */
@Composable
internal fun OtherPairedHeader(
    open: Boolean,
    onToggle: () -> Unit,
) {
    val description =
        stringResource(
            if (open) {
                Res.string.monitor_other_paired_expanded_description
            } else {
                Res.string.monitor_other_paired_collapsed_description
            },
        )
    TextButton(onClick = onToggle, modifier = Modifier.semantics { contentDescription = description }) {
        Text(
            stringResource(
                if (open) Res.string.monitor_other_paired_expanded else Res.string.monitor_other_paired_collapsed,
            ),
            style = MaterialTheme.typography.titleMedium,
        )
    }
}

/** [device] did not answer as a MIDI piano; its row stays so it can be tried again. */
@Composable
internal fun NotMidiCard(
    device: MidiDevice,
    onDismiss: () -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(stringResource(Res.string.monitor_not_midi, device.name), modifier = Modifier.padding(16.dp))
        Row(modifier = Modifier.padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(
                onClick = onDismiss,
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onErrorContainer),
            ) {
                Text(stringResource(Res.string.monitor_action_dismiss))
            }
        }
    }
}
