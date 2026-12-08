# Session composer

`SessionComposer` (in `:engine`, `session/SessionComposer.kt`) turns the learner model's `DailyPlan`, the daily
budget and each passage's history into Today's `Session`: the cards and the minutes of the Review, Lesson,
Song and Ear segments. It is pure; the Today screen supplies the history from `AttemptRepositoryPort`
through `passageHistories` (beside `PassageHistory`), the loader Songs shares.

## Cards
- **Skill check.** When the caller supplies a later-day check phrase, it comes first in the warm-up. It runs unaided
  in Perform at the 70% rung and uses one minute of the Review segment.
- **Quizzes.** Before the cold open: the due core-track skills (plan order, most overdue first) that `QuizMaker` has a
  quiz for, at most `QUIZ_MAX_PER_DAY`, as one card the quiz screen runs (`docs/algorithms/quizzes.md`). Each quiz is
  seeded by the learner day and its skill id, so a day's quiz is stable. A quizzed skill counts as reviewed today: the
  cold open and `moreDue` skip it. Skills without a quiz (passage concepts, hand-shape), ear skills and unknown skills
  never get one. Its minutes are `ceil(count * QUIZ_SECONDS / 60)` and come off the budget before the shares are split;
  they are added to the Review segment. With no quizzable due skill there is no card.
- **Cold open.** The first due skill of the plan that is not an ear skill (the plan lists them lowest retrievability first). Of the passages
  that exercise it and whose skills are all learned (the due skill itself always counts, so its own passage
  qualifies; a piece needing later skills is not used to review an early one), the one played least recently (never played counts as oldest; ties go to curriculum order). Its
  rung is the highest rung with a CLEAN timed run at that rung's tempo, else WAIT. A due skill the curriculum doesn't
  know, or with no passage, is skipped for the next one. Nothing due means no card.
