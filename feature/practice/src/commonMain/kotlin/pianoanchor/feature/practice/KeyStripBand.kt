package pianoanchor.feature.practice

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import pianoanchor.core.model.MidiNote
import pianoanchor.engine.lesson.NoteNameRule
import pianoanchor.ui.shell.PianoAnchorColors
import pianoanchor.ui.shell.keyLetterColor
import pianoanchor.ui.shell.keyLettersHeight
import pianoanchor.ui.shell.keyNameText

private val TARGET_BAND = 18.dp
private val HINT_NAME_BAND = 24.dp

/** The band's height: taller for key letters (and their padding) or for the Hint button's note name. */
@Composable
internal fun bandHeightFor(
    letter: String?,
    flat: String?,
    width: Dp,
    hintNamed: Boolean,
): Dp =
    when {
        letter != null -> maxOf(TARGET_BAND, keyLettersHeight(letter, flat, width) + LETTER_BOTTOM * 2)
        hintNamed -> HINT_NAME_BAND
        else -> TARGET_BAND
    }

/** The waiting key's own name on its band, after a tap on the Hint button. */
@Composable
internal fun BoxScope.HintName(
    note: MidiNote,
    colors: PianoAnchorColors,
) {
    Text(
        keyNameText(NoteNameRule.keyNameOf(note.number)),
        style = MaterialTheme.typography.labelSmall,
        color = keyLetterColor(colors.targetBand, MaterialTheme.colorScheme.onSurface),
        maxLines = 1,
        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = LETTER_BOTTOM),
    )
}
