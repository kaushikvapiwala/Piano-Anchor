# Agent workflow for one queue task

The steps every agent follows, Claude Code, Codex and Antigravity alike. Harness details live in the skills:
`.claude/skills/next-task/SKILL.md` (Claude Code) and `.agents/skills/next-task/SKILL.md` (Codex and Antigravity).
Spec writing is in [spec-writing.md](spec-writing.md). Claim details are in [agent-queue.md](agent-queue.md).

The aim is low usage and high quality: one small task per session, a small context. `docs/ROADMAP.md`,
`AGENTS.md`, the GitHub issues and the code carry everything between sessions.

- **Queue:** "Next up" in `docs/ROADMAP.md` on GitHub main.
- **Specs:** GitHub issues labelled `spec` (plus `ready` once approved). Never committed.
- **Owner questions:** label `needs-owner` on the issue, questions in an issue comment.
- **Research notes are private and outside the repo.** Never open, quote or commit them. A slice that needs a
  fact not yet in a repo doc (protocol or algorithm notes under `docs/`) or its issue needs the owner.

## Modes
| Argument | Who is there | Behaviour |
|---|---|---|
| *(none)* | owner at the keyboard | normal: may ask the owner, grill, show drafts |
| `unattended` | nobody (a loop script or a cloud routine) | **never ask or wait.** When a step needs the owner, record it (below) and stop with `blocked-owner` |
| `grill` | owner, batch decisions | grill the owner on the next 2-4 **decision-heavy** slices that have no spec issue yet; post each agreed spec as an issue labelled `spec` + `ready`; no code. Status `done` |
| `dry-run` | anyone | orient only: change nothing; report which task you would pick, whether it needs the owner, and the status you would end with |
| `review` | nobody or owner | Claude Opus only: review PRs labelled `awaiting-review`, one PR per session: fix small findings (and red CI on that PR); a PR needing a rewrite (over ~30% of the diff) goes back as `needs-split` on its spec (see the Claude skill). From the loop or a schedule it is unattended: never ask or wait; record `needs-owner` and stop |

**Recording an owner question (unattended):** comment on the task's issue (create a plain issue if there is
none) with numbered questions, each with your recommended answer, and add the label `needs-owner`. Mark the
"Next up" item `(needs-owner: #N)` only if you are already editing `docs/ROADMAP.md` in the roadmap cleanup PR;
otherwise the label is the record. Then stop.

## Last line of every run
The runner parses only your final message. If a Stop hook makes you continue, repeat the line at the end; write
nothing after it.

`NEXT_TASK_STATUS: <done|blocked-owner|blocked-ci|blocked-queue|queue-busy|queue-empty|error> — <one-line summary>`
- `blocked-ci`: the same PR's CI failed again after one real fix attempt in an earlier session (say so in a PR comment with the attempt count).
- `blocked-queue`: a roadmap cleanup PR that changes the queue or a dependency is still pending, or your spec's open PR needs reconciliation.
- `queue-busy`: nothing is claimable (`queue_claim.py next` exits 3: every item is busy, blocked, unready or has an open PR). Stop without changing the queue.
- `queue-empty`: "Next up" has no item this mode can do.

## 1. Orient (keep it cheap)
1. Check the session runs inside the repo (the repo root has `AGENTS.md`). Started elsewhere, the harness hooks
   are not active: tell the owner to restart inside the repo; until then run `./gradlew fastCheck` yourself
   before every commit.
2. Claim one spec before making changes (next section). Grill and dry-run take no claim; a dry run reads
   "Next up" and says which item `next` would claim.
3. Roadmap upkeep first: run `python3 -I scripts/queue_claim.py prune`. If it prints lines, take the cleanup
   claim with `python3 -I scripts/queue_claim.py acquire-roadmap <runner>` (busy: skip the cleanup). With it,
   check that no open PR has a `chore(roadmap)` title. If none, remove the pruned lines (renumbering), add
   follow-ups from merged PRs' "Follow-ups" sections, flip phase statuses, open a tiny docs PR titled
   `chore(roadmap): drop finished items` with auto-merge, then `release-roadmap <token>`. Then continue with your
   own spec on a fresh branch from main.
4. Read your spec's issue and open PRs. Continue the PR named by the claim (a failing or conflicting one) or an
   already-open implementation PR for the spec instead of opening another. Switch to a current main before
   branching. Report the chosen issue or the exact blocker. In unattended mode, record any owner decision per
   the owner-question rule above.

## 2. Claim
- If a loop passed `PIANO_ANCHOR_QUEUE_SPEC` and `PIANO_ANCHOR_QUEUE_CLAIM` (and maybe `PIANO_ANCHOR_QUEUE_PR`),
  verify that claim on that spec and leave the release to the loop.
