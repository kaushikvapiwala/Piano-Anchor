package pianoanchor.feature.practice

import androidx.compose.foundation.layout.size
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.jetbrains.compose.resources.stringResource
import pianoanchor.feature.practice.resources.Res
import pianoanchor.feature.practice.resources.practice_click_glyph
import pianoanchor.feature.practice.resources.practice_click_off
import pianoanchor.feature.practice.resources.practice_click_on
import pianoanchor.feature.practice.resources.practice_hint
import pianoanchor.feature.practice.resources.practice_hint_glyph

/** The 44 dp lightbulb button that shows the key band on the waiting step, read as "Show hint". */
@Composable
internal fun HintButton(onHint: () -> Unit) {
    val label = stringResource(Res.string.practice_hint)
    TextButton(
        onClick = onHint,
        modifier = Modifier.size(44.dp).semantics { contentDescription = label },
        contentPadding = ButtonDefaults.TextButtonWithIconContentPadding,
    ) {
        Text(stringResource(Res.string.practice_hint_glyph), fontSize = 20.sp)
    }
}

/** The 44 dp metronome switch: a note glyph, struck through while off; read as "Click on" or "Click off". */
@Composable
internal fun ClickButton(
    clickOn: Boolean,
    onToggle: () -> Unit,
) {
    val label = stringResource(if (clickOn) Res.string.practice_click_on else Res.string.practice_click_off)
    TextButton(
        onClick = onToggle,
        modifier = Modifier.size(44.dp).semantics { contentDescription = label },
        contentPadding = ButtonDefaults.TextButtonWithIconContentPadding,
    ) {
        Text(
            stringResource(Res.string.practice_click_glyph),
            fontSize = 20.sp,
            textDecoration = if (clickOn) TextDecoration.None else TextDecoration.LineThrough,
            color = if (clickOn) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
