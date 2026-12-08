package pianoanchor.feature.practice

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import pianoanchor.core.model.Band
import pianoanchor.core.model.BarRange
import pianoanchor.core.model.RunMode
import pianoanchor.engine.grading.Observation
import pianoanchor.engine.grading.Tip
import pianoanchor.engine.matcher.TempoRung
import pianoanchor.feature.practice.resources.Res
import pianoanchor.feature.practice.resources.practice_back_to_pianos
import pianoanchor.feature.practice.resources.practice_retry
import pianoanchor.feature.practice.resources.results_caption
import pianoanchor.feature.practice.resources.results_caption_memory
import pianoanchor.feature.practice.resources.results_caption_memory_tempo
import pianoanchor.feature.practice.resources.results_caption_performed
import pianoanchor.feature.practice.resources.results_caption_tempo
import pianoanchor.feature.practice.resources.results_continue
import pianoanchor.feature.practice.resources.results_details
import pianoanchor.feature.practice.resources.results_details_collapsed
import pianoanchor.feature.practice.resources.results_details_expanded
import pianoanchor.feature.practice.resources.results_finish_lesson
import pianoanchor.feature.practice.resources.results_headline_clean
import pianoanchor.feature.practice.resources.results_headline_good
import pianoanchor.feature.practice.resources.results_headline_keep_practising
import pianoanchor.feature.practice.resources.results_headline_ladder_done
import pianoanchor.feature.practice.resources.results_ladder_done_line
import pianoanchor.feature.practice.resources.results_ladder_done_memory_line
import pianoanchor.feature.practice.resources.results_lesson_clean_with_hints
import pianoanchor.feature.practice.resources.results_lesson_passed
import pianoanchor.feature.practice.resources.results_next_tempo
import pianoanchor.feature.practice.resources.results_not_found
import pianoanchor.feature.practice.resources.results_obs_clean
import pianoanchor.feature.practice.resources.results_obs_notes_long
import pianoanchor.feature.practice.resources.results_obs_notes_short
import pianoanchor.feature.practice.resources.results_obs_off_beat
import pianoanchor.feature.practice.resources.results_obs_paused
import pianoanchor.feature.practice.resources.results_obs_paused_unknown
import pianoanchor.feature.practice.resources.results_obs_short_bass
import pianoanchor.feature.practice.resources.results_obs_started_early
import pianoanchor.feature.practice.resources.results_obs_started_late
import pianoanchor.feature.practice.resources.results_obs_wrong_notes
import pianoanchor.feature.practice.resources.results_pedal_missed
import pianoanchor.feature.practice.resources.results_practise_rest
import pianoanchor.feature.practice.resources.results_sight_caption
import pianoanchor.feature.practice.resources.results_sight_down
import pianoanchor.feature.practice.resources.results_sight_replay
import pianoanchor.feature.practice.resources.results_sight_stays
import pianoanchor.feature.practice.resources.results_sight_up
import pianoanchor.feature.practice.resources.results_tip_hold_full_clicks
import pianoanchor.feature.practice.resources.results_tip_let_go_sooner
import pianoanchor.feature.practice.resources.results_tip_listen_to_click
import pianoanchor.feature.practice.resources.results_tip_practise_the_pause
import pianoanchor.feature.practice.resources.results_tip_slow_down
import pianoanchor.feature.practice.resources.results_tip_wait_for_count_in
import pianoanchor.feature.practice.resources.results_try_again
import pianoanchor.feature.practice.resources.results_unavailable
import pianoanchor.ui.shell.BackButton
import pianoanchor.ui.shell.displayFontFamily
import pianoanchor.ui.shell.keyNameText
import pianoanchor.ui.shell.pianoAnchorColors

