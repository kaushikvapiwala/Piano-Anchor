package pianoanchor.engine.sight

import pianoanchor.core.model.KeySignature
import pianoanchor.core.model.MidiNote
import pianoanchor.core.model.Passage
import pianoanchor.core.model.PedalSpan
import pianoanchor.core.model.ScoreNote
import pianoanchor.core.model.Step
import pianoanchor.core.model.TICKS_PER_QUARTER
import pianoanchor.engine.Tunables
import pianoanchor.engine.content.FOUR_FOUR
import pianoanchor.engine.content.SIX_EIGHT
import pianoanchor.engine.content.THREE_FOUR
import pianoanchor.engine.content.exerciseRights
import kotlin.math.abs
import kotlin.random.Random

private const val ID_PARTS = 3
private const val LEFT_HAND_LEVEL = 4
private const val TURNS_LEVEL = 5
private const val THREE_FOUR_LEVEL = 6
private const val HELD_LEVEL = 7
private const val CHORD_LEVEL = 8

/**
 * Mixed into a level 13 seed to pick its base level, so the pick is not the base exercise's own first random draw
 * (which chooses bar 2's chord and would then always agree with the pick).
 */
private const val PEDAL_PICK_SALT = 0x5EED_13L
private const val SKIPS_FROM_LEVEL = 2
private const val OCTAVE = 12
private const val DOTTED_HALF_QUARTERS = 3
private const val WHOLE_QUARTERS = 4
private const val MAX_STEP = 1
private const val MAX_SKIP = 2
private const val FIRST_CHORD_BAR = 0
private const val EIGHTH_LEVEL = 9
private const val DOTTED_QUARTER_LEVEL = 10
private const val DOTTED_QUARTER_EIGHTHS = 3
private const val G_POSITION_LEVEL = 11
private const val G_CHORDS_LEVEL = 12
private const val D7_BAR = 2
private const val PEDAL_LEVEL = 13
private const val SCALE_LEVEL = 14
private const val SHIFT_LEVEL = 15
private const val WALTZ_LEVEL = 16
private const val SIX_EIGHT_LEVEL = 17
private const val LEAD_SHEET_LEVEL = 18
private const val DOUBLED_LEVEL = 19
private const val BROKEN_CHORD_LEVEL = 20
private const val OTHER_KEYS_LEVEL = 21
private const val MINOR_KEYS_LEVEL = 22
private const val ARTICULATED_LEVEL = 23

/** The eight white keys C4 to C5 that level 14 walks along, and the first index above G4 (the A). */
private val C_SCALE_KEYS = listOf(60, 62, 64, 65, 67, 69, 71, 72)
private val SCALE_INDICES = C_SCALE_KEYS.indices
private const val FIRST_ABOVE_G = 5

private const val QUARTER = TICKS_PER_QUARTER
private const val HALF = 2 * TICKS_PER_QUARTER
private const val DOTTED_HALF = DOTTED_HALF_QUARTERS * TICKS_PER_QUARTER
private const val WHOLE = WHOLE_QUARTERS * TICKS_PER_QUARTER
private const val EIGHTH = TICKS_PER_QUARTER / 2
private const val DOTTED_QUARTER = DOTTED_QUARTER_EIGHTHS * EIGHTH

/** The five white keys of a hand position, as semitones above its first key (a C position and a G position agree). */
private val POSITION_STEPS = listOf(0, 2, 4, 5, 7)
private val NOTE_INDICES = POSITION_STEPS.indices

/** The first and last note of the walk: right hand in C position, left hand (level 4), right hand in G position. */
private const val C4_TONIC = 60
private const val C3_TONIC = 48
private const val G4_TONIC = 67

private fun position(tonic: Int) = POSITION_STEPS.map { tonic + it }

/** A negative length is a rest. Each cell fills one bar. */
private val CELLS_LEVEL_1 =
    listOf(
        listOf(QUARTER, QUARTER, QUARTER, QUARTER),
        listOf(HALF, QUARTER, QUARTER),
        listOf(QUARTER, QUARTER, HALF),
        listOf(HALF, HALF),
    )
