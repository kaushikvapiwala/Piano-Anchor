package pianoanchor.feature.songs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.unit.dp
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringArrayResource
import org.jetbrains.compose.resources.stringResource
import pianoanchor.core.model.Band
import pianoanchor.feature.songs.resources.Res
import pianoanchor.feature.songs.resources.songs_action_retry
import pianoanchor.feature.songs.resources.songs_months
import pianoanchor.feature.songs.resources.songs_months_long
import pianoanchor.feature.songs.resources.songs_takes_band_clean
import pianoanchor.feature.songs.resources.songs_takes_band_good
import pianoanchor.feature.songs.resources.songs_takes_band_keep_practising
import pianoanchor.feature.songs.resources.songs_takes_date
import pianoanchor.feature.songs.resources.songs_takes_day1
import pianoanchor.feature.songs.resources.songs_takes_error
import pianoanchor.feature.songs.resources.songs_takes_play
import pianoanchor.feature.songs.resources.songs_takes_row_day1
import pianoanchor.feature.songs.resources.songs_takes_row_play
import pianoanchor.feature.songs.resources.songs_takes_row_stop
import pianoanchor.feature.songs.resources.songs_takes_stop
import pianoanchor.feature.songs.resources.songs_takes_tempo
import pianoanchor.feature.songs.resources.songs_takes_tempo_description
import pianoanchor.feature.songs.resources.songs_takes_title
import pianoanchor.feature.songs.resources.songs_takes_wait
import pianoanchor.ui.shell.TakeLaneView

private val TouchTarget = 48.dp

/** The takes of a piece in a modal bottom sheet; dismissing it (scrim, back, swipe) closes the takes. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TakesSheet(
    takes: TakesState,
    actions: SongsActions,
) {
    ModalBottomSheet(
        onDismissRequest = actions.onCloseTakes,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        TakesSheetContent(takes, actions)
    }
}

/**
 * What the sheet holds: the title "<piece> · takes", then a row per take (Day 1 pinned first) or, when the store
 * couldn't be read, the error with Retry. Stateless.
 */
@Composable
internal fun TakesSheetContent(
    takes: TakesState,
    actions: SongsActions,
) {
    Column(
        modifier = Modifier.padding(horizontal = 24.dp).padding(bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            stringResource(Res.string.songs_takes_title, takes.title),
            style = MaterialTheme.typography.titleLarge,
        )
        if (takes.failed) {
            Text(stringResource(Res.string.songs_takes_error))
            TextButton(onClick = actions.onRetryTakes, modifier = Modifier.heightIn(min = TouchTarget)) {
                Text(stringResource(Res.string.songs_action_retry))
            }
        }
        takes.rows?.let { rows ->
            LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items(rows, key = { it.attemptId }) { TakeRowItem(it, it.attemptId == takes.playing, actions) }
            }
        }
    }
}

@Composable
private fun TakeRowItem(
    row: TakeRow,
    sounding: Boolean,
    actions: SongsActions,
) {
    val date = formatDate(row.date, stringArrayResource(Res.array.songs_months))
    val tempo =
        row.tempoBpm?.let { stringResource(Res.string.songs_takes_tempo, it) }
            ?: stringResource(Res.string.songs_takes_wait)
    val band = stringResource(bandWord(row.band))
    val spoken = spokenDescription(row, sounding)
    val toggle = { if (sounding) actions.onStop() else actions.onPlay(row.attemptId) }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        // The button says it all for TalkBack; the texts and the lane beside it stay silent.
        Column(
            modifier = Modifier.weight(1f).clearAndSetSemantics {},
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (row.day1) {
                    Text(
                        stringResource(Res.string.songs_takes_day1),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
                Text(date, style = MaterialTheme.typography.bodyMedium)
                Text(
                    tempo,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    band,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            TakeLaneView(row.dots, description = "")
        }
        TextButton(
            onClick = toggle,
            modifier =
                Modifier
                    .heightIn(min = TouchTarget)
                    .clearAndSetSemantics {
                        contentDescription = spoken
                        onClick {
                            toggle()
                            true
                        }
                    },
        ) {
            Text(stringResource(if (sounding) Res.string.songs_takes_stop else Res.string.songs_takes_play))
        }
    }
}

/** "25 November, crotchet 72, good, 14 notes, 2 off the beat. Play." (with "Day 1, " before the date of Day 1). */
@Composable
private fun spokenDescription(
    row: TakeRow,
    sounding: Boolean,
): String {
    val longDate = formatDate(row.date, stringArrayResource(Res.array.songs_months_long))
    val date = if (row.day1) stringResource(Res.string.songs_takes_row_day1, longDate) else longDate
    val tempo =
        row.tempoBpm?.let { stringResource(Res.string.songs_takes_tempo_description, it) }
            ?: stringResource(Res.string.songs_takes_wait)
    return stringResource(
        if (sounding) Res.string.songs_takes_row_stop else Res.string.songs_takes_row_play,
        date,
        tempo,
        stringResource(bandWord(row.band)),
        row.dots.size,
        row.dots.count { !it.onBeat },
    )
}

@Composable
private fun formatDate(
    date: LocalDate,
    months: List<String>,
): String = stringResource(Res.string.songs_takes_date, date.day, months[date.month.ordinal])

private fun bandWord(band: Band): StringResource =
    when (band) {
        Band.CLEAN -> Res.string.songs_takes_band_clean
        Band.GOOD -> Res.string.songs_takes_band_good
        Band.KEEP_PRACTISING -> Res.string.songs_takes_band_keep_practising
    }
