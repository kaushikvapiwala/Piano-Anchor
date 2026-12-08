# Glossary

Domain terms used in code, tests and docs. Add a term when you introduce it.

| Term | Meaning |
|---|---|
| Note lane | Where practice hides the staff (Unit 0), the passage as letter blocks that move to the plum play line on the staff's own clock, with the count-in drawn on that line (`NoteLane`, `CountInView`). |
| Known piano | A Bluetooth piano the phone already knows without a scan: bonded to the phone with the BLE MIDI service in its cached services, or connected by this app before (`MidiDiscoveryPort.known()`). Pianos lists them under "Paired with this phone", and auto-connect tries them. |
| Other paired device | A bonded Bluetooth LE or dual-mode device with an empty or unknown service cache, offered for an explicit "Try as piano" (`MidiDiscoveryPort.otherPaired()`); never auto-connected, validated by `connect`. |
| Ready | The selected piano is listed by `MidiInputPort.inputDevices` (`AutoConnectState.Ready`); Today's chip, session flow and pedal starts read only this device, never another listed input. |
| First-note check | Pianos' confirmation of a chosen input that is not remembered: the first Note On from it remembers it (`PianoAutoConnect.use`); after `FIRST_NOTE_CHECK_MS` without one nothing is remembered ("No notes from <name>"). Pedal and other messages don't count. |
| Selected piano | The piano the learner chose (`Settings.lastPiano` when listed), or the sole listed input when nothing is remembered (`PianoAutoConnect`). With several listed and none remembered the state is `Ambiguous`. |
| Accent | The click on the first beat of each bar, higher than the others (`METRONOME_ACCENT_HZ`), so the bar can be heard. |
| Accuracy | How cleanly a completed attempt was played by pitch: steps / (steps + wrong notes + incomplete chords), from 0 to 1 (`docs/algorithms/grading.md`). |
| Adapter | Implementation of a port for a real platform or technology (e.g. Android MIDI). Named `*Adapter`. |
| All Notes Off | MIDI control change 123 (also implied by 124–127): every key still down comes up; the sustain pedal still holds them. A piano sends it to clear stuck notes. |
| All Sound Off | MIDI control change 120: every key comes up and every sounding note stops at once, pedal-held ones included. |
| Attempt | One completed run of a passage, from the first note to `PassageComplete` (`Attempt` in `:core:model`): its counts, accuracy, band and match events, stored by `AttemptRepositoryPort`. Abandoned runs are not saved. |
| Augmentation dot | The dot after a notehead that lengthens it by half (dotted quarter = 1440 ticks); drawn right of the head, in the space above when the head sits on a line. |
| Bar heat | How many slips each bar of a passage had over its newest runs (`BAR_HEAT_RUNS`): slips per score note, averaged over the runs, as none, some or many; shown on Results with the worst bar named (`docs/algorithms/bar-heat.md`). |
| Band | The result of an attempt named for the learner: `CLEAN`, `GOOD` or `KEEP_PRACTISING`, from its accuracy and the `BAND_*_MIN_ACCURACY` tunables. |
| BLE MIDI | MIDI over Bluetooth Low Energy. A BLE MIDI piano is found by a scan and must be connected from the app (`MidiDiscoveryPort`); pairing in the system settings pairs only Bluetooth audio. |
| Beam | The thick line joining the stems of consecutive eighths inside one beat (one horizontal beam at the stem ends); a lone eighth has a flag instead (`docs/algorithms/engraving.md`). |
| Card scene | A concept card's short looping animation, written as data (`CardScene` in `:core:model`: a stage, timed cues in one fixed vocabulary and a description for TalkBack) and drawn by one renderer so every card looks and moves the same (`docs/ui/living-studio.md`, "Card animations"). |
| Chord window | The `CHORD_CLUSTER_MS` span from a step's first pressed note in which its other notes must follow; the matcher reports an incomplete chord when it runs out. |
| Cold check | The first saved attempt on a learner day that exercises a skill, in any mode and at any tempo; it becomes the skill's review for that day, rated from its band (`docs/algorithms/learner-model.md`). Later attempts that day change nothing. |
| Concept card | A concept's four required lines in the beginner course: what it is, why it exists, how it's used and when you meet it (`docs/course/beginner-course.md`); the type is `ConceptCard`. |
| Contract test | Abstract test in `testing/` that every implementation of a port must pass. |
| Daily budget | The minutes of practice the learner wants per day: 15, 20 (default) or 30 (`DailyBudget` in `Settings`). |
| Difficulty | FSRS: how hard an item is for this learner, 1 (easy) to 10 (hard); part of `MemoryState` (`docs/algorithms/scheduler.md`). |
| Dotted quarter | A quarter note with an augmentation dot: one and a half clicks (1440 ticks), usually followed by an eighth that completes the second click; counted "1 (2) &" (`docs/course/beginner-course.md`, Unit 4). |
| Due | A skill is due on a learner day when its `dueDay` (last review day plus the FSRS interval) is on or before that day; the plan lists due skills lowest retrievability first, at most `MAX_DUE_PER_DAY`. |
| Ear item | One thing to hear and answer in the ear-training track: an *echo* or an *identify* item (`EarExercise` in `:core:model`). Four of them make one review of an ear skill (`EAR_ITEMS_PER_REVIEW`). |
| Echo | An ear item answered by playing back what was heard on the piano; the next notes played are judged by `EarEcho.matches`. One note must be the exact key, melodies may be in any octave. |
| Eighth note | A note of half a click (480 ticks), two to a quarter; counted "1 &", written with a flag or, in a pair inside one click, a beam. The Rhythm Try judges the gaps between taps against the written lengths within `TRY_RHYTHM_TOLERANCE` of an eighth (`docs/algorithms/try-checks.md`). |
| Error kind | What the performance analyser can report about a score note (`ErrorKind`): wrong note, missed note, extra note, incomplete chord, mistouch, octave, early, late, hesitation, too short, too long (`docs/algorithms/performance-analysis.md`). |
| FakePiano | In-memory test double in `testing/` that implements both MIDI ports for one wired device, MIDI discovery for the devices it advertises, and decodes incoming bytes with the real parser. |
| Forgotten piano | A device id the phone excludes from automatic connection until the learner connects it explicitly. |
| Finding | One error the analyser found (`Finding` in `:core:model`): its error kind, the score note it concerns (`ScoreNoteRef`: step and pitch) and the played note involved, if any. |
| Fixture | A recorded MIDI session as a JSONL file (`fixtures/SCHEMA.md`): a header, then each message's canonical bytes and its time since the first message. Feeds the matcher and replay tests. |
| Contribution kit | One `.json` file saved from the note monitor (`docs/contribute-a-piano.md`): the app version, the piano's Identity Reply and a short fixture. Attached to a "Support for my piano" issue. |
| Fake | Deterministic test implementation of a port, in `testing/`. |
| Hint level | How much help a run of a passage starts with: Full (amber key band at once), Delayed (after the learner's usual pause) or Off (only on the Hint button). Faded by clean runs, restored by keep-practising runs (`HintFading`, `docs/algorithms/guidance.md`). |
| D7 shortcut | The left-hand D7 chord in its short form, F sharp, C and D (F#2 C3 D3): from the G chord (G B D) the little finger slides down to F sharp and finger 2 takes C (`docs/course/beginner-course.md`, Unit 5). |
| G position | A hand position on G A B C D: the right thumb on the G above middle C, or the left little finger on the low G, one finger per key (`docs/course/beginner-course.md`, Unit 5). |
| Key of G | The key whose notes use F sharp instead of F; its key signature is one sharp on the F line (`KeySignature.G`). Songs in G show it on both staves. |
| Key signature | The sharps (or flats) written after the clef that every note of a letter carries (`KeySignature`, `Passage.keySignature`; G major = one sharp, F). Flat keys (`KeySignature.F`) are drawn too: flats after the clef, and black keys are spelled as flats. |
| Compound metre | A time signature with an eighth-note beat and 6, 9 or 12 beats (6/8, 9/8, 12/8; 3/8 stays simple). Its beat is a dotted quarter: eighths beam in threes and gaps are filled with dotted-quarter rests. |
| Landmark hint | The one plain line shown after a wrong key in wait mode: how to find the key to play from the groups of two and three black keys (`wrongKeyHint`, `docs/algorithms/wrong-key-hint.md`). |
| Note names on keys | The letters ("C", "D", "C♯") written on the key strips, chosen by `NoteNameRule` (it returns a `KeyName`, a letter plus an accidental, and the UI spells it from string resources) from `Settings.noteNames` and the course progress: every white key until "C D E, then F G A B" is passed, only the key to play until it is learned, then none; black keys only after "Sharps and flats" is passed. A wrong-key hint letters its keys at any stage; Off shows none. |
| Pedal tap | A quick press and release of the sustain pedal (down, then up within `PEDAL_TAP_MAX_MS`), read by `PedalTapDetector`. Outside a run it means "continue" (the screen's primary action) while `Settings.pedalControlOn`; a longer press is a hold, which is music. |
| Piece score | The percent of a piece's score notes played at the right pitch in one full run: notes with no wrong, missed or incomplete-chord finding, latency-corrected, standard strictness; timing slips don't count (`docs/algorithms/week-highlights.md`). Progress highlights compare the best of this week with the best before. |
| Lesson step | One of a beginner lesson's five steps: Why (the concept card), See (the app plays it), Try (one action the piano checks), Use (a tiny piece), Recap. |
| Memory mode | `RunMode.MEMORY`: the practice staff shows no notes ahead of the play line and nothing gives the answer away; a clean, unhinted full run on a later learner day can earn Memorised (`docs/algorithms/guidance.md`). |
| Memorised | The Songs badge for a clean, unhinted full Memory run on a later learner day than the first clean full run with the notes. |
| Perform run | An attempt played in perform mode: one take at a timed rung with no hints and no live verdicts (`mode` PERFORM). |
| Quiz | A 10-20 s piano-checked review of a learned concept in Today's warm-up, made by `QuizMaker` from the concept's Try check and rated by mistakes (`docs/algorithms/quizzes.md`). |
| Note round | Three staff-note cards in Today's warm-up once the treble clef is passed: a note on a mini staff, the learner plays that key; one review of the treble clef (`docs/algorithms/quizzes.md`). |
| Timing miss | How far a note starts from where the tempo puts it; the typical timing miss of a take is the median over its exact-pitch notes, in ms, after the latency offset is removed (`docs/algorithms/take-replay.md`). Progress shows it for Day 1 and today. |
| Try check | The small piano-checked task of a course concept, such as "play every C" or "hold C for 2 clicks"; the type is `TryCheck`, evaluated by `TryRun` (`docs/algorithms/try-checks.md`). |
| Unaided run | A perform run with no hint shown (`Attempt.unaided`); always the case for a perform run. `Review.unaided` also holds for ear sets and placement. A skill needs one unaided recalled check before it counts as learned (`docs/algorithms/learner-model.md`). |
| Aided run | An attempt with `hintShown` true: the key band showed at some point (Full level, a Delayed hint that fired, or the Hint button). |
| Hesitation | A pause before a note that is much longer than the music asks for, without a wrong note. |
| Identify | An ear item answered by tapping the name of what was heard on screen (higher or lower, step or skip, an interval, a chord quality). Two choices in M4. |
| Incomplete chord | `ChordIncomplete`: the chord window of a step ran out before all its notes were pressed; the step must be played again. |
| Learned | A skill that has `LEARNED_MIN_RECALLED_COLD_CHECKS` recalled (Hard or Good) cold checks on distinct days, at least `LEARNED_MIN_CLEAN_COLD_CHECKS` of them clean, and stability of at least `LEARNED_MIN_STABILITY_DAYS`. Sticky: it stays learned after a lapse, and it unlocks the skills that depend on it. |
| Progress snapshot | Everything one phone knows that sync carries (`ProgressSnapshot` in `:core:model`): each learner's attempts, reviews and settings, the pianos, the latency calibrations and the tombstones of deleted learners; skill states are not part of it, they are rebuilt from the reviews. Two phones' snapshots merge so nothing practised on either is lost (`docs/algorithms/sync-merge.md`). |
| Sync account | The Google account sync runs under (`AccountPort`, `GoogleAccount`): one account holds every learner's progress in a hidden Drive app-data folder (`docs/protocols/drive-sync.md`, ADR 0030). |
| Same learner? | The question after a phone's first sign-in: each learner here that Drive doesn't know is matched to a Drive learner (preselected by name, `LearnerMatch`) or kept as a separate learner; matched learners are re-keyed to the Drive id before the merge. |
| Tombstone | The record that a learner was deleted (`Tombstone`, table `profile_tombstone`): sync carries it so another phone does not bring the learner back. |
| Learner profile | One learner of a phone (`LearnerProfile` in `:core:model`, stored by `ProfileRepositoryPort`): a name of 1 to 30 characters. Exactly one is active, and the attempt, review, skill-state and practice-settings stores read and write only the active one's rows; pianos and latency calibration are shared by all (ADR 0029). |
| Who's practising? | The picker of learners (`ProfilePickerScreen` in `:feature:today`): a large button per learner, the one who practised last first (`ProfileRepositoryPort.byLastActive`). Shown on every cold start with 2 or more learners; a tap makes that learner active. |
| Learner day | A calendar date (`kotlinx.datetime.LocalDate`) in the learner's own time zone; a skill gets at most one review per learner day. Stored as ISO `yyyy-mm-dd` text (ADR 0022). |
| Mode (major/minor) | Whether a key signature means its major key or its relative minor (`KeyMode`, `KeySignature.mode`, major by default). A minor key spells its raised 6th and 7th from the scale (`docs/algorithms/engraving.md`). |
| Natural minor | A minor scale with the notes of its relative major, e.g. E minor from G major's notes (Unit 15, `Skills.NATURAL_MINOR`). |
| Harmonic minor | A minor scale with its seventh raised a semitone, e.g. D sharp in E minor, so it leans back to the home note (Unit 15, `Skills.HARMONIC_MINOR`). |
| Natural sign | The accidental (U+E261 in Bravura) that cancels a key signature's sharp for the rest of the bar, e.g. an F in G major. |
| Note text | The compact text line a passage's notes are written in, e.g. `C4q D4q E4h`; parsed by `NoteText`. See `docs/algorithms/note-text.md`. |
| Rest entry | A note immediately after a written rest in the same bar. The rest check names the first early, late, or missed entry. |
| Review | One FSRS review (`Review` in `:core:model`): a cold check of a skill on a learner day that produced a rating, from one attempt. |
| Review log | The append-only list of reviews kept by `LearnerRepositoryPort`: the source of truth. The cached state per skill (`SkillState`) is derived from it and can be rebuilt by replaying the log. |
| Link dropped | The `LinkDropped` event: a kept Bluetooth piano's link dropped and the adapter waits up to `BLE_DROP_GRACE_MS` for it; nothing arrives until `LinkResumed`, or the flow completes. Pedal readers stop offering their tap meanwhile (`pedalListening`). |
| Link resumed | The `LinkResumed` event: a Bluetooth piano's link dropped and was reopened within the drop grace (`BLE_DROP_GRACE_MS`), and messages sent in the gap were lost. Wait-mode runs, the monitor and the onboarding ignore it; a timed practice run starts over from the count-in and says why (`docs/protocols/ble-midi.md`). |
| Latency offset | How much later (positive) or earlier (negative) a piano's notes arrive than the click they answer, in nanoseconds. A timed run subtracts it from played-note times and keeps it on the attempt (`Attempt.latencyOffsetNanos`, null on wait-mode attempts). It comes from a stored tap result (`CalibrationRepositoryPort`), else the measured link latency, else the transport default. |
| Link latency | The one-way delay of the MIDI link to a piano, measured automatically as half the smallest Identity Request round trip (`measureLinkLatencyNanos`); a piano that doesn't answer gets a default by `MidiTransport` (`defaultLinkLatencyNanos`). `docs/algorithms/latency-calibration.md`. |
| Calibration | The optional 16-click tapping run ("Fine-tune timing") that measures a piano's latency offset, tap lead included (`LatencyCalibration`, `docs/algorithms/latency-calibration.md`). |
| Instrument | A piano the app has seen, stored by its stable device id (`InstrumentRepositoryPort`): display name, instrument identity if it answered, and when it was first and last seen. Per-piano data (latency, velocity curve) hangs off it. |
| Instrument identity | What a piano reports in a MIDI Identity Reply: manufacturer id, model family, model number and four version bytes (`docs/protocols/midi-identity.md`). Null when the piano did not answer. |
| Labelled take | A generated take of a passage at a tempo with the errors injected into it as findings (`LabelledTake` in `testing/`); a clean take has none. The analyser's test harness scores findings against the labels. |
| Metronome | The audible beat behind `MetronomePort`: clicks at given monotonic times, with an accent every bar, synthesised on the device (`docs/protocols/android-audio.md`). |
| Middle C | MIDI note 60, named C4. |
| MIDI device | A MIDI instrument the platform can see: a stable `id` plus a display `name`. Listed by the MIDI input and output ports. |
| MIDI event | A typed message from the piano (`NoteOn`, `NoteOff`, `ControlChange`, `SysEx`) with a monotonic timestamp, produced by the MIDI parser from raw bytes. |
| Mistouch | An extra note one or two semitones from a correct note, played at the same moment (brushed key). |
| MIDI discovery | Finding and connecting MIDI devices that the platform does not list until connected, such as BLE MIDI pianos: `MidiDiscoveryPort.scan`, `connect` and `disconnect`. |
| Note match | One score note as the performance analyser aligned it (`NoteMatch`): the played note paired with it (none when missed), how far its onset was from the expected one and the gap from the previous step. |
| Note monitor | The Pianos screen (`:feature:monitor`), reached from Today's rail: pick a piano, watch its live notes, record a session and export it as a fixture. |
| Onset | When a step starts, in ticks from the start of the passage (`Step.onsetTicks`); onsets strictly increase. |
| Passage | A piece of music to practise (`Passage` in `:core:model`): a stable id, a title, its steps, a time signature and a written tempo. |
| Pickup (anacrusis) | A short opening bar (bar 0) that leads into the first downbeat. Its notes keep their beats before bar 1, and the staff omits the preceding padding (`Passage.pickupTicks`, `docs/algorithms/engraving.md`). |
| Piece | A passage marked `piece` (`Passage.piece`): a tune or song, listed on the Songs screen with its tempo-ladder progress, as opposed to an exercise. `Pieces.list` gives each a status: new, in progress or mastered. Nothing is locked. |
| Placement | Starting a learner past the early units (`LearnerModel.place`): each skill of the units before the start unit gets a GOOD review with attempt id `placement` and counts as learned, without counting as a cold check. The start unit comes from the placement test, in the onboarding's last step. |
| Placement test | The onboarding's "Test me" (`PlacementTest`): one passage per unit 0 to 16 (seventeen pieces) played in order in wait mode at first sight; GOOD or CLEAN passes. It stops at the first piece not passed and starts the learner at that unit (all seventeen passed: the learner starts at Unit 17, the whole course placed). Each run is saved as an attempt; its skill reviews are recorded only when it passed. |
| Performance analyser | `PerformanceAnalyser` in `:engine`: aligns a take's played notes to the passage, fits its tempo and reports findings of every error kind (`docs/algorithms/performance-analysis.md`). |
| Played note | One key as played (`PlayedNote` in `:core:model`): pitch, onset velocity, key down, key up and when it stopped sounding, paired from MIDI events by `PlayedNotes.from`. |
| Port | Interface through which the domain uses the outside world. Named `*Port`, lives in `core/ports`. |
| Practice day | A calendar day with at least one attempt, or a learner day with an ear-set review or review quiz (`LearnerModel.reviewDays`); Today's weekly goal and its 16-day line count them. Placement reviews do not count. |
| Practice screen | The wait-mode screen (`:feature:practice`): the passage on a treble staff with a cursor on the waiting note, and a live key strip. A completed run is graded and saved; a run that ends early is discarded; the header's Stop discards it and opens a "What next?" sheet (Try again, Back to ...). |
| Prerequisite | A skill that must be learned before another one is introduced (`Skill.prerequisites`, by id). |
| Rating | How a review went for the memory model: `AGAIN`, `HARD`, `GOOD` or `EASY` (`Rating` in `:core:model`). |
| Reconnect backoff | How the adapter reopens a dropped BLE MIDI device: waits that double from `BLE_RECONNECT_INITIAL_MS` up to `BLE_RECONNECT_MAX_MS`, giving up after `BLE_RECONNECT_GIVE_UP_MS`. |
| Release tail | The part of a wait-mode run after the NoteOn that completes the passage: keys up and pedal changes still join the take until nothing sounds, a new key is pressed, the piano drops or `WAIT_MODE_RELEASE_TIMEOUT_MS` passes, so the last notes get their real length. |
| Results screen | The screen after a completed run (`:feature:practice`): "run N" of the passage, a headline from the band, the Pitch tile (correct steps of all, wrong notes, incomplete chords) and Try again. |
| Retention report | Settings → "Your plan" → "How well the plan predicts you": the scheduler's predicted recall before each review plotted against what the learner recalled, in five bins, with one sentence (`LearnerModel.retentionSummary`; `docs/algorithms/learner-model.md`). Not the latency calibration. |
| Retrievability | FSRS: the chance of recalling an item now, 1 right after a review and falling with the days since; `Fsrs.retrievability`. |
| Rights record | Why a passage may ship (`Rights` in `:core:model`): original or public domain, its origin, the basis and the check date; every passage has one and `docs/generated/rights.md` lists them. |
| Running status | MIDI shorthand: after one channel status byte, further data-byte groups reuse that status without repeating it. |
| Skill node | One learnable skill (`Skill` in `:core:model`, e.g. "Right hand, C position"): a stable kebab-case id, a title and its prerequisites. Passages list the skills they exercise. |
| Stability | FSRS: the days after which recall has fallen to 90%; grows with each successful review. Part of `MemoryState`. |
| Stable device id | The `MidiDevice.id` an adapter derives from what the platform reports (e.g. `usb:<manufacturer>/<product>/<serial>`, `ble:<address>`), so the same instrument keeps its id across reconnects when the platform reports enough to tell it apart. |
| Start key | An optional MIDI note assigned in Settings. A fresh tap can start a prepared run when the key is outside the music's range. |
| Step | One moment in a passage: the keys to press together (one note, or a chord) at its onset, each with a written length in ticks (`ScoreNote`). Wait mode reads only its pitches. |
| Strictness | The learner's Settings choice of Gentle, Standard (default) or Strict: it scales the timing tolerance and the CLEAN and GOOD accuracy bands of the next run (`StrictnessProfile`, `docs/algorithms/grading.md`). |
| Skill graph | The skills and their prerequisites as a validated acyclic graph (`SkillGraph`); `unlocked` lists the skills a learner may start next. See `docs/algorithms/learner-model.md`. |
| Attempt summary | An attempt reduced to its id, passage id, start time and band (`AttemptSummary`): all the sight-reading staircase reads, fetched without events or played notes (`AttemptRepositoryPort.summariesWithPassagePrefix`). |
| Sight level | One of the twenty-three rungs of the sight-reading staircase, 1 to 23 (`SightLevel`); a level opens only once its skill, and every skill before it, is learned (`SightLevels.open`). |
| Sight-reading staircase | The rule that picks the level of the next generated exercise: up one after 2 clean first plays in a row, down one after a keep-practising first play, derived from saved attempts (`SightStaircase`, `docs/algorithms/sight-reading.md`). |
| Legato song | Concept 37, "A legato song": the original piece Evening song in 3/4, played with the fingers alone. On a piano set to No pedal it stands in for the three pedal concepts and opens Unit 7. |
| Sustain pedal | The right (damper) pedal, sent as control change 64; values 64–127 hold every released note sounding until it drops below 64. |
| SysEx | System Exclusive: a variable-length, vendor-specific MIDI message framed by 0xF0 and 0xF7. |
| Track | A strand of the curriculum a skill belongs to (`Track`: core, songs, ear). All tracks share one skill graph, one due list and one daily budget; new skills rotate between tracks (`docs/algorithms/learner-model.md`). |
| Tempo ladder | The practice screen's tempo rungs: Wait, then 60/70/85/100 % of the written tempo (`TempoRung`). Each timed rung starts a tempo run; clean runs climb it ("climb"). |
| Climb | The tempo ladder moving by itself on the practice screen (`LadderClimb`, `docs/algorithms/guidance.md`, "Ladder climb"): after `LADDER_CLEAN_RUNS` clean runs in a row on a rung a banner names the next rung and it arms; a practice run with slips banners and loops its worst bars one rung slower, then plays the whole piece again. Results open only when the climb ends. |
| Tempo rung | One step of the tempo ladder. A timed rung shows done (blue) once a clean timed attempt exists at its tempo. |
| Tempo run | Timed practice at a rung. When Today's Practise step prepares a timed take after Wait, Start count-in or a fresh pedal tap starts the count-in. Once playing starts, the cursor moves with the clock, each note is judged live and the performance analyser grades the saved take. |
| Count-in | The one bar of clicks (accented first beat) before a tempo run; tick 0 falls on the beat after it. |
| Tempo reference | What the performance analyser times a take against (`TempoReference`): a target tempo (optionally with when beat 1 fell), the tempo fitted to the take, or none (wait mode). |
| Tick | The unit of musical time in a passage: `TICKS_PER_QUARTER` (960) ticks per quarter note, so onsets and note lengths are whole numbers. |
| Time signature | Beats per bar (1–32) and the note value of a beat (1, 2, 4, 8 or 16), e.g. 3/4 (`TimeSignature`). |
| Tunable | A threshold or prior in `engine/src/commonMain/kotlin/pianoanchor/engine/Tunables.kt`, documented with why and source. |
| Update check | The opt-out daily request for the latest release (`UpdateCheckPort`, `docs/protocols/update-check.md`): the app's only network call. Today shows a banner when the release is newer than the installed version. |
| Unit | One step of the curriculum (`CurriculumUnit` in `:core:model`): a title, the skills it teaches and the passages that teach them; the units are listed in `Curriculum`. |
| Weekly goal | The days per week the learner aims to practise, 1–7, default 4 (`Settings.weeklyGoalDays`). |
| Wait mode | Practice mode where the music waits until the learner plays the right note(s). |
| Written tempo | The tempo a passage states, in quarter notes per minute (`Passage.tempoBpm`, 20–300); tempo rungs are percentages of it. |
| Wrong note | `WrongNote`: a key pressed that isn't in the current step; progress is unchanged. |
| Session | Today's plan as cards plus a bar of Review, Lesson and Song minutes, composed by `SessionComposer` from the daily plan and the daily budget. |
| Skill check | A saved take of a new phrase whose id names one target skill and a variant. |
| Transferred (course concept) | A course mark earned by a clean, timed full skill check without hints on a later learner day, on the first day the learner plays the variant. |
| Spot loop | A run of the 2 worst bars of a passage (`Attempt.spot`, `SpotFinder`), one tempo rung below the run it came from, repeated until two clean loops in a row. Saved under the piece's id with `spot` set; counts as playing the piece (last-played date) but never a run number, cold check, hint-fading input or clean-run record. |
| Guided repair | What a Today guided Practise step does after a timed take with slips (`GuidedRepair`): loop the weak bars one rung slower, then the whole phrase again at the original rung, each take started by the pedal or Start. After three loop takes in a row without a clean one the learner may go slower or finish for now. |
| Cold open | The first card of a session: the most overdue due skill's passage, played with no hints as a review. |
| Card | One item of Today: a cold open, a new lesson (with a "why now" line) or a song, each opening Practice on a passage and tempo rung. |
| Passed | A course concept the learner has passed: any of its passages has a clean wait-mode run with no hint shown (`CourseProgress.passed`). A clean run with hints, or a timed-only clean run, doesn't pass. Songs shows a tick on its pieces; nothing is locked by it. Replaces "ticked". |
| Learned (course concept) | A passed concept that came back as a quiz (or any unaided review) rated Hard, Good or Easy on a learner day after the day it was passed, or a placed one (`CourseProgress.learned`). Songs shows a star beside the tick; TalkBack says "Learned". Distinct from the FSRS "Learned" skill state above. |
| Course path | The course as units and concepts in teaching order (`CoursePath`), each with a state (Learned, Practised, In progress, Next, Not started) and a separate "Review due" flag. Today shows a compact strip of it and the full path on request; "Practised" is a passed concept without the later-day recall that makes it learned. |
| Next lesson | The first course concept in map order that isn't passed (`CourseProgress.next`). Today's Lesson card suggests it, Songs marks its pieces with a "Next" chip and the lesson's Recap offers it. |
| Lesson step | One of the five steps of a lesson, Why, See, Try, Use, Recap (`LessonStep`); the step reached is saved per concept in `Settings.lessonSteps` until the lesson is finished. |
| Chord line | The chords of a passage (`Passage.chords`, a list of `ChordMark`): a root, a quality and the tick a chord starts at, sounding until the next one. Our own simple harmony; it only feeds the play-along backing. |
| Chord fit | Judging a free left hand: a left-hand note must be in the chord sounding then; an empty chord span is an incomplete chord (`docs/algorithms/chord-fit.md`). |
| Free left hand | `Passage.freeLeftHand`: the written steps are the melody only and the left hand plays any accompaniment that fits the chord line. |
| Lead sheet | A melody with chord symbols above it; the learner plays the melody and an accompaniment of their own (a passage with a free left hand). |
| Hand split | The pitch under which notes are left hand on a lead sheet: `HAND_SPLIT_MARGIN_SEMITONES` below the lowest melody note. |
| Play-along | Playing a song over a soft chord backing and the click after a one-bar count-in (`Backing`, `docs/algorithms/play-along.md`): the session's step after Practise, and the "Chords + click" chip of Practice. |
| Session step | One part of the one-tap session (`SessionStep`): warm-up, learn, practise, play along, ear or sight-read. Today's Start session runs them in that order, with a 10-second strip between steps and a recap at the end. |
| Paused week | A week the learner paused (`Settings.pausedWeeks`, by its Monday): it counts as met for the weekly streak whatever was played. Two pauses at most are unused at once; each comes back four weeks after use. |
| First full run | The oldest attempt of a passage with no spot loop whose events end the passage (`AttemptRepositoryPort.firstFullRun`). It is kept for good: no pruning may delete it. |
| Takes | The list a Songs card's "Takes" button opens: a piece's Day 1 full run pinned on top and its latest 10 full runs, each replayable with its timing lane (`docs/algorithms/take-replay.md`). |
| Day 1 vs today | The Progress card that plays a piece's first full run next to its latest one, each with a note-timing lane. Shown only when the two started on different calendar days; until then a piece with one full take shows the milestone card "First full take saved" (its date, a replay and a hint to play again another day). |
| Legato | Notes joined: each key goes down as the one before comes up, with no gap and no blur. The Try check `Legato` judges a gap (`GAP`) and a long overlap (`OVERLAP`). |
| Sustain pedal | The pedal that keeps the sound ringing after the keys come up (MIDI controller 64). Down at value 64 or more, up again below 32. A quick tap means "continue" in a lesson unless the concept uses the pedal as music. |
| Pedal change | Lifting the pedal and pressing it again just after a new chord, so the old chord stops and the new one rings. The Try check `PedalChange` judges it (`EARLY`, `LATE`). |
| Scale | Notes in a fixed pattern of steps, played in order up and down. The C major scale is the eight white keys from C to C. The Try check `EvenSequence` judges a scale by evenness on the click. |
| Thumb-under | Passing the thumb under the hand to the next key after finger 3 (or 4) plays, so a line can climb past finger 5. The app cannot see fingers; an even scale stands in for a smooth thumb-under. |
| Finger crossing | Going the other way: a finger (usually 3) passes over the thumb to the next key, as when a scale comes down. |
| Pedal mark | A span of the sustain pedal in a passage (`PedalSpan`, `Passage.pedal`), drawn as a line under the staff with a notch at each change. Marks are drawn and don't affect the band, but a pedal concept passes only with at least as many pedal presses as the passage has marks. |
| Slur | A curved line over the treble-staff notes from one step to another: play them joined (`Slur`, `Passage.slurs`; note text `(G4e A4e)`). A mark in Practice runs; only a Try judges it. |
| Staccato | A note marked short and detached (`ScoreNote.staccato`; note text `G4q'`), drawn as a dot opposite the stem. A mark in Practice runs; only a Try judges it. |
| Pulse | The felt beat of a meter that the click and count-in sound (`RunTimebase`): a quarter note in 4/4 and 3/4, a dotted quarter in 6/8. The tempo shown to the learner is in pulses a minute. |
| Tap run | A pitch-free rhythm take (`RunMode.TAP`, `TapJudge`) offered by `TapOffer` before the first timed take of a passage with a rest or unequal onset gaps (`docs/algorithms/tempo-judge.md`). |
