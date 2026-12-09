package pianoanchor.feature.practice

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import pianoanchor.engine.matcher.TempoRung
import pianoanchor.engine.notation.CountSyllables
import pianoanchor.engine.notation.Engraving
import pianoanchor.feature.practice.resources.Res
import pianoanchor.feature.practice.resources.practice_listen
import pianoanchor.feature.practice.resources.practice_play_line_prompt
import pianoanchor.feature.practice.resources.practice_skip
import pianoanchor.ui.shell.rememberReduceMotion
import pianoanchor.ui.shell.wrongKeyHintText

/** The quarter-note tempo that scales the staff in Wait mode, where no rung sets one. */
internal const val DEFAULT_WAIT_BPM = 60

/**
 * The staff or, in Unit 0, the note lane, which draws the notes as letter blocks since there is no staff.
 */
@Composable
internal fun StaffArea(
    state: PracticeState,
    reduceMotion: Boolean = rememberReduceMotion(),
    nowNanos: (() -> Long)? = null,
) {
    val staffHeight =
        remember(state.passage) {
            val engraved = Engraving.engrave(state.passage)
            (staffHeightDp(engraved) + bassFingerRoomDp(state.passage, engraved)).dp
        }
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
            Modifier.fillMaxWidth().height(staffHeight),
            contentAlignment = Alignment.Center,
        ) {
            if (state.staffHidden) {
                state.NoteLaneView(Modifier.fillMaxSize(), nowNanos, reduceMotion)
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
                    fingers = state.laneFingers,
                    currentStep = state.currentStep,
                    nowNanos = nowNanos,
                    reduceMotion = reduceMotion,
                    modifier = Modifier.fillMaxWidth().height(staffHeight),
                )
            }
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
