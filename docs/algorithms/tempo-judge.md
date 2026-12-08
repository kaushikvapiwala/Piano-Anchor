# Tempo judge

`TempoJudge` (in `:engine`, package `matcher`) tells the learner, note by note and while they play, whether a key was
right, wrong or off time in a tempo run. It is deliberately approximate: it needs an answer within a frame, so it
looks at one note at a time and never revisits. The performance analyser grades the whole take afterwards and has the
last word; the live marks are only feedback.

## The clock
A timed run has one musical timebase (`RunTimebase` in `:engine`, package `matcher`): the count-in clicks, the backing,
the written onsets, the judge's windows and the position the screen draws all read it, so they cannot disagree. It is
anchored at the first lead-in click. The click sounds the felt pulse of the meter: a quarter in 4/4 and 3/4, a dotted
quarter in 6/8 (two a bar), accent on 1; eighth subdivision clicks are a separate option, off by default. The lead-in is
one bar, two when the pulse is below `COUNT_IN_TWO_BARS_BELOW_PULSE_BPM`. Stored tempos stay in quarter notes; the
tempo the learner sees is converted once to pulses a minute. An initial rest or pickup keeps its place in the bar.

A run at a rung's tempo puts tick 0 at `startNanos`, the beat after the count-in. The judge turns every step's written
onset into a time from that. `cursorStep(now)` is the last step whose onset has passed, clamped to the first and last
step. The run ends one beat after the last note's written end (`endNanos`).

## The rule
The judge first subtracts the piano's latency offset from the NoteOn time (`docs/algorithms/latency-calibration.md`).
A NoteOn is matched to the nearest score note that is still unjudged, has the same pitch, and whose written onset is
within half the gap to its neighbouring steps (the first and last steps use their one neighbour, a lone step one
beat). Halving the gap makes the windows of neighbouring steps meet without overlapping, so a note can belong to only
one step.

- A match within the early/late band (`TIMING_TOLERANCE_MS` or `TIMING_TOLERANCE_BEAT_FRACTION` of a beat, whichever
  is larger, the analyser's own band; the Gentle and Strict presets use their own pair, see "Strictness" in
  `docs/algorithms/grading.md`) is `Correct`; further off it is `TimingOff` with the deviation in milliseconds
  (plus late, minus early).
- No match is `Wrong`: a pitch the score doesn't ask for here, a repeat of a judged note, or a note too far from any
  step.

In a free-left-hand passage a note below the hand split is not matched to the score: it is `ChordTone` (fits the chord
sounding, or the next one within `CHORD_CLUSTER_MS`), `Neutral` (no chord yet) or `Wrong` (`docs/algorithms/chord-fit.md`).

A judged score note is never matched again, so a repeated key is `Wrong` even if it would fit.

## Keep going
A wrong note, a missed note or a note off time never stops a run. The judge only marks (a wrong key flashes grey, an
early or late note gets its tag); the cursor runs on and the run ends one beat after the last written note, whatever
was played. The analyser then grades the whole take and the attempt is saved with its slips, so the learner's hands
stay on the keys and the slips show up as findings: a practice run with slips loops its worst bars next
(`docs/algorithms/guidance.md`, "Ladder climb"). The judge keeps no list of missed notes: only the analyser knows
them. A take with no key in it at all (nobody was there) is not saved; the run arms again, and after
`TEMPO_IDLE_TAKES_BEFORE_PAUSE` such takes in a row the screen pauses ("Paused. Play any key to start.", no click) until
a key is played; that key starts the run and is not judged. A key in a take, a rung or a mode change starts the count
again.

## Why it can differ from the analyser
The analyser aligns the whole take, tolerates a drifting tempo and hesitations, treats brushed keys as mistouches and
judges note length. The judge sees none of that. A learner who is a beat late throughout is `TimingOff` on every note
live, and the analyser may read the same take differently. Both use the same tolerance so they usually agree.

The scrolling staff reads the same timebase: its position is `tickAt(frame time)`, so the note meets the play line at the instant the judge expects it.

## Tap runs
`TapJudge` (in `:engine`, package `matcher`) is the pitch-free judge for `RunMode.TAP` (`hold = false`) and `RunMode.TAP_HOLD` (`hold = true`). It reads the same `RunTimebase` and subtracts the piano's `latencyOffsetNanos` from every played timestamp before judging.

1. **Expected onsets** are the passage's steps (one tap per step, so a chord counts as one tap), placed at their written onsets on `RunTimebase`.
2. **Matching and timing band:** a NoteOn on **any key** is matched to the nearest unjudged step whose written onset is within half the gap to its neighbouring steps (a lone step uses one beat either side). Inside the tempo judge's timing band (`TIMING_TOLERANCE_MS` or `TIMING_TOLERANCE_BEAT_FRACTION` of a beat, whichever is larger, with strictness presets applied) the tap is `OnTime`; outside it is `Early` or `Late` with the signed millisecond deviation (`+` late, `-` early).
3. **Clusters and extras:** other keys pressed within `CHORD_CLUSTER_MS` of a matched tap belong to the same tap (e.g. a learner pressing two keys together) and are ignored rather than treated as extras. A NoteOn that matches no unjudged step (during a rest, a second tap past the cluster window for an already judged step, or outside every window) is recorded as an `ExtraTap` with `inRest = true` when it falls inside a written rest's span.
4. **Missed onsets:** any step still unjudged when `finish()` is called becomes `Missed`.
5. **Hold (`hold = true`):** the first NoteOff after a matched tap is paired with that step in order and compared against the step's written end (step onset plus the longest note's written length). It is `ok = true` within `HOLD_RELEASE_TOLERANCE_BEAT_FRACTION` (0.25) of a quarter-note beat either side; earlier is short and later is long (`ok = false`).
6. **Band:** `TapJudge.finish()` grades the run into `Band` (`docs/algorithms/grading.md`, "Tap band").
7. **Practice offer (`TapOffer` and `RhythmPrep`):** before the first timed take of a passage that has a rest or unequal onset gaps (at least three steps with differing gaps between consecutive onsets), `TapOffer.wanted` returns true until a clean timed attempt exists. When a lesson's `TryCheck.rhythmPrep` is `TAP` or `HOLD`, Practice opens on a timed rung with the tap (or tap-and-hold) cue even on steady pulses. Plain tap offers "Tap the rhythm on any key" with **Tap** and **Skip**; tap-and-hold (`RhythmPrep.HOLD`) offers "Tap and hold each note", runs `TapJudge(hold = true)`, saves `RunMode.TAP_HOLD`, shows `"Held"`, `"Short"`, or `"Long"` tags on each release, and names the first short or long note in the slips summary. While any tap phase runs, count syllables (`CountSyllables`) show under the staff. A `CLEAN` tap or tap-and-hold take prepares the pitched run at the same rung; slips offer **Tap again** and **Play anyway**.

