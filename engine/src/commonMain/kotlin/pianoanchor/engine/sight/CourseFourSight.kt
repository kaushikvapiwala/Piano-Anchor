package pianoanchor.engine.sight

import pianoanchor.core.model.KeyMode
import pianoanchor.core.model.KeySignature
import pianoanchor.core.model.MidiNote
import pianoanchor.core.model.Passage
import pianoanchor.core.model.ScoreNote
import pianoanchor.core.model.Slur
import pianoanchor.core.model.Step
import pianoanchor.core.model.TICKS_PER_QUARTER
import pianoanchor.engine.Tunables
import pianoanchor.engine.content.FOUR_FOUR
import pianoanchor.engine.content.THREE_FOUR
import pianoanchor.engine.content.exerciseRights
import kotlin.math.abs
import kotlin.random.Random

private const val WALK_LEVEL = 2
private const val DOUBLED_LEVEL = 19
private const val BROKEN_CHORD_LEVEL = 20
private const val OTHER_KEYS_LEVEL = 21
private const val MINOR_KEYS_LEVEL = 22
private const val ARTICULATED_LEVEL = 23

private const val TWO_OCTAVES = 24
private const val D_SHIFT = 2
private const val B_FLAT_SHIFT = 10
private const val TWO_ACCIDENTALS = 2
private const val MAX_SKIP = 2
private const val BAR_THREE = 3

private const val EIGHTH = TICKS_PER_QUARTER / 2
private const val QUARTER = TICKS_PER_QUARTER
private const val HALF = 2 * TICKS_PER_QUARTER
private const val DOTTED_HALF = 3 * TICKS_PER_QUARTER

private val FIVE_INDICES = 0..4

private val BROKEN_CHORD_C = 48 to listOf(60, 64, 67, 72)
private val BROKEN_CHORD_F = 41 to listOf(65, 69, 72, 77)
private val BROKEN_CHORD_G = 43 to listOf(67, 71, 74, 79)
private val BROKEN_CHORDS = listOf(BROKEN_CHORD_C, BROKEN_CHORD_F, BROKEN_CHORD_G)

private val E_MINOR_KEYS = listOf(64, 66, 67, 69, 71)
private val D_MINOR_KEYS = listOf(62, 64, 65, 67, 69)
private const val E_MINOR_SEVENTH = 63
private const val D_MINOR_SEVENTH = 61

private val CELLS_FOUR_FOUR_SIMPLE =
    listOf(
        listOf(QUARTER, QUARTER, QUARTER, QUARTER),
        listOf(HALF, QUARTER, QUARTER),
        listOf(QUARTER, QUARTER, HALF),
        listOf(HALF, HALF),
    )

private val QQQ = listOf(QUARTER, QUARTER, QUARTER)
private val CELLS_ARTICULATED =
    listOf(
        QQQ,
        listOf(HALF, QUARTER),
        listOf(QUARTER, HALF),
        listOf(DOTTED_HALF),
    )
private val ARTICULATED_CLOSERS = CELLS_ARTICULATED.filter { it.last() == it.max() }
private val G_POSITION_KEYS = listOf(67, 69, 71, 72, 74)

/** Level 19: level 2's right-hand walk in C, with the left hand doubling every note two octaves below. */
internal fun doubled(seed: Long): Passage {
    val base = SightReadingGenerator.passage(WALK_LEVEL, seed)
    val steps =
        base.steps.map { step ->
            val right = step.notes.single()
            val left = right.copy(pitch = MidiNote(right.pitch.number - TWO_OCTAVES))
            step.copy(notes = setOf(right, left))
        }
    return base.copy(
        id = SightReadingGenerator.idOf(DOUBLED_LEVEL, seed),
        title = "Sight-reading level $DOUBLED_LEVEL",
        steps = steps,
    )
}

/**
 * Level 20: four bars of 4/4 in C; bar chords from C, F, G (first and last bar C). Each bar's right hand plays eight
 * eighths up and back down the chord over the left-hand root held as a whole note.
 */
internal fun brokenChords(seed: Long): Passage {
    val random = Random(seed)
    val barTicks = FOUR_FOUR.barTicks
    val steps =
        (0 until Tunables.SIGHT_BARS).flatMap { bar ->
            val (root, notes) =
                if (bar == 0 || bar == Tunables.SIGHT_BARS - 1) BROKEN_CHORD_C else BROKEN_CHORDS.random(random)
            val pattern = notes + notes.reversed()
            pattern.mapIndexed { index, pitch ->
                val rh = ScoreNote(MidiNote(pitch), EIGHTH)
                val barNotes = if (index == 0) setOf(ScoreNote(MidiNote(root), barTicks), rh) else setOf(rh)
                Step(bar * barTicks + index * EIGHTH, barNotes)
            }
        }
    return Passage(
        id = SightReadingGenerator.idOf(BROKEN_CHORD_LEVEL, seed),
        title = "Sight-reading level $BROKEN_CHORD_LEVEL",
        steps = steps,
        timeSignature = FOUR_FOUR,
        tempoBpm = Tunables.SIGHT_TEMPO_BPM,
        rights = exerciseRights("sight-reading"),
    )
}

/**
 * Level 21: right-hand five-finger walk in D position (even seed, two sharps) or B-flat position (odd seed, two flats),
 * using level 2's walk rules and level 1's rhythm cells.
 */
