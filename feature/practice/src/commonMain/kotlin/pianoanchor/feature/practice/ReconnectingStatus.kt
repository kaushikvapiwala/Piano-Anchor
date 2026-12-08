package pianoanchor.feature.practice

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import pianoanchor.core.model.MidiTransport
import pianoanchor.ui.shell.PianoDroppedDialog
import pianoanchor.ui.shell.resources.Res
import pianoanchor.ui.shell.resources.piano_back_announce
import pianoanchor.ui.shell.resources.piano_chip_reconnecting
import pianoanchor.ui.shell.resources.piano_dropped_announce

private val IconSize = 20.dp
private const val KEY_COUNT = 4
private const val KEY_GAP_FRACTION = 0.08f
private const val BOX_CORNER_FRACTION = 0.15f
private const val KEY_CORNER_FRACTION = 0.2f
private const val BOX_ALPHA = 0.25f

/**
 * The one amber line while the piano is away: the piano icon and "Reconnecting…". A polite live region that says
 * "Piano disconnected. Reconnecting." when it appears, so the drop is announced once.
 */
@Composable
internal fun ReconnectingStatusLine(modifier: Modifier = Modifier) {
    val announce = stringResource(Res.string.piano_dropped_announce)
    Surface(
        modifier =
            modifier.semantics {
                liveRegion = LiveRegionMode.Polite
                contentDescription = announce
            },
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
    ) {
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PianoIcon()
            Text(stringResource(Res.string.piano_chip_reconnecting), style = MaterialTheme.typography.labelLarge)
        }
    }
}

/** A small keyboard: an outlined rounded box with key dividers, in the current content colour. */
@Composable
private fun PianoIcon() {
    val color = LocalContentColor.current
    Canvas(Modifier.size(IconSize)) {
        drawRoundRect(
            color,
            size = size,
            cornerRadius = CornerRadius(size.minDimension * BOX_CORNER_FRACTION),
            alpha = BOX_ALPHA,
        )
        val gap = size.width * KEY_GAP_FRACTION
        val keyWidth = (size.width - gap * (KEY_COUNT + 1)) / KEY_COUNT
        repeat(KEY_COUNT) { i ->
            drawRoundRect(
                color,
                topLeft = Offset(gap + i * (keyWidth + gap), gap),
                size = Size(keyWidth, size.height - gap * 2),
                cornerRadius = CornerRadius(keyWidth * KEY_CORNER_FRACTION),
            )
        }
    }
}

/**
 * The reconnect dialog over everything while [recovery] says [Recovery.dialog], with Back hiding it (then [onBack]
 * runs, the host's leave path). Once the piano is back the dialog closes by itself and a polite live region says
 * "Piano reconnected." once.
 */
@Composable
internal fun RecoveryOverlay(
    recovery: Recovery?,
    onReconnectNow: () -> Unit,
    onOpenPianos: (() -> Unit)?,
    onBack: () -> Unit,
) {
    var hidden by remember { mutableStateOf(false) }
    var wasRecovering by remember { mutableStateOf(false) }
    var back by remember { mutableStateOf(false) }
    if (recovery != null) {
        wasRecovering = true
        back = false
    } else {
        hidden = false
        if (wasRecovering) back = true
    }
    if (recovery != null && recovery.dialog && !hidden) {
        PianoDroppedDialog(
            pianoName = recovery.device.name,
            offerPianos = recovery.offerPianos,
            usb = recovery.device.transport == MidiTransport.USB,
            reconnecting = recovery.reconnecting,
            onReconnectNow = onReconnectNow,
            onOpenPianos = onOpenPianos.takeIf { recovery.offerPianos },
            onBack = {
                hidden = true
                onBack()
            },
        )
    }
    if (back) {
        val text = stringResource(Res.string.piano_back_announce)
        Box(
            Modifier.semantics {
                liveRegion = LiveRegionMode.Polite
                contentDescription = text
            },
        )
    }
}
