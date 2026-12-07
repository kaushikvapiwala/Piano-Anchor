# Testing plan

How Piano Anchor is tested by hand and with agents before and after the first release. The owner is a real beginner
learning with the app; agents (Claude Code and Codex as peers) do everything that doesn't need hands on a piano.
Installing builds and reading logs: `docs/debugging.md`. The per-feature phone checks stay in `docs/ROADMAP.md` under
"Owner device checks"; this plan says when and how they run.

## Goals and scope
Find and fix, with evidence another agent can act on without asking:
- **UX:** what is unclear, slow, cluttered or takes the hands off the keys.
- **Teaching:** whether each concept explains, practises and assesses the skill it names, and whether learning sticks.
- **Bugs:** crashes, dead ends, wrong grades, MIDI and lifecycle trouble.
- **Improvements:** what would teach better or feel better.

Scope:
- The Android phone with a real piano, over Bluetooth LE and USB in separate turns. The desktop app has no MIDI yet
  (`app-desktop/src/main/kotlin/pianoanchor/desktop/Main.kt` shows the welcome shell only). A minimal desktop harness
  (one lesson, Wait mode, USB MIDI) is estimated at 3 to 5 days; decide after Phase 1.
- The owner is the one required learner. Other learners are welcome but never planned around.
- Testing doesn't wait for the owner's own progress. Today's full path opens any lesson (nothing is locked, see
  `feature/today/src/commonMain/kotlin/pianoanchor/feature/today/CourseStrip.kt`), so late units are reached on an
  explorer learner profile (Settings, Learners) while the owner's own profile stays clean.

## Phase 1: test burst (1 to 2 weeks)
Finds most problems across all units fast.

### Agent work (no phone)
Claude runs each check; Codex checks the result independently and the findings note both verdicts.

Content checks over every course concept (`engine/src/commonMain/kotlin/pianoanchor/engine/content/`):
1. **Pass rule tests the skill.** A concept's credit path (Try check, Use passage, `CourseProgress.passed`, later-day
   review) must fail when the taught skill is broken, even if pitches are right.
2. **Keyboard range.** Every Try, Use and review can be finished on 61- and 76-key keyboards, or says why not.
3. **Copy matches the check.** The card's Why, the Try prompt and the Results line describe what was actually checked.
4. **Order.** Prerequisites come first, and no step needs notation, rhythm or chords not taught yet.
5. **Later-day checks.** Generated phrases (`engine/src/commonMain/kotlin/pianoanchor/engine/lesson/SkillCheckGenerator.kt`)
   only use what the learner has been taught, and each skill's check can actually become due on the default route.
6. **Text and music agree.** Card text, demo, Try and Use describe the same notes, fingers and rhythm.

Known findings at the start (main at 98082379), to file first:

| # | Finding | Where | Status |
|---|---|---|---|
| F1 | Jingle Bells credits eighth notes and the dotted quarter from a clean Wait run, which doesn't judge timing | `engine/src/commonMain/kotlin/pianoanchor/engine/content/Unit4.kt`, `engine/src/commonMain/kotlin/pianoanchor/engine/lesson/CourseProgress.kt` | Confirmed in source |
| F2 | Twinkle (C4 to A4) credits hand shift without checking that a shift happened | `engine/src/commonMain/kotlin/pianoanchor/engine/content/Unit8.kt` | Confirmed in source |
| F3 | Every passed counted skill check shows "Kept the beat through the rest", arpeggios included | `feature/practice/src/commonMain/composeResources/values/strings.xml`, `feature/practice/src/commonMain/kotlin/pianoanchor/feature/practice/ResultsCheckWords.kt` | Confirmed in source |
| F4 | Keyboard-wide Trys assume 88 keys, so Unit 0's "all Cs" can't be finished on a smaller keyboard | `engine/src/commonMain/kotlin/pianoanchor/engine/content/TryChecks.kt` | Confirmed in source |
| F5 | The rest pilot's Use step defaults to 60%, and a clean timed take alone can't unlock its later-day check, which needs an unaided Wait pass; the default route may record none | `engine/src/commonMain/kotlin/pianoanchor/engine/lesson/SkillCheckGenerator.kt` | Hypothesis: confirm with a Today skill-check test and on the phone |

Reproduce each finding as a failing test before fixing it: JVM tests with `FakePiano`, `FakeWallClock` and
`ErrorInjector` from `testing/src/commonMain/kotlin/pianoanchor/testing/`. Use the emulator test
(`app-android/src/androidTest/kotlin/pianoanchor/app/WalkingSkeletonEndToEndTest.kt` with the debug
`app-android/src/debug/kotlin/pianoanchor/app/VirtualPianoService.kt`) only for Android wiring.

Newcomer walkthroughs: Claude and Codex each walk the screens of a unit as a first-time adult beginner who can't read
music and log what a newcomer wouldn't understand. They stand in for fresh eyes, since the owner built the app.

### Owner sessions (3 to 4 sessions of 30 to 40 minutes)
On a debug build of current main, on the explorer profile, recorded with `scripts/capture_session.sh`. The agent
listens live in the terminal: say "mark" and a few words whenever something is off, good or confusing, and keep
playing. The agent records the UTC time and your words, and finds the video offset after the session.

A phone can't hold the debug build and the signed release at once: both use the app id `app.pianoanchor` with
different signing keys. Test on a separate test device, or uninstall the release first (which deletes its data).

Session 1:
1. A normal Today session (15 min).
2. Unit 6 interruption (5 min): hold the pedal, drop Bluetooth (piano off or out of range), release the pedal,
   reconnect. Then, separately, background the app mid-take and return. Expect a fresh count-in where timing matters,
   no Continue from the held pedal and no duplicate attempt.
