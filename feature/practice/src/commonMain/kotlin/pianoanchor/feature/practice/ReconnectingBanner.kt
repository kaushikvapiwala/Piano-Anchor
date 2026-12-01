package pianoanchor.feature.practice

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import org.jetbrains.compose.resources.stringResource
import pianoanchor.feature.practice.resources.Res
import pianoanchor.feature.practice.resources.practice_open_pianos
import pianoanchor.feature.practice.resources.practice_reconnecting

/** The banner while the piano is away: "Reconnecting to FP-30X…", plus Open Pianos after a while. */
@Composable
internal fun ReconnectingBanner(
    recovery: Recovery,
    onOpenPianos: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val actions =
        if (recovery.offerPianos && onOpenPianos != null) {
            arrayOf(CardAction(stringResource(Res.string.practice_open_pianos), onOpenPianos))
        } else {
            emptyArray()
        }
    MessageCard(
        stringResource(Res.string.practice_reconnecting, recovery.device.name),
        *actions,
        modifier = modifier.semantics { liveRegion = LiveRegionMode.Polite },
        containerColor = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
    )
}
