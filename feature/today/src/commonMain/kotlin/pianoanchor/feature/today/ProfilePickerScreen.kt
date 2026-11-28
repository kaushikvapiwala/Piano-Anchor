package pianoanchor.feature.today

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import pianoanchor.feature.today.resources.Res
import pianoanchor.feature.today.resources.picker_error_storage
import pianoanchor.feature.today.resources.picker_title

/** The height of a learner's button: comfortably above the 48 dp touch target. */
private val LearnerButtonHeight = 64.dp

/** The widest the list of learners gets, so a button stays a button on a wide landscape screen. */
private val MaxContentWidth = 480.dp

/**
 * "Who's practising?", landscape: the learners as large buttons in [ProfilePickerState.learners] order (the one who
 * practised last first); [onChoose] receives the id of the one tapped. Back is the system's: it closes the app.
 * Stateless: see [ProfilePickerViewModel].
 */
@Composable
public fun ProfilePickerScreen(
    state: ProfilePickerState,
    onChoose: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(modifier = modifier.fillMaxSize()) {
        Box(modifier = Modifier.safeDrawingPadding().fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(
                modifier =
                    Modifier
                        .widthIn(max = MaxContentWidth)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    stringResource(Res.string.picker_title),
                    style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.semantics { heading() },
                )
                if (state.storageFailed) {
                    Text(stringResource(Res.string.picker_error_storage), color = MaterialTheme.colorScheme.error)
                }
                state.learners.forEach { learner ->
                    Button(
                        onClick = { onChoose(learner.id) },
                        modifier = Modifier.fillMaxWidth().heightIn(min = LearnerButtonHeight),
                    ) {
                        Text(learner.name, style = MaterialTheme.typography.titleLarge)
                    }
                }
            }
        }
    }
}