3. Unit 10's "Up-beat start" at 60% and 100%, over Bluetooth, then over USB (10 min): click, play line and judging agree.
4. Pedal tap (5 min): 20 natural taps each on Today, Results and the lesson Recap, over Bluetooth, then USB. At least
   19 of 20 act on the first press. On a debug build `adb logcat -s PianoAnchorMidi` shows the raw bytes for 3 s after
   each screen starts reading, which tells whether the piano sends running status.
5. Full-path samples (10 min): Units 8 (moving the hand), 11 (chord symbols), 13 (two octaves), 16 (articulation).
   Do the first lesson of each as a beginner.

Sessions 2 to 4 cover the remaining units in order of what changes (new notation, new hand position, new key), plus
the owner device checks grouped by setup:
1. Bluetooth lifecycle (auto-connect, reconnect on start, brief drops, Forget).
2. USB with wireless adb (the piano takes the phone's port, see `docs/debugging.md`).
3. Musical checks on both connections (scrolling staff, Wait-to-tempo handoff, pedal, metronome, play along).
4. Drive sync and the update check once their prerequisites exist (`docs/RELEASING.md`).

### Exit
Every unit sampled, every content check run, every finding filed or dropped, no open crash or stuck-lesson issue,
then the owner tags v0.1.0 after the release checklist in `docs/RELEASING.md`. Test the update check afterwards with
an older versioned APK.

## Phase 2: experience capture (ongoing)
Answers what only weeks of real use can: does the app teach, is review well timed, does it keep the learner coming
back. Doubles as the M3 dogfood.

- **Daily practice (10 to 20 min)** on the latest tagged release, on the owner's own profile. Nothing is broken on
  purpose here.
- **Check-in (2 min)** after each session, asked by the agent: what did you learn, what confused you, was the grading
  fair (1 to 5), did you want to keep going, confidence (1 to 5). The agent adds the session's attempt data from the
  phone and notes where the feeling and the data disagree.
- **Weekly recorded session (30 min)** on the newest debug build on the test device (see Phase 1): check fixed
  findings and sample new units. Check-ins on the release use its Results and Progress screens, since its database
  can't be read over adb.
- **Learning checks**, one skill at a time, on skills the owner hasn't reached: three matched short phrases the owner
  hasn't seen (same span, tempo, count-in and difficulty), played without hints before the lesson, right after it and
  the next morning. Score the targeted skill first (for the rest skill: the first entry after the rest), then compare
  with the app's mark. A pass in the app with no gain on the phrases is a teaching finding.
- **Learning journal**, one per learner, kept by the agent in `captures/` (git-ignored).

### Exit
The M3 dogfood check in `docs/RELEASING.md` is met, and learning checks show a clear next-morning gain on at least three skills (thresholds set with the first check's phrases).

## Capturing evidence
| Source | Gives | How |
|---|---|---|
| `scripts/capture_session.sh` | Full log, the app's lines, crashes, screen video in segments, `dumpsys midi` | Started by the agent before the session |
| "mark" + words | The moment and the owner's words | The agent logs the UTC time, the video segment and offset, a screenshot (`adb exec-out screencap -p`), a UI dump (`adb shell uiautomator dump`), and `adb shell dumpsys midi` on connection marks |
| Practice database | Attempts, matches and played notes | Debug builds only: after the attempt saves, stop the app (`adb shell am force-stop app.pianoanchor`), then `adb exec-out run-as app.pianoanchor cat no_backup/piano-anchor.db > piano-anchor.db`, and copy any `-wal` and `-shm` files the same way while it stays stopped. Keep the copy local |
| Monitor fixture export | MIDI events for timing and grading bugs | Repeat the passage in the Monitor: Start recording, Stop recording, Export fixture (format: `fixtures/SCHEMA.md`). Label it as a repeat, not the original take |
| Debug event log (planned) | Screen, lesson step, attempt start and end, MIDI link changes with wall-clock times | A separate spec |

Session output goes to `captures/session-<time>/` with a findings file beside the logs. Logs can hold Bluetooth
addresses: trim them before attaching to an issue.

## Findings
Each finding in the session's findings file, and later each issue (template "Test finding"), has:
- **ID and type:** bug, ux, learning, question or idea; **severity:** blocker, major, minor.
- **Build** (commit SHA or version), **phone and Android version**, **piano and connection**.
- **Learner state:** profile, unit, concept, step, mode and tempo rung.
- **Shortest steps** to reproduce, and how many times it reproduced.
- **Expected:** the rule, citing the spec issue, doc or file it comes from. **Actual:** what happened.
- **Evidence:** log slice, video segment and offset, screenshot, UI dump, MIDI trace.
- **Suspected code** (file and line) and a fix hint.
- **Verdicts:** Claude's and Codex's.

Pipeline: the owner marks, Claude drafts, Codex reviews and tries to reproduce from code or tests, the owner keeps or
drops (about 15 minutes a week), then each kept finding becomes a GitHub issue from the "Test finding" template
(label `test-finding`). A problem met in daily practice on a release is filed right away from the "Dogfood finding"
template, and the owner adds `blocker` when it stops practice or loses data, since the release exit counts those. Fixes go through the spec queue
(`docs/agent-workflow.md`) and are checked in the next weekly session.

## Roles
| Who | Does | Time |
|---|---|---|
| Owner | Sessions with "mark", daily practice, check-ins, learning checks, keep or drop findings | Phase 1: 3 to 4 sessions of 30 to 40 min. Phase 2: 10 to 20 min a day, plus 2 min check-ins and 45 min a week |
| Claude | Runs captures, drafts findings, content checks, specs, issues, journal | — |
| Codex | Independent second check of every content check and finding; reviews specs; implements specs | — |
