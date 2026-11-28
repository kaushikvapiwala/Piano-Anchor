# Bar heat

Where in a piece the learner keeps slipping, not just in the run on screen. Results show it behind Details as the
passage's staff with each bar tinted (`docs/ui/living-studio.md`, Results screen). Code: `BarHeat` in
`engine/src/commonMain/kotlin/pianoanchor/engine/guidance/BarHeat.kt`. Thresholds and the run count are
`BAR_HEAT_*` in `Tunables.kt`.

## Input

The passage's newest full runs (`AttemptRepositoryPort.recent`, spot-loop runs excluded by the port), at most
`BAR_HEAT_RUNS`. Every mode and tempo rung counts. Each run is analysed with `WeakSpot.analyse` under the learner's
current strictness (latency corrected); a run with no analysis (an old wait-mode run without played notes) is skipped.
No analysed run means no heat. Results shows it only for a practice run (not a perform take) of a piece (not a
sight-reading exercise) over the whole passage (not a spot loop): `BarHeat.shownFor`.

## Rate

Every finding of an analysis counts one slip, whatever its kind (wrong, missed, extra, timing, length, hesitation).
Its bar is the bar of its score step. Per run a bar's rate is slips divided by the score notes of the steps that start
in it, so a three-note chord with one note left out is 1/3. The bar's rate is the mean over the analysed runs. A bar
with no score notes has rate 0.

## Levels and the worst bar

Below the "some" rate a bar is NONE (everyday noise), from it SOME, from the "many" rate MANY. The worst bar is the
highest rate among bars at SOME or MANY, the earliest on a tie, or none when every bar is NONE. The thresholds are
starting values, to be tuned with dogfood data.

## Left out on purpose

The spot loop still comes from this run alone (`WeakSpot.find`). Heat is computed when Results open and never stored.
It is not shown for perform takes, sight-reading exercises or runs of a loop, and Results work without it when the
recent runs can't be read.
