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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** The finger of a lit key (`docs/algorithms/guidance.md`): a plum circle with a white numeral above the key's cues. */
@Composable
internal fun BoxScope.FingerBadge(
    finger: Int,
    black: Boolean,
) {
    Box(
        Modifier
            .align(Alignment.BottomCenter)
            .padding(bottom = if (black) BLACK_BADGE_BOTTOM else WHITE_BADGE_BOTTOM)
            .size(FINGER_BADGE)
            .background(MaterialTheme.colorScheme.primary, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            finger.toString(),
            style = MaterialTheme.typography.labelLarge.copy(fontSize = FINGER_BADGE_SP),
            color = MaterialTheme.colorScheme.onPrimary,
        )
    }
}

private val FINGER_BADGE = 26.dp
private val WHITE_BADGE_BOTTOM = 30.dp
private val BLACK_BADGE_BOTTOM = 18.dp
private val FINGER_BADGE_SP = 14.sp