private val CELLS_LEVEL_3 =
    CELLS_LEVEL_1 +
        listOf(
            listOf(WHOLE),
            listOf(QUARTER, QUARTER, QUARTER, -QUARTER),
            listOf(HALF, QUARTER, -QUARTER),
        )

/** Level 3 values with additional quarter rests before another note in the same bar. */
private val REST_CHECK_CELLS =
    CELLS_LEVEL_3 +
        listOf(
            listOf(-QUARTER, QUARTER, QUARTER, QUARTER),
            listOf(QUARTER, -QUARTER, QUARTER, QUARTER),
            listOf(QUARTER, QUARTER, -QUARTER, QUARTER),
            listOf(-QUARTER, HALF, QUARTER),
            listOf(-QUARTER, QUARTER, HALF),
            listOf(HALF, -QUARTER, QUARTER),
            listOf(QUARTER, -QUARTER, HALF),
        )

/** Level 9 adds beamed eighth pairs, each pair filling one beat. */
private val CELLS_LEVEL_9 =
    CELLS_LEVEL_3 +
        listOf(
            listOf(EIGHTH, EIGHTH, QUARTER, QUARTER, QUARTER),
            listOf(QUARTER, QUARTER, EIGHTH, EIGHTH, QUARTER),
            listOf(QUARTER, EIGHTH, EIGHTH, HALF),
            listOf(EIGHTH, EIGHTH, EIGHTH, EIGHTH, HALF),
        )

/** Level 10 adds the dotted quarter followed by an eighth. */
private val CELLS_LEVEL_10 =
    CELLS_LEVEL_9 +
        listOf(
            listOf(DOTTED_QUARTER, EIGHTH, QUARTER, QUARTER),
            listOf(DOTTED_QUARTER, EIGHTH, HALF),
            listOf(QUARTER, DOTTED_QUARTER, EIGHTH, QUARTER),
        )
private val CELLS_THREE_FOUR =
    listOf(
        listOf(QUARTER, QUARTER, QUARTER),
        listOf(HALF, QUARTER),
        listOf(QUARTER, HALF),
        listOf(DOTTED_HALF),
        listOf(QUARTER, QUARTER, -QUARTER),
    )

/** The left-hand triads of level 8 as note numbers, near C3. */
private val C_TRIAD = listOf(48, 52, 55)
private val F_TRIAD = listOf(48, 53, 57)
private val G_TRIAD = listOf(47, 50, 55)
private val MIDDLE_CHORDS = listOf(F_TRIAD, G_TRIAD)

/** The left-hand G chord and the D7 shortcut of level 12 as note numbers, and the right-hand tones each offers. */
private val G_POSITION_G_CHORD = listOf(43, 47, 50)
private val D7_SHORTCUT = listOf(42, 48, 50)
private val G_CHORD_TONES = setOf(7, 11, 2)
private val D7_TONES = setOf(9, 0, 2)

/**
 * Level 16's waltz bass chords: the root on beat 1, then the upper notes twice (G2 B2 D3; D3 C3 F#3 for D7), all
 * below middle C so the engraving keeps them on the bass staff.
 */
private const val G_WALTZ_ROOT = 43
private val G_WALTZ_UPPER = listOf(47, 50)
private const val D7_WALTZ_ROOT = 50
private val D7_WALTZ_UPPER = listOf(48, 54)

/** Level 16's rhythm cells: level 6's 3/4 cells without the rest. */
private val CELLS_WALTZ = CELLS_THREE_FOUR.filter { cell -> cell.none { it < 0 } }

/** Level 17's cells in 6/8 (a quarter is 960 ticks, a bar 2880). Only the two long ones may close the phrase. */
private val CELLS_SIX_EIGHT =
    listOf(
        listOf(DOTTED_QUARTER, DOTTED_QUARTER),
        listOf(QUARTER, EIGHTH, DOTTED_QUARTER),
        listOf(DOTTED_QUARTER, QUARTER, EIGHTH),
        listOf(QUARTER, EIGHTH, QUARTER, EIGHTH),
        listOf(DOTTED_HALF),
    )
