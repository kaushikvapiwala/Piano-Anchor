package pianoanchor.engine.guidance

import pianoanchor.core.model.Attempt
import pianoanchor.core.model.Passage
import pianoanchor.core.model.RunMode
import pianoanchor.core.model.StrictnessProfile
import pianoanchor.engine.Tunables
import pianoanchor.engine.sight.SightReadingGenerator

/** How many slips a bar had over the recent runs, by [BarHeatEntry.rate]. */
public enum class HeatLevel { NONE, SOME, MANY }

/** [bar] is 0-based; [rate] = mean slips per score note in that bar over the runs used. */
public data class BarHeatEntry(
    val bar: Int,
    val rate: Double,
    val level: HeatLevel,
)

/**
 * The heat of every bar of a passage: [bars] one per bar in order, over [runs] analysed runs (1..BAR_HEAT_RUNS);
 * [worstBar] (0-based) is the bar with the highest rate at SOME or MANY, the earliest on ties, null when every bar is
 * NONE.
 */
public data class BarHeatMap(
    val bars: List<BarHeatEntry>,
    val runs: Int,
    val worstBar: Int?,
)

/** Where in a passage the learner keeps slipping (`docs/algorithms/bar-heat.md`). Pure. */
public object BarHeat {
    /**
     * Whether Results shows the heat for [attempt]: a practice run (not a perform take) of a piece (not a daily
     * sight-reading exercise) over the whole passage (not a spot loop).
     */
    public fun shownFor(attempt: Attempt): Boolean =
        attempt.mode == RunMode.PRACTICE && SightReadingGenerator.parse(attempt.passageId) == null &&
            attempt.spot == null

    /** Heat of [passage] over [attempts] (newest first, at most BAR_HEAT_RUNS used); null when none has an analysis. */
    public fun of(
        passage: Passage,
        attempts: List<Attempt>,
        strictness: StrictnessProfile,
    ): BarHeatMap? {
        val barCount = passage.barCount()
        val notesPerBar = IntArray(barCount)
        passage.steps.forEachIndexed { i, step -> notesPerBar[passage.barOf(i) - 1] += step.notes.size }
        val analyses =
            attempts.take(Tunables.BAR_HEAT_RUNS).mapNotNull { WeakSpot.analyse(passage, it, strictness) }
        if (analyses.isEmpty()) return null
        val rateSums = DoubleArray(barCount)
        for (analysis in analyses) {
            val slips = IntArray(barCount)
            analysis.findings.forEach { slips[passage.barOf(it.at.stepIndex) - 1]++ }
            for (bar in 0 until barCount) {
                // A bar with no score notes (a bar of rests) has no slips and rate 0.
                if (notesPerBar[bar] > 0) rateSums[bar] += slips[bar].toDouble() / notesPerBar[bar]
            }
        }
        val bars =
            (0 until barCount).map {
                val rate = rateSums[it] / analyses.size
                BarHeatEntry(it, rate, heatLevelOf(rate))
            }
        // maxBy keeps the first of equal bars: ties go to the earliest.
        val worst = bars.filter { it.level != HeatLevel.NONE }.maxByOrNull { it.rate }
        return BarHeatMap(bars, analyses.size, worst?.bar)
    }
}

/** NONE below BAR_HEAT_SOME_RATE, SOME from it, MANY from BAR_HEAT_MANY_RATE. */
internal fun heatLevelOf(rate: Double): HeatLevel =
    when {
        rate >= Tunables.BAR_HEAT_MANY_RATE -> HeatLevel.MANY
        rate >= Tunables.BAR_HEAT_SOME_RATE -> HeatLevel.SOME
        else -> HeatLevel.NONE
    }
