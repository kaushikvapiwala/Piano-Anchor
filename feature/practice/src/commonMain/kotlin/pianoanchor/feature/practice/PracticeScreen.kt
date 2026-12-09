package pianoanchor.feature.practice

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.jetbrains.compose.resources.stringResource
import pianoanchor.core.model.MidiTransport
import pianoanchor.core.model.RunMode
import pianoanchor.engine.matcher.TempoRung
import pianoanchor.engine.matcher.pulseBpm
import pianoanchor.feature.practice.resources.Res
import pianoanchor.feature.practice.resources.practice_back_to_pianos
import pianoanchor.feature.practice.resources.practice_beat
import pianoanchor.feature.practice.resources.practice_count_in
import pianoanchor.feature.practice.resources.practice_discard
import pianoanchor.feature.practice.resources.practice_disconnected
import pianoanchor.feature.practice.resources.practice_link_resumed
import pianoanchor.feature.practice.resources.practice_mode_memory
import pianoanchor.feature.practice.resources.practice_mode_memory_wait
import pianoanchor.feature.practice.resources.practice_mode_perform
import pianoanchor.feature.practice.resources.practice_mode_switch_memory
import pianoanchor.feature.practice.resources.practice_mode_switch_memory_disabled
import pianoanchor.feature.practice.resources.practice_mode_switch_perform
import pianoanchor.feature.practice.resources.practice_mode_switch_perform_disabled
import pianoanchor.feature.practice.resources.practice_mode_switch_practice
import pianoanchor.feature.practice.resources.practice_mode_tempo
import pianoanchor.feature.practice.resources.practice_mode_wait
import pianoanchor.feature.practice.resources.practice_paused
import pianoanchor.feature.practice.resources.practice_ready_timed
import pianoanchor.feature.practice.resources.practice_retry
import pianoanchor.feature.practice.resources.practice_save_failed
import pianoanchor.feature.practice.resources.practice_stop
import pianoanchor.feature.practice.resources.practice_stuck
import pianoanchor.feature.practice.resources.practice_stuck_action
import pianoanchor.feature.practice.resources.practice_tempo_done
import pianoanchor.feature.practice.resources.practice_tempo_percent
import pianoanchor.feature.practice.resources.practice_tempo_wait
import pianoanchor.ui.shell.BackButton
import pianoanchor.ui.shell.PianoRecoveryOverlay
import pianoanchor.ui.shell.ReconnectingStatusLine
import pianoanchor.ui.shell.displayFontFamily
import pianoanchor.ui.shell.pianoAnchorColors
import pianoanchor.ui.shell.rememberReduceMotion

/**
 * The practice screen (Living Studio mock, `docs/ui/living-studio.md`): top bar with the tempo ladder, the Hint
 * button and the click switch, the staff with the passage and a cursor, in a timed run the count-in and pulse line,
 * and the live key strip.
 * Stateless: see [PracticeViewModel]. [onBack] leaves the run (the back button and the disconnected card's
 * "Back to pianos"); [onSelectRung] picks a rung of the tempo ladder (discarding the run); [onToggleClick] mutes or
 * unmutes the metronome; [onToggleBacking] turns the "Chords + click" chip (shown when the passage has a chord line) on
 * or off; [onHint] shows the key band on the waiting step (the
 * lightbulb button); [onRetrySave] and [onDiscard] are the save-failed card's Retry and Discard.
 * A spot loop ([PracticeState.spotLoop]) shows its progress as the subtitle and the last loop's result under the
 * staff; its "bars are clean" card has [onPlayWhole] ("Play it") and [onKeepLooping].
 * Under the staff one line says how to find the right key after a wrong one ("landmark hint"), with the Listen button
 * ([onListen]: the passage plays for the learner) or, while it plays, Skip ([onSkipListening]). A timed run's count-in
 * shows "3, 2, 1, Play!" over the staff; a Unit 0 passage has no staff and a taller key strip.
 * [onStartPreparedRun] starts the count-in after a saved guided take ([PracticeState.repair] words the line); the stuck
 * card ([PracticeState.stuck]) has [onSlowerLoop] and [onFinishForNow].
 * [preparedPedalHint] tells the learner
 * when a pedal tap can start it too. While the piano is away ([PracticeState.recovery]) one amber status line says
 * "Reconnecting…"; after `Tunables.RECONNECT_DIALOG_DELAY_MS` the dialog ([PianoDroppedDialog]) follows with
 * [onReconnectNow], and "Open Pianos" ([onOpenPianos], null: none) once `Tunables.RESUME_HELP_AFTER_MS` has passed.
 * System Back on the dialog hides it and calls [onRecoveryBack] (the host's leave path).
 * [onStop] is the header's Stop: the ViewModel stops the take and [PracticeState.stopSheet] shows the "What next?"
 * sheet with [onTryAgain], [onStopBack] and, when not null, [onStopSkip].
 * [onStartTap] and [onSkipTap] drive the listen-and-tap step (`PracticeState.tap`).
 */
