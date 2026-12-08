package pianoanchor.feature.today

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import pianoanchor.core.model.MidiDevice
import pianoanchor.engine.midi.AutoConnectState
import pianoanchor.feature.today.resources.Res
import pianoanchor.feature.today.resources.today_calling
import pianoanchor.feature.today.resources.today_chip_separator
import pianoanchor.feature.today.resources.today_greeting_afternoon
import pianoanchor.feature.today.resources.today_greeting_evening
import pianoanchor.feature.today.resources.today_greeting_morning
import pianoanchor.feature.today.resources.today_latency_ms
import pianoanchor.feature.today.resources.today_piano_allow_bluetooth
import pianoanchor.feature.today.resources.today_piano_allow_bluetooth_description
import pianoanchor.feature.today.resources.today_piano_bluetooth_off
import pianoanchor.feature.today.resources.today_piano_bluetooth_off_description
import pianoanchor.feature.today.resources.today_piano_cant_reach
import pianoanchor.feature.today.resources.today_piano_cant_reach_description
import pianoanchor.feature.today.resources.today_piano_choose
import pianoanchor.feature.today.resources.today_piano_choose_description
import pianoanchor.feature.today.resources.today_piano_connecting
import pianoanchor.feature.today.resources.today_piano_connecting_description
import pianoanchor.feature.today.resources.today_piano_none
import pianoanchor.feature.today.resources.today_piano_none_description
import pianoanchor.feature.today.resources.today_piano_unavailable
import pianoanchor.feature.today.resources.today_piano_unavailable_description
import pianoanchor.feature.today.resources.today_piano_unavailable_use
import pianoanchor.feature.today.resources.today_piano_unavailable_use_description
import pianoanchor.feature.today.resources.today_ready
import pianoanchor.feature.today.resources.today_transport_ble
import pianoanchor.feature.today.resources.today_transport_usb

/** The greeting and the line naming the cold-open skill: the head of the plan pane. */
@Composable
internal fun Header(state: TodayState) {
    val greeting =
        when (state.greeting) {
            Greeting.MORNING -> Res.string.today_greeting_morning
            Greeting.AFTERNOON -> Res.string.today_greeting_afternoon
            Greeting.EVENING -> Res.string.today_greeting_evening
            null -> null
        }
    Column(modifier = Modifier.padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        greeting?.let { Text(stringResource(it), style = MaterialTheme.typography.headlineMedium) }
        if (state.session != null) {
            val calling =
                state.coldOpen?.let { stringResource(Res.string.today_calling, it.skill.title) }
                    ?: stringResource(Res.string.today_ready)
            Text(
                calling,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** The piano chip: the top of the side pane. */
@Composable
internal fun PianoStatus(
    state: TodayState,
    onPianos: () -> Unit,
    onAllowBluetooth: () -> Unit,
    onUsePiano: (MidiDevice) -> Unit,
) {
    Column(modifier = Modifier.padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        PianoChipView(state.piano, state.autoConnect, onPianos, onAllowBluetooth, onUsePiano)
    }
}

@Composable
private fun PianoChipView(
    piano: PianoChip?,
    autoConnect: AutoConnectState,
    onPianos: () -> Unit,
    onAllowBluetooth: () -> Unit,
    onUsePiano: (MidiDevice) -> Unit,
) {
    val (text, description) = if (piano == null) searchLabels(autoConnect) else connectedLabel(piano).let { it to it }
    val alternative = (autoConnect as? AutoConnectState.Unavailable)?.alternative
    val onClick: () -> Unit =
        when {
            piano == null && autoConnect == AutoConnectState.NeedsPermission -> onAllowBluetooth
            piano == null && alternative != null -> ({ onUsePiano(alternative) })
            else -> onPianos
        }
    OutlinedCard(
        onClick = onClick,
        shape = CircleShape,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.heightIn(min = TouchTarget).semantics { contentDescription = description },
    ) {
        Box(
            modifier = Modifier.heightIn(min = TouchTarget).padding(horizontal = 14.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(text, style = MaterialTheme.typography.labelLarge)
        }
    }
}

/** The chip text and its TalkBack description while no piano is ready: what the automatic connect is doing. */
@Composable
private fun searchLabels(autoConnect: AutoConnectState): Pair<String, String> =
    when (autoConnect) {
        is AutoConnectState.Connecting -> {
            stringResource(Res.string.today_piano_connecting) to
                stringResource(Res.string.today_piano_connecting_description)
        }

        is AutoConnectState.Failing -> {
            stringResource(Res.string.today_piano_cant_reach, autoConnect.device.name) to
                stringResource(Res.string.today_piano_cant_reach_description, autoConnect.device.name)
        }

        AutoConnectState.NeedsPermission -> {
            stringResource(Res.string.today_piano_allow_bluetooth) to
                stringResource(Res.string.today_piano_allow_bluetooth_description)
        }

        AutoConnectState.BluetoothOff -> {
            stringResource(Res.string.today_piano_bluetooth_off) to
                stringResource(Res.string.today_piano_bluetooth_off_description)
        }

        is AutoConnectState.Ambiguous -> {
            stringResource(Res.string.today_piano_choose) to
                stringResource(Res.string.today_piano_choose_description)
        }

        is AutoConnectState.Unavailable -> {
            val alt = autoConnect.alternative
            if (alt != null) {
                stringResource(Res.string.today_piano_unavailable_use, autoConnect.device.name, alt.name) to
                    stringResource(
                        Res.string.today_piano_unavailable_use_description,
                        autoConnect.device.name,
                        alt.name,
                    )
            } else {
                stringResource(Res.string.today_piano_unavailable, autoConnect.device.name) to
                    stringResource(Res.string.today_piano_unavailable_description, autoConnect.device.name)
            }
        }

        AutoConnectState.Idle, is AutoConnectState.Ready -> {
            stringResource(Res.string.today_piano_none) to stringResource(Res.string.today_piano_none_description)
        }
    }

/** The connected piano's chip text: name, transport and calibrated latency, e.g. "FP-30X · BLE · 18 ms". */
@Composable
private fun connectedLabel(piano: PianoChip): String =
    listOfNotNull(
        piano.device.name,
        piano.transport?.let {
            stringResource(
                when (it) {
                    Transport.USB -> Res.string.today_transport_usb
                    Transport.BLE -> Res.string.today_transport_ble
                },
            )
        },
        piano.latencyMs?.let { stringResource(Res.string.today_latency_ms, it) },
    ).joinToString(stringResource(Res.string.today_chip_separator))
