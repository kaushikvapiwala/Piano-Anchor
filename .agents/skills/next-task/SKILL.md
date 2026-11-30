---
name: next-task
description: Do the next task in Piano Anchor's queue (docs/ROADMAP.md "Next up"), one small PR per session, in Codex or Antigravity.
---

# Next task (Codex and Antigravity)

Read `AGENTS.md` and `docs/agent-workflow.md`. Also read `docs/spec-writing.md` when writing specs.
Codex and Antigravity both load this skill; the harness lines below say which applies.

- Runner name: `codex` in Codex, `antigravity` in Antigravity (`python3 -I scripts/queue_claim.py next <runner>`).
- Models, never pinned IDs (the table in `AGENTS.md`):
  - Codex: Sol at medium effort to implement; Sol at high effort for spec writing or decision-heavy specs; Luna
    for docs-only or config-only chores. Luna never writes Kotlin or specs.
  - Antigravity: Gemini Flash to implement; Gemini Pro for spec writing, decision-heavy specs and review;
    Gemini Flash-Lite for lookups, CI logs and docs-only or config-only chores. Flash-Lite never writes Kotlin
    or specs.
- Cloud environment (`docs/cloud-environment.md`): `PIANO_ANCHOR_CLOUD=true`, so pre-push skips `ciBuild`. Codex
  sets it in the environment; in Antigravity `.agents/environment.json` runs `scripts/codex_setup.sh`, whose
  `activate.sh` exports it. If `java -version` is not 25 or `./gradlew` cannot download, stop with
  `NEXT_TASK_STATUS: error — cloud environment not ready` before claiming.
- Only the main session runs Gradle, after edits stop; changed-module tests and `spotlessCheck`/detekt first, then
  `fastCheck`, with `origin/main` merged. Read CI with `gh pr checks`, not the branch-protection API.
- `gh` uses `GH_TOKEN` in Codex (see `docs/cloud-environment.md`) and the GitHub plugin in Antigravity. If
  `gh auth status` fails, stop with `NEXT_TASK_STATUS: error — no GitHub auth`.
- Review your own diff before opening the PR (Codex: its current review system; Antigravity: a correctness pass,
  then the cleanup pass of `docs/agent-workflow.md` section 6), fix real findings in new commits, then open the PR
  and queue auto-merge (squash). There is no `awaiting-review` label for Codex or Antigravity.
- End with the `NEXT_TASK_STATUS:` line.

## Antigravity: parallel work within the checkout rules

Subagents share this checkout (`inherit` workspace; branched or shared workspaces are not available), so reads
fan out and writes do not: at most **one writer and one Gradle build at a time** (`AGENTS.md` "Workflow").

- **Batch independent tool calls in one turn**: `gh issue view`, `gh pr list`, `prune`, file reads and searches
  that do not depend on each other go out together. Only `git` steps that change the tree wait for the previous one.
- **Scouts in parallel** (orient, step 1): invoke up to three `research` subagents at once with model
  `flash_lite`, each with one narrow question and a "quote paths and lines, max 20 lines" answer: e.g. the spec's
  named files and their tests, the existing port or helper to reuse, the matching contract test in `testing/`.
  Scouts only locate and quote; they never edit or run Gradle.
- **Roadmap cleanup alongside**: when `prune` prints lines, the cleanup PR is docs-only. Do it yourself while the
  scouts run (they don't touch the tree); finish it and switch to a fresh branch from main before the implementer
  starts.
- **One implementer**: `define_subagent` named `implementer` (write tools on) with the body of
  `.claude/agents/implementer.md` as its system prompt, except the co-author trailer is
  `Co-Authored-By: Gemini <your model name> <noreply@google.com>`. Invoke it with model `flash` and the issue number
  plus the scouts' quotes, so it does not re-read the codebase. Then end the turn and wait for its notification:
  no polling, and no edits or Gradle of your own meanwhile. Escalate to `pro` only for a spec labelled
  decision-heavy, never because Flash hit a usage limit.
- **Review while you write the PR body**: after the implementer reports, save `git diff origin/main` to a file in
  your scratch directory and invoke a `research` subagent with model `pro` for a read-only correctness review of
  that file. Fixes go through you or the implementer, one writer at a time.
- **Long Gradle runs in the background**: start `./gradlew fastCheck` with `run_command`, a short
  `WaitMsBeforeAsync` and `NotificationTimeoutSeconds` (about 1200); the system wakes you when it ends. Never
  `sleep` or poll `manage_task status` in a loop. Read only the failing task's lines from the log.
- **CI triage**: if `gh pr checks` shows a failure, save `gh run view <id> --log-failed` to a scratch file and hand
  its path to a `research` subagent with model `flash_lite` that returns only the failing step and error lines.
- `research` subagents read files and search but have no network: give them the issue text and file paths, never
  a `gh` command to run.
