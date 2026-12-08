package pianoanchor.feature.today

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import pianoanchor.core.model.RunMode
import pianoanchor.engine.Tunables
import pianoanchor.engine.session.Card
import pianoanchor.engine.session.SessionStep
import pianoanchor.feature.today.resources.Res
import pianoanchor.feature.today.resources.session_chip_ahead
import pianoanchor.feature.today.resources.session_chip_current
import pianoanchor.feature.today.resources.session_chip_done
import pianoanchor.feature.today.resources.session_chip_done_label
import pianoanchor.feature.today.resources.session_continue_now
import pianoanchor.feature.today.resources.session_in
import pianoanchor.feature.today.resources.session_next
import pianoanchor.feature.today.resources.session_next_announce
import pianoanchor.feature.today.resources.session_path
import pianoanchor.feature.today.resources.session_pause
import pianoanchor.feature.today.resources.session_resume
import pianoanchor.feature.today.resources.session_seconds_description
import pianoanchor.feature.today.resources.session_short_check
import pianoanchor.feature.today.resources.session_short_ear
import pianoanchor.feature.today.resources.session_short_learn
import pianoanchor.feature.today.resources.session_short_memory
import pianoanchor.feature.today.resources.session_short_play_along
import pianoanchor.feature.today.resources.session_short_practise
import pianoanchor.feature.today.resources.session_short_sight
import pianoanchor.feature.today.resources.session_short_warm_up
import pianoanchor.feature.today.resources.session_skip_step
import pianoanchor.ui.shell.PedalHintLine
import pianoanchor.ui.shell.rememberReduceMotion
import pianoanchor.ui.shell.withPedalHint
import kotlin.math.roundToInt

private val StripMinHeight = 58.dp
private val StripTouchTarget = 48.dp
private val RingSize = 32.dp
private val RingStroke = 4.dp
private const val FULL_TURN = 360f
private const val QUARTER_TURN = 90f

/** Where a step stands on the path: finished, the one coming next, or still ahead of it. */
internal enum class StepState { DONE, CURRENT, AHEAD }

/** The state of step [index] when step [current] is the next one. */
internal fun stepState(
    index: Int,
    current: Int,
): StepState =
    when {
        index < current -> StepState.DONE
        index == current -> StepState.CURRENT
        else -> StepState.AHEAD
    }

/**
 * The strip between two steps, under the header: the path of today's [steps] on the left, then the next step, its
 * countdown, Pause or Resume, Skip step and Continue now. [current] is the index of the next step. It wraps under the
 * chips when the width or the font does not fit. The countdown seconds are not announced; the strip announces once.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SessionStrip(
    steps: List<SessionStep>,
    current: Int,
    between: Between,
    pedalHint: Boolean,
    onContinue: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onSkip: () -> Unit,
    modifier: Modifier = Modifier,
    reduceMotion: Boolean = false,
) {
    // The first seconds value of this step: the announcement says it once and does not follow the countdown.
    val firstSeconds = remember(between.next) { between.secondsLeft }
    val announce = stringResource(Res.string.session_next_announce, stepTitle(between.next), firstSeconds)
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, modifier = modifier.fillMaxWidth()) {
        Column {
            FlowRow(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(
                            min = StripMinHeight,
                        ).padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                PathRow(steps, current, reduceMotion, Modifier.weight(1f))
                Text(
                    stringResource(Res.string.session_next, stepTitle(between.next)),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    modifier =
                        Modifier.semantics {
                            contentDescription = announce
                            liveRegion = LiveRegionMode.Polite
                        },
                )
                Countdown(between.secondsLeft, reduceMotion)
                OutlinedButton(
                    onClick = if (between.paused) onResume else onPause,
                    modifier = Modifier.heightIn(min = StripTouchTarget),
                ) { Text(stringResource(if (between.paused) Res.string.session_resume else Res.string.session_pause)) }
                OutlinedButton(onClick = onSkip, modifier = Modifier.heightIn(min = StripTouchTarget)) {
                    Text(stringResource(Res.string.session_skip_step))
                }
                val continueLabel = stringResource(Res.string.session_continue_now)
                Button(
                    onClick = onContinue,
                    modifier = Modifier.heightIn(min = StripTouchTarget).withPedalHint(continueLabel, pedalHint),
                ) { Text(continueLabel) }
            }
            Box(Modifier.padding(horizontal = 12.dp)) { PedalHintLine(pedalHint) }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
    }
}

/**
 * The strip of a session as [state] has it, for a screen that shows it on top (Results): nothing while no step is
 * announced. The controls are [actions]; [reduceMotion] stops the ring from animating.
 */
