package pianoanchor.feature.progress

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import pianoanchor.engine.progress.Highlight
import pianoanchor.engine.progress.WeekHighlightsView
import pianoanchor.feature.progress.resources.Res
import pianoanchor.feature.progress.resources.progress_highlight_concept_note
import pianoanchor.feature.progress.resources.progress_highlight_concept_speech
import pianoanchor.feature.progress.resources.progress_highlight_gain_note
import pianoanchor.feature.progress.resources.progress_highlight_gain_speech
import pianoanchor.feature.progress.resources.progress_highlight_gain_title
import pianoanchor.feature.progress.resources.progress_highlight_next
import pianoanchor.feature.progress.resources.progress_highlight_streak_note
import pianoanchor.feature.progress.resources.progress_highlight_streak_speech
import pianoanchor.feature.progress.resources.progress_highlights_quiet
import pianoanchor.feature.progress.resources.progress_highlights_quiet_browsing
import pianoanchor.feature.progress.resources.progress_highlights_title
import pianoanchor.feature.progress.resources.progress_highlights_title_browsing
import pianoanchor.feature.progress.resources.progress_week_streak

/**
 * The highlights of the shown week ([thisWeek] or an earlier one): up to three two-line items (a new concept, a piece
 * gain, the streak), then "Next week: <concept>" for this week, or a quiet-week line when there is nothing to show.
 * TalkBack reads each item as one sentence.
 */
@Composable
internal fun HighlightsCard(
    highlights: WeekHighlightsView,
    thisWeek: Boolean,
) {
    val title = if (thisWeek) Res.string.progress_highlights_title else Res.string.progress_highlights_title_browsing
    val quiet = if (thisWeek) Res.string.progress_highlights_quiet else Res.string.progress_highlights_quiet_browsing
    OutlinedCard(shape = CardShape, border = cardBorder(), modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(title), style = MaterialTheme.typography.titleMedium)
            if (highlights.items.isEmpty()) {
                Text(
                    stringResource(quiet),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            highlights.items.forEach { Item(it) }
            highlights.nextConcept?.let {
                Text(
                    stringResource(Res.string.progress_highlight_next, it.title),
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
        }
    }
}

/** One highlight: a title line and a note line, read aloud as one sentence. */
@Composable
private fun Item(highlight: Highlight) {
    val (title, note, speech) =
        when (highlight) {
            is Highlight.NewConcept -> {
                Triple(
                    highlight.skill.title,
                    stringResource(Res.string.progress_highlight_concept_note),
                    stringResource(Res.string.progress_highlight_concept_speech, highlight.skill.title),
                )
            }

            is Highlight.PieceGain -> {
                Triple(
                    stringResource(
                        Res.string.progress_highlight_gain_title,
                        highlight.passage.title,
                        highlight.nowPercent,
                    ),
                    stringResource(Res.string.progress_highlight_gain_note, highlight.beforePercent),
                    stringResource(
                        Res.string.progress_highlight_gain_speech,
                        highlight.passage.title,
                        highlight.nowPercent,
                        highlight.beforePercent,
                    ),
                )
            }

            is Highlight.Streak -> {
                Triple(
                    stringResource(Res.string.progress_week_streak, highlight.weeks),
                    stringResource(Res.string.progress_highlight_streak_note, highlight.goalDays),
                    stringResource(Res.string.progress_highlight_streak_speech, highlight.weeks, highlight.goalDays),
                )
            }
        }
    Column(modifier = Modifier.clearAndSetSemantics { contentDescription = speech }) {
        Text(title, style = MaterialTheme.typography.bodyLarge)
        Text(note, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
