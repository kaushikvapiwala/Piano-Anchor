# Living Studio (UI essentials)

The app's look, from the owner's Living Studio mock. Code: `PianoAnchorTheme` and `PianoAnchorColors` in
`ui/shell/src/commonMain/kotlin/pianoanchor/ui/shell/PianoAnchorTheme.kt`.

- **Landscape only**: the Android app is locked to landscape, either way up (the manifest's `sensorLandscape`),
  because the phone sits on the music rest. Reference layout 915×412 dp; content scrolls instead of clipping (also at
  font scale 2.0). Every Android screen has a landscape layout; the desktop window keeps its own size. The
  two-pane screens (onboarding, Ear, Pianos) split about 45/55, left to right, and TalkBack reads the left pane first.
- **Back button**: every screen with a back arrow uses `BackButton` (`ui/shell/src/commonMain/kotlin/pianoanchor/ui/shell/BackButton.kt`): TalkBack reads "Back, button" (the arrow is hidden), the arrow flips in right-to-left layouts, and it is at least 44 dp, growing with the font.
- **Material 3**, light and dark, following the system setting. Every screen is checked in both (screenshots).
- **Palette** (the studio teal of the first screens is gone):

  | Role | Light | Dark |
  |---|---|---|
  | Primary (plum) | `#7A3E6B`, white text | `#E3A6D0`, text `#3B1834` |
  | Background, surface | `#FBFAF8` | `#1B1B1F` |
  | Text | `#1B1B1F` | `#F7F5F2` |
  | Secondary text | `#5E5A66` | `#CFC8D3` |
  | Dividers / chip borders | `#EEE9EF` / `#D9CFDC` | `#3F3B45` / `#5E5A66` |

- **Feedback tokens** (`MaterialTheme.pianoAnchorColors`): correct `#1F5F8B` (dark `#8CC4E8`), waiting `#E69F00`
  (dark `#F2B84B`), wrong key grey `#9A9A9A` (dark `#8A8A8A`; never red), timing `#D55E00` (dark `#F08A4B`, our choice: the mock
  has none; the hollow mark of a timing-off note). Staff lines `#3F3B45` (dark `#CFC8D3`), upcoming notes `#1B1B1F`
  (dark `#F7F5F2`), target-key band `#FBE3B0`. Ear card accent `#8A5300` with white text (dark `#FFC857` with `#1B1B1F`).
- **Contrast** (WCAG, against the background): all text ≥ 4.5:1 in both themes; dark marks all ≥ 8:1. In light, the
  waiting amber `#E69F00` is 2.2:1, under the 3:1 for marks, and the target band is decorative (1.3:1 on a white
  key). Kept as in the mock because the waiting note is never told by colour alone (the cursor stands beside it,
  the legend names it and TalkBack reads "Waiting for D4"); a darker amber (e.g. `#A86F00`, 4.1:1) is the fix if
  the owner wants one.
- **Fonts**, bundled (SIL OFL 1.1, licences in `ui/shell/src/commonMain/composeResources/files/licenses/`): Inter
  400/500/600 for body and labels, Space Grotesk 500/700 for titles and headlines. Both are variable fonts; one file
  each serves every weight. Bravura (SMuFL, unmodified, since the licence reserves the name) draws every music glyph
  on the staff.
- **Errors** sit in an `errorContainer` card at the top of the screen, with the action that fixes them (open
  settings, turn on Bluetooth, back to pianos) and Dismiss where it applies; buttons use the card's content colour.
  A piano the monitor couldn't store shows as usual under the card "Couldn't save this piano. It will be forgotten
  when the app closes." (Dismiss only; the next connect tries again).
- **Live MIDI** (note names, times) in the monitor log is set in a monospace font so columns line up.
- **Text** comes from Compose resources (`composeResources/values/strings.xml`), never hard-coded. Every control
  has a label TalkBack can read; rows that act on a device name the device in their content description.
- No infinite animations on screens with screenshots (a spinner never lets the test go idle): show progress as text.
- **Screen on**: the phone sits on the music rest throughout, so the app keeps the screen on while it is in the
  foreground (`MainActivity` sets the window's keep-screen-on flag; the emulator end-to-end test checks it).

## Practice screen (wait mode)

Landscape (like every screen; see the lock above). Reference layout 915×412 dp; screenshots render at that size.

- **Top bar** 52 dp with a divider: back (44 dp), title (Space Grotesk 700, 16 sp) and "Wait mode" (Inter 11 sp),
  the tempo ladder (30 dp chips, radius 15, 1.5 dp border; the selected rung in plum, see Tempo runs) and
  the "Stop" pill (36 dp): it stops the take at once (not saved) and opens a "Stopped. What next?" sheet with Try again
  and a "Back to lesson / Today / Songs" button (a Skip button is planned, #529 follow-up). The sheet needs a choice: outside taps and drags do nothing.
- **Staff** 196 dp: five 1.5 dp lines 16 dp apart per staff that carries notes (treble, bass, or both as a grand staff
  joined by a line at the left edge), each with its clef (Bravura, one em = 4 staff spaces = 64 dp, so it ignores the
  font scale), the key signature (sharps, 14 dp each; none for C) and the time signature (two numbers stacked,
  Space Grotesk 700 26 sp, ink). One notehead per step and staff (19×14 dp ellipse at −18°, chords stacked), ledger
  lines beyond each staff. Stems (1.5 dp, 3.5 spaces from the outer head), flags, horizontal beams (8 dp), dots,
  rests and accidentals (sharp, natural) follow `docs/algorithms/engraving.md`; stems, flags and dots take their
  notehead's colour, a beam the colour of its first unplayed note (blue once all are played), rests, key signature
  and clefs the staff line colour. Done notes blue, the waiting note amber, upcoming notes ink; a written length of a half
  note or more is hollow (a 2.5 dp ring in the same colour), shorter notes filled. A 3×110 dp plum cursor (85 %)
  left of the waiting note; legend "correct" and "waiting for you" top right. Timing marks are the live marks below.
- **Spacing** (`StaffLayout.kt`): x is linear in ticks from just after the time signature to the final bar, which
  sits at the last note's end. Every gap between steps (and the last note's gap to the final bar) is at least 28 dp;
  the other gaps share the rest in proportion. If even 28 dp gaps don't fit (about 28 steps), every gap gets the
  same width; long passages wait for scrolling.
- **Bar lines**: 1.5 dp at each bar boundary inside the passage (a bar is beats × 4 / beat unit quarters, so 6/8 is
  three quarters); one where a step starts sits before it by 30 dp or half the gap to the step before, whichever is
  less; one inside a held note sits at its tick. The final double bar is 1.5 dp + 3 dp, 3 dp apart. At the 28 dp
  minimum a sharp can touch a bar line or the note before it, and ledger lines can join; built-in passages are
  far wider than that.
- **Key strip**: "Live keys · play the piano" and the last key's verdict ("E4 · correct, moving on"), then the keys from the C at or below the passage's lowest note to the B at or above its highest (at least two octaves). The strip scrolls by itself, 250 ms (instantly with reduced motion), until the keys waiting to be played are in view with one white key to spare; the learner can still scroll by hand. White keys 60 dp on a
  62 dp pitch, black keys 34×46 dp; the waiting step's keys carry an 18 dp amber band; held and flashing keys turn
  correct (blue) or wrong (grey, never red) with a 150 ms colour change; the flash lasts `KEY_FLASH_MS`. All Notes Off and All Sound Off clear every held and wrong key.
- **Note names on keys** (practice and lesson strips; the quiz strip only for hints; `NoteNameRule` decides, the strip draws; see `docs/algorithms/note-names.md`): while
  the learner has not passed "C D E, then F G A B" every white key carries its letter; once it is passed only the
  key(s) to play keep theirs; once it is learned none do. Black keys stay blank until "Sharps and flats" is passed,
  then show "C♯" with "D♭" under it when the key is at least 30 dp wide, else "C♯" alone. Inter 500, 12 sp (so it grows
  with font scale) but at most 40% of the key's width, at the bottom of the key: on white keys in the secondary text
  colour, on black keys white, and on a lit, wrong, glowing or banded key in whichever of white or near-black keeps
  4.5:1 contrast. A wrong-key hint letters the pressed key and the right one at any stage. A perform take shows no
  letters (no hint shows there). With the setting Off there are no letters at all. The letters are hidden from
  TalkBack: each key already reads its name. A target key's amber band grows to hold its letters (both names of a
  black key, large font scales) so every line sits on the band and keeps its contrast. The Ear echo card and the
  onboarding echo are out of the fading: they always name their five keys (they have no black keys, so the name is
  the only way to tell them apart), and so is the card animations' keyboard.
- **Wrong key in wait mode**: the played key flashes grey while the key to play glows in the theme's primary colour
  (a 3 dp primary outline on a tint of it) until it is played. One line under the staff says what was played and how to
  find the right key by the black keys: "That was F4. C is just left of the two black keys." ("D is between the two
  black keys.", "C♯ is the black key just right of C.", "Same letter, other octave: try C4."; the landmark rules are in
  `docs/algorithms/wrong-key-hint.md`). The line is a polite live region and TalkBack reads it instead of
  "Wrong, F4". No red and no sound; the app waits as before. A timed run only flashes the key grey: no glow, no line.
- **Listen and hear it first**: a passage with no attempt yet plays once on opening, at its written tempo, on the
  piano when it accepts MIDI out and else on the speaker, with the cursor and the keys following the sound; the run
  starts when it ends. A "Skip" button (right end of the line under the staff) stops it. Before the first key of a
  run a "Listen" button in the same place plays it again; the first key pressed ends a demo still playing and removes
  the button for that run. If the piano stops accepting notes midway, the speaker plays only the notes not yet struck,
  on the same timeline. The hint after a wrong chord key follows what the matcher still needs of the step (it forgets
  chord keys after `CHORD_CLUSTER_MS`) and goes when the step moves on.
- **Unit 0 layout**: a passage whose skills all belong to Unit 0 has no staff; its room goes to the key strip (240 dp
  white keys), and the next key glows at every hint level, but only while a run is under way (wait mode not
  listening, or a timed run once it plays), not during the count-in or hear-it-first. With no staff to read, a polite
  live region in its place says "Waiting for D4." (or "Done."). In a timed lead-in, `countInPulses` small dots stand in
  the numeral, one more filling per click.
- **Accessibility**: the staff reads as "Treble staff, 4/4. Notes C4, D4, E4. Waiting for D4." (or "… Done."); each key is named; the
  verdict is a polite live region announcing "Correct". A wrong key in wait mode announces the hint line instead of
  "Wrong, F4" (which stays for a timed run, and for a wrong key that has no hint, with the old "F4 · waiting for E4"
  text).
- **Finishing**: nothing new shows after the last note. Unless the climb carries on (see "Climb banner"), Results open once the last notes stop sounding (keys up, pedal
  up), at most 3 s after it (`WAIT_MODE_RELEASE_TIMEOUT_MS`); a new key press ends the wait at once.
- **Reconnecting**: when the piano drops (link loss, unplug, or Today's background release of Bluetooth pianos) the
  screen keeps its place and shows one amber status line, the piano icon and "Reconnecting…" (a polite live region that
  says "Piano disconnected. Reconnecting." once). The partial take is discarded unsaved and nothing reads the piano
  meanwhile. After `RECONNECT_DIALOG_DELAY_MS` (2 s) `PianoDroppedDialog` opens over everything (see "Piano dropped dialog"
  below); after `RESUME_HELP_AFTER_MS` (15 s) it adds "Open Pianos", which opens Pianos on top of the screen (the
  dialog closes meanwhile); back from Pianos returns to the same checkpoint. System Back on the dialog hides it and
  runs the screen's leave path, including the "Leave today's session?" guard. When the piano is back the dialog closes
  by itself and "Piano reconnected." is announced once. When the same
  piano is Ready again a timed rung is prepared for a fresh start ("FP-30X is back." and, with the pedal control on,
  "Tap the pedal when ready.", with Start count-in), a Wait rung is ready for its first note. The passage, mode, rung,
  spot loop and guided-repair counters are kept; a different piano becoming Ready does not resume. Waiting never times
  out, and back leaves with nothing saved.
- **Disconnected**: the error card "Piano disconnected" with "Back to pianos", only for a screen that opened with no
  Ready piano, and for a dropped listen-and-tap take; the run is discarded.
- **Save failed**: the error card "Couldn't save this run." with "Retry" (saves the same run again) and "Discard"
  (drops it and starts a fresh run on the same piano).

### Note lane
Where the staff is hidden (Unit 0), `NoteLane` replaces the empty area: one letter block per step, as long as the note
sounds, scrolling to the plum play line on the same `ScrollRun` clock and `scrollStaffLayout` as the staff. The current
block is plum, upcoming blocks grey, played blocks fade; live marks outline a block. Passages over one octave name
the octave of every C and of notes outside C4-B4. The count-in is drawn on the line: "click n of N" above the lane and a
ring of the meter's pulses left, which says "Play next" on the last click. A spot loop's bars are bracketed with "loop:
bars a-b". With reduced motion the blocks stay still and the marker steps. The goal strip is a separate spec.
Finger numbers stack above the blocks: the lane reserves room above them for the tallest stack in the passage (and
for the loop bracket and its label when a spot loop is on) and centres the blocks in what is left, so no stack is
clipped and the bracket always sits above the numbers. A passage with no fingers reserves nothing. On the key strip,
a lit key's finger badge sits above its letters; a short black key too small for the crowded 18 dp badge above its
letters (a large font) shows the badge and hides its letters.

### Tempo runs

The scrolling staff layout maps score ticks to distance at a constant scale. The play line sits one quarter of the
way across the space after the pinned clef, key and meter. At the run’s tempo, three seconds of music fit to the
right of the line. Dense passages expand the scale to keep at least 28 dp between consecutive note or rest onsets.

- **Tempo ladder**: every chip selects its rung (selecting ends and discards the run). Selected is plum; a rung with a
  clean timed attempt at its tempo is drawn blue and read as "60%, done". Chips keep their 30 dp look inside a 48 dp
  touch target. The subtitle reads "Tempo run, 56 BPM".
- **Key hints** (`docs/algorithms/guidance.md`): the amber band on the waiting step's keys fades per passage through
  three levels. Full shows it at once; Delayed shows it only after the learner's usual pause (counted from the
  previous step, or from the written onset in a timed run); Off shows nothing. The band is per step: the next step
  starts without it again at Delayed and Off.
- **Mode switch**: a two-segment "Practice | Perform" control right of the tempo ladder. Perform is disabled on Wait
  (its description reads "Pick a tempo to perform"), and picking Wait switches to Practice; changing mode discards a
  run in progress. In Perform the band, Hint button, the waiting note's amber, blue and orange note colours, timing tags, the legend and the key
  strip's verdict text are hidden; the staff, cursor, count-in and click stay and pressed keys light in a neutral
  colour. Results label the run "Performed" beside "run N". Today's cold open card reads "Perform cold open" at a
  timed rung.
- **Spot loop** (`docs/algorithms/guidance.md`): Results show an outlined "Loop bars 5–6" ("Loop bar 3" for one bar)
  under "Try again" when a window of bars had findings. The loop run reads "Spot loop · bars 5–6 · clean 0 of 2" as
  its subtitle, has no mode switch, and restarts at once after each loop with a short result line under the staff
  ("Clean", "2 wrong notes"). After two clean loops in a row a card says "Bars 5–6 are clean. Play the whole piece?"
  with "Play it" and "Keep looping"; a loop the screen started after a run with slips plays the whole piece by
  itself behind the banner above instead. Back leaves at any time.
- **Hint button**: a 44 dp lightbulb in the top bar, left of the click switch. A tap shows the band on the waiting step
  for that step only; TalkBack reads "Show hint".
- **Click switch**: a 44 dp note glyph left of "Stop", struck through while off; TalkBack reads "Click on" or
  "Click off". On by default and kept until the app closes.
- **Chords + click chip** (passages with a chord line only): a filter chip on its own line under the top bar, right-aligned, selected while
  the chords play with the click. Off by default in normal practice and on in the session's play-along step; tapping
  it turns the chords off (click only, as before) or on from the next count-in. The chords are quieter than the piano
  and start on the first beat after the count-in bar; a restart of the run plays them again from the top. TalkBack reads the
  label and its selected state.
- **Status line** (36 dp, between staff and keys, timed rungs only): "Get ready…" while the run arms itself (link delay measured, then
  `TEMPO_AUTO_START_DELAY_MS`; keys pressed then are not judged); then one pulse dot per beat of the bar (the accent beat larger, the current beat filled), and during the count-in the
  word "Count-in". There is no countdown numeral and no "Play!" overlay: the staff itself is the cue (see "Scrolling staff").
  The pulse is read as "Beat 2 of 4" and is not a live region (it would
  chatter). The cursor moves in quarter-beat steps, not smoothly, so screenshots stay still.
- **Scrolling staff** (timed and Wait runs on a staff; Results, lessons and sight reading keep the still staff): notes
  move right to left toward a fixed 2 dp plum play line (`primary`, full staff height) at `layout.lineX`; the line sits
  `PLAY_LINE_FRACTION` across the space right of the pinned clef, key and time signature, and `STAFF_LOOKAHEAD_S` of
  music fills the width right of it (a dense passage scales up to the 28 dp minimum gap). In a timed run the position is
  read from the frame clock each frame; the first note meets the line at the first written onset, so the lead-in is the
  notes sliding in under the prompt "Play each note as it reaches the plum line." (a polite live region, shown from
  Ready until the first onset, never in Wait). In Wait the staff slides over `WAIT_SLIDE_MS` when the right note or
  chord arrives. Only notes in the visible range are drawn.
- **Reduced motion** (`rememberReduceMotion()`): when system animations are off, the staff stays still and a 2 dp plum
  marker moves across it (`x(tick) - pageScroll`) instead of the notes sliding. When the marker passes
  `STILL_STAFF_TURN_FRACTION` of the view width, the page turns without animation so the marker returns to
  `lineX`. In the lead-in the marker starts one lead-in left of the first note (at `lineX`) and walks to tick 0 with
  the clicks under the same prompt. In Wait the marker sits on the current step's note and turns pages by the same
  rule.
- **Memory** is the third mode in Practice. The play line or reduced-motion marker stays visible alongside the clef,
  key, meter and bar lines. Correctly recalled notes appear on the staff, and wrong keys flash grey. On Wait, the
  "Back to Practice" prompt appears after a pause once the learner has played the first key. Songs uses a
  **Memorised** badge for a later-day clean recall.
- **Goal strip** (`docs/algorithms/guidance.md`, "Ladder climb"; `GoalStrip.kt`): a fixed strip under the header (58 dp
  full, 34 dp compact, surface-container colour, 1 dp divider) in runs that climb or loop. Left: the path chips "Notes ›
  60% › 70% › 85% › 100%" (done = plum with a check, current = light plum; tappable, display-only in a lesson Try or
  guided step; their states are spoken). The one sentence says the goal or why the mode changed: "Clean! 1 of 3 clean
  passes at 60%. Once more.", "Clean at 60%. Next: 70%.", "Slips in bars 5–6. Loop them at 60%: 0 of 2 clean passes,
  then the whole piece at 85%." The change message stays in full until the first written onset (timed), the first
  accepted note (Wait) or Start / pedal (guided take), then the strip turns compact with the goal. A key during the
  wait still shortens it (#343). The clean spot loop's message "Bars 5–6 clean. Now the whole piece at 70%." is
  tappable ("Keep looping"). Repair lines of a guided take show in the same message slot. A wrong or missed note never stops a run: wrong keys
  flash grey, the run ends one beat after the last note and Results or the next run follow.
- **Guided Wait-to-tempo handoff**: after a clean Wait take saves in Today's Practise step, the score and keys stay on
  screen and the first timed rung is selected. "Wait passed · Next: 60%" shows beside **Start count-in**. When pedal
  control is available, "Tap the pedal when ready" appears with the button. A fresh tap or the button starts the
  count-in. When an assigned Start key is safe for this passage, the hint names that key as well. It offers the key
  alone when the pedal shortcut is off. Changing the rung or mode or leaving the step clears the prepared take.
- **Guided repair** (Today's Practise step, `docs/algorithms/guidance.md`, "Guided repair"): a timed take with slips
  prepares the next take the same way, with the line in place of "Wait passed": "Slips in bars 5–6. Loop them at 60 %.",
  then "Bars 5–6 clean. The whole piece again at 70 %." or "One more at 70 %." After three loop takes in a row without
  a clean one a card says "This spot needs a simpler version." with **Slower: Wait** for a 60 % loop (the rung below; none at Wait) and **Finish for
  now**. A clean whole take goes to Results with **Continue**.
- **Live marks** on the staff: a correct note turns blue; a timing-off note is a hollow orange ring (`timing` token)
  with a tag such as "+92 ms" or "−40 ms" above it; unjudged notes keep their colour and the cursor step is amber.
- **Key strip text** in a timed run: "E4 · on time", "E4 · late, 92 ms", "E4 · early, 40 ms", "F4 · wrong note".
  TalkBack announces "Correct", "Late, 92 ms", "Early, 40 ms" or "Wrong, F4". The staff reads "… Cursor on D4."
- **Tap rhythm first** (`docs/algorithms/tempo-judge.md`, "Tap runs"): before the first timed take of a passage with a
  rest or unequal onset gaps (or when a lesson opens with `RhythmPrep.TAP`), the status row offers "Tap the rhythm on
  any key" with **Tap** and **Skip**. For length concepts (`RhythmPrep.HOLD`), the cue reads "Tap and hold each note",
  judges releases too (`RunMode.TAP_HOLD`), and tags each notehead on release as "Held" (blue), "Short" (orange), or
  "Long" (orange). Tapping plays the rhythm once on a single pitch with the click ("Listen to the rhythm…"), counts in,
  and lets the learner tap any key while the scrolling staff runs (flagging extra taps during a rest). While the tap
  phase is active, count syllables (`CountSyllables`, e.g. "1 & 2 &" or "1 2 3 4 5 6" in 6/8) appear under the bottom
  staff aligned with each note or rest; pitched runs keep the staff clean. A clean tap take prepares the pitched run at
  the same rung; slips name the first timing miss, first short or long note, missed onsets and rest extras with **Tap
  again** and **Play anyway**.

## Calibration screen (Fine-tune timing)

Landscape like practice, 915×412 dp, page colour and a card (radius 20) with pill buttons (44 dp high).

- **Header**: back (44 dp, same as Cancel), the title "Fine-tune timing" (heading, Space Grotesk 700 22 sp) and the
  line "Play any key on each click. 16 clicks, about 16 seconds."
- **Start**: one pill button in the card. It plays the click pattern (no accent).
- **Running**: a pulse dot (filled for half a beat after each click), "Get ready" while the warm-up clicks play and
  then "Play a key on each click", and the tap counter "7 / 12" (taps on the counted clicks). TalkBack reads the
  counter as "7 of 12 taps".
- **Accepted**: "Your piano answers 38 ms after the click. Saved." ("before" when negative), the line "Spread ± 5 ms"
  under it, and Done. The result line is a polite live region, so TalkBack reads it when it appears.
- **Any other result**: one line ("Taps were uneven: keep the spread within ± 45 ms" with "Spread ± 60 ms" under it,
  "Too few taps" or "That's more than 0.4 s: check the connection") with Try again and Cancel. A dropped piano shows the "Piano disconnected" card above Start.
- **Accepted but not saved**: "Couldn't save the result." with Retry (filled; saves the same offset again, as often
  as needed), Try again (outlined; a new 16-click run) and Cancel (outlined). Success shows the Accepted line and Done.

Tap calibration is optional: a timed run measures the piano's link delay itself (`docs/algorithms/latency-calibration.md`)
and shows nothing about it, so the practice screen has no calibrate card. The monitor's "Fine-tune timing" button (under
Advanced, enabled while connected) opens this screen and returns to the monitor; a stored result is used instead of the
measurement.

## Results screen

Landscape like practice, 915×412 dp; page `#F7F5F2` (dark `#1B1B1F`), padding 12/18 dp, 10 dp gaps
(`pianoAnchorColors.page` and `.tile`).

- **Header**: back (44 dp), the caption "C-D-E · run 3 · wait mode" (Inter 11 sp, secondary) and the headline, a
  heading (Space Grotesk 700, 22 sp) chosen by band: "Every note right." (clean), "Mostly right. A few slips to
  tidy." (good), "Let's go slower and try again." (keep practising). The run number counts the passage's older runs.
- **In words**: under the header, up to two plain sentences about the run ("You started about 1.5 beats late.",
  "Notes were short.") and one tip in a highlighted line ("Wait for 3, 2, 1, then play on the next click."); a clean
  run says "Clean run!" alone (`docs/algorithms/grading.md`, "Results in words"). A clean run has no tip: an outlined
  "Next: 70 %" button offers the next tempo.
- **Buttons** (bottom right, plain practice): the primary "Try again" plays the rung just played; an outlined
  "Slower: 60 %" ("Slower: Wait" from 60 %) after a keep-practising run on a timed rung; "Loop bars 5–6" as before; an
  outlined "Next: 70 %" after a clean run when a faster rung exists. In a session step the session strip sits on top (no "Continue"; the last step keeps "Continue") and "Try
  again" outlined, with the same "Next". A pedal tap does the primary button. When the top rung was clean the headline
  reads "Ladder done" and a line says "Every tempo clean. Try Perform." (practice mode), only when the practice screen ended the ladder; a session step never says it.
- **Sight-reading**: for a daily sight-reading exercise the caption reads "Sight-reading · level 3" (no run number) and
  one line under the headline says "Level up: 4", "Level down: 2", "Level stays 3" or, for a replay, "Only the first
  play moves your level". No spot loop is offered.
- **Details**: a toggle below the words, collapsed every time Results open; TalkBack reads "Expanded" or
  "Collapsed". The tiles below show only when it is open.
- **Bar heat** (behind Details, below the tiles; `docs/algorithms/bar-heat.md`): for a practice run of a piece that is
  not a sight-reading exercise or a spot loop, a label "Where the slips are · last 5 runs" ("last run" for one), the
  passage's staff with no cursor or live marks and each bar's background in the timing orange (none, 25% or 50% alpha
  for none, some, many slips; light and dark), a small "Most slips" tag over the worst bar and under the staff "Bar 5
  had the most slips." (1-based) or "No bar stood out.". TalkBack reads one text: "Where the slips are, last 5 runs.
  Bar 5: many slips. Bar 6: some slips. Other bars: none." The section is absent when no run has an analysis or the
  runs can't be read. The words and Details scroll; the buttons stay at the bottom right.
- **Caption**: "C-D-E · run 3 · ♩ = 72" for a timed run, "… · wait mode" otherwise.
- **Tiles** (behind Details): the mock's 4-column grid, filled left to right: **Pitch**, **Timing**, **Note length**, **Hesitation**
  (white, dark `#2A2730`, radius 16, padding 10/12, 1 dp shadow; label, value in Space Grotesk 700 22 sp, detail line).
  A wait-mode run shows Pitch and Hesitation, a timed run all four; a missing tile leaves its column blank, not a
  placeholder (a run stored before played notes were kept shows Pitch only).
  - Pitch: "3 / 3" in the correct blue and "every note right" or the slips that aren't zero ("1 wrong note",
    "2 wrong notes, 1 note missed, 1 chord incomplete"). Timed runs count score notes without a pitch finding, and the
    detail counts the same findings (wrong, missed, incomplete chords), so it never says "every note right" next to a
    value below full.
  - Timing: "±31 ms" (mean deviation), in the timing orange when any note was early or late, else blue; detail "in
    time", "late at note 6" or "early at note 3" (notes numbered from 1 in score order). Only an attempt stored before the link
    delay was measured automatically has no latency offset; it adds " · not calibrated" to the detail.
  - Note length: "86%" of notes held right; detail "every note held right", "half note held short" or "note 4 held
    long" (a note value is named only for whole, half and quarter notes).
  - Hesitation: "no pauses", "1 pause", "2 pauses"; detail the longest pause, "1.4 s before D4".
  - TalkBack reads each tile as one sentence: "Pitch: 3 of 3 correct, every note right", "Timing: within 31
    milliseconds on average, late at note 6".
  A timed run with no note at its exact pitch has no Timing or Note length tile (nothing to measure).
  "Next, and why" comes when its data exists.
