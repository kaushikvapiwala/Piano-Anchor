package pianoanchor.engine.sight

import pianoanchor.core.model.MidiNote
import pianoanchor.core.model.Passage
import pianoanchor.core.model.Step
import kotlin.math.abs
import kotlin.random.Random

private val LEDGER_KEYS = listOf(76, 77, 79, 81, 83, 84)
private val STARTS = listOf(0, 2)
private const val MAX_STEP = 2
private const val LEVEL_ONE = 1

/** A level-one rhythm with a seeded step-and-third walk from E5 or G5 to C6. */
internal fun ledgerWalk(seed: Long): Passage {
    val rhythm = SightReadingGenerator.passage(LEVEL_ONE, seed)
    val random = Random(seed)
    var position = STARTS.random(random)
    val end = LEDGER_KEYS.lastIndex
    return rhythm.copy(
        steps =
            rhythm.steps.mapIndexed { index, step ->
                if (index != 0) {
                    val remaining = rhythm.steps.lastIndex - index
                    position =
                        LEDGER_KEYS.indices
                            .filter {
                                abs(it - position) in 1..MAX_STEP && end - it <= remaining * MAX_STEP &&
                                    (remaining != 1 || it != end)
                            }.random(random)
                }
                val note = step.notes.single().copy(pitch = MidiNote(LEDGER_KEYS[position]))
                Step(step.onsetTicks, setOf(note))
            },
    )
}
