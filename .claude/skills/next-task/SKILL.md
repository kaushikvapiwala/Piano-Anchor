---
name: next-task
description: Do the next task in Piano Anchor's queue (docs/ROADMAP.md → "Next up"), one small PR per session. Opus writes specs and reviews, Sonnet implements mechanical specs, Haiku scouts. Arguments - none (owner present), `unattended`, `grill`, `dry-run`, `review`.
---

# Next task (Claude Code)

Read `AGENTS.md` and `docs/agent-workflow.md` (modes, status line, claim, implement, check, ship, limits, stop).
Spec-writing sessions also read `docs/spec-writing.md`. Runner name: `claude-code`. This file holds only the
Claude-specific parts.

## Which model am I
Check your own model name in the system prompt. Aliases only (`opus`, `sonnet`, `haiku`), never pinned IDs.
| Session | Job |
|---|---|
| **Opus** | spec writing (`grill` mode too), decision-heavy specs, `review` mode |
| **Sonnet** | mechanical specs |
| **Haiku** (`Agent` with `model: "haiku"`, `subagent_type: "Explore"`) | scouts: find files or symbols and quote them verbatim with paths; reduce a failing CI log to the failing step and error lines. Locates and quotes, never decides. Not for what one `grep` answers |

Effort is `medium` (project `effortLevel`; `run-loop.sh` passes `--effort medium`); raise it only for a
decision-heavy spec.

## GitHub access
Use `gh` (cloud environments set `GH_TOKEN`, see `docs/cloud-environment.md`). Test access with `gh api user`, not
`gh auth status`: in Claude cloud sessions the proxy authenticates for you and `gh auth status` always reports the
token invalid. If `gh api user` fails, use the GitHub MCP tools (`create_pull_request`, `enable_pr_auto_merge`,
issue and PR read tools). Same steps, other tool.

**Claude Code cloud sessions (scheduled `implement` and `review` too) refuse GitHub GraphQL**, so every `gh pr …`
and `gh issue …` command and `gh api graphql` fails there with HTTP 403. `scripts/queue_claim.py` uses REST only.
Everything else goes through `gh api` REST (`R` = `repos/kaushikvapiwala/Piano-Anchor`):
| Instead of | Use |
|---|---|
| `gh issue view N --comments` | `gh api R/issues/N` and `gh api R/issues/N/comments` |
| `gh issue comment N` / `gh pr comment N` | `gh api R/issues/N/comments -f body=…` |
| `gh issue edit N --add-label x` / `--remove-label x` | `gh api R/issues/N/labels -f 'labels[]=x'` / `gh api -X DELETE R/issues/N/labels/x` |
| `gh pr list --label awaiting-review` | `gh api 'R/issues?state=open&labels=awaiting-review&sort=created&direction=asc'` (entries with `pull_request`) |
| `gh pr view N` / `gh pr diff N` | `gh api R/pulls/N` / `git fetch origin pull/N/head` and `git diff` |
| `gh pr checks N` | `gh api R/commits/SHA/check-runs` and `gh api R/commits/SHA/status` (SHA = the PR's `head.sha`) |
| `gh run view ID --log-failed` | `gh api R/actions/jobs/JOB/logs` for the failed job of `gh api R/actions/runs/ID/jobs` |
| `gh pr create` | `gh api R/pulls -f title=… -f head=BRANCH -f base=main -f body=…` |
| `gh pr merge --auto --squash` | `gh api -X PUT R/pulls/N/ccr/auto_merge -f merge_method=squash` |
| `gh pr close N` | `gh api -X PATCH R/pulls/N -f state=closed` |

## Opus session
- **Claimed mechanical spec:** implement it (directly or via the `implementer` subagent), run `/code-review medium`
  yourself and queue auto-merge (squash). No `awaiting-review` label: you already reviewed it.
- **Nothing claimable:** write specs per `docs/spec-writing.md`.
- **Decision-heavy spec:** delegate code to the Sonnet `implementer` subagent with the brief "Implement issue #N"
  (for a chore: goal, files, constraints, done-when). If "Agent type 'implementer' not found", spawn `Agent` with
  `subagent_type: "general-purpose"`, `model: "sonnet"`, the brief and the body of `.claude/agents/implementer.md`.
  Never `isolation: "worktree"` (hooks resolve the main checkout). Do it yourself only for about 20 lines or
  mostly orchestration text. After it returns, check the branch and run
  `python3 .claude/hooks/stop_fastcheck.py pre-commit`. Then `/code-review medium` on the diff against `main`
  (`high` when it touches a `pianoanchor.kmp-library` module: 100%-coverage code), fix real findings in new
  commits, once per PR plus one re-review only if the fixes were large. Queue auto-merge (squash).
- **`/next-task review`:** take open PRs labelled `awaiting-review`, oldest first, one PR per session. For each: `/code-review medium` (`high` for 100%-coverage library modules), fix real findings with
  new commits, run `fastCheck`, remove the label, queue auto-merge (squash). No claim needed. None open: status
  `queue-empty`. Review run from the loop or a schedule is unattended: never ask or wait; record `needs-owner` and
  stop. A PR with red CI or conflicts is yours: fix it, or if you can't, comment and remove the label so the
  implementer queue can pick it up.
  **Don't rewrite a PR.** If the real fixes would change more than about 30% of the diff, or the PR misreads the
  spec, write the findings as a comment on the spec issue (what is wrong, which spec wording allowed it), swap
  its `ready` label for `needs-split`, close the PR with a link to that comment, and move on. The next
  spec-writing session sharpens the spec. Review catches problems; it doesn't redo the coding.
- `/simplify`: only the full milestone pass in the table of `docs/agent-workflow.md`.

## Sonnet session
Implement directly: no `implementer` subagent, no `/code-review`. Do the self-check from the workflow doc, open the
PR **without** auto-merge and add the label `awaiting-review`. Opus review mode merges it. A question the spec
cannot answer: stop and comment on the issue.

## Hooks
`.claude/settings.json` runs `fastCheck` when a session or the `implementer` stops, and skips it while another
Gradle build runs. If the Stop hook makes you continue, repeat the `NEXT_TASK_STATUS:` line last. A usage limit
on any subagent: follow the limits section of the workflow doc, never write its code on Opus.
