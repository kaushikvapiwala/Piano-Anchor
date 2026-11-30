package pianoanchor.feature.today

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import pianoanchor.engine.lesson.CoursePath
import pianoanchor.engine.lesson.NodeState
import pianoanchor.engine.lesson.PathNode
import pianoanchor.engine.lesson.PathSpot
import pianoanchor.engine.lesson.PathUnit
import pianoanchor.engine.lesson.strip
import pianoanchor.feature.today.resources.Res
import pianoanchor.feature.today.resources.today_chip_separator
import pianoanchor.feature.today.resources.today_path_back_to_current
import pianoanchor.feature.today.resources.today_path_complete
import pianoanchor.feature.today.resources.today_path_full
import pianoanchor.feature.today.resources.today_path_hide
import pianoanchor.feature.today.resources.today_path_mark_later
import pianoanchor.feature.today.resources.today_path_mark_learned
import pianoanchor.feature.today.resources.today_path_mark_next
import pianoanchor.feature.today.resources.today_path_mark_practised
import pianoanchor.feature.today.resources.today_path_more_songs
import pianoanchor.feature.today.resources.today_path_node_description
import pianoanchor.feature.today.resources.today_path_node_description_review
import pianoanchor.feature.today.resources.today_path_review_due
import pianoanchor.feature.today.resources.today_path_state_in_progress
import pianoanchor.feature.today.resources.today_path_state_learned
import pianoanchor.feature.today.resources.today_path_state_next
import pianoanchor.feature.today.resources.today_path_state_not_started
import pianoanchor.feature.today.resources.today_path_state_practised
import pianoanchor.feature.today.resources.today_path_unit

private val ChipShape = RoundedCornerShape(12.dp)
private val ChipBorder = 1.dp
private val CurrentBorder = 2.dp
private const val CURRENT_CHIP_WEIGHT = 2.2f
private const val PLAIN_CHIP_WEIGHT = 0.8f
private const val REVIEW_CHIP_WEIGHT = 1.8f

/**
 * The compact course strip under the session hero: the unit and its title, the concepts around the current one (what
 * was just done, the current concept, what comes next) and a way to open the full path. The full path lists every
 * unit; it opens at the current concept and "Back to current concept" returns to it. Each concept opens its lesson
 * ([onOpenLesson]); nothing is locked. Stateless but for the open/closed full path.
 */
@Composable
internal fun CourseStrip(
    path: List<PathUnit>,
    onOpenLesson: (String) -> Unit,
    onMoreSongs: () -> Unit,
) {
    val strip = CoursePath.strip(path) ?: return
    var expanded by remember { mutableStateOf(false) }
    val currentView = remember { BringIntoViewRequester() }
    val scope = rememberCoroutineScope()
    LaunchedEffect(expanded) {
        if (expanded) {
            // The rows are laid out in the next frame; asking before that scrolls to nowhere.
            withFrameNanos {}
            currentView.bringIntoView()
        }
    }
    OutlinedCard(
        shape = CardShape,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 4.dp)) {
            Text(
                heading(strip.current.unit, strip.complete),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics { heading() },
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
            ) {
                for (spot in strip.spots) {
                    // The current concept gets room for its full title, a "Review due" chip a bit more.
                    val share =
                        when {
                            spot == strip.current -> CURRENT_CHIP_WEIGHT
                            spot.node.review -> REVIEW_CHIP_WEIGHT
                            else -> PLAIN_CHIP_WEIGHT
                        }
                    NodeChip(spot, spot == strip.current, onOpenLesson, Modifier.weight(share).fillMaxHeight())
                }
                TextButton(onClick = { expanded = !expanded }, modifier = Modifier.heightIn(min = TouchTarget)) {
                    Text(stringResource(if (expanded) Res.string.today_path_hide else Res.string.today_path_full))
                }
            }
            if (expanded) {
                FullPath(path, strip.current, currentView, onOpenLesson)
                Row {
                    TextButton(
                        onClick = { scope.launch { currentView.bringIntoView() } },
                        modifier = Modifier.heightIn(min = TouchTarget),
                    ) { Text(stringResource(Res.string.today_path_back_to_current)) }
                    TextButton(onClick = onMoreSongs, modifier = Modifier.heightIn(min = TouchTarget)) {
                        Text(stringResource(Res.string.today_path_more_songs))
                    }
                }
            }
        }
    }
}

