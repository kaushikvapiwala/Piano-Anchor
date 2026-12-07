package pianoanchor.feature.practice

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.first
import org.jetbrains.compose.resources.stringResource
import pianoanchor.core.model.MidiNote
import pianoanchor.core.model.RunMode
import pianoanchor.engine.lesson.KeyName
import pianoanchor.engine.lesson.NoteNameRule
import pianoanchor.engine.matcher.TempoRung
import pianoanchor.feature.practice.resources.Res
import pianoanchor.feature.practice.resources.practice_announce_correct
import pianoanchor.feature.practice.resources.practice_announce_early
import pianoanchor.feature.practice.resources.practice_announce_late
import pianoanchor.feature.practice.resources.practice_announce_wrong
import pianoanchor.feature.practice.resources.practice_keys_label
import pianoanchor.feature.practice.resources.practice_last_key_correct
import pianoanchor.feature.practice.resources.practice_last_key_early
import pianoanchor.feature.practice.resources.practice_last_key_late
import pianoanchor.feature.practice.resources.practice_last_key_on_time
import pianoanchor.feature.practice.resources.practice_last_key_wrong
import pianoanchor.feature.practice.resources.practice_last_key_wrong_timed
import pianoanchor.ui.shell.KeyLetters
import pianoanchor.ui.shell.PianoAnchorColors
import pianoanchor.ui.shell.keyLetterColor
import pianoanchor.ui.shell.keyLettersFade
import pianoanchor.ui.shell.keyLettersHeight
import pianoanchor.ui.shell.keyNameText
import pianoanchor.ui.shell.pianoAnchorColors
import pianoanchor.ui.shell.rememberLetterAlpha
import pianoanchor.ui.shell.rememberReduceMotion
import kotlin.math.abs
import kotlin.math.roundToInt

private val WHITE_KEY = 60.dp to 76.dp
private val WHITE_PITCH = 62.dp
private val BLACK_KEY = 34.dp to 46.dp
private val TARGET_BAND = 18.dp
private val HINT_NAME_BAND = 24.dp
private const val KEY_COLOR_MS = 150
private const val GLOW_ALPHA = 0.55f

/** The key heights when the staff is hidden and the strip fills its room. */
private val TALL_WHITE_HEIGHT = 240.dp
private val TALL_BLACK_HEIGHT = 150.dp
private val GLOW_BORDER = 3.dp
private val LETTER_BOTTOM = 2.dp

/** The test tag of a target key's band. */
internal const val TARGET_BAND_TAG = "target-band"

/**
 * The live key strip: the label row with the last key's verdict, then two octaves of keys (`keyStripRange`). Target
 * keys of the waiting step carry an amber band while [PracticeState.hintVisible];
 * held and flashing keys light up correct or wrong, or neutral in a perform take.
 */
@Composable
internal fun KeyStrip(
    state: PracticeState,
    modifier: Modifier = Modifier,
    tall: Boolean = false,
) {
    val waiting = state.waitingNotes
    Column(modifier) {
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(Res.string.practice_keys_label),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.weight(1f))
            state.lastKey?.let {
                LastKeyText(
                    it,
                    waiting,
                    timed = state.rung != TempoRung.WAIT,
                    hinted = state.hint != null,
                    memory = state.memory,
                )
            }
        }
        Keys(state, if (state.hintVisible) waiting else emptySet(), waiting, tall)
    }
}

/**
 * "E4 · correct, moving on"; TalkBack announces "Correct". A wrong key in wait mode says nothing here while the
 * hint line under the staff tells how to find the right one; without a hint it reads "F4 · waiting for E4".
 * A wrong timed note reads "F4 · wrong note", announced "Wrong, F4".
 */
@Composable
private fun LastKeyText(
    key: KeyFlash,
    waiting: Set<MidiNote>,
    timed: Boolean,
    hinted: Boolean,
    memory: Boolean,
) {
    val name = key.note.name
    val ms = key.deviationMs
    val (text, announcement) =
        when {
            !key.correct && timed -> {
                stringResource(Res.string.practice_last_key_wrong_timed, name) to
                    stringResource(Res.string.practice_announce_wrong, name)
            }

            !key.correct && (hinted || memory) -> {
                return
            }

            !key.correct -> {
                stringResource(Res.string.practice_last_key_wrong, name, waiting.chordName()) to
                    stringResource(Res.string.practice_announce_wrong, name)
            }

            ms != null -> {
                val late = ms > 0
                val amount = abs(ms).toString()
                stringResource(
                    if (late) Res.string.practice_last_key_late else Res.string.practice_last_key_early,
                    name,
                    amount,
                ) to
                    stringResource(
                        if (late) Res.string.practice_announce_late else Res.string.practice_announce_early,
                        amount,
                    )
            }

            timed -> {
                stringResource(Res.string.practice_last_key_on_time, name) to
                    stringResource(Res.string.practice_announce_correct)
            }

            else -> {
                stringResource(Res.string.practice_last_key_correct, name) to
                    stringResource(Res.string.practice_announce_correct)
            }
        }
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurface,
        modifier =
            Modifier.semantics {
                liveRegion = LiveRegionMode.Polite
                contentDescription = announcement
            },
    )
}

