package pianoanchor.feature.practice

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import pianoanchor.engine.lesson.ChordChangeKind
import pianoanchor.engine.lesson.ChordChangeSlip
import pianoanchor.engine.lesson.EntrySlip
import pianoanchor.engine.lesson.LeftHandSlip
import pianoanchor.engine.lesson.RestEntry
import pianoanchor.engine.matcher.TempoRung
import pianoanchor.feature.practice.resources.Res
import pianoanchor.feature.practice.resources.practice_key_when_ready
import pianoanchor.feature.practice.resources.practice_pedal_or_key_when_ready
import pianoanchor.feature.practice.resources.practice_pedal_when_ready
import pianoanchor.feature.practice.resources.practice_piano_back
import pianoanchor.feature.practice.resources.practice_repair_both_hands
import pianoanchor.feature.practice.resources.practice_repair_chord_early
import pianoanchor.feature.practice.resources.practice_repair_chord_hesitation
import pianoanchor.feature.practice.resources.practice_repair_chord_incomplete
import pianoanchor.feature.practice.resources.practice_repair_chord_late
import pianoanchor.feature.practice.resources.practice_repair_left_early
import pianoanchor.feature.practice.resources.practice_repair_left_late
import pianoanchor.feature.practice.resources.practice_repair_left_missed
import pianoanchor.feature.practice.resources.practice_repair_one_more
import pianoanchor.feature.practice.resources.practice_repair_rest_early
import pianoanchor.feature.practice.resources.practice_repair_rest_late
import pianoanchor.feature.practice.resources.practice_repair_rest_missed
import pianoanchor.feature.practice.resources.practice_repair_slips_bar
import pianoanchor.feature.practice.resources.practice_repair_slips_bars
import pianoanchor.feature.practice.resources.practice_repair_whole_bar
import pianoanchor.feature.practice.resources.practice_repair_whole_bars
import pianoanchor.feature.practice.resources.practice_start_count_in
import pianoanchor.feature.practice.resources.practice_tempo_percent
import pianoanchor.feature.practice.resources.practice_wait_passed
import pianoanchor.ui.shell.keyNameWithOctaveText

@Composable
internal fun PreparedRunStatus(
    rung: TempoRung,
    repair: RepairBanner?,
    repairInStrip: Boolean,
    onStart: () -> Unit,
    pedalHint: Boolean,
    startKey: Int?,
    modifier: Modifier,
) {
    val tempo = stringResource(Res.string.practice_tempo_percent, checkNotNull(rung.percent).toString())
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite }) {
            if (repair == null || !repairInStrip) {
                Text(
                    if (repair == null) stringResource(Res.string.practice_wait_passed, tempo) else repairText(repair),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
            val hint =
                when {
                    startKey != null && pedalHint -> {
                        stringResource(Res.string.practice_pedal_or_key_when_ready, keyNameWithOctaveText(startKey))
                    }

                    startKey != null -> {
                        stringResource(Res.string.practice_key_when_ready, keyNameWithOctaveText(startKey))
                    }

                    pedalHint -> {
                        stringResource(Res.string.practice_pedal_when_ready)
                    }

                    else -> {
                        null
                    }
                }
            if (hint != null) {
                Text(
                    hint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Button(onClick = onStart) {
            Text(stringResource(Res.string.practice_start_count_in))
        }
    }
}

/** The prepared status line of a guided repair take: "Slips in bars 5–6. Loop them at 60 %." and its kin. */
@Composable
internal fun repairText(repair: RepairBanner): String {
    val percent = repair.percent.toString()
    return when (repair) {
        is RepairBanner.Slips -> {
            repair.chord?.let { chordRepairText(it) }
                ?: repair.left?.let { leftRepairText(it, percent) }
                ?: repair.rest?.let { restRepairText(it, percent) }
                ?: barsText(
                    repair.bars,
                    Res.string.practice_repair_slips_bar,
                    Res.string.practice_repair_slips_bars,
                    percent,
                )
        }

        is RepairBanner.BothHands -> {
            stringResource(Res.string.practice_repair_both_hands, percent)
        }

        is RepairBanner.WholePiece -> {
            barsText(repair.bars, Res.string.practice_repair_whole_bar, Res.string.practice_repair_whole_bars, percent)
        }

        is RepairBanner.OneMore -> {
            stringResource(Res.string.practice_repair_one_more, percent)
        }

        is RepairBanner.PianoBack -> {
            stringResource(Res.string.practice_piano_back, repair.name)
        }
    }
}

@Composable
private fun restRepairText(
    rest: RestEntry,
    percent: String,
): String {
    val line =
        when (rest.slip) {
            EntrySlip.EARLY -> Res.string.practice_repair_rest_early
            EntrySlip.LATE -> Res.string.practice_repair_rest_late
            EntrySlip.MISSED -> Res.string.practice_repair_rest_missed
        }
    return stringResource(line, rest.bar.toString(), percent)
}

@Composable
private fun leftRepairText(
    left: LeftHandSlip,
    percent: String,
): String {
    val line =
        when (left.slip) {
            EntrySlip.EARLY -> Res.string.practice_repair_left_early
            EntrySlip.LATE -> Res.string.practice_repair_left_late
            EntrySlip.MISSED -> Res.string.practice_repair_left_missed
        }
    return stringResource(line, left.bar.toString(), percent)
}

@Composable
private fun chordRepairText(chord: ChordChangeSlip): String =
    when (chord.kind) {
        ChordChangeKind.EARLY -> {
            stringResource(Res.string.practice_repair_chord_early, chord.chord, chord.bar.toString())
        }

        ChordChangeKind.LATE -> {
            stringResource(Res.string.practice_repair_chord_late, chord.chord, chord.bar.toString())
        }

        ChordChangeKind.INCOMPLETE -> {
            stringResource(Res.string.practice_repair_chord_incomplete, chord.chord, chord.bar.toString())
        }

        ChordChangeKind.HESITATION -> {
            stringResource(Res.string.practice_repair_chord_hesitation, chord.bar.toString())
        }
    }
