#!/usr/bin/env bash
# Run up to N unattended /next-task sessions back to back, each a fresh headless Claude Code session
# (= /clear + /next-task), one PR per session. Stops at the first status other than "done".
# Between sessions it waits (up to PR_WAIT_MIN minutes) for open PRs to merge, so the next session starts
# from a main that already has the previous PR.
#
# Logs go to $PIANO_ANCHOR_LOGS (default ~/Library/Logs/piano-anchor on macOS, ~/.local/state/piano-anchor elsewhere).
#
# Usage: run-loop.sh [N]          (default N=3)
#        run-loop.sh --dry-run    (one dry-run session: shows what it would pick, changes nothing)
#        run-loop.sh review [N]   (N Opus sessions reviewing PRs labelled awaiting-review; no spec claim)
# Models (aliases only, medium effort): sonnet for unattended and dry-run sessions, opus for review.
# PIANO_ANCHOR_MODEL overrides the alias.
set -uo pipefail

REPO="$(cd "$(dirname "${BASH_SOURCE[0]}")/../../../.." && pwd)"
if [[ "$(uname)" == "Darwin" ]]; then DEFAULT_LOGS="$HOME/Library/Logs/piano-anchor"; else DEFAULT_LOGS="$HOME/.local/state/piano-anchor"; fi
LOGDIR="${PIANO_ANCHOR_LOGS:-$DEFAULT_LOGS}"
[[ "$LOGDIR" == /* ]] || LOGDIR="$PWD/$LOGDIR"
PR_WAIT_MIN="${PR_WAIT_MIN:-45}"
LOCK="$LOGDIR/run-loop.lock"
MAX=3
MODE=unattended
MODEL=sonnet
if [[ "${1:-}" == "--dry-run" ]]; then MODE=dry-run; MAX=1
elif [[ "${1:-}" == "review" ]]; then MODE=review; MODEL=opus; [[ -n "${2:-}" ]] && MAX="$2"
elif [[ -n "${1:-}" ]]; then MAX="$1"; fi
[[ "$MAX" =~ ^[1-9][0-9]*$ ]] || { echo "Usage: run-loop.sh [N] | --dry-run | review [N]   (N: positive integer)"; exit 2; }

MODEL="${PIANO_ANCHOR_MODEL:-$MODEL}"
mkdir -p "$LOGDIR"
AWAKE=""; command -v caffeinate >/dev/null && AWAKE="caffeinate -i"
# The message goes in as an argument, never into the script text: it can contain model-written quotes.
notify() {
  osascript -e 'on run argv' -e 'display notification (item 1 of argv) with title "Piano Anchor loop"' \
    -e 'end run' "$1" >/dev/null 2>&1 || true
}
log() { echo "[$(date '+%F %T')] $*" | tee -a "$LOGDIR/run-loop.log"; }

# One wrapper per checkout. The GitHub claim also coordinates separate agents and machines.
if ! mkdir "$LOCK" 2>/dev/null; then echo "Another run-loop is active ($LOCK). Remove it if stale."; exit 1; fi
claim=""
spec=""
pr=""
beat=""
# Keeps the claim fresh while Claude runs; an unrefreshed claim goes stale after 90 min (scripts/queue_claim.py).
start_heartbeat() {
  (while sleep 600; do
    python3 -I scripts/queue_claim.py heartbeat "$1" "$2" 2>>"$LOGDIR/run-loop.log" || log "Claim heartbeat failed."
  done) &
  beat=$!
}
stop_heartbeat() {
  [[ -z "$beat" ]] && return 0
  kill "$beat" 2>/dev/null
  wait "$beat" 2>/dev/null
  beat=""
}
release_claim() {
  stop_heartbeat
  [[ -z "$claim" ]] && return 0
  if python3 -I scripts/queue_claim.py release "$claim" "$spec"; then
    claim=""
    spec=""
    pr=""
  else
    log "Could not confirm release of the GitHub claim. See docs/agent-queue.md."
    return 1
  fi
}
cleanup() {
  release_claim || true
  rmdir "$LOCK"
}
trap cleanup EXIT

cd "$REPO" || { echo "Repo not found: $REPO"; exit 1; }
gh auth status >/dev/null 2>&1 || { log "gh is not logged in; stopping."; notify "gh not logged in"; exit 1; }

# Wait for this account's open PRs with auto-merge queued to merge; PRs labelled awaiting-review have none (Opus review
# merges them) and are ignored. If one is still open after PR_WAIT_MIN, it is skipped while its CI is green or pending,
# and a failing or conflicting one is claimed by the next session (queue_claim.py next prints its PR).
wait_for_prs() {
  local open
  for ((m = 0; m < PR_WAIT_MIN; m++)); do
    open=$(gh pr list --state open --author @me --json number,autoMergeRequest,labels \
      --jq '[.[] | select(.autoMergeRequest != null and ([.labels[].name] | index("awaiting-review") | not))] | length' 2>/dev/null) || open=1
    [[ "$open" == "0" ]] && return
    sleep 60
  done
  log "PRs still open after $PR_WAIT_MIN min; the next session reconciles them."
}

for ((i = 1; i <= MAX; i++)); do
  if [[ -n "$(git status --porcelain)" ]]; then
    log "Working tree is not clean; stopping so no session builds on stray changes."
    notify "Repo not clean, loop stopped before session $i"
    exit 1
  fi
  if [[ "$MODE" == "unattended" ]]; then
    picked=$(python3 -I scripts/queue_claim.py next claude-code 2>>"$LOGDIR/run-loop.log")
    claimed=$?
    if [[ "$claimed" == "3" ]]; then
      log "Nothing claimable. Stopping without starting Claude."
      exit 0
    elif [[ "$claimed" != "0" || "$picked" != *" "* ]]; then
      log "Could not claim a spec. Stopping without starting Claude."
      exit 1
    fi
    # "<spec> <token>" or "<spec> <token> <pr>": the PR is one with red CI or conflicts for the session to continue.
    read -r spec claim pr <<<"$picked"
  fi
  [[ -n "$claim" ]] && start_heartbeat "$claim" "$spec"
  out="$LOGDIR/session-$(date '+%Y%m%d-%H%M%S').json"
  log "Session $i/$MAX ($MODE) starting -> $out"
  # caffeinate (macOS) keeps the machine awake while the session runs; each claude -p is a brand-new session.
  # shellcheck disable=SC2086 # empty when caffeinate is missing; bash 3.2 has no safe empty arrays under set -u
  PIANO_ANCHOR_QUEUE_CLAIM="$claim" PIANO_ANCHOR_QUEUE_SPEC="$spec" PIANO_ANCHOR_QUEUE_PR="$pr" $AWAKE claude -p "/next-task $MODE" \
    --model "$MODEL" --effort medium --permission-mode auto --output-format json >"$out" 2>>"$LOGDIR/run-loop.log"
  code=$?
  release_claim || exit 1

  status=$(python3 -I - "$out" <<'EOF'
import json, re, sys
try:
    d = json.load(open(sys.argv[1]))
except Exception:
    print("error|no JSON output (crash or usage limit?)"); sys.exit()
text = d.get("result") or ""
# Tolerate markdown around the status word, e.g. **NEXT_TASK_STATUS:** `done`.
m = re.findall(r"NEXT_TASK_STATUS:[*`\s]*([a-z-]+)[*`]*\s*[—-]?\s*(.*)", text)
if m:
    s, summary = m[-1]
elif re.search(r"\b(usage|rate) limit|limit reached", text, re.I):
    s, summary = "error", "usage limit: " + text.strip()[:120]
else:
    s, summary = "error", "no status line: " + text.strip()[-120:]
cost = d.get("total_cost_usd")
print(f"{s}|{summary.strip()} (turns {d.get('num_turns')}, est. ${cost:.2f})" if cost is not None else f"{s}|{summary.strip()}")
EOF
)
  st="${status%%|*}"; msg="${status#*|}"
  log "Session $i: exit $code, status $st: $msg"

  if [[ "$st" != "done" || "$MODE" == "dry-run" ]]; then
    notify "$st: $msg"
    exit 0
  fi
  ((i < MAX)) && [[ "$MODE" != "review" ]] && wait_for_prs
done
log "Reached the cap of $MAX sessions."
notify "Done: $MAX sessions"
