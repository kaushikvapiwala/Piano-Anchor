package pianoanchor.feature.today

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import pianoanchor.core.model.BarRange
import pianoanchor.engine.session.Card
import pianoanchor.engine.session.SessionStep
import pianoanchor.feature.today.resources.Res
import pianoanchor.feature.today.resources.leave_keep
import pianoanchor.feature.today.resources.leave_leave
import pianoanchor.feature.today.resources.leave_text
import pianoanchor.feature.today.resources.leave_title
import pianoanchor.feature.today.resources.recap_done
import pianoanchor.feature.today.resources.recap_learned_none
import pianoanchor.feature.today.resources.recap_learned_title
import pianoanchor.feature.today.resources.recap_minutes
import pianoanchor.feature.today.resources.recap_results_title
import pianoanchor.feature.today.resources.recap_steps_title
import pianoanchor.feature.today.resources.recap_time_title
import pianoanchor.feature.today.resources.recap_tip_bar
import pianoanchor.feature.today.resources.recap_tip_bars
import pianoanchor.feature.today.resources.recap_tip_none
import pianoanchor.feature.today.resources.recap_tip_title
import pianoanchor.feature.today.resources.recap_title
import pianoanchor.feature.today.resources.session_result_ear
import pianoanchor.feature.today.resources.session_result_learned
import pianoanchor.feature.today.resources.session_result_play_along
import pianoanchor.feature.today.resources.session_result_practised_skill
import pianoanchor.feature.today.resources.session_result_recalled
import pianoanchor.feature.today.resources.session_result_warmup
import pianoanchor.feature.today.resources.session_song_alternative
import pianoanchor.feature.today.resources.session_song_reason
import pianoanchor.feature.today.resources.session_step_done
import pianoanchor.ui.shell.rememberReduceMotion

/**
 * The session flow between its steps (and before step 0 when a song opens with an alternative), landscape: the strip
 * that counts down to the next step with a card for the step just finished below it, then the recap. Nothing else shows
 * while a step runs (its own screen is on top). Stateless. [reduceMotion] stops the ring from animating; the number
 * still counts.
 */
@Composable
public fun SessionFlowScreen(
    state: SessionFlowState,
    actions: SessionFlowActions,
    modifier: Modifier = Modifier,
    reduceMotion: Boolean = rememberReduceMotion(),
) {
    Surface(modifier = modifier.fillMaxSize()) {
        val between = state.between
        val recap = state.recap
        if (recap != null) {
            Box(modifier = Modifier.safeDrawingPadding().padding(16.dp), contentAlignment = Alignment.Center) {
                RecapView(recap, actions.onDone)
            }
        } else if (between != null) {
            Column(modifier = Modifier.safeDrawingPadding()) {
                SessionStrip(
                    steps = state.steps,
                    current = state.current + 1,
                    between = between,
                    pedalHint = state.pedalHint,
                    onContinue = actions.onGoNow,
                    onPause = actions.onPause,
                    onResume = actions.onResume,
                    onSkip = actions.onSkip,
                    reduceMotion = reduceMotion,
                )
                DoneCard(state, between, actions, Modifier.weight(1f))
            }
        }
    }
}

/** Below the strip: which step was just finished, the next song's reason and its alternative. */
@Composable
private fun DoneCard(
    state: SessionFlowState,
    between: Between,
    actions: SessionFlowActions,
    modifier: Modifier,
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
    ) {
        state.steps.getOrNull(state.current)?.let { finished ->
            OutlinedCard(shape = CardShape, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                val result = state.lastResult
                if (result == null) {
                    Text(
                        stringResource(Res.string.session_step_done, shortTitle(finished)),
                        style = MaterialTheme.typography.headlineMedium,
                        modifier = Modifier.padding(24.dp),
                    )
                } else {
                    ResultLine(result, MaterialTheme.typography.headlineMedium, Modifier.padding(24.dp))
                }
            }
        }
        (between.next.card as? Card.Song)?.reason?.let { reason ->
            Text(
                stringResource(Res.string.session_song_reason, reason.title),
                style = MaterialTheme.typography.bodyLarge,
            )
        }
        // Only before the song's Practise step: a swap at its play-along would leave the song half played.
        (between.next as? SessionStep.Practise)?.card?.alternative?.let { alternative ->
            OutlinedButton(onClick = actions.onPlayAlternative, modifier = Modifier.heightIn(min = TouchTarget)) {
                Text(stringResource(Res.string.session_song_alternative, alternative.passage.title))
            }
        }
    }
}

