package pianoanchor.feature.today

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.jetbrains.compose.resources.stringResource
import pianoanchor.engine.lesson.NodeState
import pianoanchor.feature.today.resources.Res
import pianoanchor.feature.today.resources.today_path_mark_learned
import pianoanchor.feature.today.resources.today_path_mark_passed
import pianoanchor.feature.today.resources.today_path_node_here
import pianoanchor.feature.today.resources.today_path_node_learned
import pianoanchor.feature.today.resources.today_path_node_passed
import pianoanchor.feature.today.resources.today_path_node_review
import pianoanchor.feature.today.resources.today_path_node_upcoming
import pianoanchor.feature.today.resources.today_path_review_badge
import pianoanchor.ui.shell.pianoAnchorColors

private val HereRing = 4.dp
private val UpcomingRing = 2.dp
private val HereDot = 16.dp
private val LabelShape = RoundedCornerShape(4.dp)
private val LabelTextSize = 12.sp
private val BadgeShape = RoundedCornerShape(8.dp)
private const val HALF_RING_START = 90f
private const val HALF_RING_SWEEP = 180f

/**
 * One node: the circle with its mark and the concept's title under it (the label is part of the node's one TalkBack
 * description, "Unit 2, Left hand C position, learned", so it isn't read twice). [wave] moves the circle up or down
 * from the line's centre.
 */
@Composable
internal fun NodeView(
    slot: Slot,
    onOpenLesson: (String) -> Unit,
    wave: Dp,
) {
    val node = slot.node
    val size = if (node.state == NodeState.HERE) HereSize else NodeSize
    val description = nodeDescription(slot)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier =
            Modifier
                .offset(y = NodeAreaHeight / 2 + wave - size / 2)
                .width(LabelWidth)
                .clickable(role = Role.Button, onClick = { onOpenLesson(node.skill.id) })
                .clearAndSetSemantics {
                    contentDescription = description
                    role = Role.Button
                    onClick {
                        onOpenLesson(node.skill.id)
                        true
                    }
                },
    ) {
        Box(modifier = Modifier.size(size), contentAlignment = Alignment.Center) {
            Box(
                modifier =
                    Modifier
                        .size(size)
                        .clip(CircleShape)
                        .then(nodeLook(node.state))
                        .then(
                            if (node.inProgress) {
                                halfRing(
                                    MaterialTheme.pianoAnchorColors.waiting,
                                    if (node.state == NodeState.HERE) HereRing + LineWidth / 2 else UpcomingRing * 2,
                                )
                            } else {
                                Modifier
                            },
                        ),
                contentAlignment = Alignment.Center,
            ) {
                NodeMark(node.state)
            }
            if (node.review) ReviewBadge(Modifier.align(Alignment.TopEnd))
        }
        // The surface colour behind the label keeps the line that passes under it from striking through the words.
        Text(
            node.skill.title,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = LabelTextSize),
            fontWeight = if (node.state == NodeState.HERE) FontWeight.Bold else null,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier =
                Modifier
                    .padding(top = 2.dp)
                    .background(MaterialTheme.colorScheme.surface, LabelShape)
                    .padding(horizontal = 2.dp),
        )
    }
}

@Composable
private fun NodeMark(state: NodeState) {
    val plum = MaterialTheme.colorScheme.primary
    when (state) {
        NodeState.LEARNED -> {
            MarkText(stringResource(Res.string.today_path_mark_learned), MaterialTheme.colorScheme.onPrimary)
        }

        NodeState.PASSED -> {
            MarkText(stringResource(Res.string.today_path_mark_passed), MaterialTheme.colorScheme.surface)
        }

        NodeState.HERE -> {
            Box(Modifier.size(HereDot).background(plum, CircleShape))
        }

        NodeState.UPCOMING -> {}
    }
}

/** TalkBack's text: "Unit 2, Left hand C position, learned"; a review due says so instead of the state. */
@Composable
private fun nodeDescription(slot: Slot): String {
    val node = slot.node
    return stringResource(
        when {
            node.review -> Res.string.today_path_node_review
            node.state == NodeState.LEARNED -> Res.string.today_path_node_learned
            node.state == NodeState.PASSED -> Res.string.today_path_node_passed
            node.state == NodeState.HERE -> Res.string.today_path_node_here
            else -> Res.string.today_path_node_upcoming
        },
        slot.unitNumber,
        node.skill.title,
    )
}

@Composable
private fun nodeLook(state: NodeState): Modifier {
    val colors = MaterialTheme.pianoAnchorColors
    val plum = MaterialTheme.colorScheme.primary
    return when (state) {
        NodeState.LEARNED -> {
            Modifier.background(plum, CircleShape)
        }

        NodeState.PASSED -> {
            Modifier.background(colors.correct, CircleShape)
        }

        NodeState.HERE -> {
            Modifier.background(colors.page, CircleShape).border(HereRing, plum, CircleShape)
        }

        NodeState.UPCOMING -> {
            Modifier
                .background(colors.tile, CircleShape)
                .border(UpcomingRing, MaterialTheme.colorScheme.outlineVariant, CircleShape)
        }
    }
}

/** A half ring [insetDp] inside the node's edge (clear of the "you are here" ring): a lesson left mid-way. */
private fun halfRing(
    color: Color,
    insetDp: Dp,
): Modifier =
    Modifier.drawBehind {
        val inset = insetDp.toPx()
        drawArc(
            color = color,
            startAngle = HALF_RING_START,
            sweepAngle = HALF_RING_SWEEP,
            useCenter = false,
            topLeft = Offset(inset, inset),
            size = Size(size.width - inset * 2, size.height - inset * 2),
            style = Stroke(LineWidth.toPx()),
        )
    }

/** "Review": silent, the node's description says it. */
@Composable
private fun ReviewBadge(modifier: Modifier) {
    Text(
        stringResource(Res.string.today_path_review_badge),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onTertiary,
        modifier =
            modifier
                .offset(x = BubbleGap, y = -BubbleGap / 2)
                .background(MaterialTheme.colorScheme.tertiary, BadgeShape)
                .padding(horizontal = 6.dp, vertical = 2.dp)
                .clearAndSetSemantics {},
    )
}

@Composable
private fun MarkText(
    mark: String,
    color: Color,
) {
    Text(mark, style = MaterialTheme.typography.titleLarge, color = color)
}