- **Try again**: 44 dp plum pill bottom right; it practises the passage again on the same piano. Back goes to the
  pianos.
- **Not found**: the error card "Couldn't find this run" with "Back to pianos".
- **Unavailable** (the store can't be read): the error card "Couldn't load this run." with "Retry" and "Back to
  pianos".

## Settings screen

Landscape: one centred column, at most 600 dp wide, scrolling, with the back arrow and title at its top. Opened
from the rail's gear (TalkBack "Settings"); back returns to the previous screen.
Grouped rows under plum group titles, every target at least 44 dp, every change stored at once.

- **Practice**: "Daily practice time" as a three-way segmented control (15, 20, 30 min; each segment is read as
  "20 minutes"), then "Weekly goal" with the value below ("4 days a week") and a minus and plus stepper (read as
  "Fewer days" and "More days"; each disables at its end of 1 to 7).
- **Learners** (the first group, once a learner exists): a row "Practising as Ann" with a "Rename" text button (a
  dialog with a name field of at most 30 characters and Save, disabled while blank, and Cancel), then three rows of
  at least 44 dp: "Switch learner" (opens the picker; disabled with one learner), "Add a learner" (opens the
  onboarding for a new learner; back from its name step returns here) and "Delete this learner" (disabled for the last
  learner). Delete asks "Delete Ann? Their progress on this phone is removed." with Delete and Cancel; afterwards the
  picker opens when 2 or more learners are left, else Today.
- **Sync** (below Learners): signed out, a "Sign in with Google" row (at least 44 dp, read as a button) with the note
  "Keeps every learner's progress in a hidden folder of your Google Drive. Only this app can see it."; disabled with
  "Sign-in isn't available on this phone or in this build" when Play services or a registered key is missing; a
  cancelled sign-in changes nothing and a broken one adds "Sign-in didn't work. Try again." Signed in: "Signed in as
  <email>", under it, in the error colour, "Sync paused: <reason>" only when the learner must act ("Sign in again" with a
  button of that name, "Your Google Drive is full", "Update the app to sync"; network trouble shows nothing), then
  "Sign out" and "Delete my data in Drive". Sign out asks "Sign out? Progress stays on this phone and in Drive."; Delete
  asks "Delete every learner's progress from Google Drive? It stays on this phone. Other phones signed in with this
  account will upload theirs again at their next sync." and signs out after it; offline it says "Connect to the
  internet to delete" under the row and nothing changes. There is no "Sync now" and no "Last synced". A learner delete
  in Learners reads "… on this phone and in Google Drive" while signed in.
