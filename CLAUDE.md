# CLAUDE.md

@AGENTS.md

## Claude Code specifics
- Hooks (`.claude/settings.json`) format edited Kotlin files, deny edits outside the repo, in `.git/` or
  generated docs (docs/generated), ask the user before hook/settings edits, and block finishing while
  `fastCheck` fails (main session and the `implementer` subagent). Fix the cause; never bypass them.
- Start each session with `/next-task` (`.claude/skills/next-task/`): one task from `docs/ROADMAP.md`
  "Next up" per session. The runner at `.claude/skills/next-task/scripts/run-loop.sh` takes the shared
  GitHub claim for each unattended session. Direct unattended sessions follow `docs/agent-queue.md`.
- Run `./gradlew fastCheck` before reporting work as complete and paste the result.
- Gradle runs quiet in sessions (`GRADLE_OPTS` in `.claude/settings.json`, ~20k tokens less per green
  `fastCheck`): a pass prints next to nothing (exit 0); failures still print errors and failed tests. `--info` shows more.
- Pre-push self-review: `/code-review`, then the cleanup pass that `docs/agent-workflow.md` section "6. Self-check"
  sets for what the PR touches (`/simplify` on the whole diff at a milestone's end). Sonnet unattended sessions skip `/code-review`; the
  Opus review session does it.
- Prefer background tasks for long waits (CI, builds) and keep working on independent tasks meanwhile.