private val SIX_EIGHT_CLOSERS = listOf(CELLS_SIX_EIGHT[0], CELLS_SIX_EIGHT[4])

/** The held left-hand notes of level 7. */
private val HELD_NOTES = listOf(48, 55)

/** One note to place: when, how long, in which bar, and whether it is on beat 1. */
private class Slot(
    val onset: Int,
    val length: Int,
    val bar: Int,
    val first: Boolean,
)

private fun cells(level: Int) =
    when (level) {
        1, 2 -> CELLS_LEVEL_1
        THREE_FOUR_LEVEL -> CELLS_THREE_FOUR
        EIGHTH_LEVEL -> CELLS_LEVEL_9
        DOTTED_QUARTER_LEVEL, G_POSITION_LEVEL, G_CHORDS_LEVEL -> CELLS_LEVEL_10
        else -> CELLS_LEVEL_3
    }

/**
 * Fills each bar from a rhythm cell; the last bar takes one of [closers] (by default the cells with no rest whose last
 * note is their longest).
 */
private fun slots(
    barTicks: Int,
    random: Random,
    rhythmCells: List<List<Int>>,
    closers: List<List<Int>> = rhythmCells.filter { cell -> cell.none { it < 0 } && cell.last() == cell.max() },
): List<Slot> =
    (0 until Tunables.SIGHT_BARS).flatMap { bar ->
        val pool =
            if (bar == Tunables.SIGHT_BARS - 1) {
                closers
            } else {
                rhythmCells
            }
        var onset = bar * barTicks
        pool
            .random(random)
            .map { length ->
                Slot(onset, length, bar, onset == bar * barTicks).also { onset += abs(length) }
            }.filter { it.length > 0 }
    }

/**
 * Level 14: the right hand walks the white keys C4 to C5 by steps and skips of a third (never the same key twice), in
 * quarters and halves with no rests, from C4 or C5 to C4 or C5, and climbs past G4 at least once.
 */
private fun scaleRun(seed: Long): Passage {
    val random = Random(seed)
    // Level 14 uses level 1's rhythm cells: quarters and halves, no rests.
    val slots = slots(FOUR_FOUR.barTicks, random, CELLS_LEVEL_1)
    val indices = scaleWalk(slots.size, random)
    return Passage(
        id = SightReadingGenerator.idOf(SCALE_LEVEL, seed),
        title = "Sight-reading level $SCALE_LEVEL",
        steps =
            slots.zip(indices).map { (slot, index) ->
                Step(slot.onset, setOf(ScoreNote(MidiNote(C_SCALE_KEYS[index]), slot.length)))
            },
        timeSignature = FOUR_FOUR,
        tempoBpm = Tunables.SIGHT_TEMPO_BPM,
        rights = exerciseRights("sight-reading"),
    )
}

/**
 * Key indices (0..7) for [count] notes: the first and last on a C (0 or 7), each next one or two keys from the one
 * before, at least one above the G. Backtracks out of dead ends.
 */
private fun scaleWalk(
    count: Int,
    random: Random,
): List<Int> {
    val edges = listOf(0, SCALE_INDICES.last)

    fun extend(path: List<Int>): List<Int> =
        if (path.size == count) {
            path.takeIf { p -> p.last() in edges && p.any { it >= FIRST_ABOVE_G } }.orEmpty()
        } else {
            SCALE_INDICES
                .filter { if (path.isEmpty()) it in edges else abs(it - path.last()) in 1..MAX_SKIP }
                .shuffled(random)
                .asSequence()
                .map { extend(path + it) }
                .firstOrNull { it.isNotEmpty() } ?: emptyList()
        }
    return extend(emptyList())
}

/**
 * Level 15: the right hand walks C4 D4 E4 F4 G4 for two bars (from C4, bar 2 closing on a half note or longer, so the
 * hand shifts on a long note), then G4 A4 B4 C5 D5 for two (from G4 to G4, bar 4 closing on its longest note), by steps
 * and skips of a third, in level 1's quarters and halves with no rests. Uses its own [Random], so no other level moves.
 */
