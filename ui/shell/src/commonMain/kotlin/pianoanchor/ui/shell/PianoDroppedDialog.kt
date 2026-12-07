package pianoanchor.ui.shell

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProgressIndicatorDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import org.jetbrains.compose.resources.stringResource
import pianoanchor.ui.shell.resources.Res
import pianoanchor.ui.shell.resources.piano_dropped_body
import pianoanchor.ui.shell.resources.piano_dropped_kept
import pianoanchor.ui.shell.resources.piano_dropped_open_pianos
import pianoanchor.ui.shell.resources.piano_dropped_reconnect
import pianoanchor.ui.shell.resources.piano_dropped_tip
import pianoanchor.ui.shell.resources.piano_dropped_title
import pianoanchor.ui.shell.resources.piano_dropped_usb

private val MinButtonHeight = 48.dp
private val SpinnerSize = 24.dp
private val SmallSpinnerSize = 16.dp
private val SmallStroke = 2.dp
private const val STATIC_RING = 0.75f

/**
 * The dialog a screen that needs the piano shows once the piano has been away for a while (practice, lesson, quiz):
 * "Piano disconnected", "Reconnecting to [pianoName]…" and that the place is kept. A Bluetooth piano gets "Reconnect
 * now" ([onReconnectNow], disabled while an attempt runs: [reconnecting]); a [usb] piano gets "Plug the cable back
 * in." instead. Once [offerPianos] the help line and "Open Pianos" ([onOpenPianos], null: none) follow. A tap outside
 * does nothing; the system Back button calls [onBack]. The spinner holds still under reduced motion.
 */
@Composable
public fun PianoDroppedDialog(
    pianoName: String,
    offerPianos: Boolean,
    usb: Boolean,
    reconnecting: Boolean,
    onReconnectNow: () -> Unit,
    onOpenPianos: (() -> Unit)?,
    onBack: () -> Unit,
) {
    val reduceMotion = rememberReduceMotion()
    AlertDialog(
        onDismissRequest = onBack,
        properties = DialogProperties(dismissOnClickOutside = false),
        icon = { Spinner(reduceMotion, SpinnerSize) },
        title = { Text(stringResource(Res.string.piano_dropped_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    stringResource(Res.string.piano_dropped_body, pianoName),
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
                Text(stringResource(Res.string.piano_dropped_kept))
                if (usb) Text(stringResource(Res.string.piano_dropped_usb))
                if (offerPianos) {
                    Text(
                        stringResource(Res.string.piano_dropped_tip),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        confirmButton = {
            if (!usb) {
                TextButton(
                    onClick = onReconnectNow,
                    enabled = !reconnecting,
                    modifier = Modifier.heightIn(min = MinButtonHeight),
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (reconnecting) Spinner(reduceMotion, SmallSpinnerSize, SmallStroke)
                        Text(stringResource(Res.string.piano_dropped_reconnect))
                    }
                }
            }
        },
        dismissButton =
            if (offerPianos && onOpenPianos != null) {
                {
                    TextButton(onClick = onOpenPianos, modifier = Modifier.heightIn(min = MinButtonHeight)) {
                        Text(stringResource(Res.string.piano_dropped_open_pianos))
                    }
                }
            } else {
                null
            },
    )
}

/** An indeterminate spinner, or a still ring under reduced motion. */
@Composable
private fun Spinner(
    reduceMotion: Boolean,
    size: Dp,
    strokeWidth: Dp = ProgressIndicatorDefaults.CircularStrokeWidth,
) {
    if (reduceMotion) {
        CircularProgressIndicator(progress = { STATIC_RING }, modifier = Modifier.size(size), strokeWidth = strokeWidth)
    } else {
        CircularProgressIndicator(modifier = Modifier.size(size), strokeWidth = strokeWidth)
    }
}
