package pianoanchor.feature.onboarding

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.jetbrains.compose.resources.stringResource
import pianoanchor.core.model.MidiNote
import pianoanchor.engine.lesson.NoteNameRule
import pianoanchor.feature.onboarding.resources.Res
import pianoanchor.feature.onboarding.resources.onboarding_echo_any_octave
import pianoanchor.feature.onboarding.resources.onboarding_echo_continue
import pianoanchor.feature.onboarding.resources.onboarding_echo_listen
import pianoanchor.feature.onboarding.resources.onboarding_echo_miss
import pianoanchor.feature.onboarding.resources.onboarding_echo_pedal
import pianoanchor.feature.onboarding.resources.onboarding_echo_play
import pianoanchor.feature.onboarding.resources.onboarding_echo_replay
import pianoanchor.feature.onboarding.resources.onboarding_echo_skip
import pianoanchor.feature.onboarding.resources.onboarding_echo_success
import pianoanchor.feature.onboarding.resources.onboarding_echo_title
import pianoanchor.feature.onboarding.resources.onboarding_echo_wrong
import pianoanchor.feature.onboarding.resources.onboarding_key_c
import pianoanchor.feature.onboarding.resources.onboarding_key_e
import pianoanchor.feature.onboarding.resources.onboarding_key_g
import pianoanchor.feature.onboarding.resources.onboarding_keyboard
import pianoanchor.feature.onboarding.resources.onboarding_keyboard_prompt
import pianoanchor.ui.shell.keyNameText

private val CHECKLIST = listOf(Res.string.onboarding_key_c, Res.string.onboarding_key_e, Res.string.onboarding_key_g)

private val AcceptedGreen = Color(0xFF2E7D32)
private val WrongAmber = Color(0xFFF9A825)

/** C3 and C6 (MIDI 48 and 84): the keyboard's ends, so a note in any octave of a normal piano shows. */
private const val FIRST_KEY = 48
private const val LAST_KEY = 84
private const val OCTAVE = 12
private val CHORD_KEYS = setOf(60, 64, 67)
private val WHITE_PITCH_CLASSES = setOf(0, 2, 4, 5, 7, 9, 11)

