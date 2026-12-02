package pianoanchor.engine.lesson

import pianoanchor.core.model.TryCheck
import pianoanchor.engine.Tunables
import kotlin.math.roundToLong

private const val MS_PER_MINUTE = 60_000.0

// Staccato (`docs/algorithms/try-checks.md`): presses are judged like an even sequence. `holding` says the last
// pressed key is still down; it must come up within a fraction of a beat. The run finishes when the last key is up.

/** The staccato run after [note] went down at [atMs]. */
internal fun TryState.pressStaccato(
    staccato: TryCheck.Staccato,
    note: Int,
    atMs: Long,
): TryState =
    when {
        note != staccato.notes.getOrNull(done) -> {
            wrong(note)
        }

        holding && atMs - startMs >= holdLimitMs(staccato) -> {
            brokenStaccato(staccato, note, atMs)
        }

        else -> {
            val next = pressEvenNotes(staccato.notes, staccato.bpm, note, atMs)
            next.copy(holding = next.done > 0, finished = false)
        }
    }

/** The staccato run after [note] came up at [atMs]: it must be before the hold limit, and the last key ends the run. */
internal fun TryState.releaseStaccato(
    staccato: TryCheck.Staccato,
    note: Int,
    atMs: Long,
): TryState {
    if (!holding || note != staccato.notes[done - 1]) return this
    return if (atMs - startMs < holdLimitMs(staccato)) {
        copy(holding = false, finished = done == staccato.notes.size)
    } else {
        brokenStaccato(staccato, null, atMs)
    }
}

/** The longest a staccato key may be held, in milliseconds. */
private fun holdLimitMs(staccato: TryCheck.Staccato): Long =
    (Tunables.TRY_STACCATO_MAX_HOLD_FRACTION * MS_PER_MINUTE / staccato.bpm).roundToLong()

/** A staccato note held too long: back to the start, and a press of the first note ([note]) is already note 1. */
private fun TryState.brokenStaccato(
    staccato: TryCheck.Staccato,
    note: Int?,
    atMs: Long,
): TryState {
    val restart = note == staccato.notes.first()
    return copy(
        done = if (restart) 1 else 0,
        holding = restart,
        startMs = atMs,
        firstMs = atMs,
        lastWrong = null,
        wrongCount = wrongCount + 1,
        timing = TryTiming.LONG,
    )
}
