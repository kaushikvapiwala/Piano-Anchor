package pianoanchor.feature.practice

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Bottom padding and diameter of a lit key's finger badge, and whether the key keeps its letters. */
internal data class BadgePlacement(
    val bottom: Dp,
    val diameter: Dp,
    val lettersShown: Boolean,
)

/**
 * Where a lit key's finger badge goes. Key letters sit at the key's bottom and the badge above them; where the rest
 * of the key is too short for a full badge (a black key with sharp over flat) it shrinks to 18 dp. If even that
 * does not fit above the letters, the letters give way: the finger matters more on the key to play.
 */
internal fun badgePlacement(
    black: Boolean,
    keyHeight: Dp,
    lettersHeight: Dp,
): BadgePlacement {
    val base = if (black) BLACK_BADGE_BOTTOM else WHITE_BADGE_BOTTOM
    val aboveLetters = lettersHeight + LETTER_BOTTOM * 2
    val lettersShown = lettersHeight == 0.dp || aboveLetters + CROWDED_BADGE <= keyHeight
    val lift = if (lettersShown) maxOf(base, aboveLetters) else base
    val diameter = if (lift + FINGER_BADGE > keyHeight) CROWDED_BADGE else FINGER_BADGE
    return BadgePlacement(minOf(lift, keyHeight - diameter).coerceAtLeast(0.dp), diameter, lettersShown)
}

internal val FINGER_BADGE = 26.dp
internal val WHITE_BADGE_BOTTOM = 30.dp
internal val BLACK_BADGE_BOTTOM = 18.dp
internal val CROWDED_BADGE = 18.dp
