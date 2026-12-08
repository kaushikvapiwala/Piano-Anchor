package pianoanchor.feature.practice

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import pianoanchor.ui.shell.KeyLetters
import pianoanchor.ui.shell.keyLetterColor
import pianoanchor.ui.shell.keyLettersHeight

/** A key's finger badge and letters at its bottom; a short black key's badge takes the place of its letters. */
@Composable
internal fun BoxScope.KeyCues(
    finger: Int?,
    letter: String?,
    flat: String?,
    black: Boolean,
    background: Color,
    size: Pair<Dp, Dp>,
    letterAlpha: State<Float>,
) {
    val (width, height) = size
    val badge =
        finger?.let {
            val lettersHeight = letter?.let { l -> keyLettersHeight(l, flat, width) } ?: 0.dp
            badgePlacement(black, height, lettersHeight).also { p -> FingerBadge(it, p) }
        }
    if (letter != null && badge?.lettersShown != false) {
        KeyLetters(
            letter,
            flat,
            keyLetterColor(background, if (black) Color.White else MaterialTheme.colorScheme.onSurfaceVariant),
            width,
            Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = LETTER_BOTTOM)
                .graphicsLayer { alpha = letterAlpha.value },
        )
    }
}
