# Running the implementation queue with Codex and Claude Code

Both agents take work from the upstream Piano Anchor repository. Start each session from a current checkout of main.
The first unfinished spec in “Next up” in [the roadmap](ROADMAP.md) is the only item available for unattended work.

## Select and finish one item

1. Acquire the shared GitHub claim before editing or changing an implementation PR. The Claude `run-loop.sh`
   wrapper does this once per session and passes the claim in `PIANO_ANCHOR_QUEUE_CLAIM`. A direct session
   acquires its own claim. Dry runs, grilling and review with no changes to the PR or branch need no claim.
2. While holding the claim, fetch main and inspect open PRs across authors. If an open PR changes the queue
   and could change the item to pick, wait for it to merge or close. If the queue head has an implementation
   PR, continue that PR. Do not open a second one or start the next item while the first PR is open.
3. The first spec must have the ready label and have no needs-owner label. Confirm each bracketed dependency
   is implemented on main, using its merged PR or recorded implementation on main. A draft spec, blocked
   dependency, unknown GitHub state or failed claim ends the unattended session. Do not skip ahead.
4. Before pushing or modifying the PR, verify ownership and confirm that the same item remains at the head of
   the queue. The implementation PR closes the spec and removes the completed entry from the roadmap. The
   next session reads the resulting queue only after that PR merges.
5. Release the claim after handing off the PR, stopping, or reaching a blocker. The wrapper releases its own
   claim when the Claude process exits, before waiting for its PR to merge. The GitHub PR remains the record
   for the next session. Read-only review by the other agent can happen in parallel.

## Claim via GitHub CLI

Run from the repo. Save the token locally for this session.

```sh
# Before implementation
claim=$(python3 -I scripts/queue_claim.py acquire codex) || exit $?
# Before publishing
python3 -I scripts/queue_claim.py verify "$claim" || exit $?
# After handoff or when stopping
python3 -I scripts/queue_claim.py release "$claim"
```

Use `claude-code` for a direct Claude session. For an inherited claim, verify
`PIANO_ANCHOR_QUEUE_CLAIM` and let the wrapper release it. A busy claim exits with status 3. An API failure
or unreadable claim also stops implementation.

## Claim via the GitHub connector

For sessions that have GitHub tools but no working CLI, use the same upstream repository, branch
`chore/queue-coordination` and path `.piano-anchor-queue-claim.json`.

- Acquire with **Create file** on the coordination branch. The JSON content contains `runner` (`codex` or
  `claude-code`), a new unique `token` and a UTC `started_at` timestamp. Use a create-only operation without
  an existing blob SHA. If the call conflicts or its outcome is unclear, read the file. Proceed only when
  it contains your exact token. A different token or an unconfirmed result means stop.
- Verify ownership with **Fetch file** from the coordination branch. To release your own claim, fetch it
  again and use **Delete file** with the SHA of the matching blob. If the blob changes, do not delete the
  replacement. Never use the connector's update-file operation on this path.

The shared path exists only while held. GitHub rejects a second create at the occupied path and checks the
blob SHA on deletion. The coordination branch carries claim commits, outside the app and implementation PRs.
Use only the runner name, token and time in the public claim. See [GitHub Contents API](https://docs.github.com/en/rest/repos/contents).

## Recover a stale claim

A claim goes stale 90 minutes after its newer of `started_at` and `heartbeat_at`. The next `acquire` clears a
stale claim with a checked deletion and takes the queue. A runner that is still alive then fails its next
`verify` and must stop without publishing.

- A CLI runner whose session can run longer refreshes its claim every 10 minutes or so with
  `python3 -I scripts/queue_claim.py heartbeat "$claim"`. The Claude `run-loop.sh` wrapper does this itself.
- Connector-only sessions cannot send heartbeats (they never update the claim file), so they finish or hand off
  within 90 minutes, or verify and stop.
- `python3 -I scripts/queue_claim.py status` shows the holder, when it was last seen and whether it is stale.
  To clear a live claim by hand, first confirm its run (and any background implementer) has stopped.