/** The line of a step's [result]; a warm-up adds one tick per recalled review, described as "x of y recalled". */
@Composable
private fun ResultLine(
    result: StepResult,
    style: TextStyle,
    modifier: Modifier,
) {
    when (result) {
        is StepResult.WarmUp -> {
            val recalled = stringResource(Res.string.session_result_recalled, result.recalled, result.reviews)
            Column(modifier = modifier) {
                Text(stringResource(Res.string.session_result_warmup, result.reviews), style = style)
                if (result.recalled > 0) {
                    Text(
                        "✓".repeat(result.recalled),
                        style = style,
                        modifier = Modifier.semantics { contentDescription = recalled },
                    )
                }
            }
        }

        is StepResult.Learn -> {
            val res =
                if (result.passed) {
                    Res.string.session_result_learned
                } else {
                    Res.string.session_result_practised_skill
                }
            Text(stringResource(res, result.skillTitle), style = style, modifier = modifier)
        }

        is StepResult.PlayAlong -> {
            val text = stringResource(Res.string.session_result_play_along, result.pieceTitle)
            Text(text, style = style, modifier = modifier)
        }

        is StepResult.Ear -> {
            Text(stringResource(Res.string.session_result_ear, result.skills), style = style, modifier = modifier)
        }
    }
}

/** The recap in three columns: time played, steps done and what was learned; the tip and Done below. */
@Composable
private fun RecapView(
    recap: SessionRecap,
    onDone: () -> Unit,
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
    ) {
        Text(stringResource(Res.string.recap_title), style = MaterialTheme.typography.headlineMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
            RecapColumn(stringResource(Res.string.recap_time_title), Modifier.weight(1f)) {
                Text(
                    stringResource(Res.string.recap_minutes, recap.minutes),
                    style = MaterialTheme.typography.headlineMedium,
                )
            }
            RecapColumn(stringResource(Res.string.recap_steps_title), Modifier.weight(1f)) {
                Text(recap.stepsDone.toString(), style = MaterialTheme.typography.headlineMedium)
            }
            RecapColumn(stringResource(Res.string.recap_learned_title), Modifier.weight(1f)) {
                if (recap.learned.isEmpty()) {
                    Text(stringResource(Res.string.recap_learned_none), style = MaterialTheme.typography.bodyMedium)
                }
                for (skill in recap.learned) Text(skill.title, style = MaterialTheme.typography.bodyLarge)
            }
        }
        if (recap.results.isNotEmpty()) {
            Text(stringResource(Res.string.recap_results_title), style = MaterialTheme.typography.labelLarge)
            for (result in recap.results) ResultLine(result, MaterialTheme.typography.bodyLarge, Modifier)
        }
        Text(stringResource(Res.string.recap_tip_title), style = MaterialTheme.typography.labelLarge)
        Text(tipText(recap.tip), style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Start)
        Button(onClick = onDone, modifier = Modifier.heightIn(min = TouchTarget)) {
            Text(stringResource(Res.string.recap_done))
        }
    }
}

@Composable
private fun RecapColumn(
    title: String,
    modifier: Modifier,
    content: @Composable () -> Unit,
) {
    OutlinedCard(
        shape = CardShape,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier,
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.labelLarge)
            content()
        }
    }
}

/** The tip's sentence, built from the typed [tip]; a line saying nothing stood out when there is none. */
@Composable
private fun tipText(tip: RecapTip?): String =
    when {
        tip == null -> stringResource(Res.string.recap_tip_none)
        tip.bars.isSingleBar() -> stringResource(Res.string.recap_tip_bar, tip.passageTitle, tip.bars.first)
        else -> stringResource(Res.string.recap_tip_bars, tip.passageTitle, tip.bars.first, tip.bars.last)
    }

private fun BarRange.isSingleBar(): Boolean = first == last

/** "Leave today's session?": [onKeepGoing] dismisses it, [onLeave] leaves. Finished steps stay done. */
@Composable
public fun LeaveSessionDialog(
    onKeepGoing: () -> Unit,
    onLeave: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onKeepGoing,
        title = { Text(stringResource(Res.string.leave_title)) },
        text = { Text(stringResource(Res.string.leave_text)) },
        confirmButton = { TextButton(onClick = onLeave) { Text(stringResource(Res.string.leave_leave)) } },
        dismissButton = { TextButton(onClick = onKeepGoing) { Text(stringResource(Res.string.leave_keep)) } },
    )
}
