package pianoanchor.feature.practice

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import pianoanchor.engine.matcher.TempoRung
import pianoanchor.feature.practice.resources.Res
import pianoanchor.feature.practice.resources.practice_goal_again_timed
import pianoanchor.feature.practice.resources.practice_goal_again_wait
import pianoanchor.feature.practice.resources.practice_goal_chip_ahead
import pianoanchor.feature.practice.resources.practice_goal_chip_current
import pianoanchor.feature.practice.resources.practice_goal_chip_done
import pianoanchor.feature.practice.resources.practice_goal_chip_done_label
import pianoanchor.feature.practice.resources.practice_goal_clean_bar
import pianoanchor.feature.practice.resources.practice_goal_clean_bars
import pianoanchor.feature.practice.resources.practice_goal_end
import pianoanchor.feature.practice.resources.practice_goal_loop_timed_bar
import pianoanchor.feature.practice.resources.practice_goal_loop_timed_bars
import pianoanchor.feature.practice.resources.practice_goal_loop_wait_bar
import pianoanchor.feature.practice.resources.practice_goal_loop_wait_bars
import pianoanchor.feature.practice.resources.practice_goal_notes
import pianoanchor.feature.practice.resources.practice_goal_path
import pianoanchor.feature.practice.resources.practice_goal_path_separator
import pianoanchor.feature.practice.resources.practice_goal_percent_words
import pianoanchor.feature.practice.resources.practice_goal_slips_bar
import pianoanchor.feature.practice.resources.practice_goal_slips_bars
import pianoanchor.feature.practice.resources.practice_goal_then_whole_timed
import pianoanchor.feature.practice.resources.practice_goal_then_whole_wait
import pianoanchor.feature.practice.resources.practice_goal_timed
import pianoanchor.feature.practice.resources.practice_goal_up_from_timed
import pianoanchor.feature.practice.resources.practice_goal_up_from_wait
import pianoanchor.feature.practice.resources.practice_goal_wait
import pianoanchor.feature.practice.resources.practice_goal_whole_timed
import pianoanchor.feature.practice.resources.practice_goal_whole_wait
import pianoanchor.feature.practice.resources.practice_spot_keep_looping
import pianoanchor.feature.practice.resources.practice_tempo_percent

private val FULL_HEIGHT = 58.dp
private val COMPACT_HEIGHT = 34.dp

/**
 * The goal strip under the header: the path (Notes › 60 % › …) and one sentence that says what the goal is or why the
 * mode just changed. [messageOverride] (a repair line, a guided hint) takes the message slot with its own string;
 * [onSelectRung] null makes the chips display-only; [onKeepLooping] makes a "bars are clean" message a button.
 */
