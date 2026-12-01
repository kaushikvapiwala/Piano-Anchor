package pianoanchor.feature.practice

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import org.jetbrains.compose.resources.stringResource
import pianoanchor.core.model.ScoreNoteRef
import pianoanchor.feature.practice.resources.Res
import pianoanchor.feature.practice.resources.practice_tap_held
import pianoanchor.feature.practice.resources.practice_tap_long
import pianoanchor.feature.practice.resources.practice_tap_short
import pianoanchor.feature.practice.resources.practice_timing_early_tag
import pianoanchor.feature.practice.resources.practice_timing_late_tag
import pianoanchor.ui.shell.PianoAnchorColors
import kotlin.math.abs

/** The tags above score notes: "+92 ms" / "−40 ms" for timing-off onsets, or "Held" / "Short" / "Long" for releases. */
@Composable
internal fun timingTags(marks: Map<ScoreNoteRef, LiveMark>): Map<ScoreNoteRef, LiveTag> {
    val late = Res.string.practice_timing_late_tag
    val early = Res.string.practice_timing_early_tag
    val held = Res.string.practice_tap_held
    val short = Res.string.practice_tap_short
    val long = Res.string.practice_tap_long
    return buildMap {
        for ((ref, mark) in marks) {
            val tag =
                when (mark) {
                    LiveMark.Correct -> {
                        null
                    }

                    is LiveMark.TimingOff -> {
                        val ms = abs(mark.deviationMs).toString()
                        LiveTag(stringResource(if (mark.deviationMs > 0) late else early, ms), ok = false)
                    }

                    is LiveMark.Release -> {
                        val res =
                            when (mark.kind) {
                                ReleaseKind.HELD -> held
                                ReleaseKind.SHORT -> short
                                ReleaseKind.LONG -> long
                            }
                        LiveTag(stringResource(res), ok = mark.kind == ReleaseKind.HELD)
                    }
                }
            if (tag != null) put(ref, tag)
        }
    }
}

internal fun LiveMark?.isOnsetTimingOff(): Boolean =
    this is LiveMark.TimingOff || (this is LiveMark.Release && onsetOff)

internal fun LiveMark?.color(
    status: StepStatus,
    colors: PianoAnchorColors,
): Color =
    when (this) {
        LiveMark.Correct -> colors.correct
        is LiveMark.TimingOff -> colors.timing
        is LiveMark.Release -> if (kind == ReleaseKind.HELD && !onsetOff) colors.correct else colors.timing
        null -> status.color(colors)
    }

internal fun StepStatus.color(colors: PianoAnchorColors): Color =
    when (this) {
        StepStatus.DONE -> colors.correct
        StepStatus.WAITING -> colors.waiting
        StepStatus.UPCOMING -> colors.upcomingNote
    }