- **"Same learner?" dialog** (after the first sign-in on a phone, when learners here are not in Drive): a title, then
  per such learner a heading "<name> on this phone is…" over radio rows, one per Drive learner by name and "A new
  learner", preselected by name (a Drive learner can be chosen by one row; choosing it takes it from the other); Cancel
  (signs out again, changes nothing) and Continue (merges the matched learners' runs and reviews).
- **Playing**: the "Click in timed runs" switch, the same choice as the practice screen's click glyph.
- **Pedal to continue** (below the click switch): a switch, on by default, with the note "Tap the sustain pedal to go
  on in lessons, quizzes and results." Stored at once.
- **Note names on keys** (below the pedal switch, in the Playing group): two radio rows, "Auto: shown while you
  learn them, then faded" (the default) and "Off". Stored at once; applies when the next screen opens.
- **Strictness** (below the note names rows, in the Playing group): "Strictness" with three radio rows, each a title and
  a one-line description: "Gentle: more room for timing and slips", "Standard: the default", "Strict: tight timing,
  few slips". The whole row selects and reads as a radio button; a change applies to the next run.
- **Updates**: the "Check for updates" switch with the note "Checks GitHub once a day for a new version. Sends
  nothing about you." The whole row toggles and reads as a switch.
- **Your plan** (the last group): one row "How well the plan predicts you" with a chevron, at least 44 dp, read as a
  button; it opens the retention report.
- **Storage failure**: the usual `errorContainer` card "Couldn't save the settings. Try again." with Dismiss; the
  controls show what is stored.

## Who's practising? (picker)

Shown on every cold start when the phone has 2 or more learners, after a delete that leaves 2 or more, and from
Settings → "Switch learner". Landscape, one centred column at most 480 dp wide: the heading "Who's practising?" and each
learner's name as a filled, full-width button at least 64 dp high, the learner who practised last first. A tap makes
that learner active and opens Today (or the onboarding, if that learner never finished it). Back closes the app on a
cold start and returns to Settings when opened from there. With one learner there is no picker. A learner list that
can't be read shows "Couldn't load the learners." above the buttons.

## Retention report screen

Opened from Settings → "Your plan"; back returns to Settings. Landscape: back arrow and the title "How well the plan
predicts you", then one centred column, at most 600 dp wide, scrolling.

- **Not enough reviews** (fewer than 30 qualifying): "Not enough reviews yet: 12 of 30." and a note that after 30
  reviews this shows how close the plan's prediction was. No chart.
- **Enough**: the sentence "The plan expected 90% recall; you recalled 87%." (rounded), then a square `Canvas` chart:
  x is predicted recall from 50 to 100% (lower bins clamp to the left edge), y is observed recall from 0 to 100%, a
  dashed diagonal, and one plum dot per non-empty bin with its review count beside it; a bin with fewer than 5
  reviews is a hollow ring. Axis labels "Predicted" and "Recalled"; below, "Hollow dots: fewer than 5 reviews."
  TalkBack reads the chart as one node: "Predicted 85%, recalled 82%, 14 reviews. Predicted 92%, recalled 90%, 22
  reviews." The sentence reads normally.
- **Storage failure**: the usual `errorContainer` card "Couldn't load your reviews." with Retry.
- Colours from the theme tokens, light and dark; no animation.

## Onboarding screen

Shown once per learner, on first launch (or from Settings → "Add a learner"), until `onboarded` is stored; then the app opens on Today. Landscape, page colour, one step at
a time (no accounts, no sign-in line). Every step splits into a left pane (about 45%: the step title, the explanation
and the picture or key strip, with four step dots and "Step n of 4" under it) and a right pane (about 55%: the controls,
that is the connection line and buttons, the "Not found?" hint or the start-point cards). Each pane scrolls on its own.

1. **What's your name?**: the left pane explains that everyone who plays on the phone keeps their own plan and
   progress; the right pane has a name field (label "Name", placeholder "Me", at most 30 characters) and a "Next"
   pill button that stays disabled while the name is blank. Next creates the learner and makes them active; nothing of
   the learner is stored before it. A failed save says "Couldn't save your name. Try again." A learner who never
   finished the onboarding resumes it without this step. If the phone already knows a piano (the last Bluetooth piano
   it connected to) and it is connected now, the next two steps are skipped and the start point opens on that piano.
   From Settings, back on this step gives up and returns to Settings; on a first launch back closes the app.
2. **Press any key on your piano**: the line "Searching for your piano…" becomes "Connected · FP-30X" (polite live
   region) as soon as a piano is listed (a Bluetooth piano once the scan has connected it), and the first note on any
   listed input picks that piano. A listed piano that drops keeps the line for 5 s, since a Bluetooth link often
   comes back by itself. While the line names a piano, plain text under it says "Press any key to continue." (the
   first note moves on; there is no Continue button). After 30 s without a note, the button "Not found? Open the piano list" opens Pianos,
   with the Bluetooth pianos the search connected still connected; the back button or gesture returns here. Under that
   button a line explains that pianos turn Bluetooth off when idle and need switching off and on again.
3. **Hear it, then play it back**: a card with five keys (C to G, C, E and G in the primary container colour). The piano
   plays C4, E4, G4 (500 ms apart, velocity 80), the card says "Play C, E, G" and any octave counts. A piano with no MIDI
   output skips the playing; the keys are then read as "C, play this key". A match says "You just played your first chord
   by ear." with Continue; a miss says "Close! Start again from C." with Replay, and Skip joins it after three misses.
4. **Where do you want to start?**: two cards, "Test me" (filled; a one-line summary) and "Start from the beginning"
   (Unit 0, nothing assumed). Each card is one 44 dp-high-or-more button. "Test me" plays up to six pieces, one per
   unit (`docs/algorithms/learner-model.md`, "The placement test"). A piece fills the screen: a header "Piece 3 of 6 · Hold
   and play" with a "Stop here" text button on the right, and under it the practice screen (wait mode, no hints, no Hint
   button, no tempo chips; its own back arrow also stops the test). When the piece is done the two-pane step returns:
   the header and a one-line verdict (polite live region), "Passed, next piece" with a "Next piece" button, or "That's
   where we'll start" with Continue, which saves the start and opens Today. A failed save shows the `errorContainer`
   card "Couldn't save your start point. Tap again to retry." and the same button retries.