private fun shifted(seed: Long): Passage {
    val random = Random(seed)
    val halfBars = Tunables.SIGHT_BARS / 2
    val lengths =
        (0 until Tunables.SIGHT_BARS).map { bar ->
            val closing = bar == halfBars - 1 || bar == Tunables.SIGHT_BARS - 1
            // bar 2 must end on a half note or longer, bar 4 on its longest note
            val pool =
                when {
                    bar == halfBars - 1 -> CELLS_LEVEL_1.filter { it.last() >= HALF }
                    closing -> CELLS_LEVEL_1.filter { it.last() == it.max() }
                    else -> CELLS_LEVEL_1
                }
            pool.random(random)
        }
    val firstHalf = lengths.take(halfBars).flatten()
    val secondHalf = lengths.drop(halfBars).flatten()
    val keys =
        shiftWalk(firstHalf.size, endsOnTonic = false, random).map { position(C4_TONIC)[it] } +
            shiftWalk(secondHalf.size, endsOnTonic = true, random).map { position(G4_TONIC)[it] }
    var onset = 0
    val steps =
        (firstHalf + secondHalf).zip(keys).map { (length, key) ->
            Step(onset, setOf(ScoreNote(MidiNote(key), length))).also { onset += length }
        }
    return Passage(
        id = SightReadingGenerator.idOf(SHIFT_LEVEL, seed),
        title = "Sight-reading level $SHIFT_LEVEL",
        steps = steps,
        timeSignature = FOUR_FOUR,
        tempoBpm = Tunables.SIGHT_TEMPO_BPM,
        rights = exerciseRights("sight-reading"),
    )
}

/**
 * Key indices (0..4) for [count] notes of one hand position: the first on the tonic, each next within a skip of a third
 * of the one before (it may stay put), and the last on the tonic when [endsOnTonic]. Backtracks out of dead ends.
 */
private fun shiftWalk(
    count: Int,
    endsOnTonic: Boolean,
    random: Random,
): List<Int> {
    fun extend(path: List<Int>): List<Int> =
        if (path.size == count) {
            path.takeIf { !endsOnTonic || it.last() == 0 }.orEmpty()
        } else {
            NOTE_INDICES
                .filter { if (path.isEmpty()) it == 0 else abs(it - path.last()) <= MAX_SKIP }
                .shuffled(random)
                .asSequence()
                .map { extend(path + it) }
                .firstOrNull { it.isNotEmpty() } ?: emptyList()
        }
    return extend(emptyList())
}

/** The first and last bar are on the tonic. */
private fun isEdge(bar: Int) = bar == FIRST_CHORD_BAR || bar == Tunables.SIGHT_BARS - 1

/** The six left-hand notes of one waltz bar starting at [start]: the root, then the upper notes on beats 2 and 3. */
private fun waltzBar(
    start: Int,
    d7: Boolean,
): List<Pair<Int, ScoreNote>> {
    val root = if (d7) D7_WALTZ_ROOT else G_WALTZ_ROOT
    val upper = if (d7) D7_WALTZ_UPPER else G_WALTZ_UPPER
    val chord = listOf(0 to listOf(root), 1 to upper, 2 to upper)
    return chord.flatMap { (beat, keys) -> keys.map { start + beat * QUARTER to ScoreNote(MidiNote(it), QUARTER) } }
}

/**
 * The first key of the position that plays the tune in [bar], which is also the note the walk starts and ends on:
 * level 4 is left (C3); 5 and 6 alternate, starting right (C4); 11, 12 and 16 are right hand in G position (G4);
 * the rest right (C4).
 */
private fun tonic(
    level: Int,
    bar: Int,
) = when {
    level == LEFT_HAND_LEVEL -> C3_TONIC
    level == TURNS_LEVEL || level == THREE_FOUR_LEVEL -> if (bar % 2 == 0) C4_TONIC else C3_TONIC
    level >= G_POSITION_LEVEL -> G4_TONIC
    else -> C4_TONIC
}

