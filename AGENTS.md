# AGENTS.md — instructions for AI coding agents (and humans)

Piano Anchor: an open-source, offline Android piano coach. It reads a digital piano over MIDI, diagnoses
weak spots and plans each day's practice. Kotlin Multiplatform + Compose Multiplatform, hexagonal design.
Read `docs/ARCHITECTURE.md` before changing structure; domain terms are in `docs/glossary.md`.

## Commands
- `./gradlew fastCheck` — the gate: formatting, detekt, unit tests, 100% coverage, architecture rules, docs and hook tests
- `./gradlew installGitHooks` — once per clone: git hooks format, run `fastCheck` and check sign-off (`.githooks/`)
- Claude Code cloud sessions: the environment's setup script (`docs/cloud-environment.md`) pre-installs and caches the toolchain; the `SessionStart` hook runs `scripts/cloud_setup.sh` (Android SDK into `~/android-sdk`; installs the git hooks, whose pre-push skips `ciBuild` there because CI runs it; no-op unless `CLAUDE_CODE_REMOTE=true`; also a Gradle init script that mirrors Maven Central because it answers 429 there), so `fastCheck` works there; Gradle fetches JDK 25 itself
- Codex cloud tasks: `scripts/codex_setup.sh` (setup and `--refresh` maintenance script; Gradle warm-up and `PIANO_ANCHOR_CLOUD=true`)
  so pre-push skips `ciBuild` (`docs/cloud-environment.md`).
- Antigravity cloud: `.agents/environment.json` runs `scripts/codex_setup.sh --refresh` on every new VM with the tools
  under `~/.piano-anchor-tools`; the VM's allowed hosts must include the Gradle, Google and Maven hosts (`docs/cloud-environment.md`).
- `./gradlew generateDocs` — regenerate `docs/generated/` from the code. Generated docs are regenerated, never hand-edited (`GeneratedDocsTest` fails when they are stale)
- `./gradlew spotlessApply` — auto-format (ktlint official style). Never hand-format.
  Neither ktlint 1.8 nor plain `detekt` flags unused imports: remove them yourself when you move code.
  Spotless targets are files or a narrow `fileTree`, never a string glob: that walks the whole project directory, `build/`
  included, and fails when a parallel compile rewrites it.
- `./gradlew ciBuild` — everything CI's build job runs (`fastCheck` and `check` in every module, both apps); `./gradlew :app-android:assembleDebug`, `./gradlew :app-desktop:run`
- One module: `./gradlew :engine:desktopTest`, `./gradlew :architecture-tests:test`
- `./gradlew :app-android:atdPixelDebugAndroidTest` — the emulator end-to-end test (needs KVM; CI runs it in `.github/workflows/e2e.yml`, not `fastCheck`)

## Before writing code (in order; stop at the first "yes")
1. Does this need to exist at all? Can the requirement be met by changing or deleting code?
2. Does the codebase already do it? Search first; reuse the existing port, helper or pattern.
3. Does the Kotlin stdlib, Compose or the Android platform already provide it?
4. Does a dependency we already have provide it?
5. Does a maintained, licence-compatible library provide it? Apache-2.0/MIT/BSD/EPL only, never GPL/AGPL/LGPL (the one named exception is Google Play services in `platform/android-network`, ADR 0030);
   Kotlin Multiplatform for shared modules. SIL OFL 1.1 is allowed for fonts only (ADR 0010). Propose it with a new `docs/adr/` record. No dependency for a few
   lines of code. `core/*` and `engine` stay free of non-kotlinx libraries: libraries live in adapters behind
   ports, and every spec fills "Hexagon placement" to say where each new type goes.
6. Only then write new code: the smallest version that is tested. Never cut validation, error handling,
   accessibility or tests to make code shorter.

