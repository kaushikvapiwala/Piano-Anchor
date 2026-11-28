package pianoanchor.feature.settings

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import pianoanchor.engine.Tunables
import pianoanchor.engine.learner.RetentionBin
import pianoanchor.engine.learner.RetentionSummary
import pianoanchor.feature.settings.resources.Res
import pianoanchor.feature.settings.resources.retention_axis_predicted
import pianoanchor.feature.settings.resources.retention_axis_recalled
import pianoanchor.feature.settings.resources.retention_chart_bin
import pianoanchor.feature.settings.resources.retention_error
import pianoanchor.feature.settings.resources.retention_legend
import pianoanchor.feature.settings.resources.retention_not_enough
import pianoanchor.feature.settings.resources.retention_not_enough_note
import pianoanchor.feature.settings.resources.retention_retry
import pianoanchor.feature.settings.resources.retention_reviews
import pianoanchor.feature.settings.resources.retention_sentence
import pianoanchor.feature.settings.resources.retention_title
import pianoanchor.ui.shell.BackButton
import kotlin.math.roundToInt

/** The widest the report column gets, so the chart stays readable on a wide landscape screen. */
private val MaxContentWidth = 600.dp

/** The chart's x axis starts here (percent predicted recall); bins below it clamp to the left edge. */
private const val CHART_MIN_PERCENT = 50.0
private const val PERCENT = 100.0
private const val DOT_RADIUS_DP = 6f
private const val DOT_STROKE_DP = 2f
private const val DASH_DP = 6f
private val ChartMaxWidth = 220.dp

/** The retention report, landscape: a sentence and a reliability chart, or a note while there are too few reviews. */
@Composable
public fun RetentionReportScreen(
    state: RetentionReportState,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(modifier = modifier.fillMaxSize()) {
        Box(modifier = Modifier.safeDrawingPadding().fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            Column(
                modifier = Modifier.widthIn(max = MaxContentWidth).fillMaxWidth().verticalScroll(rememberScrollState()),
            ) {
                Row(modifier = Modifier.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    BackButton(onClick = onBack)
                    Text(
                        stringResource(Res.string.retention_title),
                        style = MaterialTheme.typography.headlineMedium,
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (state.storageFailed) ErrorCard(onRetry)
                    state.summary?.let { if (it.enough) Report(it) else NotEnough(it) }
                }
            }
        }
    }
}

@Composable
private fun NotEnough(summary: RetentionSummary) {
    val needed = Tunables.RETENTION_MIN_REVIEWS
    Text(
        stringResource(Res.string.retention_not_enough, summary.qualifyingReviews.toString(), needed.toString()),
        style = MaterialTheme.typography.bodyLarge,
    )
    Text(
        stringResource(Res.string.retention_not_enough_note, needed.toString()),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun Report(summary: RetentionSummary) {
    Text(
        stringResource(
            Res.string.retention_sentence,
            summary.meanPredicted.percent().toString(),
            summary.observed.percent().toString(),
        ),
        style = MaterialTheme.typography.bodyLarge,
    )
    Chart(summary.bins.filter { it.reviews > 0 })
    Text(
        stringResource(Res.string.retention_legend, Tunables.RETENTION_MIN_BIN_REVIEWS.toString()),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

private fun Double.percent(): Int = (this * PERCENT).roundToInt()

/** The chart as one node read as a list of its dots, each with its review count. */
@Composable
private fun Chart(bins: List<RetentionBin>) {
    val description =
        bins
            .map { bin ->
                stringResource(
                    Res.string.retention_chart_bin,
                    bin.meanPredicted.percent().toString(),
                    bin.observed.percent().toString(),
                    pluralStringResource(Res.plurals.retention_reviews, bin.reviews, bin.reviews.toString()),
                )
            }.joinToString(" ")
    val predicted = stringResource(Res.string.retention_axis_predicted)
    val recalled = stringResource(Res.string.retention_axis_recalled)
    Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(recalled, style = MaterialTheme.typography.labelMedium, modifier = Modifier.align(Alignment.Start))
        ChartCanvas(bins, description)
        Text(predicted, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun ChartCanvas(
    bins: List<RetentionBin>,
    description: String,
) {
    val measurer = rememberTextMeasurer()
    val labelStyle = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurface)
    val axis = MaterialTheme.colorScheme.outline
    val dot = MaterialTheme.colorScheme.primary
    val counts = bins.map { it.reviews.toString() }
    Canvas(
        modifier =
            Modifier
                .widthIn(max = ChartMaxWidth)
                .fillMaxWidth()
                .aspectRatio(1f)
                .semantics { contentDescription = description },
    ) {
        val dp = density
        drawRect(axis, Offset.Zero, Size(size.width, size.height), style = Stroke(DOT_STROKE_DP * dp))
        drawLine(
            axis,
            Offset(0f, size.height),
            Offset(size.width, 0f),
            strokeWidth = DOT_STROKE_DP * dp,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(DASH_DP * dp, DASH_DP * dp)),
        )
        bins.forEachIndexed { index, bin ->
            val x = ((bin.meanPredicted * PERCENT - CHART_MIN_PERCENT) / (PERCENT - CHART_MIN_PERCENT))
            val centre = Offset(x.toFloat().coerceIn(0f, 1f) * size.width, (1f - bin.observed.toFloat()) * size.height)
            drawDot(centre, dot, hollow = bin.sparse, dp = dp)
            drawText(
                measurer,
                counts[index],
                centre + Offset((DOT_RADIUS_DP + 2) * dp, -DOT_RADIUS_DP * dp),
                labelStyle,
            )
        }
    }
}

private fun DrawScope.drawDot(
    centre: Offset,
    colour: Color,
    hollow: Boolean,
    dp: Float,
) {
    if (hollow) {
        drawCircle(colour, DOT_RADIUS_DP * dp, centre, style = Stroke(DOT_STROKE_DP * dp))
    } else {
        drawCircle(colour, DOT_RADIUS_DP * dp, centre)
    }
}

@Composable
private fun ErrorCard(onRetry: () -> Unit) {
    val contentColor = MaterialTheme.colorScheme.onErrorContainer
    Card(
        colors =
            CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.errorContainer,
                contentColor = contentColor,
            ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 16.dp, end = 8.dp)) {
            Text(stringResource(Res.string.retention_error), modifier = Modifier.weight(1f))
            TextButton(onClick = onRetry, colors = ButtonDefaults.textButtonColors(contentColor = contentColor)) {
                Text(stringResource(Res.string.retention_retry))
            }
        }
    }
}