private const val ID_NAME = "sight"

/** Draws sight-reading exercises (`docs/algorithms/sight-reading.md`). Pure over a seeded [Random]. */
public object SightReadingGenerator {
    /** What every exercise id starts with: "sight:". */
    public const val ID_PREFIX: String = "$ID_NAME:"

    /**
     * The exercise for [level] (1..23) and [seed]: id "sight:<level>:<seed>", SIGHT_BARS bars, rights ORIGINAL,
     * skills empty, piece false. Level 13 is, per seed, level 8's or level 12's exercise with one pedal span per bar;
     * level 14 is right hand only over the whole octave C4 to C5 in C; level 15 shifts from C position to G position;
     * level 16 is a G position tune in 3/4 over a waltz bass; level 17 is a C position tune in 6/8; level 18 is
     * level 8's tune as a lead sheet with a free left hand; level 19 doubles level 2's tune two octaves below; level 20
     * plays right-hand broken chords over held bass roots; level 21 reads D or B-flat position; level 22 reads E minor
     * or D minor with the raised seventh; level 23 is a G-position 3/4 tune with slurs and staccato; every other level
     * has no pedal marks. Same inputs give an equal [Passage]. Throws [IllegalArgumentException] for a level outside
     * 1..23.
     */
    public fun passage(
        level: Int,
        seed: Long,
    ): Passage {
        require(level in 1..SightLevels.all.size) { "sight level must be in 1..${SightLevels.all.size}, was $level" }
        return when (level) {
            PEDAL_LEVEL -> pedalled(seed)
            SCALE_LEVEL -> scaleRun(seed)
            SHIFT_LEVEL -> shifted(seed)
            WALTZ_LEVEL -> waltzed(seed)
            SIX_EIGHT_LEVEL -> sixEight(seed)
            LEAD_SHEET_LEVEL -> leadSheet(seed)
            DOUBLED_LEVEL -> doubled(seed)
            BROKEN_CHORD_LEVEL -> brokenChords(seed)
            OTHER_KEYS_LEVEL -> otherKeys(seed)
            MINOR_KEYS_LEVEL -> minorKeys(seed)
            ARTICULATED_LEVEL -> articulated(seed)
            else -> drawn(level, seed)
        }
    }

    /** Level-three material with an expanded pool of quarter-rest rhythm cells. */
    internal fun restCheck(seed: Long): Passage = drawn(Tunables.SKILL_CHECK_REST_SIGHT_LEVEL, seed, REST_CHECK_CELLS)

    /** Levels 1 to 12: a walk along a hand position (or two) with the chords and rhythm cells of the level. */
    private fun drawn(
        level: Int,
        seed: Long,
        rhythmCells: List<List<Int>> = cells(level),
    ): Passage {
        val random = Random(seed)
        val signature = if (level == THREE_FOUR_LEVEL) THREE_FOUR else FOUR_FOUR
        val held = heldNotes(level, random)
        val slots = slots(signature.barTicks, random, rhythmCells)
        val chordClasses =
            when (level) {
                CHORD_LEVEL -> held.map { chord -> chord.map { it % OCTAVE }.toSet() }
                G_CHORDS_LEVEL -> held.map { chord -> if (chord == D7_SHORTCUT) D7_TONES else G_CHORD_TONES }
                else -> emptyList()
            }
        val indices = walk(level, slots, chordClasses, if (level == 1) MAX_STEP else MAX_SKIP, random)
        val steps =
            slots.zip(indices).map { (slot, index) ->
                val notes = mutableSetOf(ScoreNote(MidiNote(position(tonic(level, slot.bar))[index]), slot.length))
                if (slot.first && held.isNotEmpty()) {
                    held[slot.bar].forEach { notes += ScoreNote(MidiNote(it), signature.barTicks) }
                }
                Step(slot.onset, notes)
            }
        return Passage(
            id = idOf(level, seed),
            title = "Sight-reading level $level",
            steps = steps,
            timeSignature = signature,
            tempoBpm = Tunables.SIGHT_TEMPO_BPM,
            rights = exerciseRights("sight-reading"),
            keySignature = if (level >= G_POSITION_LEVEL) KeySignature.G else KeySignature.C,
        )
    }

