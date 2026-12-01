# Roadmap

Living plan for Piano Anchor. Update the status column in the same PR that changes it.
Status: ✅ done · 🔄 in progress · ⏳ planned.

## Phase 0 — Foundation
| Step | Status |
|---|---|
| Build scaffolding: KMP + Compose, formatter, detekt, 100% coverage gate, `fastCheck` | ✅ |
| CI, PR conventions (Conventional Commits, DCO), templates, contributor guide | ✅ |
| Architecture rules (Konsist) | ✅ |
| Security and supply-chain checks (CodeQL, Dependency Review, actionlint) | ✅ |
| Agent guide and docs (AGENTS.md, ARCHITECTURE, ADRs, glossary, docs check) | ✅ |
| Developer hooks (git hooks, Claude Code hooks) | ✅ |
| Phase 0 exit verification (negative checks fail CI) | ✅ |

## Phase 1 — Walking skeleton
Connect a piano → play C-D-E in wait mode → see a graded result → it is saved. One thin slice through every
layer (MIDI port and adapters, parser, matcher, grading, storage, one screen), then extract agent skills
and scaffolding from the real code.

| Step | Status |
|---|---|
| MIDI event types and byte-stream parser | ✅ |
| MIDI input/output ports, `FakePiano`, contract tests (1.2) | ✅ |
| Android MIDI adapter over `MidiManager`, USB + system-opened BLE (1.4a) | ✅ |
| Bluetooth LE MIDI discovery, connect and reconnect (1.4b) | ✅ |
| Note monitor with JSONL fixture export (1.4m) | ✅ (owner hardware check pending) |
| Monitor gives up reconnecting after `MONITOR_RECONNECT_GIVE_UP_MS` | ✅ |
| Instrument identity via MIDI Identity Request, in-memory instrument store (1.5) | ✅ (hardware check pending) |
| Wait-mode matcher and the built-in C-D-E passage (1.6) | ✅ |
| Grading (accuracy, band) and the attempt storage port (1.7) | ✅ |
| SQLDelight storage adapter for instruments and attempts (1.8) | ✅ (on-device check with the hardware check) |
| Wait-mode practice screen, Living Studio palette and fonts (1.9) | ✅ |
| Results screen: headline by band, Pitch tile, Try again (1.10) | ✅ |
| **Walking skeleton** | ✅ pending the owner's end-to-end hardware check (Owner device checks) |