- **Lesson.** The first course concept in map order that isn't passed (`CourseProgress.next`): a course skill (core
  track, the 32 skills of Units 0 to 5) is passed when any passage that exercises it has a clean wait-mode run with no
  hint shown in the passage history (`PassageHistory.firstCleanUnaidedWait`; for a concept that uses the pedal as music on a
  passage with pedal marks, `firstCleanUnaidedPedalWait`: a run with at least as many pedal presses as the passage has marks). The plan's new skills play no part, so a concept with a later concept
  passed is still suggested first. The card carries the concept and its first passage (the lesson's Use step), at
  WAIT; "why now" lists the concept's prerequisites. It opens the five-step lesson, not Practice. With every concept
  passed there is no Lesson card and its share goes to the others, as for any missing card.
- **Song.** Today's song is the musical use of what was taught. Rules:
  1. A piece is eligible when it is not used by the cold open or the lesson, has skills, every one of them is taught
     (passed or placed, `CourseProgress.passed`; core skills only, so More songs pieces stay on Songs) and a next
     rung exists. Exercises are never offered. A memory-ready piece (a clean run with the notes on an earlier day)
     is also eligible, played from memory at WAIT.
  2. The pick is one deterministic card, ranked by the newest taught concept the piece applies (highest index in the
     course order), then a memory run, played before new, public domain before original, then curriculum order.
  3. `Card.Song.reason` is that newest concept, or null when it belongs to Unit 0 or Unit 1 (`BASIC_UNITS`); the
     card below the between-steps strip names it in one line.
  4. The rung is the first above the passage's highest CLEAN rung, where a clean wait-mode run counts as a clean
     WAIT. With no eligible piece, or no learned skill at all (`LearnerModel.learnedSkills`), there is no song card
     and its minutes go to the other cards.
  5. **Alternative.** When the top two eligible pieces tie on the newest concept and neither has been played, the
     second rides along as `Card.Song.alternative` (its own next rung, the song's minutes). A piece in progress is
     never displaced. The card below the between-steps strip offers it as "Or play: <title>"; the countdown, go now and a pedal tap
     keep the default, and "Or play" swaps the song step and rebuilds its play-along for the alternative. It is
     offered before the song's Practise step (between steps, and also when that Practise step opens the session). Once
     played, the alternative is in progress and stays first until it is finished or a piece applying a newer taught
     concept appears.

- **Ear.** The due ear skills in plan order, then the new ear skills, at most
  `max(1, earMinutes / EAR_MINUTES_PER_SKILL)` of them. It carries the skills (the ear screen opens them); it has no
  passage. No ear skills means no card. Ear skills never become the cold open, the lesson or `moreDue`.

## Minutes
The skill check and Quizzes cards reserve their minutes first. The remaining budget is split as below.
The budget is split by `SESSION_SHARE_REVIEW`, `SESSION_SHARE_LESSON`, `SESSION_SHARE_SONG`, `SESSION_SHARE_SIGHT`
and `SESSION_SHARE_EAR` (18/32/27/10/13 %). A missing card's share goes to the others in proportion. Minutes are
whole: each share is rounded down and the leftover minutes go to the largest fractional parts, ties in the order
review, lesson, song, sight-reading, ear, so they always add up to the budget (20 min with all five cards gives 4, 6,
5, 2, 3; with no sight-reading card, 4, 7, 6, 3). With no cards all minutes are 0.

## Sight-reading card
`compose` takes `sightLevel` (0 when the staircase is closed, see `docs/algorithms/sight-reading.md`) and
`sightDoneToday`. The card exists when the level is at least 1 and no sight-reading attempt started today. It offers
the exercise of that level seeded by the learner day's epoch day, so a day's exercise is the same every time Today
loads, opens Practice in wait mode, and sits after the Song card and before the Ear card.

## Review segment
`Session.moreDue` holds the due skills beyond the cold open, in plan order. Once a run is saved the skill is no longer
due, so the next load of Today offers the next one as its cold open.

## Session steps and the weekly goal
`SessionRunner.steps` (same package) turns a `Session` into the one-tap session's steps (ADR 0028). The run order is
warm-up (the skill check, cold open, then quizzes), learn (the lesson), practise (the song), ear, sight-read; a missing card
leaves its step out, and a card whose index in `Session.cards` is in `skipped` is dropped (the trim view's switches).
A song whose passage has a chord line also adds a play-along step right after practise, taking `PLAY_ALONG_MINUTES`
(at most half) from the song's minutes, so the session's total does not change (`docs/algorithms/play-along.md`); the
song's two steps share one card, so skipping the card drops both. The order differs from the card order the composer
emits.

Today's Practise step can run a Wait take and a timed take on the same screen. A saved clean Wait take prepares the
first timed rung. The learner starts its count-in with the button or a fresh sustain-pedal tap when pedal control is
enabled and sustain isn't part of the music. The timed take saves through the usual pipeline and opens Results, where
Continue completes the step. The Wait take alone leaves the step unfinished for session resume.

`WeekPause` keeps the weekly days goal. A week runs Monday to Sunday; its status counts the practice days of the
current week, the pauses left and the streak in weeks. The streak is the run of weeks before this one that either
reached the goal or were paused, plus this week if it does. A paused week counts as met whatever was played. At most
`WEEK_PAUSES_MAX` pauses can be unused; a pause stays used for `WEEK_PAUSE_REFILL_WEEKS` weeks counting from its own
week, then comes back. Only the current week can be paused, any day of it including Sunday; the paused Mondays live in
`Settings.pausedWeeks`.

`WeekStatusUseCase` feeds it the practice days without reading the whole history: it reads the days of the last
`STREAK_READ_WEEKS` weeks and, only when every earlier week of that window met its goal or was paused, the window
before it, and so on until a week missed or nothing older turns up. The streak equals the one an unbounded read gives.
The session's own progress (finished steps of the learner day, whether its recap was reached) is stored in `Settings`
and a new day replaces it on its first write.