    /**
     * Level 16: a G position tune (G4 to D5) in 3/4 with level 12's walk rules (beat 1 of each bar a tone of that
     * bar's chord, G then G or D7, D7, G), over a waltz bass: the root on beat 1, the upper chord notes on beats 2 and
     * 3. Uses its own [Random], so no other level moves.
     */
    private fun waltzed(seed: Long): Passage {
        val random = Random(seed)
        val bar = THREE_FOUR.barTicks
        val chords = heldNotes(G_CHORDS_LEVEL, random).map { it == D7_SHORTCUT }
        val slots = slots(bar, random, CELLS_WALTZ)
        val chordClasses = chords.map { if (it) D7_TONES else G_CHORD_TONES }
        val indices = walk(WALTZ_LEVEL, slots, chordClasses, MAX_SKIP, random)
        val right =
            slots.zip(indices).map { (slot, index) ->
                slot.onset to ScoreNote(MidiNote(position(G4_TONIC)[index]), slot.length)
            }
        val left = chords.withIndex().flatMap { (barIndex, d7) -> waltzBar(barIndex * bar, d7) }
        val steps =
            (right + left)
                .groupBy({ it.first }, { it.second })
                .toSortedMap()
                .map { (onset, notes) -> Step(onset, notes.toSet()) }
        return Passage(
            id = idOf(WALTZ_LEVEL, seed),
            title = "Sight-reading level $WALTZ_LEVEL",
            steps = steps,
            timeSignature = THREE_FOUR,
            tempoBpm = Tunables.SIGHT_TEMPO_BPM,
            rights = exerciseRights("sight-reading"),
            keySignature = KeySignature.G,
        )
    }

    /**
     * Level 17: a right-hand tune in 6/8 over C4 to G4 (level 2's walk: steps and skips of a third, from C4 to C4),
     * in the cells of [CELLS_SIX_EIGHT]; the last bar is a long one. Uses its own [Random], so no other level moves.
     */
    private fun sixEight(seed: Long): Passage {
        val random = Random(seed)
        val slots = slots(SIX_EIGHT.barTicks, random, CELLS_SIX_EIGHT, SIX_EIGHT_CLOSERS)
        val indices = walk(SIX_EIGHT_LEVEL, slots, emptyList(), MAX_SKIP, random)
        return Passage(
            id = idOf(SIX_EIGHT_LEVEL, seed),
            title = "Sight-reading level $SIX_EIGHT_LEVEL",
            steps =
                slots.zip(indices).map { (slot, index) ->
                    Step(slot.onset, setOf(ScoreNote(MidiNote(position(C4_TONIC)[index]), slot.length)))
                },
            timeSignature = SIX_EIGHT,
            tempoBpm = Tunables.SIGHT_TEMPO_BPM,
            rights = exerciseRights("sight-reading"),
        )
    }

    /** Level 13: the level 8 or 12 exercise of [seed] (a salted coin flip picks) with a pedal span per bar. */
    private fun pedalled(seed: Long): Passage {
        val base = passage(if (Random(seed xor PEDAL_PICK_SALT).nextBoolean()) CHORD_LEVEL else G_CHORDS_LEVEL, seed)
        val bar = base.timeSignature.barTicks
        return base.copy(
            id = idOf(PEDAL_LEVEL, seed),
            title = "Sight-reading level $PEDAL_LEVEL",
            pedal = List(Tunables.SIGHT_BARS) { PedalSpan(it * bar, (it + 1) * bar) },
        )
    }

    public fun idOf(
        level: Int,
        seed: Long,
    ): String = "$ID_PREFIX$level:$seed"

    /** The exercise an id names (see [parse]); null for any other id. */
    public fun fromId(id: String): Passage? = parse(id)?.let { (level, seed) -> passage(level, seed) }

