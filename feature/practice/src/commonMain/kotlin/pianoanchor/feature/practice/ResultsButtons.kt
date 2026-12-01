package pianoanchor.feature.practice

import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.jetbrains.compose.resources.stringResource
import pianoanchor.engine.matcher.TempoRung
import pianoanchor.feature.practice.resources.Res
import pianoanchor.feature.practice.resources.results_slower_tempo
import pianoanchor.feature.practice.resources.results_slower_wait
import pianoanchor.ui.shell.PedalHintLine
import pianoanchor.ui.shell.withPedalHint

/** The primary button of the results; with [pedalHint] a small line under it says a pedal tap does the same. */
@Composable
internal fun PrimaryResultButton(
    label: String,
    onClick: () -> Unit,
    pedalHint: Boolean,
) {
    Button(
        onClick = onClick,
        modifier = Modifier.height(44.dp).withPedalHint(label, pedalHint),
        shape = RoundedCornerShape(22.dp),
    ) {
        Text(label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
    PedalHintLine(pedalHint)
}

/** A secondary results button. */
@Composable
internal fun OutlinedResultButton(
    label: String,
    onClick: () -> Unit,
) {
    OutlinedButton(onClick = onClick, modifier = Modifier.height(44.dp), shape = RoundedCornerShape(22.dp)) {
        Text(label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}

/** "Slower: 60 %", or "Slower: Wait" when the slower rung is Wait. */
@Composable
internal fun slowerLabel(rung: TempoRung): String =
    rung.percent?.let { stringResource(Res.string.results_slower_tempo, it.toString()) }
        ?: stringResource(Res.string.results_slower_wait)

/** One floating button with the gap after it, and the pedal hint line under the primary one. */
private val BUTTON_SLOT = 52.dp
private val PEDAL_LINE_SLOT = 24.dp

/** Room under the content for the buttons that float over the bottom right: one slot per button shown. */
internal fun buttonsClearance(
    state: ResultsState.Ready,
    hasPrimary: Boolean,
): Dp {
    // "Try again" is there unless a rest check ruled it out; a session step or lesson adds its own primary button.
    val shown =
        listOf(
            state.offersTryAgain,
            hasPrimary,
            state.slowerRung != null,
            state.spot != null,
            state.nextRung != null,
            state.check?.slip != null,
        )
    return BUTTON_SLOT * shown.count { it } + PEDAL_LINE_SLOT
}
