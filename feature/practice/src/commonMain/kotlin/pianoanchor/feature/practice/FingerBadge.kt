package pianoanchor.feature.practice

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pianoanchor.ui.shell.keyLettersHeight

/** The finger of a lit key (`docs/algorithms/guidance.md`): a plum circle with a white numeral above the key's cues. */
@Composable
internal fun BoxScope.FingerBadge(
    finger: Int,
    black: Boolean,
    letter: String?,
    flat: String?,
    width: Dp,
    keyHeight: Dp,
) {
    val lettersHeight = letter?.let { keyLettersHeight(it, flat, width) } ?: 0.dp
    // Key letters sit at the key's bottom; the badge goes above them. Where the rest of the key is too short for a
    // full badge (a black key with sharp over flat), it shrinks.
    val lift = maxOf(if (black) BLACK_BADGE_BOTTOM else WHITE_BADGE_BOTTOM, lettersHeight + LETTER_BOTTOM * 2)
    val crowded = lift + FINGER_BADGE > keyHeight
    val diameter = if (crowded) CROWDED_BADGE else FINGER_BADGE
    Box(
        Modifier
            .align(Alignment.BottomCenter)
            // At a large font even the small badge may not fit above the letters: it overlaps their top,
            // inside the key.
            .padding(bottom = minOf(lift, keyHeight - diameter))
            .size(diameter)
            .background(MaterialTheme.colorScheme.primary, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            finger.toString(),
            style =
                MaterialTheme.typography.labelLarge.copy(
                    fontSize = if (crowded) CROWDED_BADGE_SP else FINGER_BADGE_SP,
                ),
            color = MaterialTheme.colorScheme.onPrimary,
        )
    }
}

private val FINGER_BADGE = 26.dp
private val WHITE_BADGE_BOTTOM = 30.dp
private val BLACK_BADGE_BOTTOM = 18.dp
private val FINGER_BADGE_SP = 14.sp
private val CROWDED_BADGE = 18.dp
private val CROWDED_BADGE_SP = 11.sp