@Composable
private fun heading(
    unit: PathUnit,
    complete: Boolean,
): String =
    if (complete) {
        stringResource(Res.string.today_path_complete)
    } else {
        stringResource(Res.string.today_path_unit, unit.number, unit.title)
    }

/** One concept of the strip: its mark, title and state word; the current one has a plum outline. */
@Composable
private fun NodeChip(
    spot: PathSpot,
    current: Boolean,
    onOpenLesson: (String) -> Unit,
    modifier: Modifier,
) {
    val node = spot.node
    val outline =
        if (current) {
            BorderStroke(CurrentBorder, MaterialTheme.colorScheme.primary)
        } else {
            BorderStroke(ChipBorder, MaterialTheme.colorScheme.outlineVariant)
        }
    Column(
        modifier =
            modifier
                .border(outline, ChipShape)
                .clickable { onOpenLesson(node.skill.id) }
                .nodeSemantics(spot, onOpenLesson)
                .padding(horizontal = 6.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            "${markOf(node)} ${node.skill.title}",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (current) FontWeight.Bold else null,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        StateLine(node)
    }
}

/** The state word, and "Review due" after it in the tertiary colour: a review is not a position on the path. */
@Composable
private fun StateLine(node: PathNode) {
    val word = stateWord(node)
    val separator = stringResource(Res.string.today_chip_separator)
    val review = stringResource(Res.string.today_path_review_due)
    val tertiary = MaterialTheme.colorScheme.tertiary
    Text(
        buildAnnotatedString {
            append(word)
            if (node.review) {
                append(separator)
                withStyle(SpanStyle(color = tertiary)) { append(review) }
            }
        },
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

/** Every unit with its concepts as rows; the current concept's row is what [currentView] brings into view. */
@Composable
private fun FullPath(
    path: List<PathUnit>,
    current: PathSpot,
    currentView: BringIntoViewRequester,
    onOpenLesson: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        for (unit in path) {
            Text(
                stringResource(Res.string.today_path_unit, unit.number, unit.title),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.padding(top = 8.dp).semantics { heading() },
            )
            for (node in unit.nodes) {
                val spot = PathSpot(unit, node)
                val here = node.skill.id == current.node.skill.id
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = TouchTarget)
                            .then(if (here) Modifier.bringIntoViewRequester(currentView) else Modifier)
                            .clickable { onOpenLesson(node.skill.id) }
                            .nodeSemantics(spot, onOpenLesson),
                ) {
                    Text(
                        "${markOf(node)} ${node.skill.title}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (here) FontWeight.Bold else null,
                        modifier = Modifier.weight(1f),
                    )
                    StateLine(node)
                }
            }
        }
    }
}

/** One TalkBack description per concept: "Unit 1, Steps and skips, Practised, review due". */
@Composable
private fun Modifier.nodeSemantics(
    spot: PathSpot,
    onOpenLesson: (String) -> Unit,
): Modifier {
    val node = spot.node
    val description =
        stringResource(
            if (node.review) {
                Res.string.today_path_node_description_review
            } else {
                Res.string.today_path_node_description
            },
            spot.unitNumber,
            node.skill.title,
            stateWord(node),
        )
    return clearAndSetSemantics {
        contentDescription = description
        role = Role.Button
        onClick {
            onOpenLesson(node.skill.id)
            true
        }
    }
}

/** In progress (a lesson left mid-way: it wins), else Learned, Practised, Next (to learn) or Not started. */
@Composable
private fun stateWord(node: PathNode): String =
    stringResource(
        when {
            node.inProgress -> Res.string.today_path_state_in_progress
            node.state == NodeState.LEARNED -> Res.string.today_path_state_learned
            node.state == NodeState.PASSED -> Res.string.today_path_state_practised
            node.state == NodeState.HERE -> Res.string.today_path_state_next
            else -> Res.string.today_path_state_not_started
        },
    )

@Composable
private fun markOf(node: PathNode): String =
    stringResource(
        when (node.state) {
            NodeState.LEARNED -> Res.string.today_path_mark_learned
            NodeState.PASSED -> Res.string.today_path_mark_practised
            NodeState.HERE -> Res.string.today_path_mark_next
            NodeState.UPCOMING -> Res.string.today_path_mark_later
        },
    )
