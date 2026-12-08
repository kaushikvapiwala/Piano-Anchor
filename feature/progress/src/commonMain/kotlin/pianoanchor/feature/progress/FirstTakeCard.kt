package pianoanchor.feature.progress

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import pianoanchor.feature.progress.resources.Res
import pianoanchor.feature.progress.resources.progress_first_take_description
import pianoanchor.feature.progress.resources.progress_first_take_hint
import pianoanchor.feature.progress.resources.progress_first_take_play
import pianoanchor.feature.progress.resources.progress_first_take_play_description
import pianoanchor.feature.progress.resources.progress_first_take_stop
import pianoanchor.feature.progress.resources.progress_first_take_stop_description
import pianoanchor.feature.progress.resources.progress_first_take_title
import pianoanchor.ui.shell.dayMonthText

/**
 * "First full take saved": the milestone before "Day 1 vs today" has a second day to compare. The piece's title, the
 * take's date, a play (or stop, while [playing] is [Take.DAY_1]) button and a hint to play again another day. Same
 * frame as [CompareCard], so the layout doesn't jump when it turns into the comparison.
 */
@Composable
internal fun FirstTakeCard(
    firstTake: FirstTake,
    playing: Take?,
    actions: ProgressActions,
) {
    val title = firstTake.passage.title
    val dateText = dayMonthText(firstTake.date)
    val sounding = playing == Take.DAY_1
    val summary = stringResource(Res.string.progress_first_take_description, title, dateText)
    val buttonDescription =
        if (sounding) {
            stringResource(Res.string.progress_first_take_stop_description, title)
        } else {
            stringResource(Res.string.progress_first_take_play_description, title)
        }
    OutlinedCard(shape = CardShape, border = cardBorder(), modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(modifier = Modifier.clearAndSetSemantics { contentDescription = summary }) {
                Text(stringResource(Res.string.progress_first_take_title), style = MaterialTheme.typography.titleMedium)
                Text(title, style = MaterialTheme.typography.bodyLarge)
                Text(
                    dateText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            TextButton(
                onClick = { if (sounding) actions.onStop() else actions.onPlay(Take.DAY_1) },
                modifier =
                    Modifier.heightIn(min = TouchTarget).clearAndSetSemantics {
                        contentDescription =
                            buttonDescription
                    },
            ) {
                Text(
                    stringResource(
                        if (sounding) Res.string.progress_first_take_stop else Res.string.progress_first_take_play,
                    ),
                )
            }
            Text(
                stringResource(Res.string.progress_first_take_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
