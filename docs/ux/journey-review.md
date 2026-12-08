# Journey review: hands on the keys (2026-11-29)

A walk through the learner's journey after the owner's first real use, with what got in the way, why, and what was
decided. Each fix is a spec issue (M10 in `docs/ROADMAP.md`). The guiding rule: **the learner's hands stay on the
piano**. Every screen tap while practising breaks the loop of play, hear, adjust.

## 1. Getting the piano connected
**Today.** Onboarding and Pianos scan for Bluetooth MIDI; Today tries the last piano once (15 s) and gives up quietly.
**What went wrong.** The owner had to forget the piano in Android settings and restart it, several times.
**Why (code audit).**
- The app kept an output link open after "Forget" and after onboarding released the pianos not chosen. Android keeps
  the radio link up while any client holds the device, so the piano stayed connected to the phone, stopped
  advertising, and scans found nothing until it was restarted.
- Opening a Bluetooth device had no timeout and ran under the lock that Forget also waits on, so a stuck open froze
  Connect and Forget with no feedback.
- Pianos already bonded to the phone were never offered: a connected peripheral doesn't advertise, and the app only
  scanned.
- Connect errors on Today were swallowed; every scan failure read as "Bluetooth off".

**Decision (#342).** Connect by itself on start and on every return to the app, to the last piano or a bonded one;
retry quietly while open; let go in the background; show "Connecting…"; after three failures, say how to clear a
stale bond.

## 2. Practising a piece: the tempo ladder
**Today.** Wait mode, then 60, 70, 85 and 100 % chips. A clean run opens Results with the line "Try the next tempo."
**What went wrong.** That line looks like a button and does nothing. After acing Wait the learner taps "Try again",
lands on the *entry* rung (the rung just played is forgotten) and must tap the next chip: three screen touches per
rung, each one hands off the keys.

A timed run also stopped and restarted from the top at the first wrong note, so a learner could replay bar 1 a dozen
times and never reach the hard bar.

**Evidence.** Expert practisers play a passage correctly several times in a row before raising the tempo, stop and
fix the exact spot during practice, and keep going in a run-through (Duke, Simmons & Cash 2009, JRME 56). Teaching
guidance gives 3–5 clean passes per step.

**Decision (#343).**
- Three clean runs climb a rung on the same screen, with a 3 s banner and no Results.
- A practice run with slips plays through, then goes straight into a loop of its worst bars one rung slower, then
  plays the whole piece again.
- Perform runs keep going and end on Results.
- "Try again" keeps the rung that was played.

## 3. Knowing when to play
**Today.** One bar of clicks, the numerals "3, 2, 1" over beats 2–4, and "Play!" on the downbeat. The cursor jumps to
a note only when its time has come.
**What went wrong.** "Play!" lands on the beat the learner should already be playing, so the cue is always late. The
count runs the opposite way to how musicians count, and nothing on screen shows a note *approaching*.
**How others teach it.**
- Wait mode first, so the notes come before the clock.
- Hear it first, then play.
- A teacher counts one bar aloud ("1 2 3 4") before the start.
- Many apps let notes travel to a fixed line, so "when" is seen rather than counted.

**Decision (#344).**
- One scrolling staff for every rung, with a fixed play line at a quarter of the width and about 3 s visible ahead.
- Unit 0 passages hide the staff and show a note lane instead: letter blocks on the same clock and play line, with the count-in on the line (#527). After Unit 0 the staff replaces it.
- In Wait mode the staff slides to the waiting note.
- The count-in counts up "1 2 3 4" (two bars below 60 BPM) and the first key glows.

## 4. Feeling the journey
**Today.** Today shows one session hero; nothing lists the course, so there is no sense of where the learner is or
how far they have come.
**Evidence.** One recommended path with choice inside it supports autonomy. Visible competence (what you can now play)
motivates adults. Points, leagues and characters have small and unstable effects, and expected rewards can undercut
intrinsic motivation.
**Decision (#345).** Today keeps its layout and gains a compact course strip under the session hero: the unit, the
current concept and its neighbours, each in words (Learned, Practised, In progress, Next, Not started, Review due),
with a full path through Units 0–7 on demand and nothing locked. The hero keeps its single Start action. No coins,
leagues or characters.

## 5. Making it stick
**What went wrong.** A learner can press the lit key, move on and finish without learning to read or remember
anything.
**Evidence.**
- Constant guidance helps while it is on and hurts retention once it is gone (the guidance hypothesis).
- Retrieval (playing it back without the notes) and spacing (on a later day, after sleep) are the strongest retention
  effects.
- Rhythm errors are the most common beginner errors, and teachers sequence "tap and count, then play and count".

**Decisions.**
- **#346:** the "press here" band shows only in Wait mode, so from 60 % the learner reads the staff (the Hint button
  remains). A new Memory mode hides the notes; a piece earns ★ only with a clean run from memory on a later day.
- **#347:** before a piece's first timed rung, a Tap rung: tap the rhythm on any key with the click while the staff
  shows the counts.

## What a session feels like afterwards
1. Open the app with the piano on: it connects with no tap. Today shows the path, and "you are here" holds today's
   session. A pedal tap starts it.
2. A piece starts in Wait mode with the staff sliding note by note. After three clean runs the goal strip says "Next: tap the
   rhythm". Tap it, then the notes arrive at the line at 60 %, then 70 %, 85 % and 100 %. Slips loop their bars and
   come back. No screen touch is needed.
3. The next day, the session asks for the piece from memory. A clean run turns its node ★ on the path.

## Next ideas (not yet specced)
- Fade the metronome: after clean passes, click on alternate runs, then only beats 1 and 3, and score tempo drift
  with the click off.
- Hands-together layering: when slips cluster in one hand, loop that hand alone, then add a reduced version of the
  other hand.
- Feedback in sound terms ("even sound", "let the melody sing") from velocity and articulation: an external focus of
  attention helps amateur pianists more than body cues.

## Onboarding echo (spec #532)
Every key the learner presses flashes on a C3-C6 keyboard for `ECHO_FLASH_MS` (accepted green, the note that broke the
attempt amber, other notes plum). A C, E, G checklist ticks as notes are accepted; a wrong note is named ("A instead of
G"). Success is a card that stays until "Choose where to start" or a pedal tap. On the start screen "Start from the
beginning" is the primary choice ("New to piano? Start here."). The optional success sound is not built yet.
