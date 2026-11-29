# Key-hint fading

The practice screen's amber band, which marks the keys of the waiting step, is a crutch. A passage that holds
without it is known; one that doesn't needs it back. `HintFading` and `HintDelay` (in `:engine`, package `guidance`)
decide how much help a run starts with. They are pure functions over the passage's stored attempts, so the level can
never drift from the history: there is no separate store.

## Levels
`HintLevel` has three values. At Full the band shows on the waiting step at once. At Delayed it appears only when the
learner has not pressed the step's keys within a delay. At Off it never appears unless the learner taps the Hint
button, which shows it for that step only. One level belongs to the passage and covers every rung, wait mode and timed
runs alike: hints are about knowing the notes, not the tempo.

## Level rule
`HintFading.level` walks the passage's attempts oldest first, starting at Full. A run of consecutive CLEAN attempts as
long as the fade count moves the level one step down; a run of KEEP_PRACTISING attempts as long as that count moves it
one step up. Every move resets both counts, and a GOOD attempt breaks either streak without adding to one. The level
stops at Full and at Off. Spot-loop attempts (those with a bar range) are skipped: they neither count nor break a
streak. The practice screen reads the level when its first run starts and keeps the band hidden until it has it, so a slow
store never flashes the band before a Delayed or Off run. Later runs on the same screen reuse that read (the history
can't change there); a failed read is tried again at the next start, and a failed save clears it.

## Delay rule
`HintDelay.millis` pools the gaps between the `StepCorrect` events of the newest few runs (the events already carry
each step's timestamp, in wait mode and timed runs alike, so no extra data is stored), takes their median and scales
it by a factor, then clamps the result so a fluent player is never flashed and a beginner never left stuck. With no
gap to learn from it returns a default.

The screen times the delay. In wait mode it counts from the previous step's completion, or from the start of the run
for the first step. In a timed run it counts from the step's written onset (the moment the cursor reaches it), and a
correct key press cancels it. A new step starts without the band again.

## Recording
Each attempt stores the level it started at and `hintShown`: true at Full, or once a delayed hint fired or the Hint
button was tapped during the run. Attempts stored before this existed read back as Full and shown, which is what they
were. Later milestones use `hintShown` to tell aided runs from unaided ones.

## Run modes
A run is played in one of three modes, stored as `Attempt.mode` (`RunMode`). Practice is the behaviour above: live
verdicts plus the faded hints. Perform is one take at a timed rung, like playing from a music stand: no key band at any
level, no Hint button, no live verdicts (note colours, timing tags and the key strip's verdict text stay hidden, and
TalkBack announces none); the staff, cursor, count-in, click and the keys lighting neutrally when pressed remain.
Results show everything afterwards. A perform run always stores `hintShown` false. It still stores the hint
level the passage would have started at and counts in the fading history like any run. Wait mode has no perform mode: it
always practises. The mode isn't remembered per passage; Practice opens by default, except that the cold open performs
when its rung is timed. A perform take still reads the notes, so it does not count as recall.

### Band per rung
The amber key band shows only on the Wait rung (at the level `HintFading` gives). From 60 % up the learner reads the
staff, so a timed practice run shows no band whatever the level says; the Hint button still shows it for the waiting
step only, and that run is then aided. A Unit 0 passage has no staff to read, so it keeps its glow of the next key at
every rung, and the count-in's first-key glow stays.

### Memory mode
Memory is the third mode, offered on every rung once the piece has a clean run (before that its segment is disabled:
"Play it with the notes first"). The staff keeps its clef, key, time signature, bar lines, play line and scroll, but
draws no notehead, rest or beam ahead of the play line. A note the judge calls correct appears where it belongs, in blue
(a note off its time keeps the orange); a wrong key lights grey. There are no letters on the keys, no band, no Hint
button, no first-key glow, no listen demo and no landmark line after a wrong key, and TalkBack names no note. On the
Wait rung the app waits for the right note without showing it; after `MEMORY_STUCK_MS` with no correct key a quiet line
offers "Back to Practice", and that run is saved with `hintShown` true and a band no better than GOOD, so it counts as
neither clean nor unaided. Results say "from memory", and a clean run climbs the ladder on the spot as in practice.
A Memory run with no hint is the only unaided run (`Attempt.unaided`). A spot loop, a sight-reading exercise, a Unit 0
passage and a lesson's Use step have no Memory mode.

A piece whose P100 is clean and whose course skills are not all learned is memory-ready: on a later learner day Today's
Song card for it plays from memory at Wait ("Play from memory: <title>"), Songs says "Play it from memory" on its card,
and Results' "Ladder done" line points to it.

Numbers live in `engine/src/commonMain/kotlin/pianoanchor/engine/Tunables.kt` (the `HINT_*` and `SPOT_LOOP_*` constants).

## Spot loops

After a run, Results can offer to loop the stretch that went worst.

- **Findings per bar.** A bar of a step is its onset tick divided by the bar length (from the time signature), plus
  one. A wait-mode run's findings are its `WrongNote` and `ChordIncomplete` events, counted at the step they name. A
  timed run's findings are the performance analyser's, counted at their score note's step.
- **Window.** `SpotFinder.worst` slides a window of `SPOT_LOOP_BARS` bars over the passage and picks the one with the
  most findings; the earliest wins a tie. A passage shorter than the window gives its whole range. No findings, no
  window, and Results offer nothing. A perform take offers none either: loops are practice. A CLEAN run offers none:
  only GOOD and KEEP_PRACTISING runs do. Timed findings use the learner's strictness (the timing band the run was
  graded with), so the window agrees with the Results screen.
- **Slice.** `Passage.slice` keeps the steps inside the bars, moves them so the first bar starts at tick 0 and keeps
  the time signature, tempo, rights and skills. Its in-memory id gets a `#bars5-6` suffix; it never reaches storage.
- **Loop run.** Practice opens on the slice in practice mode, one tempo rung below the run's (wait mode stays wait),
  at the key-hint level the piece has reached (read from the whole piece's attempts, not the loop's).
  Each finished loop is graded and saved as usual under the piece's own id with `spot` set, then the next one starts
  at once; a short line says "Clean" or what went wrong. After `SPOT_LOOP_CLEAN_TARGET` CLEAN loops in a row the screen asks whether to play
  the whole piece ("Play it" opens the full passage at the original rung) or keep looping (the streak restarts). Any
  loop that is not clean resets the streak.
- **Auto loop.** A loop that the climb started (below) plays the whole piece again by itself once it is clean: a
  banner "Bars 5–6 clean. The whole piece again." shows for `LADDER_BANNER_MS` while the full passage arms behind it at the rung
  the run left. Back and "Keep looping" (a tap on the banner) stay available. A loop opened from Results or Songs
  keeps the card.
- **Not a review.** An attempt with `spot` set is never a cold check (`LearnerModel.record` skips it), does not count
  for hint fading, and is left out of the run-number, recent-runs, clean-tempo and clean-wait-run queries of the attempt
  store (Results' "run N" counts full runs only). It does count as playing the piece: the last-played date and the
  practice days include it. The done rungs a loop shows are the piece's.

## Ladder climb
The tempo ladder climbs on the practice screen itself, so the learner's hands stay on the keys
(`LadderClimb.after`, pure rules in `:engine`; the practice ViewModel carries them out). Wait is the lowest rung, then
60, 70, 85 and 100 % (`TempoRung.above()` is the next faster one, null at 100 %).

After a saved full run (practice or perform, outside a spot loop) the ViewModel counts the clean runs in a row on the
rung and mode and asks `LadderClimb.after` with the run's band, that count (this run included) and, for a practice
run with slips, its worst bars (`WeakSpot.of`, the helper Results use):
- **Clean, fewer than `LADDER_CLEAN_RUNS` in a row:** a banner "Clean · 1 of 3" and the same rung arms again.
- **Clean, enough in a row:** a banner "3 clean! Next: 70 % · 63 BPM" and the next faster rung arms; the count starts
  again. At 100 % the ladder is done and Results open ("Ladder done": the practice screen tells Results, so a first clean run at 100 % does not say it).
- **Not clean, a practice run with bars to loop:** a banner "Slips in bars 5–6. Let's loop them at 60 %." and, after
  `LADDER_BANNER_MS`, the spot loop on those bars one rung slower starts in place (at Wait it stays at Wait). Once
  the loop is clean it plays the whole piece again at the rung it left (see "Auto loop").
- **Anything else** (a perform run with slips, a practice run with no bars to loop): Results open.

Every run is saved as usual, so Songs and history see the climb. The banner shows for `LADDER_BANNER_MS` over the
staff, then the next run arms (a timed rung waits its usual auto-start delay, a Wait rung is ready for the first key
at once). A key pressed during the banner ends it early and, on a Wait rung, counts as the first note. The count of
clean runs resets on a run with slips, a rung or mode change and on leaving.

Not climbing, they keep the old flow and end on Results: sight-reading, placement pieces, a lesson's unaided Use run,
the session's play-along step and any step of the one-tap session (it ends on Results with Continue; Results offer
"Next: 70 %" inside it). Results' buttons: "Try again" plays the rung just played, "Slower: 60 %" the rung below after
a KEEP_PRACTISING run (not from Wait), "Loop bars" as before, and "Next: 70 %" after a clean run when a faster rung
exists.