@Composable
internal fun EchoLeft(state: OnboardingState) {
    Title(Res.string.onboarding_echo_title)
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            EchoKeyboard(state.keysHighlighted, state.flashing)
            Checklist(state.echoAccepted)
            if (state.echo == EchoPhase.PASSED) {
                SuccessCard()
            } else {
                Text(
                    echoMessage(state),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
            if (state.echo == EchoPhase.LISTENING) {
                Text(
                    stringResource(Res.string.onboarding_echo_any_octave),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** The success card: it stays until the learner moves on. */
@Composable
private fun SuccessCard() {
    Card(
        colors =
            CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            stringResource(Res.string.onboarding_echo_success),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(16.dp).semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
}

/** The line under the keys: what was heard, naming a wrong note when one broke the attempt. */
@Composable
private fun echoMessage(state: OnboardingState): String {
    val wrong = state.echoWrong
    return when {
        state.echo == EchoPhase.MISSED && wrong != null && wrong.second != 0 -> {
            stringResource(
                Res.string.onboarding_echo_wrong,
                keyNameText(NoteNameRule.keyNameOf(wrong.first.number)),
                keyNameText(NoteNameRule.keyNameOf(wrong.second)),
            )
        }

        else -> {
            stringResource(
                when (state.echo) {
                    EchoPhase.PLAYING -> Res.string.onboarding_echo_listen
                    EchoPhase.LISTENING -> Res.string.onboarding_echo_play
                    EchoPhase.MISSED -> Res.string.onboarding_echo_miss
                    EchoPhase.PASSED -> Res.string.onboarding_echo_success
                },
            )
        }
    }
}

/** Three circles, C, E and G: a green tick once accepted, announced politely. */
@Composable
private fun Checklist(accepted: Int) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        for ((index, label) in CHECKLIST.withIndex()) {
            val done = index < accepted
            val name = stringResource(label)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier =
                    Modifier.semantics(mergeDescendants = true) {
                        contentDescription = if (done) name else ""
                    },
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier =
                        Modifier
                            .size(28.dp)
                            .background(
                                if (done) AcceptedGreen else MaterialTheme.colorScheme.surfaceVariant,
                                CircleShape,
                            ),
                ) {
                    Text(
                        if (done) "✓" else "",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.clearAndSetSemantics {},
                    )
                }
                Text(name, fontWeight = FontWeight.Bold, modifier = Modifier.clearAndSetSemantics {})
            }
        }
    }
}

@Composable
internal fun EchoRight(
    state: OnboardingState,
    actions: OnboardingActions,
) {
    ConnectionLine(state.device)
    EchoButtons(state, actions)
    if (state.echo == EchoPhase.PASSED && state.pedalListening) {
        Text(
            stringResource(Res.string.onboarding_echo_pedal),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun EchoButtons(
    state: OnboardingState,
    actions: OnboardingActions,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (state.echo == EchoPhase.PASSED) {
            PillButton(stringResource(Res.string.onboarding_echo_continue), actions.onContinue)
        }
        if (state.echo == EchoPhase.MISSED) {
            PillButton(stringResource(Res.string.onboarding_echo_replay), actions.onReplay)
        }
        if (state.canSkipEcho && state.echo != EchoPhase.PASSED) {
            OutlinedButton(
                onClick = actions.onContinue,
                modifier = Modifier.height(TouchTarget),
                shape = PillShape,
            ) {
                Text(
                    stringResource(Res.string.onboarding_echo_skip),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

/**
 * A keyboard from C3 to C6: the chord keys (C4, E4, G4) in the primary colour when [promptKeys] (the piano can't play
 * them), the keys in [flashing] lit in their flash colour. Colours switch, nothing animates.
 */
@Composable
private fun EchoKeyboard(
    promptKeys: Boolean,
    flashing: Map<MidiNote, KeyFlash>,
) {
    val colors = MaterialTheme.colorScheme
    val white = colors.surfaceVariant
    val black = colors.onSurfaceVariant
    val prompt = colors.primaryContainer
    val lit = colors.primary
    val outline = colors.outline
    val described =
        stringResource(if (promptKeys) Res.string.onboarding_keyboard_prompt else Res.string.onboarding_keyboard)
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(96.dp)
            .semantics { contentDescription = described },
    ) {
        fun color(
            key: Int,
            base: Color,
        ): Color =
            when (flashing[MidiNote(key)]) {
                KeyFlash.ACCEPTED -> AcceptedGreen
                KeyFlash.WRONG -> WrongAmber
                KeyFlash.OTHER -> lit
                null -> if (promptKeys && key in CHORD_KEYS) prompt else base
            }
        val whiteKeys = (FIRST_KEY..LAST_KEY).filter { it % OCTAVE in WHITE_PITCH_CLASSES }
        val keyWidth = size.width / whiteKeys.size
        whiteKeys.forEachIndexed { index, key ->
            val left = index * keyWidth
            drawRect(color(key, white), Offset(left, 0f), Size(keyWidth, size.height))
            drawRect(outline, Offset(left, 0f), Size(keyWidth, size.height), style = Stroke(1f))
        }
        whiteKeys.forEachIndexed { index, key ->
            val above = key + 1
            if (above <= LAST_KEY && above % OCTAVE !in WHITE_PITCH_CLASSES) {
                val width = keyWidth * BLACK_KEY_WIDTH
                drawRect(
                    color(above, black),
                    Offset((index + 1) * keyWidth - width / 2, 0f),
                    Size(
                        width,
                        size.height * BLACK_KEY_HEIGHT,
                    ),
                )
            }
        }
    }
}

private const val BLACK_KEY_WIDTH = 0.6f
private const val BLACK_KEY_HEIGHT = 0.6f