@Composable
public fun PracticeScreen(
    state: PracticeState,
    onBack: () -> Unit,
    onSelectRung: (TempoRung) -> Unit,
    onToggleClick: () -> Unit,
    onRetrySave: () -> Unit,
    onDiscard: () -> Unit,
    modifier: Modifier = Modifier,
    onHint: () -> Unit = {},
    onSelectMode: (RunMode) -> Unit = {},
    onPlayWhole: () -> Unit = {},
    onKeepLooping: () -> Unit = {},
    onListen: () -> Unit = {},
    onSkipListening: () -> Unit = {},
    onToggleBacking: () -> Unit = {},
    onStartPreparedRun: () -> Unit = {},
    preparedPedalHint: Boolean = false,
    onSlowerLoop: () -> Unit = {},
    onFinishForNow: () -> Unit = {},
    onStartTap: () -> Unit = {},
    onSkipTap: () -> Unit = {},
    onOpenPianos: (() -> Unit)? = null,
    onReconnectNow: () -> Unit = {},
    onRecoveryBack: () -> Unit = onBack,
    onTryAgain: () -> Unit = {},
    onStop: () -> Unit = onBack,
    onStopBack: () -> Unit = onBack,
    onStopSkip: (() -> Unit)? = null,
    reduceMotion: Boolean = rememberReduceMotion(),
    nowNanos: (() -> Long)? = null,
) {
    Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(Modifier.safeDrawingPadding(), contentAlignment = Alignment.Center) {
            Column(Modifier.fillMaxSize()) {
                val strip = goalStrip(state)
                TopBar(state, strip != null, onBack, onStop, onSelectRung, onToggleClick, onHint, onSelectMode)
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                strip?.let {
                    GoalStripBar(
                        strip = it,
                        onSelectRung = onSelectRung.takeUnless { state.rungsLocked },
                        onKeepLooping = onKeepLooping,
                        messageOverride = state.repair?.let { repair -> repairText(repair) },
                    )
                }
                if (state.hasChords && !state.memory) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), horizontalArrangement = Arrangement.End) {
                        BackingChip(state.backingOn, onToggleBacking)
                    }
                }
                StatusCards(
                    state,
                    onBack,
                    onRetrySave,
                    onDiscard,
                    onPlayWhole,
                    onKeepLooping,
                    onSlowerLoop,
                    onFinishForNow,
                )
                StaffArea(state, reduceMotion, nowNanos)
                PracticeStatusArea(
                    state = state,
                    onSelectMode = onSelectMode,
                    onListen = onListen,
                    onSkipListening = onSkipListening,
                    onStartPreparedRun = onStartPreparedRun,
                    preparedPedalHint = preparedPedalHint,
                    onStartTap = onStartTap,
                    onSkipTap = onSkipTap,
                )
                KeyStrip(
                    state,
                    modifier = Modifier.padding(horizontal = 20.dp).fillMaxWidth(),
                    tall = state.staffHidden,
                )
            }
        }
        state.stopSheet?.let { StopSheetView(it, onTryAgain, onStopBack, onStopSkip) }
        RecoveryOverlay(state.recovery, onReconnectNow, onOpenPianos, onRecoveryBack)
    }
}

/** The cards above the staff: the reconnecting line, disconnected, save failed and the clean spot loop. */
@Composable
private fun StatusCards(
    state: PracticeState,
    onBack: () -> Unit,
    onRetrySave: () -> Unit,
    onDiscard: () -> Unit,
    onPlayWhole: () -> Unit,
    onKeepLooping: () -> Unit,
    onSlowerLoop: () -> Unit,
    onFinishForNow: () -> Unit,
) {
    state.recovery?.let { ReconnectingStatusLine(modifier = CARD_MODIFIER) }
    if (state.connection == PracticeConnection.DISCONNECTED) {
        MessageCard(
            stringResource(Res.string.practice_disconnected),
            CardAction(stringResource(Res.string.practice_back_to_pianos), onBack),
            modifier = CARD_MODIFIER,
        )
    }
    if (state.saveFailed) {
        MessageCard(
            stringResource(Res.string.practice_save_failed),
            CardAction(stringResource(Res.string.practice_retry), onRetrySave),
            CardAction(stringResource(Res.string.practice_discard), onDiscard),
            modifier = CARD_MODIFIER,
        )
    }
    state.spotLoop?.takeIf { it.offerFull }?.let { loop ->
        SpotCleanCard(loop.bars, onPlayWhole, onKeepLooping, modifier = CARD_MODIFIER)
    }
    state.stuck?.let { StuckCardView(it, onSlowerLoop, onFinishForNow, modifier = CARD_MODIFIER) }
}

