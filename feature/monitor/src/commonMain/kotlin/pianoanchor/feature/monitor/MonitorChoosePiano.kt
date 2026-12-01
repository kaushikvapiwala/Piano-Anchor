package pianoanchor.feature.monitor

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import pianoanchor.core.model.MidiDevice
import pianoanchor.core.model.MidiTransport
import pianoanchor.feature.monitor.resources.Res
import pianoanchor.feature.monitor.resources.monitor_check_confirmed
import pianoanchor.feature.monitor.resources.monitor_check_no_notes
import pianoanchor.feature.monitor.resources.monitor_check_waiting
import pianoanchor.feature.monitor.resources.monitor_choose_option
import pianoanchor.feature.monitor.resources.monitor_choose_title
import pianoanchor.feature.monitor.resources.monitor_choose_use
import pianoanchor.feature.monitor.resources.monitor_transport_ble
import pianoanchor.feature.monitor.resources.monitor_transport_usb

private val ButtonHeight = 48.dp

/** "Which piano are you playing?": one outlined button per candidate when several inputs are connected. */
@Composable
internal fun ChoosePianoCard(
    candidates: List<MidiDevice>,
    onCheck: (MidiDevice) -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(stringResource(Res.string.monitor_choose_title), style = MaterialTheme.typography.titleMedium)
            candidates.forEach { device ->
                val description = stringResource(Res.string.monitor_choose_use, device.name)
                OutlinedButton(
                    onClick = { onCheck(device) },
                    modifier =
                        Modifier
                            .padding(top = 8.dp)
                            .heightIn(min = ButtonHeight)
                            .semantics { contentDescription = description },
                ) {
                    val transport = device.transport.label()
                    Text(
                        if (transport == null) {
                            device.name
                        } else {
                            stringResource(Res.string.monitor_choose_option, device.name, transport)
                        },
                    )
                }
            }
        }
    }
}

/** The first-note check's message, as a polite live region. */
@Composable
internal fun PianoCheckText(check: PianoCheck) {
    val text =
        when (check) {
            is PianoCheck.Waiting -> stringResource(Res.string.monitor_check_waiting, check.device.name)
            is PianoCheck.Confirmed -> stringResource(Res.string.monitor_check_confirmed, check.device.name)
            is PianoCheck.NoNotes -> stringResource(Res.string.monitor_check_no_notes, check.device.name)
        }
    Text(
        text,
        style = MaterialTheme.typography.bodyLarge,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
}

@Composable
private fun MidiTransport.label(): String? =
    when (this) {
        MidiTransport.BLUETOOTH -> stringResource(Res.string.monitor_transport_ble)
        MidiTransport.USB -> stringResource(Res.string.monitor_transport_usb)
        MidiTransport.OTHER -> null
    }