internal fun otherKeys(seed: Long): Passage {
    val even = (seed and 1L) == 0L
    val base = SightReadingGenerator.passage(WALK_LEVEL, seed)
    val shift = if (even) D_SHIFT else B_FLAT_SHIFT
    val steps =
        base.steps.map { step ->
            val note = step.notes.single()
            step.copy(notes = setOf(note.copy(pitch = MidiNote(note.pitch.number + shift))))
        }
    return base.copy(
        id = SightReadingGenerator.idOf(OTHER_KEYS_LEVEL, seed),
        title = "Sight-reading level $OTHER_KEYS_LEVEL",
        steps = steps,
        keySignature = KeySignature(if (even) TWO_ACCIDENTALS else -TWO_ACCIDENTALS),
    )
}

/**
 * Level 22: right-hand five-finger walk in E minor (even seed, raised 7th D#4) or D minor (odd seed, raised 7th C#4),
 * starting on the tonic; the last bar is the raised seventh (quarter) then the tonic (dotted half).
 */
internal fun minorKeys(seed: Long): Passage {
    val random = Random(seed)
    val even = (seed and 1L) == 0L
    val keys = if (even) E_MINOR_KEYS else D_MINOR_KEYS
    val seventh = if (even) E_MINOR_SEVENTH else D_MINOR_SEVENTH
    val barTicks = FOUR_FOUR.barTicks
    val lengths = (0 until Tunables.SIGHT_BARS - 1).flatMap { CELLS_FOUR_FOUR_SIMPLE.random(random) }
    val walkPitches = fiveKeyWalk(lengths.size, 1, random).map { keys[it] }
    var onset = 0
    val walkSteps =
        lengths.zip(walkPitches).map { (length, pitch) ->
            Step(onset, setOf(ScoreNote(MidiNote(pitch), length))).also { onset += length }
        }
    val lastBarStart = (Tunables.SIGHT_BARS - 1) * barTicks
    val closingSteps =
        listOf(
            Step(lastBarStart, setOf(ScoreNote(MidiNote(seventh), QUARTER))),
            Step(lastBarStart + QUARTER, setOf(ScoreNote(MidiNote(keys[0]), DOTTED_HALF))),
        )
    return Passage(
        id = SightReadingGenerator.idOf(MINOR_KEYS_LEVEL, seed),
        title = "Sight-reading level $MINOR_KEYS_LEVEL",
        steps = walkSteps + closingSteps,
        timeSignature = FOUR_FOUR,
        tempoBpm = Tunables.SIGHT_TEMPO_BPM,
        rights = exerciseRights("sight-reading"),
        keySignature = KeySignature(if (even) 1 else -1, KeyMode.MINOR),
    )
}

/**
 * Level 23: right-hand 3/4 tune in G (G4-D5, steps and thirds, starting and ending on G4) with slurs on odd `q q q`
 * bars (1, 3) and staccato on even `q q q` bars (2, 4), guaranteed at least one of each.
 */
internal fun articulated(seed: Long): Passage {
    val random = Random(seed)
    val barTicks = THREE_FOUR.barTicks
    val cells =
        (0 until Tunables.SIGHT_BARS)
            .map { bar ->
                (if (bar == Tunables.SIGHT_BARS - 1) ARTICULATED_CLOSERS else CELLS_ARTICULATED).random(random)
            }.toMutableList()
    if (cells[0] != QQQ && cells[2] != QQQ) cells[if (random.nextBoolean()) 0 else 2] = QQQ
    if (cells[1] != QQQ && cells[BAR_THREE] != QQQ) cells[if (random.nextBoolean()) 1 else BAR_THREE] = QQQ
    val lengths = cells.flatten()
    val indices = fiveKeyWalk(lengths.size, 0, random)
    var index = 0
    val slurs = mutableListOf<Slur>()
    val steps =
        (0 until Tunables.SIGHT_BARS).flatMap { bar ->
            val cell = cells[bar]
            val staccato = bar % 2 == 1 && cell == QQQ
            var onset = bar * barTicks
            val barSteps =
                cell.map { length ->
                    val pitch = MidiNote(G_POSITION_KEYS[indices[index++]])
                    Step(onset, setOf(ScoreNote(pitch, length, staccato))).also { onset += length }
                }
            if (bar % 2 == 0 && cell == QQQ) slurs += Slur(barSteps.first().onsetTicks, barSteps.last().onsetTicks)
            barSteps
        }
    return Passage(
        id = SightReadingGenerator.idOf(ARTICULATED_LEVEL, seed),
        title = "Sight-reading level $ARTICULATED_LEVEL",
        steps = steps,
        timeSignature = THREE_FOUR,
        tempoBpm = Tunables.SIGHT_TEMPO_BPM,
        rights = exerciseRights("sight-reading"),
        keySignature = KeySignature.G,
        slurs = slurs,
    )
}

/**
 * Key indices (0..4) for [count] notes starting on the tonic (0), moving by steps and thirds, and ending at most
 * [maxEnd]. Backtracks out of dead ends.
 */
private fun fiveKeyWalk(
    count: Int,
    maxEnd: Int,
    random: Random,
): List<Int> {
    fun extend(path: List<Int>): List<Int> =
        if (path.size == count) {
            if (path.last() <= maxEnd) path else emptyList()
        } else {
            FIVE_INDICES
                .filter { if (path.isEmpty()) it == 0 else abs(it - path.last()) <= MAX_SKIP }
                .shuffled(random)
                .asSequence()
                .map { extend(path + it) }
                .firstOrNull { it.isNotEmpty() } ?: emptyList()
        }
    return extend(emptyList())
}