/** Says why a timed run started over by itself: the piano's link dropped and came back. */
@Composable
internal fun LinkResumedLine(modifier: Modifier = Modifier) {
    Text(
        stringResource(Res.string.practice_link_resumed),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
}

@Composable
private fun TopBar(
    state: PracticeState,
    hasStrip: Boolean,
    onBack: () -> Unit,
    onStop: () -> Unit,
    onSelectRung: (TempoRung) -> Unit,
    onToggleClick: () -> Unit,
    onHint: () -> Unit,
    onSelectMode: (RunMode) -> Unit,
) {
    val bpm = state.rung.bpm(state.passage)?.let { pulseBpm(state.passage.timeSignature, it) }
    Row(
        modifier = Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        BackButton(onClick = onBack)
        Column {
            Text(state.passage.title, fontFamily = displayFontFamily, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Text(
                if (state.memory) {
                    if (bpm == null) {
                        stringResource(Res.string.practice_mode_memory_wait)
                    } else {
                        stringResource(Res.string.practice_mode_memory, bpm.toString())
                    }
                } else if (bpm == null) {
                    stringResource(Res.string.practice_mode_wait)
                } else if (state.mode == RunMode.PERFORM) {
                    stringResource(Res.string.practice_mode_perform, bpm.toString())
                } else {
                    stringResource(Res.string.practice_mode_tempo, bpm.toString())
                },
                style = MaterialTheme.typography.bodySmall,
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.weight(1f))
        if (!state.lessonTry) TempoControls(state, hasStrip, onSelectRung, onSelectMode)
        if (state.showsHintButton) HintButton(onHint)
        ClickButton(state.clickOn, onToggleClick)
        Button(
            onClick = onStop,
            modifier = Modifier.height(36.dp),
            shape = RoundedCornerShape(18.dp),
            contentPadding = ButtonDefaults.ContentPadding,
        ) {
            Text(stringResource(Res.string.practice_stop), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

/** The tempo chips and the mode switch: not for a sight-reading exercise or a rest check, which have no choice. */
@Composable
private fun TempoControls(
    state: PracticeState,
    hasStrip: Boolean,
    onSelectRung: (TempoRung) -> Unit,
    onSelectMode: (RunMode) -> Unit,
) {
    if (state.sightReading || state.check) return
    if (!hasStrip) {
        TempoRung.entries.forEach { rung ->
            val label =
                rung.percent?.let { stringResource(Res.string.practice_tempo_percent, it.toString()) }
                    ?: stringResource(Res.string.practice_tempo_wait)
            TempoChip(label, selected = rung == state.rung, done = rung in state.doneRungs) { onSelectRung(rung) }
        }
    }
    if (state.spotLoop == null) ModeSwitch(state, onSelectMode)
}

/**
 * The two-segment "Practice | Perform" switch. Perform is disabled on the WAIT rung, where its description says
 * "Pick a tempo to perform".
 */
@Composable
private fun ModeSwitch(
    state: PracticeState,
    onSelectMode: (RunMode) -> Unit,
) {
    val canPerform = state.rung.canPerform
    val practice = stringResource(Res.string.practice_mode_switch_practice)
    val perform = stringResource(Res.string.practice_mode_switch_perform)
    val memory = stringResource(Res.string.practice_mode_switch_memory)
    val canRecall = state.allows(RunMode.MEMORY)
    val memoryDescription = if (canRecall) memory else stringResource(Res.string.practice_mode_switch_memory_disabled)
    val performDescription =
        if (canPerform) perform else stringResource(Res.string.practice_mode_switch_perform_disabled)
    Row {
        ModeSegment(practice, practice, RunMode.PRACTICE, state.mode, enabled = true, onSelectMode)
        ModeSegment(perform, performDescription, RunMode.PERFORM, state.mode, canPerform, onSelectMode)
        ModeSegment(memory, memoryDescription, RunMode.MEMORY, state.mode, canRecall, onSelectMode)
    }
}

/** One segment of the mode switch: plum when it is the [current] mode. */
@Composable
private fun ModeSegment(
    label: String,
    description: String,
    mode: RunMode,
    current: RunMode,
    enabled: Boolean,
    onSelectMode: (RunMode) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val selected = mode == current
    val shape =
        when (mode) {
            RunMode.PRACTICE -> RoundedCornerShape(topStart = 15.dp, bottomStart = 15.dp)
            RunMode.PERFORM -> RoundedCornerShape(0.dp)
            RunMode.MEMORY, RunMode.TAP, RunMode.TAP_HOLD -> RoundedCornerShape(topEnd = 15.dp, bottomEnd = 15.dp)
        }
    val textColor =
        when {
            selected -> colors.onPrimary
            enabled -> colors.onSurfaceVariant
            else -> colors.onSurfaceVariant.copy(alpha = DISABLED_ALPHA)
        }
    Pill(
        label = label,
        description = description,
        selected = selected,
        enabled = enabled,
        shape = shape,
        borderColor = if (selected) colors.primary else colors.outline,
        textColor = textColor,
        onClick = { onSelectMode(mode) },
    )
}

/** The 30 dp radio pill behind [ModeSegment] and [TempoChip]: [selected] fills it plum, [minWidth] widens it. */
@Composable
private fun Pill(
    label: String,
    description: String,
    selected: Boolean,
    enabled: Boolean,
    shape: Shape,
    borderColor: Color,
    textColor: Color,
    onClick: () -> Unit,
    minWidth: Dp = Dp.Unspecified,
) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier =
            Modifier
                .minimumInteractiveComponentSize()
                .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onClick)
                .semantics { contentDescription = description }
                .height(30.dp)
                .widthIn(min = minWidth)
                .border(1.5.dp, borderColor, shape)
                .background(if (selected) colors.primary else colors.background, shape)
                .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = textColor)
    }
}

/** One rung of the tempo ladder: plum when [selected], blue ink when [done] (also said in its description). */
@Composable
private fun TempoChip(
    label: String,
    selected: Boolean,
    done: Boolean,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val doneColor = MaterialTheme.pianoAnchorColors.correct
    val description = if (done) stringResource(Res.string.practice_tempo_done, label) else label
    val shape = RoundedCornerShape(15.dp)
    val borderColor =
        when {
            selected -> colors.primary
            done -> doneColor
            else -> colors.outline
        }
    val textColor =
        when {
            selected -> colors.onPrimary
            done -> doneColor
            else -> colors.onSurfaceVariant
        }
    Pill(
        label = label,
        description = description,
        selected = selected,
        enabled = true,
        shape = shape,
        borderColor = borderColor,
        textColor = textColor,
        onClick = onClick,
        minWidth = 44.dp,
    )
}

/**
 * The timed run's status line: "Get ready…" while arming, then the beat pulse (one dot per beat of the
 * bar, the current one filled) with the count while counting in.
 */
@Composable
internal fun RunStatus(
    state: PracticeState,
    modifier: Modifier = Modifier,
) {
    val beats = state.passage.timeSignature.beats
    val colors = MaterialTheme.colorScheme
    val beatText = stringResource(Res.string.practice_beat, state.beat.toString(), beats.toString())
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

            RunPhase.COUNT_IN, RunPhase.PLAYING -> {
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
                if (state.phase == RunPhase.COUNT_IN) {
                    Text(
                        stringResource(Res.string.practice_count_in),
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.onSurfaceVariant,
                    )
                }
            }

            RunPhase.PREPARED, RunPhase.FINISHED -> {
                // Nothing to show: the screen is about to leave for the results.
            }
        }
    }
}

private const val DISABLED_ALPHA = 0.5f

private val CARD_MODIFIER = Modifier.padding(horizontal = 20.dp, vertical = 6.dp).fillMaxWidth()

/** The reconnect dialog over everything while [recovery] is set. */
@Composable
private fun RecoveryOverlay(
    recovery: Recovery?,
    onReconnectNow: () -> Unit,
    onOpenPianos: (() -> Unit)?,
    onBack: () -> Unit,
) {
    PianoRecoveryOverlay(
        recovering = recovery != null,
        dialog = recovery?.dialog == true,
        pianoName = recovery?.device?.name.orEmpty(),
        usb = recovery?.device?.transport == MidiTransport.USB,
        offerPianos = recovery?.offerPianos == true,
        reconnecting = recovery?.reconnecting == true,
        onReconnectNow = onReconnectNow,
        onOpenPianos = onOpenPianos,
        onBack = onBack,
    )
}