## Ear screen

Landscape, opened by Today's Ear card; back (or Done) returns to Today after the piano is closed. Two panes. Left
(about 45%): a back arrow (TalkBack "Back"), the skill title and "Skill 1 of 3", the counter "Item 2 of 4" (read out)
with a progress bar, the prompt, the feedback line and the Replay, Show me or Next buttons. Right (about 55%): the answer
buttons or key strip. Each pane scrolls on its own; the summary is one scrolling column.
- **Identify** item: "Listen, then choose what you heard." and the choices as outlined buttons of at least 48 dp, stacked in the
  right pane. **Echo** item: "Listen, then play it back on your piano." and a strip of five keys (C4 to G4).
- The prompt reads "Listening…" while the item sounds. **Replay (2 left)** plays it again (disabled when none are left).
- A wrong answer says "Not quite. Listen again." (polite live region) and offers **Show me**. After a second wrong answer
  or Show me, the answer is shown: for identify the answer button is filled and carries a check mark, for echo the keys
  of the answer are filled with a check mark before the letter, and the line says "Here is the answer. Listen once
  more." with a **Next** button.
- **Summary**: "Ear practice done", "3 skills · 10 of 12 first try" and Done.

## Songs screen

Landscape, with the navigation rail (Songs selected; its glyph is a music note). A "Songs" heading above an adaptive
grid (cards at least 260 dp wide, so 2 to 3 columns): each unit's title spans the grid, followed by one bordered card
per piece in content order. Cards are at least 56 dp high; the grid scrolls and the storage error spans it.