@Composable
public fun SessionStripFor(
    state: SessionFlowState,
    actions: SessionFlowActions,
    modifier: Modifier = Modifier,
    reduceMotion: Boolean = rememberReduceMotion(),
) {
    val between = state.between ?: return
    SessionStrip(
        steps = state.steps,
        current = state.current + 1,
        between = between,
        pedalHint = state.pedalHint,
        onContinue = actions.onGoNow,
        onPause = actions.onPause,
        onResume = actions.onResume,
        onSkip = actions.onSkip,
        modifier = modifier,
        reduceMotion = reduceMotion,
    )
}

@Composable
private fun PathRow(
    steps: List<SessionStep>,
    current: Int,
    reduceMotion: Boolean,
    modifier: Modifier,
) {
    val description = stringResource(Res.string.session_path)
    val scroll = rememberScrollState()
    var currentStart by remember { mutableIntStateOf(0) }
    // Bring the next chip into view; nothing moves when every chip fits (the scroll range is empty then).
    LaunchedEffect(current, currentStart) {
        if (reduceMotion) scroll.scrollTo(currentStart) else scroll.animateScrollTo(currentStart)
    }
    Row(
        modifier.horizontalScroll(scroll).semantics { contentDescription = description },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        steps.forEachIndexed { index, step ->
            val chip =
                if (index ==
                    current
                ) {
                    Modifier.onPlaced { currentStart = it.positionInParent().x.roundToInt() }
                } else {
                    Modifier
                }
            StepChip(shortTitle(step), stepState(index, current), chip)
        }
    }
}

@Composable
private fun StepChip(
    title: String,
    state: StepState,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val spoken =
        when (state) {
            StepState.DONE -> stringResource(Res.string.session_chip_done)
            StepState.CURRENT -> stringResource(Res.string.session_chip_current)
            StepState.AHEAD -> stringResource(Res.string.session_chip_ahead)
        }
    val (background, content) =
        when (state) {
            StepState.DONE -> colors.primary to colors.onPrimary
            StepState.CURRENT -> colors.primaryContainer to colors.onPrimaryContainer
            StepState.AHEAD -> colors.surface to colors.onSurfaceVariant
        }
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier
            .semantics {
                contentDescription = title
                stateDescription = spoken
            }.background(background, shape)
            .border(1.dp, colors.outlineVariant, shape)
            .padding(horizontal = 8.dp, vertical = 3.dp),
    ) {
        Text(
            if (state == StepState.DONE) stringResource(Res.string.session_chip_done_label, title) else title,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = content,
            modifier = Modifier.clearAndSetSemantics {},
        )
    }
}

/** A small ring that empties over the countdown, then "in 7". The seconds are not announced as they change. */
@Composable
private fun Countdown(
    secondsLeft: Int,
    reduceMotion: Boolean,
) {
    val target = secondsLeft.toFloat() / Tunables.SESSION_NEXT_COUNTDOWN_S
    // Reduced motion: the ring jumps a second at a time (no animation); the number counts either way.
    val animated by animateFloatAsState(target)
    val fraction = if (reduceMotion) target else animated
    val track = MaterialTheme.colorScheme.outlineVariant
    val arc = MaterialTheme.colorScheme.primary
    val description = stringResource(Res.string.session_seconds_description, secondsLeft)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Canvas(Modifier.size(RingSize)) {
            val stroke = Stroke(RingStroke.toPx(), cap = StrokeCap.Round)
            val inset = RingStroke.toPx() / 2
            val box = Size(size.width - 2 * inset, size.height - 2 * inset)
            drawArc(track, 0f, FULL_TURN, false, Offset(inset, inset), box, style = stroke)
            drawArc(arc, -QUARTER_TURN, FULL_TURN * fraction, false, Offset(inset, inset), box, style = stroke)
        }
        Text(
            stringResource(Res.string.session_in, secondsLeft),
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.semantics { contentDescription = description },
        )
    }
}

/** The short name of [step] for its chip: the kind without what it is about. */
@Composable
internal fun shortTitle(step: SessionStep): String =
    stringResource(
        when (val card = step.card) {
            is Card.SkillCheck -> {
                Res.string.session_short_check
            }

            is Card.ColdOpen, is Card.Quizzes -> {
                Res.string.session_short_warm_up
            }

            is Card.Lesson -> {
                Res.string.session_short_learn
            }

            is Card.Song -> {
                when {
                    step is SessionStep.PlayAlong -> Res.string.session_short_play_along
                    card.mode == RunMode.MEMORY -> Res.string.session_short_memory
                    else -> Res.string.session_short_practise
                }
            }

            is Card.Ear -> {
                Res.string.session_short_ear
            }

            is Card.SightReading -> {
                Res.string.session_short_sight
            }
        },
    )