    /** level and seed of a "sight:<level>:<seed>" id; null for any other id. */
    public fun parse(id: String): Pair<Int, Long>? {
        val parts = id.split(':')
        val level = parts.getOrNull(1)?.toIntOrNull()?.takeIf { it in 1..SightLevels.all.size }
        val seed = parts.getOrNull(2)?.toLongOrNull()
        val sight = parts.size == ID_PARTS && parts[0] == ID_NAME
        return if (sight && level != null && seed != null) level to seed else null
    }

    /** The left-hand notes held through each bar at levels 7 (one note), 8 and 12 (a chord); empty otherwise. */
    private fun heldNotes(
        level: Int,
        random: Random,
    ): List<List<Int>> =
        when (level) {
            HELD_LEVEL -> {
                List(
                    Tunables.SIGHT_BARS,
                ) { bar -> listOf(if (isEdge(bar)) HELD_NOTES[0] else HELD_NOTES.random(random)) }
            }

            CHORD_LEVEL -> {
                List(
                    Tunables.SIGHT_BARS,
                ) { bar -> if (isEdge(bar)) C_TRIAD else MIDDLE_CHORDS.random(random) }
            }

            G_CHORDS_LEVEL -> {
                List(Tunables.SIGHT_BARS) { bar ->
                    when {
                        isEdge(bar) -> G_POSITION_G_CHORD
                        bar == D7_BAR -> D7_SHORTCUT
                        else -> listOf(G_POSITION_G_CHORD, D7_SHORTCUT).random(random)
                    }
                }
            }

            else -> {
                emptyList()
            }
        }

    /**
     * The key index (0..4) of every slot: a random walk from the tonic by the allowed jumps (it may stay put) that
     * ends on the tonic and, when [chordClasses] is given, puts each bar's beat-1 note in that bar's chord. Backtracks
     * out of dead ends.
     */
    private fun walk(
        level: Int,
        slots: List<Slot>,
        chordClasses: List<Set<Int>>,
        maxJump: Int,
        random: Random,
    ): List<Int> {
        fun fits(
            slot: Int,
            index: Int,
        ): Boolean {
            val s = slots[slot]
            val edgeOnTonic = (slot != 0 && slot != slots.lastIndex) || index == 0
            return edgeOnTonic &&
                (
                    !s.first || chordClasses.isEmpty() ||
                        position(tonic(level, s.bar))[index] % OCTAVE in chordClasses[s.bar]
                )
        }

        fun extend(path: List<Int>): List<Int> =
            if (path.size == slots.size) {
                path
            } else {
                NOTE_INDICES
                    .filter { path.isEmpty() || abs(it - path.last()) <= maxJump }
                    .filter { fits(path.size, it) }
                    .shuffled(random)
                    .asSequence()
                    .map { extend(path + it) }
                    .firstOrNull { it.isNotEmpty() } ?: emptyList()
            }
        return extend(emptyList())
    }
}

/** Level seven with the written bass note repeated on each beat. */
internal fun pulseCheck(seed: Long): Passage {
    val source = SightReadingGenerator.passage(HELD_LEVEL, seed)
    val barTicks = source.timeSignature.barTicks
    val bass =
        source.steps.filter { it.onsetTicks % barTicks == 0 }.flatMap { step ->
            val bassNote = step.notes.minBy { it.pitch.number }.copy(lengthTicks = TICKS_PER_QUARTER)
            (0 until barTicks step TICKS_PER_QUARTER).map { Step(step.onsetTicks + it, setOf(bassNote)) }
        }
    val right =
        source.steps.map { step ->
            if (step.onsetTicks % barTicks ==
                0
            ) {
                Step(step.onsetTicks, step.notes - step.notes.minBy { it.pitch.number })
            } else {
                step
            }
        }
    val steps =
        (bass + right).groupBy { it.onsetTicks }.entries.sortedBy { it.key }.map { (onset, coincident) ->
            Step(onset, coincident.flatMapTo(mutableSetOf()) { it.notes })
        }
    return source.copy(steps = steps)
}