- **Unlocked card**: the title and a progress line: "New", "rung 3 of 5" (the next rung to play, as on Today's Song
  card) or "✓ Mastered". Tapping opens Practice on that piece at its next rung (a mastered piece at its top rung);
  with no piano connected it opens Pianos.
- **Ticks**: a piece whose course concepts are all passed (a clean wait-mode run with no hint) shows a plum "✓" before
  its title and TalkBack adds "Passed"; when they are all Learned too (quizzed unaided on a later day) it shows "✓★" and
  TalkBack says "Learned". A piece that exercises the suggested next concept shows a "Next" chip beside its title and
  TalkBack adds "Suggested next".
- **Takes**: a card of a piece with a full run has a "Takes" text button under its progress line (48 dp high; TalkBack
  "Takes of <piece>"); it opens the takes sheet and not Practice. The modal bottom sheet is titled "<piece> · takes" and
  lists the Day 1 run pinned first (labelled "Day 1"), then the latest 10 full runs newest first, Day 1 not repeated.
  A row shows the date ("25 Nov"), "♩ = 72" or "wait mode", the band word (clean, good, keep practising), the note
  timing lane (the lane shared with Progress) and a Play or Stop text button (48 dp). TalkBack reads the button as
  "25 November, crotchet 72, good, 14 notes, 2 off the beat. Play." One take sounds at a time; closing the sheet,
  leaving Songs or opening Practice stops it. A storage error shows "Couldn't load the takes." with Retry.
- **Locked card**: dimmed, with a lock and "Needs: <skill title>"; not tappable. TalkBack reads "Locked. Needs <skill
  title>."
- **Storage error**: an `errorContainer` card with Retry. The list reloads when the screen is opened again after a run.

## Lesson screen

Landscape (915×412 dp), no rail. Left pane (about 40%): a back button and the concept's title, the concept's animation (see "Card animations") and
the one-line What, with a "More" text button (44 dp, "Less" once open) that opens Why, How and When in place, then the
dot row. The four fields stay required in the content; only the card's view is short. Right pane (about 60%): the content of
the current step; only this pane changes between steps. A key strip runs along the bottom.

- **Dots**: five tappable buttons (44 dp or more) with the step name under each; filled up to the current step, the
  current name in bold. Any dot jumps to its step. TalkBack reads "Step 3 of 5, Try, current". When the Try is a
  passage the Try dot reads "In Use" (TalkBack "Step 3 of 5, Try, in Use") and jumps to Use.
- **Why**: the card's animation (when the concept has one; the left pane shows it in the other steps), the card's Why line and "Next". **See**: "Watch and listen: the keys light as they sound." with "Play again"
  (off while sounding) and "Skip"; when a hand can play the demo (`HandDemo`: white keys only, at most five of them),
  five fingers with number badges sit over the key strip, the thumb on the lowest key (the left hand: the highest),
  and each presses its key (4 dp down, darker fill, solid badge) as it sounds; after the last press the hand stays
  0.6 s and fades, then a "Your turn" chip shows above the strip. Reduced motion: nothing moves or fades, only the
  pressed finger's fill and badge change. TalkBack reads "Fingers 1, 2, 3 play C, D, E" on the strip; a concept with nothing to hear says "Watch the hand" with "Next". **Try**: the
  per-check instruction, the progress ("3 of 8", "✓ Well done" when passed), "That was D♯4. Waiting for D4." after a
  wrong key (a polite live region) and a big count-in numeral for checks with a click; "Skip" is always there; a
  dropped piano is explained in place. **Use**: the first passage's title, "Play it" (opens Practice in wait mode, which
  ends in Results with "Finish lesson") and "Next". **Recap**: "You’ve learned <concept>. Next: <next concept>." (the next concept not passed yet, as on Today's Next card; when this one isn't passed, "<concept> isn’t passed yet: play its Try and Use to pass it. It stays next on Today." and only "Done") with
  "Next lesson" and "Done", or "You've finished the course!" with "Done".
- **Hands-free** (ADR 0027): with "Pedal to continue" on and the piano connected, a tap of the sustain pedal does
  what the step's main button does (Why and See: go on, Use: "Play it", Recap: "Next lesson", or "Done" at the end of
  the course); a Try ignores it. A concept that uses the pedal as music is meant to ignore it too: the lesson has the flag for that, but nothing sets it yet; it is wired when course 2's pedal unit adds pedal concepts. A small line beside the button
  says "Tap the pedal to continue" (TalkBack reads it as part of the button). Why moves on by itself after 4.6 s (one
  animation loop and its rest), See when the demo ends (a concept with nothing to hear: after 4.6 s), Use opens
  Practice after 1.5 s unless the lesson was just reopened there; Recap always waits. Playing the demo again by hand
  does not move on. Any tap or pedal tap moves on early; dots and back still work.