## Next up
The task queue for `/next-task` (`.claude/skills/next-task/`): one item per session and PR, top first.
Feature PRs leave this list alone; a `chore(roadmap): drop finished items` PR removes closed specs and adds follow-ups (`docs/agent-queue.md`). Dependencies in brackets, as spec issue numbers
(renumbering items doesn't break them); `docsCheck` fails when an item comes before an item whose spec it depends on.
Checks that need a phone and a piano are under "Owner device checks", not here.
1. **Memory mode** (spec #373) [#387]: play a piece with the notes hidden ahead of the line, earn a Memorised badge on a later day, and keep the key band to Wait.
2. **Tap runs in the engine** (spec #441): judge taps and tap-and-hold on any key; keep them out of pitched history.
3. **Listen and tap** (spec #347) [#441, #343, #387, #356]: tap an uneven rhythm on any key before the first timed take, then play it.
4. **Tap and hold, count syllables** (spec #442) [#347, #441]: a note-length task and 1 & 2 & under the staff during tap runs.
5. **Selected piano everywhere** (spec #385) [#359]: every screen practises on the selected piano.
6. **Choose and confirm the piano** (spec #386) [#359]: pick among connected inputs on Pianos and confirm with a first note.
7. **Persistent Forget** (spec #360) [#359]: a forgotten piano never reconnects by itself.
8. **Empty service cache** (spec #389) [#360]: offer paired Bluetooth devices whose MIDI service was never cached.
9. **Pianos Forget and Try as piano** (spec #390) [#360, #389, #386]: wire Forget, Connect and Try as piano on Pianos.
10. **Resume the interrupted phrase** (spec #361) [#359, #356, #363]: restore the checkpoint and prepare a fresh count-in after reconnect.
11. **Start key setting** (spec #364) [#359]: assign an optional piano key that can start a prepared run.
12. **Start key on ready screens** (spec #396) [#364, #356]: accept a fresh tap of the Start key where it can't collide with the music.
13. **Later-day mastery evidence** (spec #357): record one targeted skill check on new material without changing existing marks.
14. **Rest check engine** (spec #366) [#357, #358]: a later-day rest phrase per day, its due rule and the entry words.
15. **Rest check on Today** (spec #400) [#366, #357]: offer the check in the warm-up and run it unaided.
16. **Pulse-through-a-rest lesson** (spec #368) [#347, #363, #387, #400]: pilot the complete lesson and later-day transfer.
17. **Independent-hands lesson** (spec #365) [#368, #366]: teach steady left-hand pulse under a changing right-hand rhythm.
18. **Chord-change lesson** (spec #367) [#365, #366]: teach landing the change on the beat and check it in new music.
19. **Today's song applies a taught skill** (spec #351): offer only a piece whose skills are all taught, newest concept first, and name it.
20. **Pedal-free legato song** (spec #406): a new *Evening song* concept opens Unit 7 on a piano without a pedal.
21. **Per-piano pedal setting** (spec #407): store and sync whether each piano has a sustain pedal.
22. **Today and Songs follow the pedal setting** (spec #408) [#406, #407, #385]: skip the pedal lessons on a piano set to No pedal.
23. **Set the pedal on Pianos and in a lesson** (spec #409) [#408]: a Pianos switch, "No pedal on this piano", and a pedal press turns it back on.
24. **Record pedal presses** (spec #412): every attempt saves how many times the sustain pedal went down.
25. **Pedal concepts need the pedal** (spec #413) [#412, #406]: a pedal concept passes only with a press at each pedal mark.
26. **Results asks for the pedal** (spec #414) [#413]: one line when a clean run missed the pedal marks.
27. **Second song between steps** (spec #415) [#351]: offer an equally good unplayed piece as "Or play".
28. **Week recap follows the pedal setting** (spec #416) [#406, #408]: the week's Next skips pedal concepts without a pedal.
29. **Course 3 map** (spec #417): record course 3's units, concepts and candidate songs.
30. **Unit 8, moving the hand** (spec #418) [#406]: middle C position, hand shifts, ledger notes and Twinkle, Twinkle.
31. **Unit 9, broken chords and inversions** (spec #421) [#418]: inversions, broken chords, waltz bass and Daisy Bell.
32. **Sight level 15 and Twinkle in placement** (spec #422) [#418]: a hand shift in sight-reading; the placement test's ninth piece.
33. **Pickup bars** (spec #423): a short first bar in the model, note text and engraving.
34. **Draw pickup bars** (spec #424) [#423]: the staff draws them; Amazing Grace starts with a pickup.
35. **Unit 10, pickups and 6/8** (spec #425) [#424, #421]: the pickup, 6/8's two beats, its long-short lilt and Silent Night.
36. **Chord fit** (spec #426): judge a free left hand against chord symbols.
37. **Chord symbols on lead sheets** (spec #427) [#426]: draw the symbols above the staff.
38. **Unit 11, lead sheets** (spec #428) [#425, #427, #424]: chord symbols, alternating bass, F, A minor and Greensleeves.
39. **Sight level 16 and Daisy Bell in placement** (spec #430) [#421, #422]: a 3/4 tune in G over a waltz bass.
40. **Sight level 17 and Silent Night in placement** (spec #431) [#425, #430]: a C-position tune in 6/8.
41. **Sight level 18 and Greensleeves in placement** (spec #432) [#428, #431]: a lead sheet with a free left hand.
42. **Ledger-notes check** (spec #433) [#418, #357, #366]: a later-day check on a new high walk.
43. **Chord-symbols check** (spec #434) [#432, #357, #366]: a later-day check on a new lead sheet.
44. **Card scenes, Units 8 and 9** (spec #435) [#418, #421]: looping animations for concepts 43-51.
45. **Card scenes, Units 10 and 11** (spec #436) [#425, #428]: looping animations for concepts 52-60.
46. **Course 4 map** (spec #437): record course 4's units, concepts and candidate pieces.

## Owner device checks
Manual checks on a real Android phone and piano, done by the owner when both are at hand. Unattended runs never
pick these; nothing in "Next up" waits for them. Installing a build and capturing logs: `docs/debugging.md` (`scripts/capture_session.sh` records a session).

- **Scrolling staff alignment (#387):** on a BLE and a USB piano, check that the click, the note crossing the
  plum line and the judging agree by ear and eye at 60% and 100%.

- **Guided Wait-to-tempo handoff (#383):** on a real Android phone, start a Today Practise step at Wait over BLE
  and again over USB. Play a clean Wait take and check that the same score stays open at 60% while timing waits.
  Tap the pedal as soon as the prompt appears and play the timed take through Results and Continue. Repeat
  using Start count-in.

- **Bluetooth auto-connect (#342):** kill the app and reopen it with the piano on: it connects with no tap. Background
  the app: the phone's Bluetooth settings show the piano free (not connected to the app) and the piano advertises
  again. Forget on Pianos, then scan: the scan finds the piano. With the piano off, Today's chip stays on "No piano"
  or "Connecting…" without freezing Pianos, and after three failed opens Pianos shows the "Can't reach" hint.

- **Drive sync (#327):** needs the owner's Google Cloud setup first (`docs/RELEASING.md`, section 7). Two phones, one
  Google account. Sign in on phone A, then on phone B, answering "same learner" for each learner. Practise on each
  offline, then online: both phones show both phones' runs under one learner. A learner deleted on one phone
  disappears from the other. "Delete my data in Drive", then signing in again on A, uploads A's data.
- **Learner profiles (#325):** an upgraded install keeps all progress under "Me"; Settings → Learners → "Add a
  learner" runs the name step (and skips pairing with the piano connected), the new learner starts fresh; a cold start
  with two learners shows "Who's practising?" (last active first); switching mid-week shows each learner's own streak,
  songs and progress; deleting a learner removes only their progress.
- **Scales (#300):** Unit 7's even-scale Trys pass with steady notes on the click and fail when rushed or dragged; the
  thumb-under Try needs C up to A; Joy to the World plays with its left-hand chords.
- **Pedal and legato (#294, #295):** Unit 6's lessons on a real piano: the legato Try passes with joined keys, the
  sustain-pedal and pedal-change Trys read the pedal (CC 64), a pedal tap doesn't skip those lessons, the See demo's
  pedal cue sounds on the piano, and Amazing Grace's staff shows the pedal line with a notch each bar.
- **Progress tab (#271):** the rail's Progress tab shows this week's days, streak and minutes by day; after a piece
  has full runs on two days, "Day 1 vs today" plays each take through the speaker, one at a time, and leaving the tab
  stops it.
- **Play along (#270):** in a session with today's song, the Play along step counts in one bar and the soft chords
  land on bar 1 with the click, under the piano; the chords restart with each restart of the run and stop with it;
  "Chords + click" turns them off.
- **See hand (#269):** in a lesson's See step the drawn fingers (no palm) press the key strip in time with the
  sound; the left-hand C position shows finger 5 on C3; reduce motion keeps the hand still; after the demo the hand holds, fades and
  shows "Your turn" before Try starts (#298).
- **One-tap session (#268):** Start on Today runs the day's steps in a row with the 10 s card between them (Pause,
  Skip step, a pedal tap goes now), back mid-step asks "Leave today's session?", the recap names minutes, steps and
  a tip, and "Pause this week" keeps the streak. Since #297 a Practise or Sight-read step ends on Results with "Continue" (or a
  pedal tap), and killing the app mid-session resumes after the finished steps.
- **Note names on keys (#266):** a new learner sees C to B on every white key; after the "C D E, then F G A B"
  concept passes only the key to play keeps its letter, and after its quiz none; Settings → "Note names on keys" →
  Off clears them; letters stay readable in light and dark and fade in just after a lesson or practice screen opens
  (#306), with no jump in the target band.
- **Lesson mastery (#265):** a Try needs 3 clean reps (2 for long ones), the lesson's Use piece runs with no hints and
  passes the concept, and the next day's quiz turns the tick into a ★ on Songs.
- **First release and dogfood (M3 exit):** cut v0.1.0 by following `docs/RELEASING.md` (keystore, secrets, the
  `dogfood` and `blocker` labels, then the tag; the first run also proves the untested emulator smoke job), then use
  the released APK daily as the M3 exit check says.
- **Hardware check:** install the debug app (the `app-android-debug-<sha>` artifact of the latest CI run
  on main, or `./gradlew :app-android:assembleDebug`), connect a piano over BLE, play keys, survive a disconnect
  and export a C-D-E fixture into `fixtures/` (done 2026-11-16: `fixtures/cde-frp-nuvola-ble.jsonl`, replayed by
  `MatchWaitModeFlowTest` and `RealRecordingAnalysisTest`; the 1.4b BLE scan/connect glue and the 1.4a USB
  transport on real hardware; the emulator end-to-end test, `.github/workflows/e2e.yml`, covers the 1.4a `MidiManager` glue and the
  1.4m Android wiring over a virtual MIDI device); note whether the piano answers the 1.5 Identity Request (the
  monitor shows "model …") and that the piano is still known after an app restart (1.8 storage). If a piano known
  to answer shows none, the request may race the input port's open: `MidiInputPort` would then need an
  "opened" signal. Also open Practice from the monitor, play C-D-E, and check the monitor shows the piano connected
  again afterwards (1.9: the monitor closes the input for practice and reopens it on return). End to end (closes
  Phase 1): play C-D-E, see Results (1.10) with "run N", Try again, and the run count survives an app restart.
- **Reconnect on start** (from #184): connect a Bluetooth piano in Pianos, kill the app and reopen it: Today's chip
  reads "Connecting…" and then names the piano without a scan. With the piano off, the chip settles on "No piano"
  with no error. "Forget" on Pianos disconnects it, and the next start doesn't reconnect it.
- **Brief Bluetooth drops** (from #180): on a piano whose Bluetooth link drops about 2 s after connecting, the
  onboarding echo, Pianos and a wait-mode run carry on through the drop; a timed run says "The piano disconnected for
  a moment. Starting again." and waits for the starting key.
- **Pedal as a control** (from #264): the piano's sustain pedal sends CC 64 over Bluetooth and a quick tap reads as
  "continue" in a lesson, while holding it during a piece does not (the recorded C-D-E fixture has no pedal events).
- **Metronome by ear** (from M1.4a, #63): on the first tempo-mode run on a device, check the click's timing against
  the cursor and that the accent is audible on phone speakers.
- **Update check on a device** (from M3.6, #81): once a release exists, open Today with "update check" on and an
  older build (untagged builds are `0.0.0-dev` and never offer updates, so build one with
  `./gradlew :app-android:assembleDebug -PpianoanchorVersion=0.0.9`): the banner names the newer version, "See
  release" opens its page, "Not now" hides it; with the
  switch off, no request (the `HttpsURLConnection` glue runs only on a device).

## Phase 2+ — Features
| Milestone | Scope | Exit check |
|---|---|---|
| M1 | MIDI input, real-time matcher, offline analyser (🔄 M1.1 rhythm in passages, M1.2 played notes and analyser harness, and M1.3 offline analyser done: exit check met on synthetic takes, real-fixture confirmation pending the hardware check; M1.4a metronome and M1.4b staff rhythm done, the click pending an owner check by ear; M1.4c tempo mode, M1.4d tiles and M1.5 latency calibration done) | Recorded fixtures with injected errors classified ≥ 95% correctly |
| M2 | Learner model (skill graph) and spaced-repetition scheduler (FSRS-6) (✅ M2.1 FSRS-6 memory model, M2.2 skill graph, M2.3 learner storage, M2.4 learner model and the M2.5 90-day simulation exit check done) | Matches reference test vectors; simulated learner behaves sensibly |
| M3 | First playable coach (units 0–2), daily plan, first APK release (specced: #76–#82; 🔄 M3.1 content format, M3.2 units 0–2, M3.3 settings, M3.4 Today, M3.5 onboarding, M3.6 update check and M3.7 release pipeline done; v0.1.0 and the dogfood are the owner's) | Dogfood (`docs/RELEASING.md`): the owner uses the released APK; Today's practice-day line shows 14 practice days within 16, and no open `dogfood` issue is labelled `blocker` |
| M4 | Songs & chords and ear-training tracks; contribute-a-piano kit (✅ done: tracks in the daily plan #151, ear #152, songs and chords #153, the contribute-a-piano kit #154) | All tracks share the daily plan |
| M5 | Guidance fading, practice/perform modes, strictness setting (✅ done: M5.1 hint fading, M5.2 perform mode, M5.3 spot loops and M5.4 unaided pass and strictness) | Unaided pass required before "learned" |
| M6 | Sight-reading staircase, played placement test, course 2 (Units 4–7: eighth notes, G position, pedal, scales); units 0–3 are the first course (ADR 0026). M6.1 (generator and staircase, #245), M6.2 (daily sight-reading card, #246) and M6.3 (played placement test, #247) done; staff notation done (#272); M6.4 (Unit 4, eighth notes and the dotted quarter, #273) done; M6.5 (Unit 5, G position and the key of G, #274) done; M6.6 (Unit 6, legato and the pedal, #295) and M6.7 (Unit 7, scales with thumb-under, #300) done: course 2 complete | Placement reproducible |
| M7 | Heatmaps, recordings, calibration report (✅ M7.1 retention report done, ✅ M7.2 heatmap done, ✅ M7.3 Progress week done, ✅ M7.4 highlights done, ✅ M7.5 Takes done) ✅ done | Predicted vs observed retention plotted |
| M8 | Optional Google Drive sync (✅ done except the owner's device check: M8.1 profiles, several learners on one phone, #325; M8.2 sync core, snapshot, merge and `SyncPort`, #326; M8.3 Google Drive sync through Play services, #327, ADR 0030) | Round-trip sync between two devices |
| M9 | Kids (ages 6–8+): research pass, age-appropriate content | — |
| M10 | Hands on the keys: auto-connect, standalone ladder and guided Wait-to-tempo handoff are implemented (#342, #343, #383). Next up tracks guided readiness, fixed-line scrolling, Today path, rhythm practice, MIDI recovery and the three-skill transfer pilot (trackers #344, #346, #349, #350, #352). Optional song memorization is separate (#355). | Complete the guided Wait-to-tempo handoff without touching the phone when a pedal is available on BLE and USB. Verify the selected known BLE piano on three cold starts. |
| Later | iOS; more piano brands | — |
