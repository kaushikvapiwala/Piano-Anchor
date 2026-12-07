package pianoanchor.feature.practice

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import pianoanchor.core.model.RunMode
import pianoanchor.engine.matcher.TempoRung
import pianoanchor.feature.practice.resources.Res
import pianoanchor.feature.practice.resources.practice_list_join
import pianoanchor.feature.practice.resources.practice_skip
import pianoanchor.feature.practice.resources.practice_stuck
import pianoanchor.feature.practice.resources.practice_stuck_action
import pianoanchor.feature.practice.resources.practice_tap_again
import pianoanchor.feature.practice.resources.practice_tap_button
import pianoanchor.feature.practice.resources.practice_tap_cue
import pianoanchor.feature.practice.resources.practice_tap_early
import pianoanchor.feature.practice.resources.practice_tap_extra_in_rest
import pianoanchor.feature.practice.resources.practice_tap_held_long
import pianoanchor.feature.practice.resources.practice_tap_held_short
import pianoanchor.feature.practice.resources.practice_tap_hold_cue
import pianoanchor.feature.practice.resources.practice_tap_late
import pianoanchor.feature.practice.resources.practice_tap_listening
import pianoanchor.feature.practice.resources.practice_tap_missed
import pianoanchor.feature.practice.resources.practice_tap_play_anyway
import pianoanchor.feature.practice.resources.practice_tap_rest_extras
import kotlin.math.abs

@Composable
internal fun PracticeStatusArea(
    state: PracticeState,
    onSelectMode: (RunMode) -> Unit,
    onListen: () -> Unit,
    onSkipListening: () -> Unit,
    onStartPreparedRun: () -> Unit,
    preparedPedalHint: Boolean,
    onStartTap: () -> Unit,
    onSkipTap: () -> Unit,
) {
    val statusModifier = Modifier.padding(horizontal = 20.dp).fillMaxWidth()
    val tap = state.tap
    when {
        tap != null -> {
            TapStatus(tap, onStartTap, onSkipTap.takeUnless { state.lessonTry }, statusModifier)
        }

        state.phase == RunPhase.PREPARED -> {
            PreparedRunStatus(
                state.rung,
                state.repair,
                goalStrip(state) != null,
                onStartPreparedRun,
                preparedPedalHint,
                state.preparedStartKey,
                statusModifier,
            )
        }

        state.memoryStuck -> {
            Row(statusModifier, verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(Res.string.practice_stuck),
                    modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
                )
                TextButton(onClick = { onSelectMode(RunMode.PRACTICE) }) {
                    Text(stringResource(Res.string.practice_stuck_action))
                }
            }
        }

        else -> {
            HintRow(state, onListen, onSkipListening, statusModifier)
        }
    }
    if (state.linkResumed) LinkResumedLine(Modifier.padding(horizontal = 20.dp, vertical = 4.dp))
    val showRunStatus =
        state.rung != TempoRung.WAIT && state.phase != RunPhase.PREPARED &&
            (tap == null || tap is TapPhase.Tapping)
    if (showRunStatus) {
        RunStatus(state, statusModifier)
    }
    state.spotLoop?.lastLoop?.let {
        LoopResultLine(it, Modifier.padding(horizontal = 20.dp, vertical = 4.dp))
    }
}

/**
 * The listen-and-tap status bar (`docs/algorithms/tempo-judge.md`, "Tap runs"):
 * - [TapPhase.Cue]: "Tap the rhythm on any key" with **Tap** and **Skip**
 * - [TapPhase.Listening]: "Listen to the rhythm…"
 * - [TapPhase.Tapping]: prompt (plus rest-tap note if [TapPhase.Tapping.extraInRest])
 * - [TapPhase.Slips]: plain summary of the slips with **Tap again** and **Play anyway**
 */
@Composable
internal fun TapStatus(
    tap: TapPhase,
    onStartTap: () -> Unit,
    onSkipTap: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        when (tap) {
            is TapPhase.Cue -> {
                TapCueContent(tap.hold, onStartTap, onSkipTap)
            }

            TapPhase.Listening -> {
                Text(
                    stringResource(Res.string.practice_tap_listening),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
                )
            }

            is TapPhase.Tapping -> {
                TapRunningText(tap.hold, tap.extraInRest, Modifier.weight(1f))
            }

            is TapPhase.Slips -> {
                Text(
                    tapSlipsText(tap),
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
                )
                if (onSkipTap != null) {
                    OutlinedButton(onClick = onSkipTap) {
                        Text(stringResource(Res.string.practice_tap_play_anyway))
                    }
                }
                Button(onClick = onStartTap) {
                    Text(stringResource(Res.string.practice_tap_again))
                }
            }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.TapCueContent(
    hold: Boolean,
    onStartTap: () -> Unit,
    onSkipTap: (() -> Unit)?,
) {
    Text(
        stringResource(if (hold) Res.string.practice_tap_hold_cue else Res.string.practice_tap_cue),
        style = MaterialTheme.typography.labelLarge,
        modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
    )
    if (onSkipTap != null) TextButton(onClick = onSkipTap) { Text(stringResource(Res.string.practice_skip)) }
    Button(onClick = onStartTap) { Text(stringResource(Res.string.practice_tap_button)) }
}

@Composable
private fun TapRunningText(
    hold: Boolean,
    extraInRest: Boolean,
    modifier: Modifier = Modifier,
) {
    val text =
        when {
            extraInRest -> stringResource(Res.string.practice_tap_extra_in_rest)
            hold -> stringResource(Res.string.practice_tap_hold_cue)
            else -> stringResource(Res.string.practice_tap_cue)
        }
    val color =
        if (extraInRest) {
            MaterialTheme.colorScheme.error
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        }
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = color,
        modifier = modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
}

@Composable
private fun tapSlipsText(slips: TapPhase.Slips): String {
    val parts =
        listOfNotNull(
            slips.firstTimingOff?.let { off ->
                val noteNumber = (off.step + 1).toString()
                val ms = abs(off.deviationMs).toString()
                stringResource(
                    if (off.deviationMs < 0) Res.string.practice_tap_early else Res.string.practice_tap_late,
                    noteNumber,
                    ms,
                )
            },
            slips.firstReleaseOff?.let { rel ->
                val noteNumber = (rel.step + 1).toString()
                stringResource(
                    if (rel.short) Res.string.practice_tap_held_short else Res.string.practice_tap_held_long,
                    noteNumber,
                )
            },
            if (slips.missed > 0) {
                pluralStringResource(Res.plurals.practice_tap_missed, slips.missed, slips.missed)
            } else {
                null
            },
            if (slips.extrasInRest > 0) {
                pluralStringResource(Res.plurals.practice_tap_rest_extras, slips.extrasInRest, slips.extrasInRest)
            } else {
                null
            },
        )
    return if (parts.isEmpty()) {
        stringResource(if (slips.hold) Res.string.practice_tap_hold_cue else Res.string.practice_tap_cue)
    } else {
        parts.joinToString(stringResource(Res.string.practice_list_join))
    }
}