- A direct session runs `python3 -I scripts/queue_claim.py next <runner>` (`claude-code`, `codex` or `antigravity`). It prints
  `<spec> <token>` or `<spec> <token> <pr>`; exit 3 is `queue-busy`. `next` reads the roadmap from origin/main.
  The session releases its own claim when finished or blocked.
- A third field, or `PIANO_ANCHOR_QUEUE_PR`, is an open PR for the spec with failing CI or conflicts: continue
  that PR with new commits instead of starting fresh.
- Details: [agent-queue.md](agent-queue.md).

## 3. Kind of slice
| Slice kind | Examples | Before the spec |
|---|---|---|
| **Decision-heavy** (product, UX, algorithm, protocol facts) | device adapters, the monitor, matcher, instrument identity, practice screen | needs an owner-approved spec: a `spec` + `ready` issue from a `grill` session. Attended: grill now. **Unattended without one: `blocked-owner`** ("needs a grill session for 1.x") |
| **Mechanical** (well-defined code, chores) | parser, ports, storage adapter, CLI tools, docs, CI | no grilling. The spec lists its Assumptions; the owner can override by commenting |

## 4. Implement from the spec
- Read the spec issue. When it carries test code, add that code **unchanged first**, then make it pass. If a
  given test looks wrong, stop and ask on the spec instead of editing it.
- Follow the order in `AGENTS.md` "Before writing code". Commits: `git commit -s`, Conventional Commit
  message, the co-author trailer for the current model.
- Only the main session runs Gradle, and only once edits have stopped: never compile or test while a subagent
  is still editing.
- A question or deviation from the spec: answer it from the roadmap, ADRs or code (owner only if needed),
  **edit the issue** so the spec stays the source of truth, and add a line to `docs/spec-writing.md` or
  `AGENTS.md` so the next spec covers it (ratchet rule).

## 5. Check
First run the changed modules' tests plus `spotlessCheck` and detekt for them, then the full `./gradlew fastCheck`.
Merge `origin/main` before that final `fastCheck`, and again right before pushing if main moved.
Run `./gradlew fastCheck` (or `python3 .claude/hooks/stop_fastcheck.py pre-commit` in Claude Code, which skips
when the hooks recorded a pass for this exact tree). Never trust a green that someone only reports.

## 6. Self-check
Look at the diff beyond what Konsist catches: the hexagon (adapter or library types in port signatures, domain
logic in adapters or ViewModels, adapters without their contract test) and reinvention (code duplicating the
stdlib, an existing dependency or an obvious library). Cleanup by what the PR touches:
| PR touches | Cleanup |
|---|---|
| Only docs, CI, config, hooks, scripts | none |
| Kotlin source | one inline pass: reuse, simplification, efficiency, altitude |
| The last PR of a milestone | full `/simplify` (Claude) on the whole milestone diff, as its own small cleanup PR |

Fixes go in **new commits**; never amend or force-push. Run `fastCheck` again after fixes.

## 7. Ship
- Verify your spec claim before pushing or changing the implementation PR. Do not edit `docs/ROADMAP.md`:
  parallel PRs would conflict. Put follow-ups you found in the PR body under a "Follow-ups" heading (or open a
  spec issue); the roadmap cleanup PR picks them up.
- Push, open a ready (not draft) PR with a Conventional Commit title and `Closes #N`. Auto-merge and review
  differ by harness: see the skill. **Don't wait for CI or the merge;** the next session checks with one call.
  Read CI with `gh pr checks` or `gh pr view --json statusCheckRollup`; never call the branch-protection API
  (the token cannot read it). Claude Code cloud sessions refuse GraphQL, so `gh pr` and `gh issue` fail there:
  use the `gh api` REST calls listed in the Claude skill.
  If CI failed, pull only the failing step and error lines from the failed run's log; fix with new commits.

## 8. Limits
- **Time limit** and the same-failure rule: see "Shared implementation queue" in `AGENTS.md`. Stop, comment on
  the spec, swap `ready` for `needs-split`, release the claim, don't push a red branch.
- **Usage limit:** if you or a subagent stops on a usage limit, don't move the work to the top model. Commit
  nothing half-done, leave the branch pushed only if it is green, release the claim and stop with
  `NEXT_TASK_STATUS: error — usage limit, resets <time>`, so another session picks the spec up.

## 9. Clean cut, then stop
- Ratchet rule: a mistake an agent could repeat gets a check, a test, or one line in `AGENTS.md` (in this PR
  or as a follow-up in the PR body).
- Leave the working tree clean (the runner stops on stray changes). Release your claim once the PR is handed
  off or the session is blocked. Inherited claims are released by the loop after the process ends.
- Report in a few lines: task, PR link, follow-ups. End with the `NEXT_TASK_STATUS:` line and **stop**. Don't
  start the next task: a fresh session is cheaper and avoids context drift.

## Never
- Open or commit private research notes; write SysEx to unverified addresses; add GPL, vendor or competitor code.
- Use pinned model IDs.
- Do more than one task per session.
