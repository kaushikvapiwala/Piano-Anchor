package pianoanchor.feature.practice

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontWeight
import org.jetbrains.compose.resources.stringResource
import pianoanchor.engine.lesson.EntrySlip
import pianoanchor.feature.practice.resources.Res
import pianoanchor.feature.practice.resources.results_check_aided
import pianoanchor.feature.practice.resources.results_check_clean
import pianoanchor.feature.practice.resources.results_check_early
import pianoanchor.feature.practice.resources.results_check_late
import pianoanchor.feature.practice.resources.results_check_missed
import pianoanchor.feature.practice.resources.results_check_tomorrow

/** What a later-day rest check showed: the slip or the clean take, the hint line and what comes next. */
@Composable
internal fun CheckWords(check: CheckOutcome) {
    val slip = check.slip
    val line =
        when {
            slip != null -> {
                val template =
                    when (slip.slip) {
                        EntrySlip.EARLY -> Res.string.results_check_early
                        EntrySlip.LATE -> Res.string.results_check_late
                        EntrySlip.MISSED -> Res.string.results_check_missed
                    }
                stringResource(template, slip.bar.toString())
            }

            check.counted -> {
                stringResource(Res.string.results_check_clean)
            }

            else -> {
                null
            }
        }
    val style = MaterialTheme.typography.bodyMedium
    line?.let { Text(it, style = style, fontWeight = FontWeight.SemiBold) }
    if (check.aided) Text(stringResource(Res.string.results_check_aided), style = style)
    if (!check.counted && !check.takesLeft) Text(stringResource(Res.string.results_check_tomorrow), style = style)
}
