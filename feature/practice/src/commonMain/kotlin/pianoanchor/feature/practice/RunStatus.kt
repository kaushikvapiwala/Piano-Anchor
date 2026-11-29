package pianoanchor.feature.practice

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import pianoanchor.feature.practice.resources.Res
import pianoanchor.feature.practice.resources.practice_beat
import pianoanchor.feature.practice.resources.practice_count_in
import pianoanchor.feature.practice.resources.practice_count_in_first
import pianoanchor.feature.practice.resources.practice_paused
import pianoanchor.feature.practice.resources.practice_ready_timed

/**
 * The timed run's status line: "Get ready…" while arming; while counting in "Count-in" and the counter (1 2 3 4, the
 * current beat large, counting up each bar; TalkBack: "Count-in, 1" on the very first beat, then "2", "3", …); then the
 * beat pulse (one dot per beat of the bar, the current one filled).
 */
@Composable
internal fun RunStatus(
    state: PracticeState,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier.height(36.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        when (state.phase) {
            RunPhase.READY -> {
                Text(
                    stringResource(if (state.paused) Res.string.practice_paused else Res.string.practice_ready_timed),
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.onSurfaceVariant,
                )
            }

            RunPhase.COUNT_IN -> {
                Text(
                    stringResource(Res.string.practice_count_in),
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.onSurfaceVariant,
                )
                CountInCounter(state)
            }

            RunPhase.PLAYING -> {
                BeatPulse(state)
            }

            RunPhase.FINISHED -> {
                // Nothing to show: the screen is about to leave for the results.
            }
        }
    }
}

/** The count-in counter: every beat of the bar as a number, the current one large and in the primary colour. */
@Composable
private fun CountInCounter(state: PracticeState) {
    val current = state.countInBeat
    val spoken =
        if (state.countInElapsedBeat == 1) {
            stringResource(Res.string.practice_count_in_first, current.toString())
        } else {
            current?.toString().orEmpty()
        }
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier.semantics(mergeDescendants = true) {
                liveRegion = LiveRegionMode.Polite
                contentDescription = spoken
            },
    ) {
        repeat(state.passage.timeSignature.beats) { i ->
            val on = i + 1 == current
            Text(
                (i + 1).toString(),
                style = if (on) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.titleSmall,
                fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
                color = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** One dot per beat of the bar, the current one filled. */
@Composable
private fun BeatPulse(state: PracticeState) {
    val beats = state.passage.timeSignature.beats
    val colors = MaterialTheme.colorScheme
    val beatText = stringResource(Res.string.practice_beat, state.beat.toString(), beats.toString())
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.semantics { contentDescription = beatText },
    ) {
        repeat(beats) { i ->
            val on = i + 1 == state.beat
            Box(
                Modifier
                    .size(if (i == 0) 16.dp else 12.dp)
                    .border(1.5.dp, colors.primary, CircleShape)
                    .background(if (on) colors.primary else colors.background, CircleShape),
            )
        }
    }
}
