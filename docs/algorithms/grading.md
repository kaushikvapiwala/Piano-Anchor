# Grading

`Grader` (in `:engine`, package `grading`) turns a completed wait-mode run into an `Attempt`: its counts, an
accuracy, a band and the run's match events. `AttemptRepositoryPort` stores attempts; the Results screen reads them.

## Accuracy
accuracy = steps / (steps + wrong notes + incomplete chords)

`steps` is the passage's step count. In wait mode the matcher moves on only after a step was played, so a
completed run played every step correctly exactly once; the errors are everything else the learner pressed on the
way. A run without errors scores 1.0, and every slip lowers the score a little less than the one before, so one
wrong note costs more on a short passage than on a long one. The score never reaches 0.

Wrong notes and incomplete chords weigh the same: both are a moment where the hands did something other than the
music asked.

## Bands
The band names the result for the learner: `CLEAN` from `BAND_CLEAN_MIN_ACCURACY`, `GOOD` from
`BAND_GOOD_MIN_ACCURACY`, `KEEP_PRACTISING` below. An accuracy exactly at a threshold gets the higher band.

### Tap band
`TapJudge` grades pitch-free tap and tap-and-hold runs (`docs/algorithms/tempo-judge.md`, "Tap runs") directly to a
`Band`:
- `CLEAN`: every expected onset is `OnTime`, there are no `ExtraTap`s, and (for tap-and-hold) every step has a release
  marked `ok = true`.
- `GOOD`: no onset is `Missed`, at least `TAP_GOOD_ON_TIME_FRACTION` (0.85) of expected onsets are `OnTime`, and there
  are at most `TAP_GOOD_MAX_EXTRAS` (2) extra taps.
- `KEEP_PRACTISING`: otherwise.

Tap and tap-and-hold attempts (`RunMode.TAP`, `RunMode.TAP_HOLD`) are kept out of pitched history (`cleanTempos`,
wait-mode passes and skill reviews) while still counting toward `lastPlayed` and practice days.

## Strictness
The learner's strictness (Settings: Gentle, Standard or Strict, default Standard) maps to a `StrictnessProfile` with the
timing tolerance, its beat fraction and the two band thresholds. `Grader`, `TempoJudge` and `PerformanceAnalyser` take
the profile and default to Standard, which is the tunables above, so existing callers behave as before.

| Preset | Timing tolerance | Beat fraction | Clean from | Good from |
|---|---|---|---|---|
| Gentle | 90 ms | 0.1875 | 0.90 | 0.75 |
| Standard | 60 ms | 0.125 | 0.95 | 0.80 |
| Strict | 40 ms | 0.083 | 0.98 | 0.90 |

The analyser's early and late findings use the same tolerance; its hesitation, mistouch and note-length thresholds stay
fixed, so strictness is about timing and slips, not about what counts as a mistake. `PracticeViewModel` reads the
setting when a run starts and grades and judges that run with it; a changed setting applies to the next run. Stored
bands are never regraded. `ResultsViewModel` reads the setting on each load (Standard when it can't be read) and
analyses the run, and picks its loop bars, with it; so Results and loop offers use the learner's strictness.

## Building an attempt
`Grader.attempt` counts `WrongNote` and `ChordIncomplete` in the run's events, takes the duration from the first
NoteOn (`startedAtNanos`) to `PassageComplete`, and rebases every event's timestamp so the first NoteOn is 0. The
events must end with `PassageComplete`: only completed runs are graded and stored, abandoned ones are dropped.

Events are kept with their relative timestamps so later analysis (a timing ribbon, hesitations) can use them
without a new recording.

## Timed accuracy
A tempo run is graded from the played notes, not from matcher events: `Grader.timedAttempt` runs the performance
analyser against the rung's tempo, with tick 0 at time 0 (the take is rebased to the written time of tick 0).

accuracy = score notes without a finding / (score notes + extra notes + mistouches)

Every finding on a score note (wrong, missed, octave, incomplete chord, early, late, hesitation, too short or long)
spoils that note. An extra or brushed key is not a fault of any score note, so it only enlarges the denominator
instead of also spoiling the note it sits next to. The bands use the same thresholds as wait mode. The attempt's wrong
notes count wrong, octave, extra and mistouch findings; incomplete chords count chord findings; it keeps no match
events, but stores its tempo and the played notes. Wait mode also stores its played notes, rebased to the first
NoteOn, with no tempo.

Wait mode itself has no tempo, so it still grades by pitch alone.

## Results summaries
`ResultsSummary.of` turns an attempt and its analysis into the Results tiles. A timed attempt is analysed against its
tempo with tick 0 at time 0; a wait-mode attempt with played notes is analysed untimed; an attempt stored before played
notes were kept is not analysed and shows pitch only.

- Pitch: timed runs count score notes without a wrong, missed, octave or incomplete-chord finding; wait mode counts
  steps, all correct. The detail line agrees with the value: wrong notes (wrong and octave findings, per score note),
  missed notes, and incomplete chords (per step) for a timed run; the attempt's own counts for wait mode.
- A timed attempt is always analysed, even with no played notes (every note is then missed). Only a wait-mode attempt
  without played notes is skipped.
- Timing (timed only, and only when some note had its exact pitch; otherwise the tile is blank): the mean absolute onset deviation over exact-pitch matches in whole milliseconds; off the beat
  when any early or late finding exists. The worst note is the early or late finding with the largest deviation.
- Note length (timed only, blank like Timing without an exact-pitch note): the share of exact-pitch matches without a too-short or too-long finding. The worst note is
  the finding furthest from the written length, as held over written when long and written over held when short.
- Hesitation: the number of hesitation findings. The longest pause is the largest gap before the step of those
  findings, with the note it came before, rounded once to the nearest millisecond; it is unknown when the previous step had no matched note.

## Results in words
`ResultsWordsRule.of` picks what Results say first, as keys; the screen holds the sentences. Every observation that
applies is collected in this order and the first two are kept:

1. Started late or early (timed runs): the median signed onset deviation of the exact-pitch notes is at least
   `RESULTS_SHIFT_BEATS` (0.5) beats, one beat being 60 000 / tempo ms. The sign says late or early; a late start
   names its shift rounded to the nearest half beat.
2. Wrong notes: wrong, missed and incomplete-chord counts add up to more than zero.
3. Notes short or long: the share held right is under `RESULTS_HELD_RIGHT_MIN_PERCENT` (70); the worst length
   finding's kind picks which.
4. Off the beat: some note was early or late, unless the run already started early or late.
5. Paused: at least one hesitation, named by the note it came before.
6. Clean: nothing applies, or the band is CLEAN; shown alone.

Wait mode has no tempo, so it can only say wrong notes, paused or clean. One tip follows the first observation:
started early or late, wait for the count-in; wrong notes, slow down; short, hold the full clicks; long, let go
sooner; off the beat, listen to the click; paused, play that spot slowly; clean, no tip (the Next button offers the next tempo). Both
thresholds are starting values to tune from dogfood. The number tiles sit behind a collapsed "Details".

On a lead sheet the left hand's chord misfits count as wrong notes and each chord span with no chord tone as an incomplete chord, so a clean melody with an empty span is not CLEAN (`docs/algorithms/chord-fit.md`).