@Composable
private fun Keys(
    state: PracticeState,
    waiting: Set<MidiNote>,
    followed: Set<MidiNote>,
    tall: Boolean,
) {
    val colors = MaterialTheme.pianoAnchorColors
    val all = state.steps.flatMap { it.notes }
    val notes = keyStripRange(all.minBy { it.number }, all.maxBy { it.number }).map(::MidiNote)
    val whites = notes.filterNot { it.isBlack }
    val stripWidth = WHITE_PITCH * whites.size - (WHITE_PITCH - WHITE_KEY.first)
    val whiteHeight = if (tall) TALL_WHITE_HEIGHT else WHITE_KEY.second
    val blackHeight = if (tall) TALL_BLACK_HEIGHT else BLACK_KEY.second
    val letterAlpha = rememberLetterAlpha(state.noteLabels != null)
    val scroll = rememberScrollState()
    FollowWaitingKeys(scroll, notes, followed)
    Box(Modifier.horizontalScroll(scroll).size(stripWidth, whiteHeight)) {
        whites.forEachIndexed { i, note ->
            Key(
                note,
                state,
                note in waiting,
                colors,
                WHITE_KEY.first,
                whiteHeight,
                WHITE_PITCH * i,
                black = false,
                letterAlpha,
            )
        }
        notes.filter { it.isBlack }.forEach { note ->
            val whitesBelow = whites.count { it.number < note.number }
            val x = WHITE_PITCH * whitesBelow - (WHITE_PITCH - WHITE_KEY.first) / 2 - BLACK_KEY.first / 2
            Key(note, state, note in waiting, colors, BLACK_KEY.first, blackHeight, x, black = true, letterAlpha)
        }
    }
}

@Composable
private fun Key(
    note: MidiNote,
    state: PracticeState,
    target: Boolean,
    colors: PianoAnchorColors,
    width: Dp,
    height: Dp,
    x: Dp,
    black: Boolean,
    letterAlpha: State<Float>,
) {
    val lit = state.isLit(note)
    val glow = note in state.glowKeys && !lit
    val wrong = state.isWrong(note)
    val idle = if (black) colors.blackKey else colors.whiteKey
    val accent = MaterialTheme.colorScheme.primary
    val fill by animateColorAsState(
        targetValue =
            if (glow) {
                accent
                    .copy(
                        alpha = GLOW_ALPHA,
                    ).compositeOver(idle)
            } else {
                litColor(lit, wrong, state.mode != RunMode.PERFORM, state.memory, idle, colors)
            },
        animationSpec = tween(KEY_COLOR_MS),
    )
    val shape = RoundedCornerShape(bottomStart = if (black) 7.dp else 10.dp, bottomEnd = if (black) 7.dp else 10.dp)
    val name = note.name
    Box(
        modifier =
            Modifier
                .offset(x = x)
                .size(width, height)
                .clip(shape)
                .background(fill)
                .then(outline(glow, black, accent, colors, shape))
                .semantics { contentDescription = name },
    ) {
        KeyContent(note, state, target, target && !lit && !glow, fill, colors, width, black, letterAlpha)
    }
}

