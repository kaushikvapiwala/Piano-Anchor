package pianoanchor.feature.practice

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.jetbrains.compose.resources.stringResource
import pianoanchor.engine.Tunables
import pianoanchor.engine.matcher.ClimbStep
import pianoanchor.engine.matcher.TempoRung
import pianoanchor.engine.notation.CountSyllables
import pianoanchor.engine.notation.Engraving
import pianoanchor.feature.practice.resources.Res
import pianoanchor.feature.practice.resources.practice_climb_again
import pianoanchor.feature.practice.resources.practice_climb_fix_bar
import pianoanchor.feature.practice.resources.practice_climb_fix_bar_wait
import pianoanchor.feature.practice.resources.practice_climb_fix_bars
import pianoanchor.feature.practice.resources.practice_climb_fix_bars_wait
import pianoanchor.feature.practice.resources.practice_climb_up
import pianoanchor.feature.practice.resources.practice_climb_up_description
import pianoanchor.feature.practice.resources.practice_climb_whole_bar
import pianoanchor.feature.practice.resources.practice_climb_whole_bars
import pianoanchor.feature.practice.resources.practice_listen
import pianoanchor.feature.practice.resources.practice_next_key
import pianoanchor.feature.practice.resources.practice_next_key_done
import pianoanchor.feature.practice.resources.practice_play_line_prompt
import pianoanchor.feature.practice.resources.practice_skip
import pianoanchor.feature.practice.resources.practice_spot_keep_looping
import pianoanchor.ui.shell.displayFontFamily
import pianoanchor.ui.shell.rememberReduceMotion
import pianoanchor.ui.shell.wrongKeyHintText

private val HIDDEN_STAFF_HEIGHT = 72.dp

/** The quarter-note tempo that scales the staff in Wait mode, where no rung sets one. */
private const val DEFAULT_WAIT_BPM = 60

/**
 * The staff or, in Unit 0, a short gap that only speaks: a polite live region reads which key comes next, since there
 * is no staff to describe it.
 */
@Composable
internal fun StaffArea(
    state: PracticeState,
    onKeepLooping: () -> Unit = {},
    reduceMotion: Boolean = rememberReduceMotion(),
    nowNanos: (() -> Long)? = null,
) {
    val next = state.nextKeyDescription()
    val staffHeight = remember(state.passage) { staffHeightDp(Engraving.engrave(state.passage)).dp }
    Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 6.dp).fillMaxWidth()) {
        if (state.showsLinePrompt) {
            Text(
                stringResource(Res.string.practice_play_line_prompt),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        Box(
            Modifier.fillMaxWidth().height(if (state.staffHidden) HIDDEN_STAFF_HEIGHT else staffHeight),
            contentAlignment = Alignment.Center,
        ) {
            if (state.staffHidden) {
                Spacer(
                    Modifier.fillMaxSize().semantics {
                        liveRegion = LiveRegionMode.Polite
                        contentDescription = next
                    },
                )
                state.leadInDots?.let { LeadInDots(state.countInPulses, it) }
            } else if (state.check) {
                // The check's score stands still: nothing scrolls, so nothing moves toward the notes.
                StaffView(
                    passage = state.passage,
                    steps = state.shownSteps,
                    liveMarks = state.liveMarks,
                    timed = state.rung != TempoRung.WAIT,
                    legend = state.showsVerdicts,
                    modifier = Modifier.fillMaxWidth().height(staffHeight),
                )
            } else {
                val timed = state.rung != TempoRung.WAIT
                val syllables =
                    remember(state.passage, state.tap != null) {
                        if (state.tap != null) CountSyllables.of(state.passage) else emptyList()
                    }
                ScrollingStaff(
                    passage = state.passage,
                    steps = state.shownSteps,
                    run = state.scrollRun(),
                    bpm = state.rung.bpm(state.passage) ?: DEFAULT_WAIT_BPM,
                    liveMarks = state.liveMarks,
                    legend = state.showsVerdicts,
                    timed = timed,
                    memory = state.memory,
                    syllables = syllables,
                    nowNanos = nowNanos,
                    reduceMotion = reduceMotion,
                    modifier = Modifier.fillMaxWidth().height(staffHeight),
                )
            }
            state.climb?.let { ClimbBannerView(it, onKeepLooping) }
        }
    }
}

/** Where the staff is: sliding in Wait, scrolling on the clock in a timed lead-in or run, else still. */
internal fun PracticeState.scrollRun(): ScrollRun {
    val anchor = anchorNanos
    val tempo = quarterBpm
    return when {
        rung == TempoRung.WAIT -> {
            ScrollRun.Wait(currentStep)
        }

        phase == RunPhase.FINISHED -> {
            ScrollRun.Ended(positionTicks ?: 0.0)
        }

        anchor != null && tempo != null && (phase == RunPhase.COUNT_IN || phase == RunPhase.PLAYING) -> {
            ScrollRun.Timed(anchor, tempo)
        }

        else -> {
            ScrollRun.Ready
        }
    }
}

/** One small dot per lead-in pulse of a run with no staff; [filled] of them are filled, one more per click. */
@Composable
private fun LeadInDots(
    pulses: Int,
    filled: Int,
) {
    val on = MaterialTheme.colorScheme.primary
    val off = MaterialTheme.colorScheme.outlineVariant
    Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(pulses) { i ->
            Box(Modifier.size(12.dp).background(if (i < filled) on else off, CircleShape).testTag("lead-in-dot-$i"))
        }
    }
}

