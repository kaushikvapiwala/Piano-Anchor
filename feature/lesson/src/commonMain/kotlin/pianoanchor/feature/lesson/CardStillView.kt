package pianoanchor.feature.lesson

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import pianoanchor.core.model.CardStill
import pianoanchor.feature.lesson.resources.Res
import pianoanchor.feature.lesson.resources.card_hand_curve
import pianoanchor.feature.lesson.resources.card_hand_thumb
import pianoanchor.feature.lesson.resources.card_hand_tips
import pianoanchor.feature.lesson.resources.card_hand_wrist
import pianoanchor.feature.lesson.resources.hand_shape_still
import pianoanchor.ui.shell.pianoAnchorColors

/** The picture is drawn in a 380 x 300 space; positions below are in it and scale with the card's width. */
private const val STILL_WIDTH = 380f
private const val STILL_HEIGHT = 300f

private const val LABEL_MAX_LINES = 2

/** Above this font scale the labels stack under the picture instead of sitting beside it. */
private const val LARGE_FONT_SCALE = 1.3f
private val LABEL_GAP = 8.dp
private const val RIGHT_MARGIN = 4f

/** The thumb label wraps before the wrist, which starts at x = 87. */
private const val THUMB_LABEL_WIDTH = 76f

/** That narrow, the thumb label needs a third line to show whole; three lines still end above the picture's bottom. */
private const val THUMB_LABEL_MAX_LINES = 3
private const val TILE_CORNER_DP = 12
private val LEADER_WIDTH = 1.5.dp
private val ANCHOR_RADIUS = 3.dp

/**
 * A label of a still: its [text], the [anchor] it points at and where the text starts (both in picture space), with
 * the [textWidth] and [maxLines] it wraps in.
 */
private class StillLabel(
    val text: StringResource,
    val anchor: Offset,
    val textAt: Offset,
    val textWidth: Float = STILL_WIDTH - textAt.x - RIGHT_MARGIN,
    val maxLines: Int = LABEL_MAX_LINES,
)

private class StillArt(
    val picture: DrawableResource,
    val labels: List<StillLabel>,
)

private val HAND_SHAPE_ART =
    StillArt(
        Res.drawable.hand_shape_still,
        listOf(
            StillLabel(Res.string.card_hand_curve, Offset(149f, 124f), Offset(256f, 132f)),
            StillLabel(Res.string.card_hand_tips, Offset(110f, 92f), Offset(256f, 40f)),
            StillLabel(
                Res.string.card_hand_thumb,
                Offset(29f, 140f),
                Offset(8f, 236f),
                THUMB_LABEL_WIDTH,
                THUMB_LABEL_MAX_LINES,
            ),
            StillLabel(Res.string.card_hand_wrist, Offset(150f, 262f), Offset(256f, 252f)),
        ),
    )

private fun CardStill.art(): StillArt =
    when (this) {
        CardStill.HAND_SHAPE -> HAND_SHAPE_ART
    }

/**
 * A concept card's still picture with its labels and a leader line from each label to the spot it names. The picture is
 * a swappable drawable; the labels are localized text. TalkBack reads [description] only: it covers the labels.
 */
@Composable
internal fun CardStillView(
    still: CardStill,
    description: String,
    modifier: Modifier = Modifier,
) {
    val art = still.art()
    val tile = MaterialTheme.pianoAnchorColors.tile
    val labelStyle = MaterialTheme.typography.labelMedium.copy(color = MaterialTheme.colorScheme.onSurface)
    val semantics: SemanticsPropertyReceiver.() -> Unit = {
        contentDescription = description
        role = Role.Image
    }
    if (LocalDensity.current.fontScale > LARGE_FONT_SCALE) {
        // Labels at a large font no longer fit beside the picture: stack them under it, without leader lines.
        Column(
            modifier
                .fillMaxWidth()
                .background(
                    tile,
                    RoundedCornerShape(TILE_CORNER_DP.dp),
                ).clearAndSetSemantics(semantics),
            verticalArrangement = Arrangement.spacedBy(LABEL_GAP),
        ) {
            Image(painterResource(art.picture), null, Modifier.fillMaxWidth().aspectRatio(STILL_WIDTH / STILL_HEIGHT))
            art.labels.forEach {
                Text(
                    stringResource(it.text),
                    Modifier.padding(horizontal = LABEL_GAP),
                    style = labelStyle,
                )
            }
        }
        return
    }
    val leader = MaterialTheme.colorScheme.primary
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .aspectRatio(STILL_WIDTH / STILL_HEIGHT)
            .background(tile, RoundedCornerShape(TILE_CORNER_DP.dp))
            .clearAndSetSemantics(semantics),
    ) {
        val scale = maxWidth / STILL_WIDTH
        Image(painterResource(art.picture), contentDescription = null, modifier = Modifier.matchParentSize())
        Canvas(Modifier.matchParentSize()) {
            val px = size.width / STILL_WIDTH
            art.labels.forEach {
                drawLeader(it.anchor * px, labelEdge(it, px), leader)
            }
        }
        art.labels.forEach {
            Text(
                stringResource(it.text),
                Modifier
                    .offset(scale * it.textAt.x, scale * it.textAt.y)
                    .width(scale * it.textWidth),
                style = labelStyle,
                maxLines = it.maxLines,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Where a leader meets its label: the label's left edge, a little below its top (the middle of its first line). */
private fun labelEdge(
    label: StillLabel,
    pxPerUnit: Float,
): Offset = Offset(label.textAt.x * pxPerUnit, (label.textAt.y + LABEL_LINE_MID) * pxPerUnit)

private const val LABEL_LINE_MID = 8f

private fun DrawScope.drawLeader(
    from: Offset,
    to: Offset,
    color: Color,
) {
    drawLine(color, from, to, strokeWidth = LEADER_WIDTH.toPx())
    drawCircle(color, ANCHOR_RADIUS.toPx(), from)
}
