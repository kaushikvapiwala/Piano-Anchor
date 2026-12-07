# Architecture

Piano Anchor uses **hexagonal architecture** (ports and adapters) inside a Kotlin Multiplatform build.
The domain knows nothing about Android, MIDI hardware, databases or UI; those plug in through ports.
Rules in this document are enforced by `architecture-tests/` (Konsist) and the coverage gate.

```
   driving adapters                    domain (pure Kotlin)                  driven adapters
 ┌──────────────────┐        ┌───────────────────────────────────┐        ┌───────────────────┐
 │ ui/shell, feature│ calls  │ engine: matcher, analysis, learner │ calls  │ platform MIDI,    │
 │ app-android      │ ─────▶ │ model, scheduler, session          │ ─────▶ │ storage, clock,   │
 │ app-desktop      │        │ core/model · core/ports (*Port)    │  ports │ instrument drivers│
 └──────────────────┘        └───────────────────────────────────┘        └───────────────────┘
```

## Modules

| Module | Role | Notes |
|---|---|---|
| `:core:model` | Domain types (e.g. `MidiNote`, `MidiEvent`, `Attempt`) | Pure Kotlin, 100% coverage |
| `:core:ports` | Driven ports (e.g. `ClockPort`, `MidiInputPort`, `MidiOutputPort`, `MidiDiscoveryPort`, `MetronomePort`, `InstrumentRepositoryPort`, `AttemptRepositoryPort`, `CalibrationRepositoryPort`, `LearnerRepositoryPort`, `SettingsRepositoryPort`, `ProfileRepositoryPort`, `SyncPort`, `SnapshotStorePort`, `UpdateCheckPort`) | Interfaces only, each with KDoc |
| `:engine` | Coaching logic: the `update` version comparison (`isNewer`), the `midi` byte-stream parser and the playback helper (`playTones`: timed NoteOn/NoteOff over `MidiOutputPort`), the link-delay measurement (`measureLinkLatencyNanos`: Identity Request round trips), `PianoAutoConnect` (selects the Ready piano and connects a remembered or paired Bluetooth piano while the app is in the foreground, letting every Bluetooth piano go after a grace period in the background, timed by `BackgroundRelease`; one helper for Today, Pianos and the lifecycle hook, `docs/protocols/ble-midi.md`), the `kit` contribute-a-piano file (`ContributionKitCodec`), the `matcher` (wait mode, `TempoJudge`, `TapJudge`, `TapOffer`), `grading`, `guidance` (key-hint level and delay, spot-loop window and passage slicing), `analysis` (played notes from MIDI events, the offline performance analyser), built-in `content` (the `Curriculum` of units, skills and passages, and the `NoteText` parser), `notation` (`Engraving`: a passage into staff symbols: values, stems, beams, rests, accidentals), `playalong` (`Backing`: a passage's chord line into tones for the play-along), `sync` (`SnapshotMerge`, `SnapshotCodec`, `SyncUseCase`: the order-independent merge of two phones' progress snapshots and one round of sync, `docs/algorithms/sync-merge.md`); `Tunables` holds every threshold | Pure Kotlin, 100% coverage |
| `:testing` | Fakes (e.g. `FakePiano`, `FakeMetronome`), abstract port contract tests and the analyser test harness (`TakeGenerator`, `ErrorInjector`, `ClassificationScore`) | Used by test source sets only |
| `:platform:android-midi` | Driven adapters over Android's MIDI service: `AndroidMidiAdapter` (both MIDI ports and Bluetooth LE discovery, including the phone's bonded pianos), `AndroidClockAdapter` | Logic in `commonMain`, 100% coverage on the JVM; `androidMain` glue excluded (see Testing) |
| `:platform:android-audio` | Driven adapter over Android's audio output: `AndroidMetronomeAdapter` (synthesised clicks on a low-latency `AudioTrack`, placed by `AudioTrack.getTimestamp`) and `AndroidToneAdapter` (`TonePort`: sine tones from `ToneRenderer`, for the ear screen when the piano has no MIDI output) | Logic in `commonMain` behind the `AudioSink` seam, 100% coverage on the JVM; the `AudioTrackSink` glue is excluded and checked by ear on a device |
| `:platform:android-network` | Driven adapters for the two network features: `GitHubUpdateCheckAdapter` (the opt-out update check, one anonymous GET, `docs/protocols/update-check.md`), `DriveSyncAdapter` (`SyncPort` over Drive REST v3 in the hidden app-data folder, `docs/protocols/drive-sync.md`) and `PlayServicesAccountAdapter` (`AccountPort` over Google Play services, the one licence exception, ADR 0030); the only module allowed to use networking APIs or `com.google.android.gms` (architecture tests) | Request and JSON handling in `commonMain` behind the `HttpClient` seam, 100% coverage on the JVM; the `HttpsURLConnection` glue is excluded and checked on a device |
| `:platform:storage` | Driven adapters over the on-device SQLite database (SQLDelight, ADR 0019): `SqlInstrumentRepositoryAdapter`, `SqlAttemptRepositoryAdapter`, `SqlSettingsRepositoryAdapter` (key-value rows), `SqlProfileRepositoryAdapter` (learner profiles), `SqlSnapshotStoreAdapter` (export and atomic update of everything sync carries), `createPianoAnchorDatabaseDriver` per platform | Adapters in `commonMain` over `SqlDriver`, tested on the JVM SQLite driver at 100% (generated code excluded); the Android driver factory is excluded |
| `:ui:shell` | Shared Compose root, `PianoAnchorTheme` (`docs/ui/living-studio.md`), the shared navigation rail `AppNavRail`, the shared wrong-key hint text `wrongKeyHintText` and string resources | Driving adapter |
| `:feature:monitor` | Note monitor: `MonitorViewModel`, `MonitorScreen`; records JSONL fixtures (`fixtures/SCHEMA.md`) and saves the contribution kit | Driving adapter over ports and `:engine`; Roborazzi screenshots in `fastCheck` |
| `:feature:practice` | Practice, Perform and Memory modes: `PracticeViewModel` (matcher, grading, saving the attempt, `RunMode`, the play-along chords through `TonePort` planned from the click's clock reading), `PracticeScreen` with the Canvas `StaffView` and the live `KeyStrip`; the run's results: `ResultsViewModel` and `ResultsScreen` ("Finish lesson" when started from a lesson) | Driving adapter over ports and `:engine`; Roborazzi screenshots in `fastCheck` |
| `:feature:lesson` | The five-step lesson: `LessonViewModel` (saved step, See demo through `MidiOutputPort` or `TonePort`, Try read from `MidiInputPort` into `TryRun`, Recap from `CourseProgress`), `LessonScreen` (card pane, step dots, right pane, key strip); Use opens practice through the app's navigation | Driving adapter over ports and `:engine`; Roborazzi screenshots in `fastCheck` |
| `:feature:songs` | Songs: `SongsViewModel` (pieces from `Pieces.list` over attempt history, course passes and learned concepts, and the suggested concept, piano), `SongsScreen` (unit cards, every row open, a tick, star or "Next" chip per piece, a "Takes" button), `TakesSheet` (a piece's last full runs with Day 1 pinned, played through `TonePort`; `TakeList` in `:engine`) | Driving adapter over ports and `:engine`; Roborazzi screenshots in `fastCheck` |
| `:feature:progress` | Progress tab: `ProgressViewModel` (week status through `WeekStatusUseCase`, minutes by day, week highlights, "Day 1 vs today" and its playback through `TakePlayer` and `TonePort`), `ProgressScreen` (week card, seven minute bars, highlights card, compare card with a note-timing lane per take); `TakePlayer`, `TakeReplay` and `TakeLane` in `:engine` (the lane composable is `TakeLaneView` and the day-month date text `dayMonthText` in `:ui:shell`, both also used by Songs' takes sheet) | Driving adapter over ports and `:engine`; Roborazzi screenshots in `fastCheck` |
| `:feature:today` | Today, the start screen and "Who's practising?" (`ProfilePickerViewModel` over `ProfileRepositoryPort.byLastActive`, `ProfilePickerScreen`, `launchTarget`): `TodayViewModel` (plan, budget, piano chip, practice days, the update banner), `TodayScreen` (rail, three cards, session bar, update banner); cards are composed by `SessionComposer` in `:engine` | Driving adapter over ports and `:engine`; Roborazzi screenshots in `fastCheck` |
| `:feature:onboarding` | First-launch onboarding: `OnboardingViewModel` (connect on the first note, C-E-G echo through `MidiOutputPort`, the placement test, whose pieces the app hosts as Practice runs in the screen's slot), `OnboardingScreen` | Driving adapter over ports and `:engine`; Roborazzi screenshots in `fastCheck` |
| `:feature:ear` | Ear training: `EarViewModel` (items from `EarGenerator`, MIDI or speaker playback, echo answers read from `MidiInputPort`, one `recordEarSet` per finished skill), `EarScreen` (identify buttons, echo key strip, summary) | Driving adapter over ports and `:engine`; Roborazzi screenshots in `fastCheck` |
| `:feature:settings` | Settings: `SettingsViewModel` over `SettingsRepositoryPort` and `ProfileRepositoryPort`, `SettingsScreen` (learners, daily budget, weekly goal, click, strictness, update check, "Your plan" row) and `RetentionReportViewModel`/`RetentionReportScreen` over `LearnerModel.retentionSummary()`; opened from Today's rail | Driving adapter over ports; Roborazzi screenshots in `fastCheck` |
| `:app-android` | Android app: composition root (Koin module, permission request, file export) and screen navigation (the picker with 2 or more learners on a cold start, onboarding until `onboarded`, then Today; monitor → settings; monitor → practice → results, Try again → practice; Today → lesson → practice → results → lesson Recap; one ViewModel store per route) | No business logic |
| `:app-desktop` | Desktop development harness | No business logic |
| `:architecture-tests` | Konsist rules enforcing this document | Runs in `fastCheck` |

Build configuration lives in `build-logic/` convention plugins: `pianoanchor.kmp-library` (pure modules,
100% coverage gate), `pianoanchor.kmp-compose` (UI), `pianoanchor.android-app`, `pianoanchor.jvm`, and
`pianoanchor.quality` (formatting, detekt, Kover, per-module `fastCheck`). Versions: `gradle/libs.versions.toml`.
Developer hooks (`.githooks/`, `.claude/hooks/`) run the same checks locally; see `docs/adr/0011-developer-hooks.md`.
`docs/generated/` is produced by `./gradlew generateDocs` and checked by `GeneratedDocsTest`; never edit it by hand.

## Dependency rules
- Domain code (`pianoanchor.core.*`, `pianoanchor.engine`) imports only Kotlin, `kotlinx.coroutines` (for `Flow`
  in ports, ADR 0013), `kotlinx.serialization` (fixture format, ADR 0016), `kotlinx.datetime` (learner days, ADR 0022)
  and other domain code: no Android,
  AndroidX, Compose, Koin or `java.*`/`javax.*`.
- `:testing` depends on `:engine` (`FakePiano` uses the real `MidiParser`). Only test code uses it: production code
  outside `pianoanchor.testing` never imports it.
- Domain code never imports driving adapters (`pianoanchor.ui`, `pianoanchor.app`, `pianoanchor.desktop`),
  driven adapters (`pianoanchor.platform`) or test support (`pianoanchor.testing`).
- Platform adapter modules (`platform/*`) depend on `:core:ports` and may use `:engine` helpers (e.g. `MidiParser`).
- Feature modules (`feature/*`, package `pianoanchor.feature`) are driving adapters: a ViewModel
  (`androidx.lifecycle` KMP) and stateless screens, depending on ports, `:engine` and `:ui:shell` (theme), never on
  driven adapters (`platform/*`) or apps.
- Apps are composition roots: they wire adapters to ports (Koin, ADR 0017) and contain no business logic.

## Ports
- A port is a top-level interface in `core/ports`, named `*Port`, documenting its contract in KDoc.
- Ports describe what the domain needs (time, MIDI input/output, storage), not how a platform does it.
- Failures cross a port as domain exceptions from `core/model`, never platform types: MIDI as
  `MidiDeviceUnavailableException`, Bluetooth as `BluetoothUnavailableException`, storage as
  `StorageUnavailableException` (disk full, corrupt or locked database).

## Learner profiles and scoping
- Several learners share a phone (ADR 0029). `LearnerProfile` is the domain type, `ProfileRepositoryPort` the port
  (`profiles` oldest first, `byLastActive` for the picker, `active`, `create`, `rename`, `setActive`, `delete`).
  Creating or activating a learner stamps `profile.last_active_ms` (always above the others', so a backwards phone
  clock or two taps in one millisecond still order them); schema 14 added the column.
- Learner-owned data (attempts with their events and notes, reviews, skill states, practice settings) carries a
  `profile_id`; pianos (`instrument`) and latency calibration are per phone. The per-phone settings (update check,
  last piano) are stored under the empty profile id of the same `setting` table, so `SettingsRepositoryPort` stays one
  port with two key spaces.
- The repository ports take no profile: the SQL of every learner-owned query names the active profile
  (`profile_id = (SELECT id FROM profile WHERE active = 1)`), read on every call, so nothing caches an id and a switch
  by `setActive` takes effect at once (and re-runs the settings flow). Screens that must rebuild on a switch
  collect `ProfileRepositoryPort.active`.
- A profile exists before anything writes learner data: an upgraded install gets "Me" from the schema migration, a
  fresh one gets its learner from the onboarding's name step (`OnboardingViewModel.confirmName`), which runs before
  anything else of the onboarding. Start-up navigation reads learner data only when a learner exists (`launchTarget`
  in `:feature:today`: 2 or more learners on a cold start open the picker, a learner who never finished the onboarding
  resumes it, else Today).
- Switching learners (the picker, a delete, a finished onboarding) restarts the app's navigation on the new scope:
  `MainActivity` keys everything below the start decision by a scope counter, so every route's ViewModel store is
  cleared and none keeps the last learner's data; the session flow closes its piano reader before the restart (one
  reader per input).


## Sync core
- A `ProgressSnapshot` (`:core:model`) is everything sync carries: every learner's attempts, reviews and per-learner
  settings, the pianos, the calibrations and the tombstones of deleted learners; skill states are rebuilt, never
  carried (`docs/algorithms/sync-merge.md`). `SnapshotMerge.merge` is pure and order independent;
  `SnapshotCodec` writes it as JSON through private DTOs (ADR 0016); `SyncUseCase.sync` runs one round.
- Two ports: `SyncPort` is the one remote file (bytes and a version tag, a conditional write), `SnapshotStorePort` the
  phone's own data (`export`, and `update`, an atomic read-modify-write of every table and the rebuilt skill states in one transaction).
  `SqlSnapshotStoreAdapter` implements the second over the learner tables, and `rekeyProfile` gives a learner a new
  id in one transaction (every table that holds the profile id follows). `DriveSyncAdapter` implements the first.
- Schema 15 gave what is merged a time: `setting.changed_at_ms` (bumped only when a value changes),
  `profile.updated_at_ms` (creation and rename), `instrument.updated_at_ms` and `calibration.updated_at_ms`, and a
  `profile_tombstone` table that `SqlProfileRepositoryAdapter.delete` writes.
- Schema 16 added `instrument.sustain_pedal` (default yes): whether the piano has a sustain pedal, set by
  `InstrumentRepositoryPort.setSustainPedal` and synced with the piano's record.
- Schema 17 added `attempt.pedal_presses` (default 0): how many times the sustain pedal went down during the run
  (`PedalPresses`), saved by Practice's Wait and timed runs (tap runs save 0) and synced with the attempt.

## Storage error model
- The repository ports throw `StorageUnavailableException` when the store can't be read or written (`recent`'s flow
  fails with it). Programming errors keep their own types (a duplicate attempt id is `IllegalArgumentException`).
- `:platform:storage` translates the driver's exceptions (`android.database.SQLException`, `java.sql.SQLException`,
  via `Throwable.isStorageFailure()`) in one helper per call and passes everything else through unchanged.
- Screens recover rather than crash: the monitor shows a piano it couldn't save and keeps MIDI flowing
  (`MonitorError.STORAGE`), practice keeps a graded run it couldn't save and offers Retry or Discard, and results
  show "Couldn't load this run." with Retry. Nothing retries automatically.

## Adapters
- An adapter implements a port outside the domain and is named `*Adapter` (class or object).
- Test doubles live in `testing/`, are named `Fake*`, and obey the same contract.

## Testing
- Each port has an abstract `<Port>ContractTest` in `testing/`; for every port it implements, an implementation
  has a test class named `<Impl>…Test` that extends that contract (e.g. `FakeClockContractTest`,
  `FakePianoInputContractTest`), so fakes and real adapters behave the same.
- Every `*ViewModel` and `*UseCase` has a `*Test`; test classes are named `*Test`. ViewModel tests run on the JVM
  with `Dispatchers.setMain` and the fakes from `testing/`.
- Screens have golden screenshots (Roborazzi on Robolectric, `androidHostTest`) in light and dark, committed under
  the module's `screenshots/` and verified by `fastCheck`; `recordRoborazziAndroidHostTest` rewrites them after an
  intended change (`docs/adr/0018-screenshot-tests.md`). Controls and TalkBack labels are checked by Compose UI
  tests (`runComposeUiTest`) in the same source set (`docs/adr/0020-compose-ui-tests.md`).
- The top of the pyramid is one emulator end-to-end test, `WalkingSkeletonEndToEndTest` in
  `app-android/src/androidTest/`: the real app on a Gradle Managed Device, fed by a virtual MIDI piano
  (`VirtualPianoService`, a `MidiDeviceService` in `app-android/src/debug/`, disabled until the test enables it) and
  driven only through its UI. It runs in `.github/workflows/e2e.yml`
  on main, nightly and on PRs that change it, never in `fastCheck` (`docs/adr/0021-emulator-end-to-end-tests.md`).
- Pure modules need 100% line and branch coverage; `@ExcludeFromCoverage("reason")` marks the rare exception.
- Platform adapters split into **logic** and **glue**. The logic talks to the platform through a thin internal
  seam (e.g. `MidiSystem` in `:platform:android-midi`) and lives in `commonMain`, so it runs and is measured on the
  JVM against a fake seam (`FakeMidiSystem`), contract tests included. The glue implements the seam over the real
  platform API in `androidMain`, does no decisions of its own and is `@ExcludeFromCoverage`; it is verified on a
  device: by the emulator end-to-end test over a virtual MIDI device, by the owner's hardware check for the USB and
  Bluetooth LE specifics.
  See `docs/adr/0014-platform-adapter-modules.md`. The glue logs to logcat under `PianoAnchor*` tags; release builds
  keep warnings only (`docs/adr/0024-glue-logging.md`, `docs/debugging.md`).
- An adapter that works in the background (e.g. reopening a dropped Bluetooth LE device) takes a `CoroutineScope`
  in its internal constructor; the Android factory gives it an app-lived scope and tests pass `backgroundScope`, so
  timing runs in virtual time (`docs/adr/0015-adapter-background-scope.md`).

## Drive sync (M8.3, ADR 0030)
- `AccountPort` (`:core:ports`, contract `AccountPortContractTest`, fake `FakeAccount`) is the Google account;
  `PlayServicesAccountAdapter` implements it over a small `PlayServicesAuth` seam (commonMain, JVM-tested) whose
  Play services glue and local email store are in `androidMain`. The consent screen is a `ConsentLauncher` the
  composition root implements with an activity result launcher (`ActivityConsentLauncher`); the port has no Android types.
- `SyncUseCase` (`:engine`) gains `status` (the reason of the last failed sync, for Settings' "Sync paused" line),
  `planFirstSync` and `firstSync` (the "same learner?" question: `LearnerMatch` preselects by name, matched learners are
  re-keyed to the Drive learner's id, then the normal merge runs) and `deleteRemote`. Until a phone has synced once
  (`Settings.firstSyncDone`, a per-phone setting) `sync()` returns `SyncResult.Waiting` instead of uploading learners
  Drive may already know as separate ones.
- Triggers are composition-root code in `:app-android`: `SyncTriggers` queues one WorkManager unique work (`KEEP`,
  `CONNECTED`, exponential backoff from `Tunables.SYNC_BACKOFF_MINUTES`) on app start and sign-in, cancels it on
  sign-out, and is asked at a session's end (the recap, or a lone practice run's Results). Only while signed in.
  `SyncWorker` calls `SyncUseCase.sync()` only.
- Settings' Sync group (`SettingsViewModel`, `SyncGroup`) signs in and out, shows the pause reason and runs the
  match dialog and "Delete my data in Drive".

