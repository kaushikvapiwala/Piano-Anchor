# Running the implementation queue with Codex and Claude Code

Both agents take work from the upstream Piano Anchor repository. Start each session from a current checkout of main.
Each spec has its own claim, so runners work on different independent specs at the same time. The queue is
“Next up” in [the roadmap](ROADMAP.md): a session takes the first item it can claim, not only the head.
The other steps of a task (implement, check, ship, stop) are in [agent-workflow.md](agent-workflow.md); this
page covers claims and the roadmap cleanup.

## Select and finish one item

1. Claim a spec before editing or changing an implementation PR. `python3 -I scripts/queue_claim.py next <runner>`
   reads “Next up” from origin/main, picks and claims the first claimable item and prints `<spec> <claim-id>`, or
   `<spec> <claim-id> <pr>` when that spec has an open PR to continue. The Claude `run-loop.sh` wrapper
   does this once per session and passes `PIANO_ANCHOR_QUEUE_CLAIM` (the claim id), `PIANO_ANCHOR_QUEUE_SPEC`
   (the spec) and `PIANO_ANCHOR_QUEUE_PR` (the PR, often empty). A direct session runs `next` itself. Dry runs, grilling and review with no changes to the PR or
   branch need no claim.
2. An item is claimable when its spec issue is open, labelled ready and not labelled needs-owner. Each bracketed
   dependency spec must be closed as completed, which means it is implemented on main. If an open PR closes the
   spec (GitHub's closing references), its own session continues the work, so the item is skipped while that PR
   is green or pending and mergeable, or labelled `awaiting-review` (review mode owns it, red CI included). When a check failed or was cancelled, or the PR conflicts, the item is
   claimable and `next` prints the PR: continue that PR with new commits instead of starting fresh. `next`
   skips every other item, one stderr line each
   with the reason, and also skips a spec another runner holds. It exits 3 when nothing is claimable, and the
   session stops. A draft spec, unknown GitHub state or failed claim also ends the unattended session.
3. Before pushing or modifying the PR, verify your claim on that spec. The implementation PR closes the spec
   and does not edit the roadmap. Follow-ups found during the task go in the PR body under a “Follow-ups”
   heading, or in a new spec issue.
4. Release the claim after handing off the PR, stopping, or reaching a blocker. The wrapper releases its own
   claim when the Claude process exits. The GitHub PR remains the record for the next session. Read-only
   review by the other agent can happen in parallel.

## Roadmap cleanup PR

Feature PRs never touch `docs/ROADMAP.md`, so parallel PRs do not conflict there. Cleanup is its own tiny PR
titled `chore(roadmap): drop finished items`.

- Before claiming, a session runs `python3 -I scripts/queue_claim.py prune`. It prints the “Next up” lines
  whose spec issue is closed.
- If it prints lines, the session takes the cleanup claim with `acquire-roadmap <runner>` (one fixed file,
  `.piano-anchor-queue-claims/roadmap.json`; busy means skip the cleanup) and releases it with
  `release-roadmap <claim-id>` after opening the PR.
- With that claim, if no open PR has a `chore(roadmap)` title, the session removes those lines (renumbering
  the rest), adds follow-ups from merged PRs' “Follow-ups” sections, flips phase statuses, and opens that PR
  with auto-merge. Then it continues with its own spec.
- `./gradlew docsCheck` passes with closed specs still listed, so a late cleanup never blocks a feature.

## Claim via GitHub CLI

Run from the repo. Save the claim id locally for this session.

```sh
# Before implementation: first claimable spec; prints "<spec> <claim-id>" or "<spec> <claim-id> <pr>"
picked=$(python3 -I scripts/queue_claim.py next codex) || exit $?
read -r spec claim pr <<<"$picked"
# Or claim a spec you already know
claim=$(python3 -I scripts/queue_claim.py acquire codex "$spec") || exit $?
# Before publishing
python3 -I scripts/queue_claim.py verify "$claim" "$spec" || exit $?
# After handoff or when stopping
python3 -I scripts/queue_claim.py release "$claim" "$spec"
```

`scripts/queue_claim.py` reads and writes claim files with git (fetch, a plumbing commit, a push without force), not the
Contents API: Claude Code cloud sessions refuse Contents API writes but allow `git push`. The claim layout is the
same as in the connector section below, so both ways interoperate.

Use `claude-code` for a direct Claude session and `antigravity` for an Antigravity session. For an inherited
claim, verify `PIANO_ANCHOR_QUEUE_CLAIM` on `PIANO_ANCHOR_QUEUE_SPEC` and let the wrapper release it. A busy
claim exits with status 3. An API failure
or unreadable claim also stops implementation.

## Claim via the GitHub connector

For sessions that have GitHub tools but no working CLI, pick the spec by hand with the same rules as above
(roadmap on main, issue labels, dependencies, open PRs). Do not claim while the old global file
`.piano-anchor-queue-claim.json` exists on the coordination branch. Use the same upstream repository, branch
`chore/queue-coordination` and path `.piano-anchor-queue-claims/spec-<N>.json`, one file per spec.

- Acquire with **Create file** on the coordination branch. The JSON content contains `runner` (`codex` or
  `claude-code`), `spec` (the number), a new unique `claim_id` (a random UUID that only marks the holder and grants no access; older claims used the key `token`, still read) and a UTC `started_at` timestamp. Use a create-only
  operation without an existing blob SHA. If the call conflicts or its outcome is unclear, read the file.
  Proceed only when it contains your exact claim id. A different claim id or an unconfirmed result means skip that
  spec (or stop).
- Verify ownership with **Fetch file** from the coordination branch. To release your own claim, fetch it
  again and use **Delete file** with the SHA of the matching blob. If the blob changes, do not delete the
  replacement. Never use the connector's update-file operation on this path.

The path exists only while held. GitHub rejects a second create at the occupied path and checks the
blob SHA on deletion. The coordination branch carries claim commits, outside the app and implementation PRs.
Use only the runner name, spec, claim id and time in the public claim. See [GitHub Contents API](https://docs.github.com/en/rest/repos/contents).

## Recover a stale claim

A claim goes stale 90 minutes after its newer of `started_at` and `heartbeat_at`. The next `acquire` of that
spec clears a stale claim with a checked deletion and takes it. A runner that is still alive then fails its
next `verify` and must stop without publishing.

- A CLI runner whose session can run longer refreshes its claim every 10 minutes or so with
  `python3 -I scripts/queue_claim.py heartbeat "$claim" "$spec"`. The Claude `run-loop.sh` wrapper does this itself.
- Connector-only sessions cannot send heartbeats (they never update the claim file), so they finish or hand off
  within 90 minutes, or verify and stop.
- `python3 -I scripts/queue_claim.py status` lists every held spec with its holder, when it was last seen and
  whether it is stale. To clear a live claim by hand, first confirm its run (and any background implementer)
  has stopped.