## Architecture rules (most enforced by `architecture-tests/`; magic numbers by detekt)
- Domain = `core/model`, `core/ports`, `engine`: pure Kotlin, no Android/AndroidX/Compose/Koin/`java.*`.
- Ports are interfaces in `core/ports` named `*Port`, with KDoc and an abstract `<Port>ContractTest` in `testing/`.
- Adapters implement ports outside the domain, are named `*Adapter`, and have a test extending the contract test.
  Test doubles live in `testing/` and are named `Fake*`.
- Thresholds live in `engine/src/commonMain/kotlin/pianoanchor/engine/Tunables.kt`, each with `Why:` and `Source:` in its KDoc. No magic numbers.
- Every `*ViewModel` and `*UseCase` has a `*Test`. Use cases only for logic shared by several callers.
- Logic two ViewModels need goes into one engine helper both call; never copy it from another ViewModel (a copy
  drops its rules, as the recap tip lost the sight-reading exclusion in #268).
- An input has one reader at a time (`AndroidMidiAdapter.events` throws on a second open): when a screen hands a
  piano to another, the old reader closes it (`cancelAndJoin`) before the next one opens it.
- In docs, backtick only paths that exist (`docsCheck` fails otherwise); name planned files and modules in plain words.
- UI text goes in Compose resources (`composeResources/values/strings.xml`), never hard-coded (review-enforced until a lint rule lands).

## Testing
- Pure-Kotlin modules: **100% line and branch coverage** (Kover fails the build). If code truly can't run on the
  JVM, annotate `@ExcludeFromCoverage("reason + where it is tested")`.
- A timed practice run arms and restarts by itself, so a test that leaves its `PracticeViewModel` open makes
  `runTest`'s final drain spin forever: close every ViewModel a test opens (the `runHints`/`runLoops` helpers do).
- Kover counts `companion object` `val` getters as uncovered lines: put private constants at file top level instead.
- Screenshot host tests in `feature/practice` run with `forkEvery = 4` (a fresh JVM every 4 classes) so one JVM never accumulates all of them (#579); keep it when adding classes.
- Robolectric breaks on a checkout path with spaces: keep `robolectric.dependency.dir` under the Gradle user home,
  as `feature/monitor/build.gradle.kts` does (copy that setup into new modules with Robolectric tests).
- Write the failing test first for behaviour changes. Use fakes, not mocks. Name tests after behaviour.
- A fake that calls back on another thread must change shared state (e.g. a `StateFlow`) on the caller's thread:
  while `runTest`'s body waits on another thread, virtual time can skip through background `delay`s.
- A component the system starts on its own (service, receiver) never goes in an `androidTest` manifest: it runs in the
  test APK's process, which lacks the Kotlin stdlib. Put it in `app-android/src/debug/`, disabled until the test enables it.
- Pyramid: unit (JVM) → integration (contract tests on real adapters) → UI (screenshots, Compose UI tests) →
  few end-to-end tests on an emulator. A real piano is a manual release checklist.

## Definition of done (all must be true before you say "done")
1. Tests added or updated, and `./gradlew fastCheck` passes. Show the command output.
2. Docs updated: `docs/ARCHITECTURE.md` for structure, `docs/glossary.md` for new terms,
   `docs/algorithms/` for engine behaviour, `docs/ROADMAP.md` only for scope changes (finished items and phase statuses go in the roadmap cleanup PR),
   a new `docs/adr/` record for any new dependency or architectural decision.
3. Self-review: correctness review, then a cleanup pass (reuse, simplification, efficiency).

## Workflow
- One feature per PR, on a branch (`feat/…`, `fix/…`, `docs/…`, `ci/…`, `chore/…`). Never commit to `main`.
- PR title = Conventional Commit (`feat(engine): …`); it becomes the squash commit. Sign off: `git commit -s`.
- Never force-push or rewrite pushed history; add commits (`.claude/settings.json` allows `git add`/`commit`/`push`
  for unattended auto-mode runs and denies force-push, push to `main` and `--amend`). Never commit secrets, `local.properties`,
  build output or `.claude/worktrees/`.
- AI loop: unattended Claude cloud sessions on Sonnet implement one spec directly and open the PR labelled
  `awaiting-review`; a scheduled Opus `/next-task review` session reviews it, fixes small findings and queues
  auto-merge, or sends a PR that needs a rewrite back as `needs-split`. Sonnet sessions skip `/code-review`; the
  Opus review session does it. A PR labelled `awaiting-review` is not claimable by the implementer queue. With the owner present, an Opus session
  may still orchestrate the `implementer` subagent (`.claude/agents/`, Sonnet), which
  can't finish while `fastCheck` fails (`SubagentStop` hook; `.claude/hooks/stop_fastcheck.py` also skips when another Gradle build runs, and in cloud sessions only subagent stops run it, since two builds in one checkout crash the Robolectric tests); Haiku
  subagents only locate and quote. Specs are GitHub issues (label `spec`), never committed.
- While a subagent works, end the turn and wait for its notification: no `sleep` poll loops (each wakeup re-reads
  the whole context) and no Gradle build of your own in the same checkout. Don't re-run `fastCheck` by hand
  after a hook passed it; the pass is recorded per tree, so pre-commit skips it too. Builds need no `--max-workers=1`.
- **Cheapest model that fits** (Claude Code, Codex and Antigravity alike): the top model only for judgement (orchestration,
  specs, review); a mid-tier model for implementation from a spec; the smallest model for lookups, quoting and
  CI log triage. Use model aliases, never pinned IDs, and lower reasoning effort for mechanical steps (Claude:
  orchestration at `--effort medium`, `/code-review medium`; Codex: medium reasoning effort unless a spec is
  decision-heavy). On a usage limit, stop and release the claim; never move the implementation to the top model.
- Which model for which job (every harness; the newest model of each family, never pinned IDs):

  | Job | Claude Code | Codex | Antigravity |
  |---|---|---|---|
  | Spec writing, decision-heavy specs, review | Opus | Sol, high effort | Gemini Pro |
  | Implementing mechanical specs | Sonnet | Sol, medium effort | Gemini Flash |
  | Scouting, CI logs, docs-only or config-only chores | Haiku | Luna | Gemini Flash-Lite |

  Haiku, Luna and Flash-Lite never write Kotlin or specs.
- **Ratchet rule:** when review catches a new kind of mistake, add the cheapest permanent guard: an
  architecture or detekt rule, a test, or one line in this file.

## Shared implementation queue

- The step-by-step protocol for one queue task (modes, claim, implement, check, ship, stop) is
  `docs/agent-workflow.md`; spec writing is `docs/spec-writing.md`; claims are `docs/agent-queue.md`.
  Claude Code uses `.claude/skills/next-task/`, Codex and Antigravity use `.agents/skills/next-task/`.
- **Time limit per spec:** after about 90 minutes on one spec, or the same `fastCheck` failure three times in
  a row, stop. Comment on the spec with what is done, what blocks and a proposed split; swap its `ready` label
  for `needs-split`; release the claim. Don't push a red branch. The next spec-writing session splits it.
- Codex, Claude Code and Antigravity share "Next up" in `docs/ROADMAP.md`, but each spec has its own GitHub claim
  (`python3 -I scripts/queue_claim.py next <runner>` before changing files; if nothing is claimable, stop).
- Feature PRs never edit `docs/ROADMAP.md`; follow-ups go in the PR body under "Follow-ups". A tiny
  `chore(roadmap): drop finished items` PR removes finished items.
- Read-only review can run alongside the implementer. The Claude runner's local lock covers its own checkout.

## Never
- Copy code from GPL projects, piano-vendor apps or commercial learning apps (clean-room; Apache-2.0 repo).
- Write a piano setting (SysEx address) that isn't documented and verified; probe unknown ones with reads only.
- Bundle copyrighted music. Pieces must be public domain (with a rights record) or original.
- Add network calls, analytics or accounts. The exceptions are the opt-out update check (ADR 0004, `UpdateCheckPort`) and, second, the opt-in Google Drive sync (ADR 0030, `SyncPort`, `AccountPort`). Learner data stays on the device unless the learner signs in to sync.
