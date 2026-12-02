package pianoanchor.engine.lesson

import pianoanchor.core.model.KeySignature
import pianoanchor.core.model.MidiNote
import pianoanchor.core.model.Passage
import pianoanchor.core.model.ScoreNote
import pianoanchor.core.model.Step
import pianoanchor.core.model.TICKS_PER_QUARTER
import pianoanchor.engine.Tunables
import pianoanchor.engine.content.FOUR_FOUR
import pianoanchor.engine.content.Skills
import pianoanchor.engine.content.exerciseRights
import kotlin.math.abs
import kotlin.random.Random

private val C_ARPEGGIO = listOf(60, 64, 67, 72, 76, 79, 84, 79, 76, 72, 67, 64, 60)
private val F_ARPEGGIO = listOf(65, 69, 72, 77, 81, 84, 89, 84, 81, 77, 72, 69, 65)
private val G_ARPEGGIO = listOf(67, 71, 74, 79, 83, 86, 91, 86, 83, 79, 74, 71, 67)
private val ARPEGGIO_SHAPES = listOf(C_ARPEGGIO, F_ARPEGGIO, G_ARPEGGIO)

private const val QUARTER = TICKS_PER_QUARTER
private const val HALF = 2 * TICKS_PER_QUARTER
private const val DOTTED_HALF = 3 * TICKS_PER_QUARTER

private val KEY_OF_D_KEYS = listOf(61, 62, 64, 66, 67, 69, 71)
private const val C_SHARP_4 = 61
private const val D_INDEX = 1
private const val F_SHARP_4 = 66
private const val MAX_SKIP = 2
private const val D_SHARPS = 2

private val CELLS_LEVEL_1 =
    listOf(
        listOf(QUARTER, QUARTER, QUARTER, QUARTER),
        listOf(HALF, QUARTER, QUARTER),
        listOf(QUARTER, QUARTER, HALF),
        listOf(HALF, HALF),
    )
private val LEVEL_1_CLOSERS = CELLS_LEVEL_1.filter { it.last() == it.max() }

/** A seeded two-octave right-hand arpeggio (C, F or G), up and back in quarters ending on a dotted half. */
internal fun arpeggioCheck(seed: Long): Passage {
    val notes = ARPEGGIO_SHAPES[Random(seed).nextInt(ARPEGGIO_SHAPES.size)]
    val steps =
        notes.mapIndexed { index, midi ->
            val length = if (index == notes.lastIndex) DOTTED_HALF else QUARTER
            Step(index * QUARTER, setOf(ScoreNote(MidiNote(midi), length)))
        }
    return Passage(
        id = SkillChecks.idOf(Skills.C_ARPEGGIO.id, seed.toString()),
        title = "Play an arpeggio over two octaves",
        steps = steps,
        timeSignature = FOUR_FOUR,
        tempoBpm = Tunables.SIGHT_TEMPO_BPM,
        rights = exerciseRights("a two-octave arpeggio"),
        keySignature = KeySignature.C,
        skills = setOf(Skills.C_ARPEGGIO.id),
    )
}

/** A seeded four-bar right-hand walk in D (C#4-B4) from D4 to D4 using level 2's steps/thirds and level 1's cells. */
internal fun keyOfDCheck(seed: Long): Passage {
    val random = Random(seed)
    val lengths =
        (0 until Tunables.SIGHT_BARS).flatMap { bar ->
            val pool = if (bar == Tunables.SIGHT_BARS - 1) LEVEL_1_CLOSERS else CELLS_LEVEL_1
            pool.random(random)
        }
    var position = D_INDEX
    var onset = 0
    val steps =
        lengths.mapIndexed { index, length ->
            if (index != 0) {
                val remaining = lengths.lastIndex - index
                position =
                    KEY_OF_D_KEYS.indices
                        .filter { abs(it - position) <= MAX_SKIP && abs(it - D_INDEX) <= remaining * MAX_SKIP }
                        .random(random)
            }
            Step(onset, setOf(ScoreNote(MidiNote(KEY_OF_D_KEYS[position]), length))).also { onset += length }
        }
    return Passage(
        id = SkillChecks.idOf(Skills.KEY_OF_D.id, seed.toString()),
        title = "Read in the key of D",
        steps = steps,
        timeSignature = FOUR_FOUR,
        tempoBpm = Tunables.SIGHT_TEMPO_BPM,
        rights = exerciseRights("reading in the key of D"),
        keySignature = KeySignature(D_SHARPS),
        skills = setOf(Skills.KEY_OF_D.id),
    )
}

/** Tries consecutive key-of-D phrase seeds up to the configured limit until both C#4 and F#4 appear. */
internal fun firstKeyOfDPhrase(
    seed: Long,
    generate: (Long) -> Passage,
): Passage? =
    (0 until Tunables.SKILL_CHECK_SEED_TRIES).firstNotNullOfOrNull { offset ->
        generate(seed + offset).takeIf { phrase ->
            val pitches = phrase.steps.flatMapTo(mutableSetOf()) { step -> step.notes.map { it.pitch.number } }
            C_SHARP_4 in pitches && F_SHARP_4 in pitches
        }
    }
