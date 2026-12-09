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
Results show the full analysis afterwards. Perform stores the hint level the passage would have started at and
sets `hintShown` false, which makes the take `Attempt.unaided` for skill reviews. Practice opens by default, and
a timed cold open uses Perform.

### Band per rung
The amber key band follows `HintFading` on the Wait rung. On a timed rung the Hint button shows the band for the
current step and marks the run as aided. Unit 0 uses its next-key glow on every rung.

### Finger numbers
A note's finger (1-5, from the note text) shows as a plum circle with the numeral on its lit key while the key band
shows: always at Full, after the delay at Delayed, after the Hint button at Off. It never shows in a Perform or Memory
take, an unaided run or a tap run, and an unfingered note shows nothing. The key's description reads "E4, finger 3".
In the note lane the finger also shows above its block, small (13 sp, at most 18 sp with large text) and stacked low
to high for a chord: at Full above every step still to play (the waiting step's in plum, the rest muted), at Delayed
and Off above the waiting step only, once the key band shows. The same limits apply. The scrolling staff draws the same numbers: right-hand (treble-staff) fingers above the step's top treble head, left-hand (bass-staff) fingers below its lowest bass head.

### Memory mode
A clean full run unlocks Memory. The staff keeps its clef, key, meter, bar lines and play line. Notes appear
individually when the learner plays their pitches, with blue for an on-time note and orange for an early or late
note. Rests appear when the line reaches them. Wrong keys flash grey. The score and the spoken description hide
upcoming pitches, and Memory turns off the key letters, key band, first-key glow, demo and landmark hints.

On Wait, the timer starts on the first key and restarts on each correct key. A disconnect cancels it. After
`MEMORY_STUCK_MS`, the screen offers "Back to Practice". Finishing that take saves `hintShown` true and caps the
grade at GOOD. Results say "from memory", and clean runs can climb the ladder within Memory. Spot loops,
sight-reading, Unit 0 and lesson Use steps keep their existing practice modes. The Memorised badge comes from
the piece's attempt history.

A piece is memory-ready when its P100 rung is clean and it has yet to earn **Memorised**. The badge requires a clean,
unhinted full Memory run on a later learner day than the first clean full run with the notes. Songs offers
"Play it from memory" at Wait. Today can suggest the same run when the piece was last played on an earlier learner day
and had no Memory run yesterday. A Memory step keeps all of its minutes for recall.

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
  goal strip message "Bars 5–6 clean. Now the whole piece at 60%." shows for `LADDER_BANNER_MS` while the full passage arms behind it at the rung
  the run left. Back and "Keep looping" (a tap on that message) stay available. A loop opened from Results or Songs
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
- **Clean, fewer than `LADDER_CLEAN_RUNS` in a row:** the goal strip says "Clean! 1 of 3 clean passes at 60%. Once more." and the same rung arms again.
- **Clean, enough in a row:** the strip says "Clean at 60%. Next: 70%." and the next faster rung arms; the count starts
  again. At 100 % the ladder is done and Results open ("Ladder done": the practice screen tells Results, so a first clean run at 100 % does not say it).
- **Not clean, a practice run with bars to loop:** the strip says "Slips in bars 5–6. Loop them at 60%: 0 of 2 clean passes, then the whole piece at 70%." and, after
  `LADDER_BANNER_MS`, the spot loop on those bars one rung slower starts in place (at Wait it stays at Wait). Once
  the loop is clean it plays the whole piece again at the rung it left (see "Auto loop").
- **Anything else** (a perform run with slips, a practice run with no bars to loop): Results open.

Every run is saved as usual, so Songs and history see the climb. The change message shows in full in the goal strip
under the header (never over the staff); after `LADDER_BANNER_MS` the next run arms (a timed rung waits its usual auto-start delay, a Wait rung is ready for the first key
at once). A key pressed during that wait shortens the wait before the next run and, on a Wait rung, counts as the first note; the strip's message stays until the first written onset or accepted note. The count of
clean runs resets on a run with slips, a rung or mode change and on leaving.

Sight-reading, placement pieces, a lesson's unaided Use run and play-along keep their own run flow. In Today's
Practise step, a saved clean Wait take prepares `TempoRung.above()` on the same score. Timing starts only when the
learner presses Start count-in or makes a fresh pedal tap with pedal control enabled. The timed take ends on Results
with Continue. Results' buttons include "Try again" for the rung just played, "Slower: 60 %" for the rung below after
a KEEP_PRACTISING timed run, "Loop bars" and "Next: 70 %" when a clean run has a faster rung.

## Guided repair

A pilot lesson's separate Try uses the same prepared run and guided repair as Today. The rest lesson uses the first
slipped entry after a written rest to choose the bar and explain what to fix.
A Today guided Practise step on a timed rung does not climb the ladder. `GuidedRepair` (pure rules in `:engine`, next
to `LadderClimb`) picks the next take, and every take it prepares waits for the pedal or Start count-in; nothing arms
by itself. Songs practice and Perform keep their own flows.

After a saved full take at the prepared rung, `GuidedRepair.afterTake` looks at its band and its weak bars
(`WeakSpot.of`):
- **Clean:** the step ends on Results with Continue, whatever the passage length.
- **Slips with weak bars:** a prepared loop of those bars one rung slower, behind "Slips in bars 5–6. Loop them at 60 %."
  At Wait the loop is a wait-mode loop, which needs no start.
- **Slips, no weak bars:** the same rung again, behind "One more at 70 %."

After a loop take, `GuidedRepair.afterLoop` gets the clean loops in a row and the loop takes in a row without a clean
one, this take counted:
- **`SPOT_LOOP_CLEAN_TARGET` clean loops in a row:** the whole phrase at the original rung, behind "Bars 5–6 clean. The
  whole piece again at 70 %."
- **Not clean, fewer than `GUIDED_REPAIR_TRIES` in a row:** the loop again.
- **`GUIDED_REPAIR_TRIES` loop takes in a row without a clean one:** the stuck card. "Slower: <the rung below>", e.g. "Slower: Wait" for a 60 % loop (hidden at Wait)
  prepares the loop one rung down with both counts starting over; "Finish for now" ends the step on the last loop
  take, which is already saved, with no mastery change.

Every finished take is saved as usual, so loop takes keep `Attempt.spot` and never count as cold checks; an interrupted
take is not saved. Leaving, a rung or mode change and a dropped link cancel the pending take and reset both counts.
Results' "Try again" keeps the played mode and rung.

## Start key

An assigned key starts a prepared take or advances the between-steps strip after a fresh press and release within
one second. It must sit at least three semitones outside the music's pitch range. In a rhythm task that accepts any
key, the shortcut is off. A press held when readiness begins must be released before a new tap can count. The Start
button remains available.

The adapter keeps one receiver and one MIDI parser per link, so running status survives a handoff between screens.
Every pedal hint ("Tap the pedal to ...") shows only while its screen is listening: after the reader's `InputOpened`
event, and not after the reader ends or a kept Bluetooth link drops (`LinkDropped`; it returns with the
reopened input's `InputOpened`). The engine helper `pedalListening` holds the rule.

The Hint button (the bulb) shows only while a tap adds something: the waiting step of a run being played (not the
lead-in), with the key band or the next note's name still missing. A tap shows both for that step. It stays hidden in
Perform, Memory, sight-reading, unaided and tap runs, and once Unit 0 glows the next key by itself; with the hint
level faded to Off it shows, and the take counts as aided.