/**
 * The results screen (Living Studio mock, `docs/ui/living-studio.md`): the run's caption and headline, the Pitch
 * tile and "Try again". Stateless: see [ResultsViewModel]. [onBack] leaves for the pianos; [onTryAgain] practises
 * the passage again; [onFinishLesson], set only when the run started from a lesson, adds "Finish lesson" (back to
 * the lesson's recap); [sessionStrip], set only for a step of the one-tap session, draws the session strip on top
 * (it counts down to the next step, so there is no "Continue") and [onRetryInSession] runs when "Try again", a spot
 * loop or a rung starts another run, to pause that countdown; [onContinue], set only for the last step of a session
 * (no strip then), makes "Continue" the primary button (back to the session) and leaves "Try again" beside it;
 * [onRetry] reads the run again after
 * [ResultsState.Unavailable]; [onLoopBars] starts a spot loop on the bars of
 * [ResultsState.Ready.spot], offered as "Loop bars 5–6" under "Try again" when there are any. [onSlower] plays
 * [ResultsState.Ready.slowerRung] ("Slower: 60 %") and [onNext] [ResultsState.Ready.nextRung] ("Next: 70 %"), each an
 * outlined button shown only when its rung is set.
 * [detailsOpen] shows Details open at first (the goldens use it; a person taps the toggle).
 * With [pedalHint], a small line by the primary button says a pedal tap does the same.
 * After a later-day rest check ([ResultsState.Ready.check]) "Try again" shows only while takes are left and the take
 * did not count (else a line says "Tomorrow, a new phrase."), and after a slip [onPractiseRest] opens the lesson.
 */