- **Key strip**: whole octaves around the Try's notes (at least two; the whole keyboard for "every C"). Sounding or
  held keys are blue, the key of a wrong press grey, and the expected key glows in the accent (always for a lit key or
  a sequence, after a wrong key for the rest). Letters on the keys follow the same rules as the practice strip's
  (the glowing keys are the ones to play; a wrong key's hint letters show only while the check is live); keys are
  24 dp wide, so the letter is capped at 40% of that.
- The step is saved as it changes and the lesson reopens there; a finished lesson reopens at Why.

## Quiz screen

Landscape like the lesson, no rail. Left pane (about 30%): a back button and a small "Quiz 2 of 3" header; a quiz that
shows a note on the staff draws a mini treble staff with it below (TalkBack reads "A note on the staff: G4"). Right
pane: the prompt ("Play every F", "A skip up from E4", "Hold C4 for 2 clicks"), the progress ("1 of 3", "✓ Well done"),
the gentle wrong-key hint in a polite live region ("That was F4. G is in the three black keys, just left of the middle
one."; a chord says "Try again"), a count-in numeral for quizzes with a click and "Skip", always visible. The key
strip runs along the bottom: held keys lit, the wrong key grey, the expected key glowing after a wrong key. There is no
See step and no card. After the last quiz the right pane reads "3 quizzes: 2 clean" with "Done" back to Today; a pedal
tap there is "Done" too, with the "Tap the pedal to continue" line beside the button (not during a quiz). The
piano is handed over as practice does: leaving closes it first.
- **Note names**: the quiz strip never letters keys by stage (a prompt like "Play the E" must not be answerable by reading letters); only a wrong key's hint letters the pressed and the right key while the check is live, and none with the setting Off.


## Card animations

Each concept card has a short looping animation, shown on the lesson's Why step and in the card pane (`CardAnimation` in
`feature/lesson`). A concept's animation is a scene: data in the engine's content (`CardScenes`), written in one shared
vocabulary (`SceneAction`: light a key, show a finger, pose the hand, draw a staff note, highlight keys, pulse the beat,
caption). One renderer draws every scene, so the animations stay consistent by construction. A concept that needs a
new kind of action extends the vocabulary in its own spec and this section; it never draws ad hoc.

- **Time**: every loop lasts exactly 4000 ms, followed by a 600 ms rest with everything faded, then repeats. Every cue
  fades in and out over 150 ms with `FastOutSlowInEasing`; there is no other motion curve (the loop clock itself is
  linear). Cues start inside the loop and end by its end.
- **Stills**: a pose the learner must copy (the Unit 0 hand shape) is a still picture, not a loop: `CardScene.still` set,
  no cues, a swappable vector drawable with localized labels and leader lines over it (`CardStillView`). It never
  animates, with or without reduced motion; at a large font the labels stack under the picture.
- **Reduce motion** (system animations off): the frame at the middle of the loop (2000 ms), not animated. TalkBack
  reads the scene's description and nothing else of the stage.
- **Stage**: 16:9. The keyboard is always the bottom 40% (white keys evenly across the width, black keys 60% as wide
  and tall), the staff above it, the hand over the keys, the caption at the top and the beat dot in the top right.
  The keyboard never mirrors in right-to-left layouts (pianos don't); captions follow the locale.
- **Colours**, all from theme tokens so light and dark match: a lit key is the accent (60% opacity); a strong key is
  the accent at full opacity with a 2 dp ring; a highlight is an outline in outline-variant; a finger number is an
  accent chip with on-accent text; the staff uses the practice staff's colour; the hand is an outline in
  on-surface-variant.
- **Strokes**: one weight, 2 dp, for the hand, outlines, key borders and the staff.
- **Hand**: five rounded plum-outline fingers and no palm (a curved pose bends them), the same in every scene, with the thumb over the
  pose's key (mirrored for the left hand). A curved pose bends the fingers only.
- **Captions**: at most 24 characters, one at a time, so they fit the narrow pane at font scale 2.0. They are content
  text and not translated yet.
- **Goldens**: every scene at its midpoint frame, light and dark (`CardScene_*` in `feature/lesson/screenshots/`).

## Pianos screen

Landscape: a header across the top (back arrow when it was opened from another screen, and the title; the settings gear
lives on Today; the title is "Pianos"), then two panes. The left pane (about 45%) holds the error card, the devices list, the Scan button,
the scanned pianos, the connection status and the practice button, then a collapsed section "Advanced" (fine-tune
timing, the record and export buttons and the contribution kit; collapsed every time the screen opens, not saved); the
right pane (the rest) is the note log. Each pane scrolls on its own. When a Bluetooth scan ends with no piano found
and none listed, a line under "No piano found" says pianos turn Bluetooth off when idle and need switching off and on
again; it goes when a scan starts or a piano is listed.

The piano the app has connected (auto-connect `Ready`) is selected on its own, until the learner picks a piano
themself; their choice is never overridden. While the selected piano is connected over Bluetooth, a line under the
status says "Connected through Piano Anchor. Android's Bluetooth settings won't list it — that's normal."

Under the devices, a section "Paired with this phone" lists the known pianos that are not listed (bonded to the phone,
or the remembered one), each with a "Connect" text button (TalkBack: "Connect FP-30X"). While its connect runs the row
reads "Connecting…" in place of the button and the status line says "Connecting to FP-30X…"; a failed connect shows the
"not available" card. Scanned pianos that are already known appear only under "Paired with this phone".

The piano connected last through onboarding or Pianos is remembered. Its row on Pianos, in "Paired with this phone"
when it is not listed, has a "Forget" text button (TalkBack: "Forget FP-30X"): it disconnects the piano and keeps it
out of the automatic connect, also after the app restarts. A forgotten piano stays under "Paired with this phone" with
"Connect"; an explicit Connect lifts the exclusion. Connect never remembers the piano by itself: it starts the
first-note check ("Play any key on FP-30X."), and the first note remembers it.

Paired devices the phone has no MIDI service for (for example a Bluetooth LE keyboard bonded before it was ever used
for MIDI) sit in a group "Other paired Bluetooth devices", closed at first (TalkBack: "Other paired Bluetooth devices,
collapsed"; "expanded" when open), shown only when there is one. Each row has a "Try as piano" text button (TalkBack:
"Try FP-30X as piano") and reads "Connecting…" while it runs. If it answers as a MIDI piano it is listed and the
first-note check starts on it. If not, a card in the "not available" style says "<name> didn't answer as a MIDI
piano." with "Dismiss", the row stays and nothing keeps reconnecting it. Nothing in either group connects by itself.
The group refreshes when Pianos opens, after a scan and after a connect.

When the automatic connect has failed three times on a paired piano, a card at the top of the devices says "Can't reach
<name>. Is it switched on? If it was paired with another phone or reset, remove it in Bluetooth settings, then turn the piano off and on."
with a "Bluetooth settings" button. A scan the platform could not run (not Bluetooth being off) gives the error card
"Couldn't search right now. Try again in a few seconds."

When several inputs are connected and none is remembered, a card at the top of the devices asks "Which piano are you
playing?", with one outlined button per candidate ("FP-30X · BLE", 48 dp; TalkBack "Use FP-30X"). Every listed input
that is not the selected piano also has a "Use this piano" text button on its row (TalkBack "Use FP-30X"). Both start the
**first-note check** on that input: it is selected (its note log is the only reader) and the line "Play any key on
FP-30X." appears. Its first Note On remembers the piano and the line becomes "FP-30X is your piano." for three seconds;
CC, pedal and clock messages don't count. After 20 seconds without a note the line says "No notes from FP-30X. Try
another piano." and nothing is remembered. Leaving Pianos ends the check. A remembered piano that comes back is never
re-checked. The check lines are polite live regions. Today's "Use <other>" chip opens Pianos and starts this check for
that piano. Onboarding step 2 is unchanged: it is a chooser and a check in one.


## Today screen

The start screen, landscape, in three panes read left to right: a navigation rail (Today selected, Songs, Pianos,
Settings gear; shared by Today and Songs as `AppNavRail`; every item has a text label), the plan (a scrolling column
that takes the rest of the width) and a side pane about 280 dp wide. The plan holds the storage
error card (always first), the greeting and the session hero; the side pane holds the piano chip (fixed at its top,
never scrolled away; "Bluetooth", not "BLE"), the week card,
"Practised 9 of the last 16 days" and the update banner. The old per-card layout is gone (ADR 0028).

- **Greeting**: by time of day ("Good morning" from 05:00, afternoon from 12:00, evening from 18:00; nothing shows
  until the plan has loaded, so there is no wrong first greeting) and the line
  "Middle C is calling." naming the cold-open skill ("Ready when you are." with none).
- **Piano chip**: name, USB or BLE and the latency offset when calibrated, e.g. "FP-30X · BLE · 18 ms" for the
  Ready piano; it follows `PianoAutoConnect`, which starts whenever the app comes to the foreground (no scan UI, no
  dialog): "Connecting…" while it connects a Bluetooth piano; "No piano" when there is nothing to try yet;
  "Bluetooth off" when Bluetooth is off (taps open Pianos); "Choose a piano" when two or more inputs are listed with
  none remembered (taps open Pianos); "<name> not found" when the remembered piano is gone (taps open Pianos), or
  "<name> not found · Use <alternative>" when another input is listed (taps switch `lastPiano` to that alternative);
  "Can't reach <name>" after three failed opens (taps open Pianos, which explains the fix); "Allow Bluetooth" when the
  Bluetooth permission was never granted (the tap asks for it, the same request as Pianos; no prompt opens by itself).
- TalkBack reads the plan first, then the side pane.
- **Session hero**: one card, "Today · about 25 minutes", a segmented bar showing progress (a filled segment for
  the minutes finished, then one dimmed segment per step still to do, as wide as its minutes; empty at 0 min), the
  caption "0 of 25 min" (TalkBack reads "0 of 25 minutes done, 5 steps"), the **Start session** button and a text
  button **Choose steps**. Start runs every step still to do today; with no piano connected it opens Pianos. With the
  pedal control on and a piano connected the button carries "Tap the pedal to start" (to continue once a step is finished) and a pedal tap starts.
- **Trim view** (Choose steps): the same card lists the steps, each with a switch (48 dp target, described as
  "Learn: Middle C, 9 minutes"), its title and minutes, a button "Start 4 steps · 21 min" (disabled at 0 steps) and
  "Back to the whole session". Switched-off steps are left out of that run only.
- **Done for today**: once the recap was reached the hero says "Done for today" with "Practise more", which starts
  the session again.
- **Course strip** (spec #345): a compact outlined card below the hero in the plan column, same shape and palette as
  the hero, about 80 dp tall so it shows at 915 x 412 dp. A small label names the place, "Unit 1 · Five-finger tunes"
  (or "Course complete"), then one row: the concept before the current one, the current one (plum outline, bold) and
  the one after, each a chip with a mark, the concept's title and a state word, and a **Full path** text button.
  States are words and marks, never colour alone: Learned (★), Practised (✓, passed), In progress (a lesson left
  mid-way), Next (●, the concept to learn) and Not started (○). **Review due** follows the state word in the tertiary
  colour: a review is not a position on the path, so a practised concept can be due. A saved lesson step wins over
  Learned and Practised ("In progress": the lesson can be resumed). The current chip is twice as wide as its
  neighbours, so its full title shows. TalkBack reads one description
  per chip, "Unit 0, Steady beat, Practised, review due". Full path opens every unit and concept as rows inside the
  card (the plan scrolls); it comes into view at the current concept, and **Back to current concept** returns to it
  after exploring; **Hide full path** closes it; **More songs** opens Songs, the route to the optional repertoire.
  Every concept is open: a tap opens its lesson on the connected piano, or Pianos when none is connected. The strip
  is absent while the plan can't be read. It never replaces Start: the hero keeps its single action and pedal hint.
  Marks come from `CourseMarksLoader` and `CoursePath` (the same passed and learned rules as Songs), the due reviews of
  the plan and `Settings.lessonSteps` for lessons left mid-way. Not built yet (follow-ups): showing the last confirmed
  checkpoint of a paused session, and returning to a selected concept after a piano connects.
- **Week card**: "This week · 3 of 4 days" with a dot per goal day, "3-week streak", and while the week can be paused
  "Busy week? **Pause this week**" with "Paused weeks never break your streak." Pausing asks to confirm. A paused week
  reads "This week is paused" with no button. Dots at the bottom show the pauses left (two at most, one comes back
  four weeks after it was used).
- **All caught up**: "All caught up. Play a song or come back tomorrow." above the hero, if nothing but a song or
  sight-reading is due.
- **Storage error**: an `errorContainer` card with Retry. The list reloads when the screen is opened again after a run.

## Session flow

After Start session the app runs the steps one after another (ADR 0028): each step's own screen (lesson, practice,
ear, quizzes, sight-reading) opens by itself, and when it finishes the flow takes over.

- **Between steps**: a strip under the header (58 dp, wraps taller when the width or font needs it; the colours of the
  practice goal strip). On the left the path of today's steps as chips ("✓ Warm-up › ✓ Learn › Practise › Ear": done,
  next and ahead; the row scrolls sideways). Then "Next: <step title>", a small countdown ring with "in 7"
  (`SESSION_NEXT_COUNTDOWN_S` seconds, then the next step opens), **Pause** (it turns into **Resume**), **Skip step**
  and **Continue now**. Below the strip a centred card says what the step just finished achieved, read from the stores: Warm-up "Warm-up
  done · 3 reviews" with one ✓ per recalled review (TalkBack "2 of 3 recalled"), Learn "Learned: <skill>" or "Practised:
  <skill>" while not yet passed, Play along "Played along: <piece>", Ear "Ear training · 2 skills". A step with nothing
  recorded (or an unreadable store) falls back to "✓ <short step name> done". The next
  song's reason and its "Or play" button sit under it. A pedal tap with the pedal control on opens the next step at
  once. With reduced motion the ring does not animate; the number still counts. TalkBack announces "Next: <step> in N
  seconds" once (a polite live region) and does not read the seconds as they change.
- **Play along**: a song with a chord line has a step after Practise, "Play along: <title>", at the song's current timed
  rung (the slowest timed rung before any clean timed run) with the chord chip on. Its minutes come out of the song's
  share, so the hero's total is unchanged. Choose steps switches Practise and Play along of one song together.
- **Rest check**: when the later-day check is due, Today's first step is the warm-up "New music: keep the beat through
  a rest" (1 minute, skippable). Its practice screen shows a still score (`StaffView`, nothing scrolls), no key band or
  note letters, no tempo chips or mode switch, and the click only in the lead-in (even with the click off); the Hint button stays and makes the
  take aided. Results add one line: "You came in early|late after the rest in bar N." or "You missed the note after
  the rest in bar N." with **Practise the rest** (the lesson at Try), then **Try again** while takes remain or
  "Tomorrow, a new phrase."; a clean take says "Shown in new music. Kept the beat through the rest."; a hinted take
  adds "With a hint this time, so it doesn't count yet."
- **Recap** after the last step: three columns, "Time played" (minutes), "Steps done" and "What you learned" (skills
  that became learned during the run, at most three), then a tip naming the passage and bars of the weakest spot of
  the run's practice, or "No weak spot stood out", a "Step by step" list of those result lines in step order, and
  **Done** (back to Today).
- **Leaving**: system back or the back arrow on a step asks "Leave today's session?" (Keep going / Leave). Leaving
  keeps the finished steps done. Start again resumes at the first unfinished one. After the Practise take is saved,
  Results offers **Continue**. A clean guided Wait take instead prepares the first timed take on the same score, with
  Results and **Continue** after that timed take.

## Lesson screen

Landscape (915×412 dp), no rail. Left pane (about 40%): a back button and the concept's title, the concept's animation (see "Card animations") and
the one-line What, with a "More" text button (44 dp, "Less" once open) that opens Why, How and When in place, then the
dot row. The four fields stay required in the content; only the card's view is short. Right pane (about 60%): the content of
the current step; only this pane changes between steps. A key strip runs along the bottom.

- **Dots**: five tappable buttons (44 dp or more) with the step name under each; filled up to the current step, the
  current name in bold. Any dot jumps to its step. TalkBack reads "Step 3 of 5, Try, current". When the Try is a
  passage the Try dot reads "In Use" (TalkBack "Step 3 of 5, Try, in Use") and jumps to Use.
- **Why**: the card's animation (when the concept has one; the left pane shows it in the other steps), the card's Why line and "Next". **See**: "Watch and listen: the keys light as they sound." with "Play again"
  (off while sounding) and "Skip"; when a hand can play the demo (`HandDemo`: white keys only, at most five of them),
  five fingers with number badges sit over the key strip, the thumb on the lowest key (the left hand: the highest),
  and each presses its key (4 dp down, darker fill, solid badge) as it sounds; after the last press the hand stays
  0.6 s and fades, then a "Your turn" chip shows above the strip. Reduced motion: nothing moves or fades, only the
  pressed finger's fill and badge change. TalkBack reads "Fingers 1, 2, 3 play C, D, E" on the strip; a concept with nothing to hear says "Watch the hand" with "Next". **Try**: the
  per-check instruction, the progress ("3 of 8", "✓ Well done" when passed), "That was D♯4. Waiting for D4." after a
  wrong key (a polite live region) and a big count-in numeral for checks with a click; "Skip" is always there; a
  dropped piano is explained in place. **Use**: the first passage's title, "Play it" (opens Practice in wait mode, which
  ends in Results with "Finish lesson") and "Next". **Recap**: "You’ve learned <concept>. Next: <next concept>." (the next concept not passed yet, as on Today's Next card; when this one isn't passed, "<concept> isn’t passed yet: play its Try and Use to pass it. It stays next on Today." and only "Done") with
  "Next lesson" and "Done", or "You've finished the course!" with "Done".