@Composable
internal fun GoalStripBar(
    strip: GoalStripView,
    onSelectRung: ((TempoRung) -> Unit)?,
    onKeepLooping: () -> Unit,
    modifier: Modifier = Modifier,
    messageOverride: String? = null,
) {
    val text = messageOverride ?: strip.message.text()
    val keepLooping = stringResource(Res.string.practice_spot_keep_looping)
    val message = strip.message
    val tappable = messageOverride == null && message is GoalMessage.WholeAgain && !strip.compact
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, modifier = modifier.fillMaxWidth()) {
        Column {
            val height = if (strip.compact) COMPACT_HEIGHT else FULL_HEIGHT
            val body =
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = height)
                    .padding(horizontal = 12.dp, vertical = 4.dp)
            val textModifier =
                Modifier
                    .semantics { if (!strip.compact || messageOverride != null) liveRegion = LiveRegionMode.Polite }
                    .let {
                        if (tappable) {
                            it.minimumInteractiveComponentSize().clickable(
                                role = Role.Button,
                                onClickLabel = keepLooping,
                                onClick = onKeepLooping,
                            )
                        } else {
                            it
                        }
                    }
            if (strip.compact) {
                Row(
                    body,
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    PathRow(strip.path, onSelectRung)
                    StripText(text, strip.compact, textModifier.weight(1f))
                }
            } else {
                Column(body, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    PathRow(strip.path, onSelectRung)
                    StripText(text, strip.compact, textModifier)
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
    }
}

@Composable
private fun StripText(
    text: String,
    compact: Boolean,
    modifier: Modifier,
) {
    Text(
        text,
        style = if (compact) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge,
        fontWeight = if (compact) FontWeight.Normal else FontWeight.SemiBold,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}

@Composable
private fun PathRow(
    path: List<PathChip>,
    onSelectRung: ((TempoRung) -> Unit)?,
) {
    val description = stringResource(Res.string.practice_goal_path)
    Row(
        Modifier.semantics { contentDescription = description },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        path.forEachIndexed { index, chip ->
            if (index > 0) {
                Text(
                    stringResource(Res.string.practice_goal_path_separator),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.clearAndSetSemantics {},
                )
            }
            PathChipView(chip, onSelectRung)
        }
    }
}

@Composable
private fun PathChipView(
    chip: PathChip,
    onSelectRung: ((TempoRung) -> Unit)?,
) {
    val colors = MaterialTheme.colorScheme
    val label =
        chip.rung.percent?.let { stringResource(Res.string.practice_tempo_percent, it.toString()) }
            ?: stringResource(Res.string.practice_goal_notes)
    val spoken =
        chip.rung.percent?.let { stringResource(Res.string.practice_goal_percent_words, it.toString()) } ?: label
    val state =
        when (chip.state) {
            PathState.DONE -> stringResource(Res.string.practice_goal_chip_done)
            PathState.CURRENT -> stringResource(Res.string.practice_goal_chip_current)
            PathState.AHEAD -> stringResource(Res.string.practice_goal_chip_ahead)
        }
    val shape = RoundedCornerShape(12.dp)
    val (background, content) =
        when (chip.state) {
            PathState.DONE -> colors.primary to colors.onPrimary
            PathState.CURRENT -> colors.primaryContainer to colors.onPrimaryContainer
            PathState.AHEAD -> colors.surface to colors.onSurfaceVariant
        }
    val base =
        Modifier
            .semantics {
                contentDescription = spoken
                stateDescription = state
            }.background(background, shape)
            .border(1.dp, colors.outlineVariant, shape)
    val modifier =
        if (onSelectRung == null) {
            base
        } else {
            base.selectable(
                chip.state == PathState.CURRENT,
                role = Role.RadioButton,
                onClick = { onSelectRung(chip.rung) },
            )
        }
    Box(modifier.padding(horizontal = 8.dp, vertical = 3.dp), contentAlignment = Alignment.Center) {
        Text(
            if (chip.state ==
                PathState.DONE
            ) {
                stringResource(Res.string.practice_goal_chip_done_label, label)
            } else {
                label
            },
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = content,
        )
    }
}

/** The sentence of [this] message (rule 4 of the goal strip spec). */
@Composable
internal fun GoalMessage.text(): String =
    when (this) {
        is GoalMessage.Goal -> {
            rung.percent?.let { stringResource(Res.string.practice_goal_timed, it.toString()) }
                ?: stringResource(Res.string.practice_goal_wait)
        }

        is GoalMessage.CleanAgain -> {
            rung.percent?.let {
                stringResource(Res.string.practice_goal_again_timed, clean.toString(), needed.toString(), it.toString())
            } ?: stringResource(Res.string.practice_goal_again_wait, clean.toString(), needed.toString())
        }

        is GoalMessage.Up -> {
            val target = to.percent?.toString().orEmpty()
            from.percent?.let { stringResource(Res.string.practice_goal_up_from_timed, it.toString(), target) }
                ?: stringResource(Res.string.practice_goal_up_from_wait, target)
        }

        is GoalMessage.Fix -> {
            fixText(this)
        }

        is GoalMessage.WholeAgain -> {
            val head = barsText(bars, Res.string.practice_goal_clean_bar, Res.string.practice_goal_clean_bars)
            val tail =
                rung.percent?.let { stringResource(Res.string.practice_goal_whole_timed, it.toString()) }
                    ?: stringResource(Res.string.practice_goal_whole_wait)
            "$head $tail"
        }
    }

@Composable
private fun fixText(fix: GoalMessage.Fix): String {
    val head = barsText(fix.bars, Res.string.practice_goal_slips_bar, Res.string.practice_goal_slips_bars)
    val clean = fix.clean.toString()
    val needed = fix.needed.toString()
    val single = fix.bars.bars == 1
    val loop =
        fix.loopRung.percent?.let {
            val line = if (single) Res.string.practice_goal_loop_timed_bar else Res.string.practice_goal_loop_timed_bars
            stringResource(line, it.toString(), clean, needed)
        } ?: stringResource(
            if (single) Res.string.practice_goal_loop_wait_bar else Res.string.practice_goal_loop_wait_bars,
            clean,
            needed,
        )
    val tail =
        when {
            !fix.auto -> {
                stringResource(Res.string.practice_goal_end)
            }

            else -> {
                fix.fullRung.percent?.let { stringResource(Res.string.practice_goal_then_whole_timed, it.toString()) }
                    ?: stringResource(Res.string.practice_goal_then_whole_wait)
            }
        }
    return "$head $loop$tail"
}
