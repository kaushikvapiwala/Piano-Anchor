package pianoanchor.feature.practice

import androidx.compose.runtime.Composable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import org.jetbrains.compose.resources.stringResource
import pianoanchor.engine.notation.Engraved
import pianoanchor.feature.practice.resources.Res
import pianoanchor.feature.practice.resources.practice_list_join
import pianoanchor.feature.practice.resources.practice_staff_chord_bar
import pianoanchor.feature.practice.resources.practice_staff_chord_pickup
import pianoanchor.ui.shell.PianoAnchorColors

/** The text size of a chord symbol, in sp. */
private const val SYMBOL_SP = 16

/** The text style of a chord symbol. */
internal fun chordSymbolStyle(colors: PianoAnchorColors) =
    TextStyle(colors.upcomingNote, SYMBOL_SP.sp, FontWeight.SemiBold)

/**
 * " Bar 1: chord Am. Bar 2: chord F." for the bars a chord symbol starts in ("Pickup: chord Am." for the pickup bar);
 * empty without symbols.
 */
@Composable
internal fun chordsText(engraved: Engraved): String {
    val join = stringResource(Res.string.practice_list_join)
    return engraved.chordSymbols
        .groupBy { it.bar }
        .map { (bar, symbols) ->
            val names = symbols.joinToString(join) { it.text }
            if (bar == 0) {
                stringResource(Res.string.practice_staff_chord_pickup, names)
            } else {
                stringResource(Res.string.practice_staff_chord_bar, bar.toString(), names)
            }
        }.joinToString("") { " $it" }
}
