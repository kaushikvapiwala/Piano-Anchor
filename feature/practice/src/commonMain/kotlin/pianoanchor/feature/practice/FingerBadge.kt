package pianoanchor.feature.practice

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.sp
import pianoanchor.ui.shell.keyLettersFade
import pianoanchor.ui.shell.rememberReduceMotion

/** The finger of a lit key (`docs/algorithms/guidance.md`): a plum circle with a white numeral above the key's cues. */
@Composable
internal fun BoxScope.FingerBadge(
    finger: Int,
    placement: BadgePlacement,
) {
    val crowded = placement.diameter == CROWDED_BADGE
    val diameter = placement.diameter
    // Moves with the letters' fade, so the badge never snaps when letters arrive or leave.
    val bottom by animateDpAsState(placement.bottom, keyLettersFade(rememberReduceMotion()))
    Box(
        Modifier
            .align(Alignment.BottomCenter)
            .padding(bottom = bottom)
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

private val FINGER_BADGE_SP = 14.sp
private val CROWDED_BADGE_SP = 11.sp