@Composable
public fun ResultsScreen(
    state: ResultsState,
    onBack: () -> Unit,
    onTryAgain: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    onLoopBars: (BarRange) -> Unit = {},
    onNext: (TempoRung) -> Unit = {},
    onSlower: (TempoRung) -> Unit = {},
    onFinishLesson: (() -> Unit)? = null,
    onContinue: (() -> Unit)? = null,
    sessionStrip: (@Composable () -> Unit)? = null,
    onRetryInSession: () -> Unit = {},
    pedalHint: Boolean = false,
    detailsOpen: Boolean = false,
    onPractiseRest: () -> Unit = {},
) {
    // Another run (Try again, a spot loop, a rung) leaves Results: the countdown to the next step pauses first.
    val retrying = { run: () -> Unit -> if (sessionStrip != null) onRetryInSession().also { run() } else run() }
    Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.pianoAnchorColors.page) {
        Column(modifier = Modifier.safeDrawingPadding()) {
            sessionStrip?.invoke()
            Column(
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    BackButton(onClick = onBack)
                    if (state is ResultsState.Ready) Header(state)
                }
                // A session step that can't show its results still offers "Continue", so the session is never stuck.
                val continueAction = onContinue?.let { CardAction(stringResource(Res.string.results_continue), it) }
                when (state) {
                    ResultsState.Loading -> {
                        // The read takes a moment: show the back button only, with no spinner (screenshots stay idle).
                    }

                    ResultsState.NotFound -> {
                        MessageCard(
                            stringResource(Res.string.results_not_found),
                            *listOfNotNull(continueAction).toTypedArray(),
                            CardAction(stringResource(Res.string.practice_back_to_pianos), onBack),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    ResultsState.Unavailable -> {
                        MessageCard(
                            stringResource(Res.string.results_unavailable),
                            CardAction(stringResource(Res.string.practice_retry), onRetry),
                            *listOfNotNull(continueAction).toTypedArray(),
                            CardAction(stringResource(Res.string.practice_back_to_pianos), onBack),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    is ResultsState.Ready -> {
                        Ready(
                            state,
                            ResultsActions(
                                { retrying(onTryAgain) },
                                { bars -> retrying { onLoopBars(bars) } },
                                { rung -> retrying { onNext(rung) } },
                                { rung -> retrying { onSlower(rung) } },
                                onPractiseRest,
                            ),
                            onContinue ?: onFinishLesson,
                            onContinue != null,
                            pedalHint,
                            detailsOpen,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Header(state: ResultsState.Ready) {
    Column {
        Text(
            caption(state),
            style = MaterialTheme.typography.bodySmall,
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            stringResource(headline(state)),
            fontFamily = displayFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 22.sp,
            modifier = Modifier.semantics { heading() },
        )
        if (state.pedalMissed) {
            Text(
                stringResource(Res.string.results_pedal_missed),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        state.sight?.let {
            Text(
                sightLine(it),
                style = MaterialTheme.typography.bodySmall,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun sightLine(sight: SightOutcome): String =
    when (sight.change) {
        SightChange.UP -> stringResource(Res.string.results_sight_up, sight.newLevel.toString())
        SightChange.DOWN -> stringResource(Res.string.results_sight_down, sight.newLevel.toString())
        SightChange.STAYS -> stringResource(Res.string.results_sight_stays, sight.newLevel.toString())
        SightChange.REPLAY -> stringResource(Res.string.results_sight_replay)
    }

@Composable
private fun caption(state: ResultsState.Ready): String =
    if (state.sight != null) {
        stringResource(Res.string.results_sight_caption, state.sight.level.toString())
    } else if (state.tempoBpm == null) {
        stringResource(
            if (state.mode == RunMode.MEMORY) Res.string.results_caption_memory else Res.string.results_caption,
            state.passageTitle,
            checkNotNull(state.runNumber).toString(),
        )
    } else if (state.mode == RunMode.MEMORY) {
        stringResource(
            Res.string.results_caption_memory_tempo,
            state.passageTitle,
            checkNotNull(state.runNumber).toString(),
            state.tempoBpm.toString(),
        )
    } else if (state.mode == RunMode.PERFORM) {
        stringResource(
            Res.string.results_caption_performed,
            state.passageTitle,
            checkNotNull(state.runNumber).toString(),
            state.tempoBpm.toString(),
        )
    } else {
        stringResource(
            Res.string.results_caption_tempo,
            state.passageTitle,
            checkNotNull(state.runNumber).toString(),
            state.tempoBpm.toString(),
        )
    }

private fun headline(state: ResultsState.Ready): StringResource =
    if (state.ladderDone) {
        Res.string.results_headline_ladder_done
    } else {
        headline(state.band)
    }

private fun headline(band: Band): StringResource =
    when (band) {
        Band.CLEAN -> Res.string.results_headline_clean
        Band.GOOD -> Res.string.results_headline_good
        Band.KEEP_PRACTISING -> Res.string.results_headline_keep_practising
    }

/** What the results buttons do. */
private class ResultsActions(
    val onTryAgain: () -> Unit,
    val onLoopBars: (BarRange) -> Unit,
    val onNext: (TempoRung) -> Unit,
    val onSlower: (TempoRung) -> Unit,
    val onPractiseRest: () -> Unit,
)

@Composable
private fun ColumnScope.Ready(
    state: ResultsState.Ready,
    actions: ResultsActions,
    onPrimary: (() -> Unit)?,
    inSession: Boolean,
    pedalHint: Boolean,
    detailsOpen: Boolean,
) {
    // The buttons sit bottom right over the content; the content scrolls, with room under the heat for them.
    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Words(state)
            var expanded by rememberSaveable { mutableStateOf(detailsOpen) }
            DetailsToggle(expanded) { expanded = !expanded }
            if (expanded) {
                Tiles(state)
                state.heat?.let { HeatSection(it) }
            }
            // Room for the floating buttons, however many show, so the content can always scroll clear of them.
            Spacer(Modifier.height(buttonsClearance(state, onPrimary != null)))
        }
        Column(
            modifier = Modifier.align(Alignment.BottomEnd),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (onPrimary != null) {
                val label = if (inSession) Res.string.results_continue else Res.string.results_finish_lesson
                PrimaryResultButton(stringResource(label), onPrimary, pedalHint)
            }
            if (state.offersTryAgain) {
                if (onPrimary == null) {
                    PrimaryResultButton(stringResource(Res.string.results_try_again), actions.onTryAgain, pedalHint)
                } else {
                    OutlinedResultButton(stringResource(Res.string.results_try_again), actions.onTryAgain)
                }
            }
            if (state.check?.slip != null) {
                OutlinedResultButton(stringResource(Res.string.results_practise_rest), actions.onPractiseRest)
            }
            state.slowerRung?.let { rung ->
                OutlinedResultButton(slowerLabel(rung)) { actions.onSlower(rung) }
            }
            state.spot?.let { spot -> OutlinedResultButton(loopBarsLabel(spot)) { actions.onLoopBars(spot) } }
            state.nextRung?.let { rung ->
                OutlinedResultButton(stringResource(Res.string.results_next_tempo, rung.percent.toString())) {
                    actions.onNext(rung)
                }
            }
        }
    }
}

/** The observations as body text and the tip as a highlighted line. */
@Composable
private fun Words(state: ResultsState.Ready) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        for (observation in state.words.observations) {
            Text(observationText(observation, state), style = MaterialTheme.typography.bodyMedium)
        }
        state.check?.let { check -> CheckWords(check) }
        state.words.tip?.let { tip ->
            Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.secondaryContainer) {
                Text(
                    stringResource(tipText(tip)),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }
        }
        if (state.ladderDone && state.mode == RunMode.PRACTICE) {
            val line =
                if (state.memoryReady) {
                    Res.string.results_ladder_done_memory_line
                } else {
                    Res.string.results_ladder_done_line
                }
            Text(stringResource(line), style = MaterialTheme.typography.bodyMedium)
        }
        state.lesson?.let { lesson ->
            Text(
                stringResource(
                    when (lesson) {
                        LessonResult.PASSED -> Res.string.results_lesson_passed
                        LessonResult.CLEAN_WITH_HINTS -> Res.string.results_lesson_clean_with_hints
                    },
                ),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun observationText(
    observation: Observation,
    state: ResultsState.Ready,
): String =
    when (observation) {
        Observation.STARTED_LATE -> {
            val beats = state.shiftBeats
            val shown = if (beats % 1.0 == 0.0) beats.toInt().toString() else beats.toString()
            pluralStringResource(Res.plurals.results_obs_started_late, if (beats == 1.0) 1 else 2, shown)
        }

        Observation.STARTED_EARLY -> {
            stringResource(Res.string.results_obs_started_early)
        }

        Observation.WRONG_NOTES -> {
            val count = state.wrongNotes + state.missedNotes + state.incompleteChords
            pluralStringResource(Res.plurals.results_obs_wrong_notes, count, count)
        }

        Observation.NOTES_SHORT -> {
            state.length?.worst?.shortBassName?.let {
                stringResource(
                    Res.string.results_obs_short_bass,
                    keyNameText(it),
                )
            }
                ?: stringResource(Res.string.results_obs_notes_short)
        }

        Observation.NOTES_LONG -> {
            stringResource(Res.string.results_obs_notes_long)
        }

        Observation.OFF_BEAT -> {
            stringResource(Res.string.results_obs_off_beat)
        }

        Observation.PAUSED -> {
            val note = state.hesitation?.longest?.noteName
            if (note == null) {
                stringResource(Res.string.results_obs_paused_unknown)
            } else {
                stringResource(Res.string.results_obs_paused, note)
            }
        }

        Observation.CLEAN -> {
            stringResource(Res.string.results_obs_clean)
        }
    }

private fun tipText(tip: Tip): StringResource =
    when (tip) {
        Tip.WAIT_FOR_COUNT_IN -> Res.string.results_tip_wait_for_count_in
        Tip.SLOW_DOWN -> Res.string.results_tip_slow_down
        Tip.HOLD_FULL_CLICKS -> Res.string.results_tip_hold_full_clicks
        Tip.LET_GO_SOONER -> Res.string.results_tip_let_go_sooner
        Tip.LISTEN_TO_CLICK -> Res.string.results_tip_listen_to_click
        Tip.PRACTISE_THE_PAUSE -> Res.string.results_tip_practise_the_pause
    }

/** The "Details" toggle: a 44 dp-high button that reads "Expanded" or "Collapsed" to TalkBack. */
@Composable
private fun DetailsToggle(
    expanded: Boolean,
    onToggle: () -> Unit,
) {
    val state =
        stringResource(if (expanded) Res.string.results_details_expanded else Res.string.results_details_collapsed)
    Text(
        stringResource(Res.string.results_details),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier =
            Modifier
                .heightIn(min = 44.dp)
                .clickable(role = Role.Button, onClick = onToggle)
                .semantics { stateDescription = state }
                .padding(vertical = 12.dp),
    )
}