- **Hands-free** (ADR 0027): with "Pedal to continue" on and the piano connected, a tap of the sustain pedal does
  what the step's main button does (Why and See: go on, Use: "Play it", Recap: "Next lesson", or "Done" at the end of
  the course); a Try ignores it. A concept that uses the pedal as music is meant to ignore it too: the lesson has the flag for that, but nothing sets it yet; it is wired when course 2's pedal unit adds pedal concepts. A small line beside the button
  says "Tap the pedal to continue" (TalkBack reads it as part of the button). Why moves on by itself after 4.6 s (one
  animation loop and its rest), See when the demo ends (a concept with nothing to hear: after 4.6 s), Use opens
  Practice after 1.5 s unless the lesson was just reopened there; Recap always waits. Playing the demo again by hand
  does not move on. Any tap or pedal tap moves on early; dots and back still work.
- **Key strip**: whole octaves around the Try's notes (at least two; the whole keyboard for "every C"). Sounding or
  held keys are blue, the key of a wrong press grey, and the expected key glows in the accent (always for a lit key or
  a sequence, after a wrong key for the rest). Letters on the keys follow the same rules as the practice strip's
  (the glowing keys are the ones to play; a wrong key's hint letters show only while the check is live); keys are
  24 dp wide, so the letter is capped at 40% of that.
- The step is saved as it changes and the lesson reopens there; a finished lesson reopens at Why.

## Quiz screen

Landscape like the lesson, no rail. Left pane (about 30%): a back button and a small "Quiz 2 of 3" header; a quiz that
shows a note on the staff draws a mini treble staff with it below (TalkBack reads "A note on the staff: G4"). Right
pane: the prompt ("Play every F", "A skip up from E4", "Hold C4 for 2 clicks"), the progress ("1 of 3", "✓ Well done"),
the gentle wrong-key hint in a polite live region ("That was F4. G is in the three black keys, just left of the middle
one."; a chord says "Try again"), a count-in numeral for quizzes with a click and "Skip", always visible. The key
strip runs along the bottom: held keys lit, the wrong key grey, the expected key glowing after a wrong key. There is no
See step and no card. After the last quiz the right pane reads "3 quizzes: 2 clean" with "Done" back to Today; a pedal
tap there is "Done" too, with the "Tap the pedal to continue" line beside the button (not during a quiz). The
piano is handed over as practice does: leaving closes it first.
- **Note names**: the quiz strip never letters keys by stage (a prompt like "Play the E" must not be answerable by reading letters); only a wrong key's hint letters the pressed and the right key while the check is live, and none with the setting Off.


## Card animations

Each concept card has a short looping animation, shown on the lesson's Why step and in the card pane (`CardAnimation` in
`feature/lesson`). A concept's animation is a scene: data in the engine's content (`CardScenes`), written in one shared
vocabulary (`SceneAction`: light a key, show a finger, pose the hand, draw a staff note, highlight keys, pulse the beat,
caption). One renderer draws every scene, so the animations stay consistent by construction. A concept that needs a
new kind of action extends the vocabulary in its own spec and this section; it never draws ad hoc.

- **Time**: every loop lasts exactly 4000 ms, followed by a 600 ms rest with everything faded, then repeats. Every cue
  fades in and out over 150 ms with `FastOutSlowInEasing`; there is no other motion curve (the loop clock itself is
  linear). Cues start inside the loop and end by its end.
- **Stills**: a pose the learner must copy (the Unit 0 hand shape) is a still picture, not a loop: `CardScene.still` set,
  no cues, a swappable vector drawable with localized labels and leader lines over it (`CardStillView`). It never
  animates, with or without reduced motion; at a large font the labels stack under the picture.
- **Reduce motion** (system animations off): the frame at the middle of the loop (2000 ms), not animated. TalkBack
  reads the scene's description and nothing else of the stage.
- **Stage**: 16:9. The keyboard is always the bottom 40% (white keys evenly across the width, black keys 60% as wide
  and tall), the staff above it, the hand over the keys, the caption at the top and the beat dot in the top right.
  The keyboard never mirrors in right-to-left layouts (pianos don't); captions follow the locale.
- **Colours**, all from theme tokens so light and dark match: a lit key is the accent (60% opacity); a strong key is
  the accent at full opacity with a 2 dp ring; a highlight is an outline in outline-variant; a finger number is an
  accent chip with on-accent text; the staff uses the practice staff's colour; the hand is an outline in
  on-surface-variant.
- **Strokes**: one weight, 2 dp, for the hand, outlines, key borders and the staff.
- **Hand**: five rounded plum-outline fingers and no palm (a curved pose bends them), the same in every scene, with the thumb over the
  pose's key (mirrored for the left hand). A curved pose bends the fingers only.
- **Captions**: at most 24 characters, one at a time, so they fit the narrow pane at font scale 2.0. They are content
  text and not translated yet.
- **Goldens**: every scene at its midpoint frame, light and dark (`CardScene_*` in `feature/lesson/screenshots/`).

## Pianos screen

Landscape: a header across the top (back arrow when it was opened from another screen, and the title; the settings gear
lives on Today; the title is "Pianos"), then two panes. The left pane (about 45%) holds the error card, the devices list, the Scan button,
the scanned pianos, the connection status and the practice button, then a collapsed section "Advanced" (fine-tune
timing, the record and export buttons and the contribution kit; collapsed every time the screen opens, not saved); the
right pane (the rest) is the note log. Each pane scrolls on its own. When a Bluetooth scan ends with no piano found
and none listed, a line under "No piano found" says pianos turn Bluetooth off when idle and need switching off and on
again; it goes when a scan starts or a piano is listed.

The piano connected last through onboarding or Pianos is remembered. Its row on Pianos (when it is listed) has a
"Forget" text button (TalkBack: "Forget FP-30X"): it disconnects the piano and stops Today reconnecting it.

## Today screen

The start screen, landscape, in three panes read left to right: a navigation rail (Today selected, Songs, Pianos,
Settings gear; shared by Today and Songs as `AppNavRail`; every item has a text label), the plan (a scrolling column
that takes the rest of the width) and a side pane about 280 dp wide (it scrolls too). The plan holds the storage
error card (always first), the greeting, the cards and the session bar; the side pane holds the piano chip, the
weekly goal dots, "Practised 9 of the last 16 days" and the update banner.

- **Greeting**: by time of day ("Good morning" from 05:00, afternoon from 12:00, evening from 18:00) and the line
  "Middle C is calling." naming the cold-open skill ("Ready when you are." with none).
- **Piano chip**: name, USB or BLE and the latency offset when calibrated, e.g. "FP-30X · BLE · 18 ms"; "No piano"
  opens Pianos; "Connecting…" while the app reconnects the remembered piano in the background when Today opens, with
  no scan and no dialog; if that fails the chip reads "No piano", with no error card and no retry until Today opens
  again. Below it, the weekly goal dots (one per goal day, plum for each day practised since Monday).
- TalkBack reads the plan first, then the side pane.
- **Cold open** card: dark (`#2A2730`, light text, light button) with "Start cold open", the skill, its minutes and
  "n more to review". **New lesson**: surface with a border titled with the first unpassed concept, its passage and minutes, "Begin" and the "why now" line; it opens the lesson (absent once every concept is passed). **Song**: "♩ = 72 · rung 3
  of 5" (wait mode reads "Wait mode · rung 1 of 5") and "Continue". Each opens Practice on the card's passage and
  rung (the lesson card opens the lesson); with no piano connected a card opens Pianos.
- **Quizzes** card (first, when due skills have a quiz): surface with a 2 dp border in the primary colour, "Quick
  quizzes · 3", "About 1 min, checked by your piano" and "Start quizzes"; it opens the quiz screen.
- **Sight-reading** card (after the Song, while the level is open and today's exercise is unplayed): label
  "Sight-reading", the exercise title, "One unseen exercise · 4 min" and "Start sight-reading". It opens Practice in
  wait mode with no Hint button, tempo chips or perform switch. The card does not count against "All caught up".
- **Ear** card: surface with a 2 dp border in the ear accent (above), the label "EAR · 3 MIN" in amber,
  the first skill's title, "3 skills today" and an amber "Start ear" button. It opens the Ear screen with its skills.
- **Session bar**: Review, Lesson, Song, Sight-reading (tertiary colour) and (amber) Ear segments with widths proportional to their minutes (a zero
  segment is left out), decorative; the caption under it, "Today's 20 minutes: review 4, lesson 6, song 5, sight-reading 2, ear 3", is
  what TalkBack reads.
- **All caught up**: "All caught up. Play a song or come back tomorrow." above the Song card, if any.
- **Storage error**: an `errorContainer` card with Retry.
- Nothing animates (the mock's breathing dot is static).

## Progress tab
Landscape, with the rail (Today, Songs, Progress, Pianos, Settings; each item 48 dp high with a text label). Two
scrolling columns beside it.
- **Left**: the heading, a storage error card when a read failed (same card as Songs, with Retry), the week card
  ("This week · 3 of 4 days", a dot per goal day, the streak in weeks, "This week is paused" when paused and the dots
  of the pauses left; read-only, pausing stays on Today) and "Minutes by day": seven plum bars Monday to Sunday with
  a day label, today's bar outlined, a dash for a day without practice. Each column reads aloud as "Monday, 12 minutes".
- **Right**: "This week's highlights" (`docs/algorithms/week-highlights.md`): up to three two-line items, in this
  order: a course concept first passed that week (title over "new concept"), the piece with the biggest gain
  ("Ode to Joy at 85%" over "up from 70%") and the streak ("7-week streak" over "goal 4 days a week"), then
  "Next week: <concept>" for this week only; "A quiet week. Play a little today to start one." when there is nothing.
  TalkBack reads each item as one sentence ("Ode to Joy at 85 percent, up from 70"). Then, when a piece has two full runs on different days, "Day 1 vs today": the piece title, then a row per take with its
  date, a Play button (Stop while it sounds) and a lane of dots, one per played note, blue on the beat and timing
  orange off it (`timing` token). TalkBack reads each lane as "Day 1: 12 notes, 3 off the beat". With one full take
  (or all on one day) the same card frame shows "First full take saved", the piece title, the date, a Play button
  (Stop while it sounds) and "Play it again another day to hear what changed."; it is hidden only without a full take.
- **Last week and earlier weeks**: each day's column also draws the same weekday of the week before as an outlined
  ghost bar (1.5 dp `outline` border, radius 8) behind its plum bar, on one scale (the longest day of both weeks). A
  legend under the bars shows a plum square "this week" and an outlined square "last week". A "‹ Last week" text
  button under the heading steps back a week, down to the week of the first attempt. While browsing, the heading reads
  "Week of 10 November", a "This week" button returns, the legend reads "week of 10 Nov" and "week before", and the
  week card, the bars and the highlights (titled "That week's highlights", with no "Next week" line) follow the browsed week. "Day 1 vs today" never changes. The
  tab opens on this week every time. TalkBack adds "20 minutes the week before" to a column that has a ghost.
- **Timing miss**: under the take rows of "Day 1 vs today", "140 → 35 ms" (Space Grotesk 700, 26 sp) over "typical
  timing miss, Day 1 to today"; read aloud as "Typical timing miss: 140 milliseconds on Day 1, 35 today." Hidden when
  either take has no value (a wait-mode take, or no exact-pitch note).
Playing one take stops the other; leaving the tab stops playback. Goldens: `feature/progress/screenshots/`.

The **Start key** is off by default. In Settings, tap **Set** and press a key on the selected piano. The row names the
saved note and octave. **Off** clears it.

## Piano dropped dialog
Practice shows the quiet status line first (piano icon and "Reconnecting…" in amber) and this dialog after the delay.
When the piano drops under a screen that needs it, `PianoDroppedDialog` (`ui/shell`) opens once the drop has lasted
`RECONNECT_DIALOG_DELAY_MS` (2 s); shorter drops only show "Reconnecting…" on the header's piano chip. It is a Material 3
alert dialog that a tap outside does not close: a spinner (a still ring under reduced motion), "Piano disconnected",
"Reconnecting to <piano>…" and "Your place is kept. Keep your hands ready." A Bluetooth piano gets "Reconnect now"
(disabled while an attempt runs); a USB piano gets "Plug the cable back in." instead. After `RESUME_HELP_AFTER_MS` it adds
"Open Pianos" and "Not coming back? Turn the piano off and on." System Back calls `onBack`. Buttons are at least 48 dp.
The screens' wiring (practice first, then lesson and quiz) follows the spec issue #539.
