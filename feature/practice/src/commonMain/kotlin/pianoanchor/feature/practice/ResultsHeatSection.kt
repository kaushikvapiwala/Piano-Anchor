package pianoanchor.feature.practice

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import pianoanchor.engine.guidance.BarHeatMap
import pianoanchor.engine.guidance.HeatLevel
import pianoanchor.engine.notation.Engraving
import pianoanchor.feature.practice.resources.Res
import pianoanchor.feature.practice.resources.results_heat_bar_many
import pianoanchor.feature.practice.resources.results_heat_bar_some
import pianoanchor.feature.practice.resources.results_heat_description
import pianoanchor.feature.practice.resources.results_heat_label
import pianoanchor.feature.practice.resources.results_heat_none
import pianoanchor.feature.practice.resources.results_heat_others_none
import pianoanchor.feature.practice.resources.results_heat_tag
import pianoanchor.feature.practice.resources.results_heat_worst

/** The timing colour's alpha behind a bar with some slips. */
private const val SOME_ALPHA = 0.25f

/** The timing colour's alpha behind a bar with many slips. */
private const val MANY_ALPHA = 0.5f

/** The background alpha of a bar at [level]: none for NONE, 25% for SOME, 50% for MANY. */
internal fun HeatLevel.alpha(): Float =
    when (this) {
        HeatLevel.NONE -> 0f
        HeatLevel.SOME -> SOME_ALPHA
        HeatLevel.MANY -> MANY_ALPHA
    }

/**
 * "Where the slips are" (`docs/algorithms/bar-heat.md`): [heat]'s passage on its staff, with each bar tinted by its
 * level, a "Most slips" tag over the worst bar and a line naming it. TalkBack reads one text instead of the staff:
 * the run count, then the bars with many and some slips (the others are summed up as none).
 */
@Composable
internal fun HeatSection(
    heat: ResultsHeat,
    modifier: Modifier = Modifier,
) {
    val map = heat.heat
    val passage = heat.passage
    val staffHeight = remember(passage) { staffHeightDp(Engraving.engrave(passage)).dp }
    val steps = remember(passage) { passage.steps.map { StepView(it.pitches, StepStatus.UPCOMING) } }
    val staffHeat =
        StaffHeat(map.bars.map { it.level.alpha() }, map.worstBar, stringResource(Res.string.results_heat_tag))
    val description = heatDescription(map)
    Column(
        modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = description },
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            pluralStringResource(Res.plurals.results_heat_label, map.runs, map.runs),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        StaffView(
            passage = passage,
            steps = steps,
            legend = false,
            heat = staffHeat,
            modifier = Modifier.fillMaxWidth().height(staffHeight),
        )
        Text(
            map.worstBar?.let { stringResource(Res.string.results_heat_worst, (it + 1).toString()) }
                ?: stringResource(Res.string.results_heat_none),
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

/** "Where the slips are, last 5 runs. Bar 5: many slips. Bar 6: some slips. Other bars: none." */
@Composable
private fun heatDescription(map: BarHeatMap): String {
    val warm = map.bars.filter { it.level != HeatLevel.NONE }.sortedByDescending { it.level }
    val parts =
        buildList {
            add(pluralStringResource(Res.plurals.results_heat_description, map.runs, map.runs))
            if (warm.isEmpty()) {
                add(stringResource(Res.string.results_heat_none))
            } else {
                warm.forEach {
                    val template =
                        if (it.level ==
                            HeatLevel.MANY
                        ) {
                            Res.string.results_heat_bar_many
                        } else {
                            Res.string.results_heat_bar_some
                        }
                    add(stringResource(template, (it.bar + 1).toString()))
                }
                if (warm.size < map.bars.size) add(stringResource(Res.string.results_heat_others_none))
            }
        }
    return parts.joinToString(" ")
}
