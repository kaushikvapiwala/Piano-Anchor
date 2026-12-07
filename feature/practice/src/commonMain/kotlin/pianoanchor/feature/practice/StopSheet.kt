package pianoanchor.feature.practice

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import pianoanchor.feature.practice.resources.Res
import pianoanchor.feature.practice.resources.practice_stop_back
import pianoanchor.feature.practice.resources.practice_stop_back_lesson
import pianoanchor.feature.practice.resources.practice_stop_back_songs
import pianoanchor.feature.practice.resources.practice_stop_back_today
import pianoanchor.feature.practice.resources.practice_stop_skip
import pianoanchor.feature.practice.resources.practice_stop_title
import pianoanchor.feature.practice.resources.practice_stop_try_again
import pianoanchor.feature.practice.resources.practice_stop_unsaved

private val StopButtonHeight = 48.dp

/**
 * The "What next?" sheet after Stop: "Try again" ([onTryAgain]), the way back ([onBack], worded by [StopSheet.exit])
 * and, when [onSkip] is not null, "Skip this step". A choice is required: tapping outside or dragging down does
 * nothing. System Back is the way back: the sheet hides itself on Back without asking `confirmValueChange`, so it
 * calls [onBack] and comes back up if the screen stays (a session's leave guard declined).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun StopSheetView(
    sheet: StopSheet,
    onTryAgain: () -> Unit,
    onBack: () -> Unit,
    onSkip: (() -> Unit)?,
) {
    val state =
        rememberModalBottomSheetState(
            skipPartiallyExpanded = true,
            confirmValueChange = { it != SheetValue.Hidden },
        )
    val scope = rememberCoroutineScope()
    ModalBottomSheet(
        onDismissRequest = {
            onBack()
            scope.launch { state.show() }
        },
        sheetState = state,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .safeDrawingPadding()
                .verticalScroll(
                    rememberScrollState(),
                ).padding(horizontal = 24.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                stringResource(Res.string.practice_stop_title),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.semantics { heading() },
            )
            Text(stringResource(Res.string.practice_stop_unsaved), style = MaterialTheme.typography.bodyMedium)
            Button(onClick = onTryAgain, Modifier.fillMaxWidth().heightIn(min = StopButtonHeight)) {
                Text(stringResource(Res.string.practice_stop_try_again))
            }
            OutlinedButton(onClick = onBack, Modifier.fillMaxWidth().heightIn(min = StopButtonHeight)) {
                Text(backLabel(sheet.exit))
            }
            if (onSkip != null) {
                OutlinedButton(onClick = onSkip, Modifier.fillMaxWidth().heightIn(min = StopButtonHeight)) {
                    Text(stringResource(Res.string.practice_stop_skip))
                }
            }
        }
    }
}

@Composable
private fun backLabel(exit: StopExit): String =
    stringResource(
        when (exit) {
            StopExit.LESSON -> Res.string.practice_stop_back_lesson
            StopExit.TODAY -> Res.string.practice_stop_back_today
            StopExit.SONGS -> Res.string.practice_stop_back_songs
            StopExit.BACK -> Res.string.practice_stop_back
        },
    )