/** "Waiting for D4." or "Done."; empty while no step waits. */
@Composable
private fun PracticeState.nextKeyDescription(): String =
    when {
        !memory && waitingNotes.isNotEmpty() -> stringResource(Res.string.practice_next_key, waitingNotes.chordName())
        steps.all { it.status == StepStatus.DONE } -> stringResource(Res.string.practice_next_key_done)
        else -> ""
    }

/** The landmark line under the staff (a wrong key in wait mode) and the Listen or Skip button. */
@Composable
internal fun HintRow(
    state: PracticeState,
    onListen: () -> Unit,
    onSkipListening: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val hint = state.hint
    Row(modifier.heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
        if (hint != null) {
            Text(
                wrongKeyHintText(hint),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
            )
        } else {
            Spacer(Modifier.weight(1f))
        }
        if (state.listening) {
            TextButton(onClick = onSkipListening) { Text(stringResource(Res.string.practice_skip)) }
        } else if (state.showsListen) {
            TextButton(onClick = onListen) { Text(stringResource(Res.string.practice_listen)) }
        }
    }
}

/**
 * The banner over the staff after a full run: "Clean · 1 of 3", "3 clean! Next: 70 % · 63 BPM" or the slips line
 * before a spot loop (a polite live region, read in full: "3 clean. Next: 70 percent, 63 BPM").
 */
@Composable
internal fun ClimbBannerView(
    climb: ClimbBanner,
    onKeepLooping: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bars = climb.wholeAgain
    if (bars == null) {
        BannerBox(climbText(climb), modifier, description = climbDescription(climb))
    } else {
        // The loop is clean: the whole piece plays again by itself; a tap keeps looping.
        val keepLooping = stringResource(Res.string.practice_spot_keep_looping)
        val text = barsText(bars, Res.string.practice_climb_whole_bar, Res.string.practice_climb_whole_bars)
        BannerBox(
            text,
            modifier
                .minimumInteractiveComponentSize()
                .clickable(role = Role.Button, onClickLabel = keepLooping, onClick = onKeepLooping),
        )
    }
}

@Composable
private fun BannerBox(
    text: String,
    modifier: Modifier = Modifier,
    description: String = text,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        modifier = modifier,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            modifier =
                Modifier
                    .padding(horizontal = 16.dp, vertical = 10.dp)
                    .semantics {
                        liveRegion = LiveRegionMode.Polite
                        contentDescription = description
                    },
        )
    }
}

@Composable
private fun climbText(climb: ClimbBanner): String =
    when (val step = climb.step) {
        is ClimbStep.Again -> {
            stringResource(
                Res.string.practice_climb_again,
                step.cleanInARow.toString(),
                Tunables.LADDER_CLEAN_RUNS.toString(),
            )
        }

        is ClimbStep.Up -> {
            stringResource(
                Res.string.practice_climb_up,
                Tunables.LADDER_CLEAN_RUNS.toString(),
                step.to.percent.toString(),
                climb.bpm.toString(),
            )
        }

        is ClimbStep.FixSpot -> {
            fixSpotText(step)
        }

        ClimbStep.LadderDone, ClimbStep.ShowResults -> {
            ""
        }
    }

/** The spoken form of [climbText]: the percent sign and the dot are said in words. */
@Composable
private fun climbDescription(climb: ClimbBanner): String {
    val step = climb.step
    return if (step is ClimbStep.Up) {
        stringResource(
            Res.string.practice_climb_up_description,
            Tunables.LADDER_CLEAN_RUNS.toString(),
            step.to.percent.toString(),
            climb.bpm.toString(),
        )
    } else {
        climbText(climb)
    }
}

@Composable
private fun fixSpotText(step: ClimbStep.FixSpot): String {
    val percent = step.loopRung.percent
    return if (percent == null) {
        barsText(step.bars, Res.string.practice_climb_fix_bar_wait, Res.string.practice_climb_fix_bars_wait)
    } else {
        barsText(
            step.bars,
            Res.string.practice_climb_fix_bar,
            Res.string.practice_climb_fix_bars,
            percent.toString(),
        )
    }
}