/** A key's target band (when [banded]) and its letters (a [target] key keeps its own), at the key's bottom. */
@Composable
private fun BoxScope.KeyContent(
    note: MidiNote,
    state: PracticeState,
    target: Boolean,
    banded: Boolean,
    fill: Color,
    colors: PianoAnchorColors,
    width: Dp,
    black: Boolean,
    letterAlpha: State<Float>,
) {
    val letter = state.keyLetter(note, target)?.let { keyNameText(it) }
    val flat = if (letter != null && black) NoteNameRule.flatLabel(note.number)?.let { keyNameText(it) } else null
    val hintName = state.hintName.takeIf { target }
    if (banded) {
        // A lettered band is as tall as its letters and their padding, so the letters sit wholly on the band.
        val bandTarget =
            if (letter == null) {
                TARGET_BAND
            } else {
                maxOf(TARGET_BAND, keyLettersHeight(letter, flat, width) + LETTER_BOTTOM * 2)
            }.let { if (hintName != null) maxOf(it, HINT_NAME_BAND) else it }
        // Grows with the letters' fade-in, so the band never jumps a frame ahead of them.
        val bandHeight by animateDpAsState(bandTarget, keyLettersFade(rememberReduceMotion()))
        Box(
            Modifier
                .testTag(TARGET_BAND_TAG)
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(bandHeight)
                .background(colors.targetBand),
        )
        if (hintName != null && letter == null) {
            Text(
                hintName,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = LETTER_BOTTOM),
            )
        }
    }
    if (letter != null) {
        KeyLetters(
            letter,
            flat,
            keyLetterColor(
                if (banded) colors.targetBand else fill,
                if (black) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
            ),
            width,
            Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = LETTER_BOTTOM)
                .graphicsLayer { alpha = letterAlpha.value },
        )
    }
}

/**
 * The letter of [note] on the strip, or null: none in a perform or memory run (no hint shows there), else the
 * rule's label
 * for the stage; a wrong-key hint letters the pressed key and the right one while it shows.
 */
private fun PracticeState.keyLetter(
    note: MidiNote,
    target: Boolean,
): KeyName? {
    if (mode != RunMode.PRACTICE) return null
    val hinted = hint?.let { setOf(it.played, it.expected) }.orEmpty()
    return noteLabels?.label(note.number, if (target) setOf(note.number) else emptySet(), hinted)
}

/** Held, flashing or playing for the learner (hear it first). */
private fun PracticeState.isLit(note: MidiNote) = note in keysDown || flash?.note == note || note in demoKeys

/** Pressed wrong: held since or flashing as wrong. */
private fun PracticeState.isWrong(note: MidiNote) = note in wrongKeys || (flash?.note == note && !flash.correct)

/** A glowing key gets a thick accent outline; a white key its thin border; a black key none. */
private fun outline(
    glow: Boolean,
    black: Boolean,
    accent: Color,
    colors: PianoAnchorColors,
    shape: Shape,
): Modifier =
    when {
        glow -> Modifier.border(GLOW_BORDER, accent, shape)
        black -> Modifier
        else -> Modifier.border(1.dp, colors.keyBorder, shape)
    }

/**
 * A key's fill: [idle] unless [lit]. A perform take lights pressed keys in a neutral colour (the instrument responds,
 * nothing is judged), and so does a [memory] run for a wrong key (grey, no red: the answer is not given away);
 * otherwise a [wrong] key is the wrong colour and the rest correct.
 */
@Composable
private fun litColor(
    lit: Boolean,
    wrong: Boolean,
    verdicts: Boolean,
    memory: Boolean,
    idle: Color,
    colors: PianoAnchorColors,
): Color =
    when {
        !lit -> idle
        !verdicts || (memory && wrong) -> MaterialTheme.colorScheme.outline
        wrong -> colors.wrongKey
        else -> colors.correct
    }

/** Scrolls the strip, when the keys waiting to be played change, until they are in view with a white key to spare. */
@Composable
private fun FollowWaitingKeys(
    scroll: ScrollState,
    notes: List<MidiNote>,
    waiting: Set<MidiNote>,
) {
    val density = LocalDensity.current
    val reduceMotion = rememberReduceMotion()
    LaunchedEffect(waiting, notes) {
        // Before the first layout the scroll state knows no viewport (and its maxValue is Int.MAX_VALUE).
        val viewport = snapshotFlow { scroll.viewportSize }.first { it > 0 }.toFloat()
        val whites = notes.filterNot { it.isBlack }
        val pitch = with(density) { WHITE_PITCH.toPx() }
        val keyWidth = with(density) { WHITE_KEY.first.toPx() }
        val blackWidth = with(density) { BLACK_KEY.first.toPx() }
        val xs =
            waiting.filter { it in notes }.map { note ->
                val left =
                    if (note.isBlack) {
                        pitch * whites.count { it.number < note.number } - (pitch - keyWidth) / 2 - blackWidth / 2
                    } else {
                        pitch * whites.indexOf(note)
                    }
                left..(left + if (note.isBlack) blackWidth else keyWidth)
            }
        followScroll(xs, scroll.value.toFloat(), viewport, pitch)?.let { target ->
            val clamped = target.coerceIn(0f, scroll.maxValue.toFloat()).roundToInt()
            if (reduceMotion) scroll.scrollTo(clamped) else scroll.animateScrollTo(clamped, tween(FOLLOW_SCROLL_MS))
        }
    }
}

private const val FOLLOW_SCROLL_MS = 250
