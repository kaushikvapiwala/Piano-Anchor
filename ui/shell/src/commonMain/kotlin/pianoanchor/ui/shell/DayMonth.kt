package pianoanchor.ui.shell

import androidx.compose.runtime.Composable
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.stringArrayResource
import org.jetbrains.compose.resources.stringResource
import pianoanchor.ui.shell.resources.Res
import pianoanchor.ui.shell.resources.shell_day_month
import pianoanchor.ui.shell.resources.shell_months_long
import pianoanchor.ui.shell.resources.shell_months_short

/**
 * [date] as its day and month, "25 Nov" or, with [long], "25 November" (what TalkBack reads). Shared by Progress and
 * the Songs takes sheet.
 */
@Composable
public fun dayMonthText(
    date: LocalDate,
    long: Boolean = false,
): String {
    val months = stringArrayResource(if (long) Res.array.shell_months_long else Res.array.shell_months_short)
    return stringResource(Res.string.shell_day_month, date.day, months[date.month.ordinal])
}
