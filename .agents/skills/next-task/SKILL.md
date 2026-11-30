---
name: next-task
description: Do the next task in Piano Anchor's queue (docs/ROADMAP.md "Next up"), one small PR per session, in Codex.
---

# Next task (Codex)

Read `AGENTS.md` and `docs/agent-workflow.md`. Also read `docs/spec-writing.md` when writing specs.

- Runner name: `codex` (`python3 -I scripts/queue_claim.py next codex`).
- Models, never pinned IDs: Sol at medium effort to implement; Sol at high effort for spec writing or
  decision-heavy specs; Luna for docs-only or config-only chores. Luna never writes Kotlin or specs.
- In Codex cloud tasks set `PIANO_ANCHOR_CLOUD=true` (pre-push then skips `ciBuild`; see
  `docs/cloud-environment.md`).
- Only the main session runs Gradle, after edits stop; changed-module tests and `spotlessCheck`/detekt first, then
  `fastCheck`, with `origin/main` merged. Read CI with `gh pr checks`, not the branch-protection API.
- `gh` uses `GH_TOKEN` (see `docs/cloud-environment.md`). If `gh auth status` fails, stop with
  `NEXT_TASK_STATUS: error — no GitHub auth`.
- Review your own diff with Codex's current review system before opening the PR, fix real findings in new
  commits, then open the PR and queue auto-merge (squash). There is no `awaiting-review` label for Codex.
- End with the `NEXT_TASK_STATUS:` line.
