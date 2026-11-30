#!/usr/bin/env python3
"""Claim one Piano Anchor spec at a time, per spec, using files on a git branch.

Each spec has its own claim file, `.piano-anchor-queue-claims/spec-<N>.json` on the coordination branch, so
runners work on different independent specs at the same time. Commands: `acquire|verify|heartbeat|release
<runner|claim-id> <spec>`, `status` (every claim), `next <runner>` (claim the first claimable "Next up" item of
`docs/ROADMAP.md` on origin/main and print `<spec> <claim_id>`, plus a third field, the open PR to continue, when
that PR has red CI or conflicts; exit 3 when nothing is claimable), `prune` (print "Next up" lines whose spec issue
is closed, for the roadmap cleanup PR) and `acquire-roadmap|release-roadmap` (the one claim that guards that
cleanup PR, at `.piano-anchor-queue-claims/roadmap.json`). While the old global
`.piano-anchor-queue-claim.json` exists, `acquire` and `next` refuse (exit 3).

A claim goes stale when neither `started_at` nor `heartbeat_at` is newer than STALE_AFTER. The next `acquire`
deletes a stale claim (checked against its blob SHA) and creates its own, so a runner that crashed or hung no
longer blocks that spec. A runner that is still alive learns it lost the claim at its next `verify` and stops.

Claim files are read and written with git (`claim_request`): fetch the branch, build a commit with plumbing (no
checkout, no touch of the working tree) and push it without force. A push the remote rejects as non-fast-forward
means another runner moved the branch first, so the operation re-reads and tries again; that is what makes a
create fail while the path is occupied. Claude Code cloud sessions refuse writes to GitHub's Contents API but
allow `git push`, which is why the claim does not use that API. GitHub reads (issues, PRs) stay on `gh api`.
"""

from __future__ import annotations

import argparse
import base64
import json
import re
import os
import subprocess
import sys
import tempfile
from datetime import datetime, timedelta, timezone
from pathlib import Path
from typing import Callable
from urllib.parse import urlencode
from uuid import uuid4

sys.path.insert(0, str(Path(__file__).resolve().parent))  # `python3 -I` leaves the script directory off the path
import check_docs  # noqa: E402

ROOT = Path(__file__).resolve().parent.parent
CLAIM_BRANCH = "chore/queue-coordination"
CLAIM_DIR = "repos/kaushikvapiwala/Piano-Anchor/contents/.piano-anchor-queue-claims"
CLAIM_LIST = f"{CLAIM_DIR}?{urlencode({'ref': CLAIM_BRANCH})}"
RUNNERS = ("codex", "claude-code", "antigravity")
Request = Callable[..., "dict | list"]
# Lookup(numbers) -> (issues, open PRs). Issues map number -> {"state", "reason", "labels": set}; unknown numbers are
# absent. PRs are `gh pr list --json` dicts: number, closingIssuesReferences, mergeable, statusCheckRollup, labels.
Lookup = Callable[[list[int]], "tuple[dict[int, dict], list[dict]]"]
ReadRoadmap = Callable[[], str]
LEGACY_PATH = "repos/kaushikvapiwala/Piano-Anchor/contents/.piano-anchor-queue-claim.json"
REPO = ("kaushikvapiwala", "Piano-Anchor")
BAD_CHECKS = {"FAILURE", "CANCELLED", "TIMED_OUT", "ACTION_REQUIRED", "ERROR"}
Clock = Callable[[], datetime]
# Long enough for one task between heartbeats; run-loop.sh sends one every 10 minutes.
STALE_AFTER = timedelta(minutes=90)


# A claim target is a spec number, or "roadmap" for the roadmap cleanup claim.
def claim_path(spec: "int | str") -> str:
    return f"{CLAIM_DIR}/{'roadmap' if spec == 'roadmap' else f'spec-{spec}'}.json"


def label(spec: "int | str") -> str:
    return "Roadmap cleanup" if spec == "roadmap" else f"Spec #{spec}"


def claim_get(spec: "int | str") -> str:
    return f"{claim_path(spec)}?{urlencode({'ref': CLAIM_BRANCH})}"


def utc_now() -> datetime:
    return datetime.now(timezone.utc)


class ClaimError(RuntimeError):
    """The runner cannot confirm ownership and must stop."""


class ClaimBusy(ClaimError):
    """Another runner owns the claim."""


class ApiError(ClaimError):
    def __init__(self, status: int | None, detail: str) -> None:
        self.status = status
        super().__init__(detail)


def github_request(method: str, path: str, body: dict | None = None) -> dict:
    command = ["gh", "api", "--hostname", "github.com", "--include", "--method", method, path]
    if body is not None:
        command += ["--input", "-"]
    try:
        response = subprocess.run(
            command, input=json.dumps(body) if body is not None else None,
            text=True, capture_output=True, timeout=30, check=False,
        )
    except (OSError, subprocess.TimeoutExpired) as error:
        raise ApiError(None, f"GitHub could not confirm the claim operation: {error}") from error
    header, _, payload = response.stdout.partition("\n\n")
    status = re.match(r"HTTP/\S+ (\d{3})\b", header)
    if response.returncode or not status or not 200 <= int(status[1]) < 300:
        raise ApiError(int(status[1]) if status else None, "GitHub could not confirm the claim operation")
    try:
        return json.loads(payload)
    except ValueError as error:
        raise ApiError(None, "GitHub returned an unreadable claim response") from error


CONTENTS = "repos/kaushikvapiwala/Piano-Anchor/contents/"
PUSH_TRIES = 5
GIT_TIMEOUT = 60


def run_git(*args: str, env: dict | None = None, text: bool = True, stdin: "str | bytes | None" = None) -> "subprocess.CompletedProcess":
    try:
        return subprocess.run(
            ["git", *args], cwd=ROOT, env={**os.environ, **(env or {})}, input=stdin,
            text=text, capture_output=True, timeout=GIT_TIMEOUT, check=False,
        )
    except (OSError, subprocess.TimeoutExpired) as error:
        raise ApiError(None, f"GitHub could not confirm the claim operation: {error}") from error


def commit_change(tip: str, repo_path: str, blob: str | None, message: str) -> str:
    """A commit on `tip` that sets `repo_path` to `blob` (or removes it when None); the working tree is untouched."""
    with tempfile.TemporaryDirectory() as scratch:
        env = {
            "GIT_INDEX_FILE": str(Path(scratch) / "index"),
            "GIT_AUTHOR_NAME": "piano-anchor-queue", "GIT_AUTHOR_EMAIL": "queue@piano-anchor.invalid",
            "GIT_COMMITTER_NAME": "piano-anchor-queue", "GIT_COMMITTER_EMAIL": "queue@piano-anchor.invalid",
        }
        update = ["update-index", "--add", "--cacheinfo", f"100644,{blob},{repo_path}"] if blob else ["update-index", "--force-remove", repo_path]
        for step in (["read-tree", tip], update):
            if run_git(*step, env=env).returncode:
                raise ApiError(None, "GitHub could not confirm the claim operation")
        tree = run_git("write-tree", env=env)
        commit = run_git("commit-tree", tree.stdout.strip(), "-p", tip, "-m", message, env=env)
        if tree.returncode or commit.returncode:
            raise ApiError(None, "GitHub could not confirm the claim operation")
        return commit.stdout.strip()


def claim_request(method: str, path: str, body: dict | None = None) -> dict | list:
    """The Contents-API calls this script makes, done with git: GET a file or the claim directory, PUT (create without
    `sha`, update with it) and DELETE (with `sha`). `sha` is the file's git blob id. Raises ApiError(404) for a missing
    path, ApiError(409) for a create on an occupied path or a stale `sha`, ApiError(None) when git cannot confirm."""
    repo_path = path.split("?")[0].removeprefix(CONTENTS)
    for _ in range(PUSH_TRIES):
        if run_git("fetch", "-q", "origin", CLAIM_BRANCH).returncode:
            raise ApiError(None, "GitHub could not confirm the claim operation")
        tip = run_git("rev-parse", "FETCH_HEAD").stdout.strip()
        entries = run_git("ls-tree", tip, "--", repo_path).stdout.split("\n")
        found = [line.split() for line in entries if line]
        if method == "GET" and repo_path == CLAIM_DIR.removeprefix(CONTENTS):
            listing = run_git("ls-tree", "--name-only", f"{tip}:{repo_path}")
            if listing.returncode:
                raise ApiError(404, "missing")
            return [{"name": name} for name in listing.stdout.split()]
        current = next((line[2] for line in found if line[3] == repo_path), None)
        if method == "GET":
            if current is None:
                raise ApiError(404, "missing")
            blob = run_git("cat-file", "blob", current, text=False)
            return {"sha": current, "content": base64.b64encode(blob.stdout).decode()}
        assert body is not None
        if (current is not None) != ("sha" in body) or (current is not None and body["sha"] != current):
            raise ApiError(409, "version changed or path occupied")
        if method == "PUT":
            made = run_git("hash-object", "-w", "--stdin", text=False, stdin=base64.b64decode(body["content"]))
            blob = made.stdout.decode().strip()
        else:
            blob = None
        commit = commit_change(tip, repo_path, blob, body["message"])
        pushed = run_git("push", "-q", "--no-verify", "origin", f"{commit}:refs/heads/{CLAIM_BRANCH}")
        if not pushed.returncode:
            return {}
        if not re.search(r"rejected|non-fast-forward|fetch first", pushed.stderr):
            raise ApiError(None, "GitHub could not confirm the claim operation")
    raise ApiError(409, "the claim branch kept changing")


def read_claim(request: Request, spec: "int | str") -> tuple[dict, str] | None:
    try:
        file = request("GET", claim_get(spec))
    except ApiError as error:
        if error.status == 404:
            return None
        raise
    try:
        claim = json.loads(base64.b64decode(file["content"]))
        if "claim_id" not in claim and "token" in claim:
            claim["claim_id"] = claim.pop("token")  # Claims written before the key was renamed.
        sha = file["sha"]
        if not isinstance(sha, str) or not sha or not all(
            isinstance(claim[name], str) and claim[name] for name in ("runner", "claim_id", "started_at")
        ):
            raise ValueError("incomplete claim")
    except (KeyError, TypeError, ValueError) as error:
        raise ClaimError("The GitHub claim is malformed. Stop and ask the owner to inspect it.") from error
    return claim, sha


def last_seen(claim: dict) -> datetime:
    """The newer of `started_at` and `heartbeat_at`; an unreadable time counts as long ago (stale)."""
    seen = datetime.min.replace(tzinfo=timezone.utc)
    for name in ("started_at", "heartbeat_at"):
        try:
            stamp = datetime.fromisoformat(claim[name])
        except (KeyError, TypeError, ValueError):
            continue
        seen = max(seen, stamp if stamp.tzinfo else stamp.replace(tzinfo=timezone.utc))
    return seen


def is_stale(claim: dict, now: datetime) -> bool:
    return now - last_seen(claim) > STALE_AFTER


def busy(claim: dict, spec: "int | str") -> ClaimBusy:
    return ClaimBusy(f"{label(spec)} held by {claim['runner']} since {claim['started_at']}, last seen {last_seen(claim).isoformat()}")


def encode(claim: dict) -> str:
    return base64.b64encode((json.dumps(claim) + "\n").encode()).decode()


def create(request: Request, claim: dict, spec: "int | str") -> None:
    # No blob SHA. GitHub accepts this only while the path is absent.
    request("PUT", claim_path(spec), {"message": f"chore(queue): acquire claim on {spec}", "content": encode(claim), "branch": CLAIM_BRANCH})


def refuse_legacy(request: Request) -> None:
    """The old single global claim must be gone first, or runners using it would collide with per-spec claims."""
    try:
        request("GET", f"{LEGACY_PATH}?{urlencode({'ref': CLAIM_BRANCH})}")
    except ApiError as error:
        if error.status == 404:
            return
        raise
    raise ClaimBusy("The old global claim .piano-anchor-queue-claim.json still exists. Wait for it to clear.")


def acquire(request: Request, runner: str, spec: "int | str", now: Clock = utc_now) -> str:
    refuse_legacy(request)
    claim_id = uuid4().hex
    claim = {"runner": runner, "claim_id": claim_id, "started_at": now().isoformat()}
    if isinstance(spec, int):
        claim["spec"] = spec
    for attempt in range(2):
        try:
            create(request, claim, spec)
            return claim_id
        except ApiError as error:
            current = read_claim(request, spec)
            if current is None:
                if attempt == 0 and error.status is not None:
                    continue  # Released between our create and read: try once more.
                raise error
            held, sha = current
            if held["claim_id"] == claim_id:
                return claim_id  # The operation reached GitHub even though the response was lost.
            if attempt == 1 or not is_stale(held, now()):
                raise busy(held, spec) from error
            try:
                # Checked deletion: GitHub rejects it if the stale claim was replaced after we read it.
                request("DELETE", claim_path(spec), {"message": f"chore(queue): clear stale claim on spec {spec}", "sha": sha, "branch": CLAIM_BRANCH})
            except ApiError:
                pass  # Another runner cleared or replaced it; the next create decides.
    raise AssertionError("unreachable")


def heartbeat(request: Request, claim_id: str, spec: "int | str", now: Clock = utc_now) -> None:
    """Refreshes `heartbeat_at` on our own claim (checked update), so it does not go stale."""
    current = read_claim(request, spec)
    if current is None:
        raise ClaimError("No GitHub claim found. Do not start or publish implementation work.")
    claim, sha = current
    if claim["claim_id"] != claim_id:
        raise busy(claim, spec)
    content = encode({**claim, "heartbeat_at": now().isoformat()})
    try:
        request("PUT", claim_path(spec), {"message": f"chore(queue): heartbeat on spec {spec}", "content": content, "sha": sha, "branch": CLAIM_BRANCH})
    except ApiError:
        current = read_claim(request, spec)
        if current is None or current[0]["claim_id"] != claim_id or current[1] == sha:
            raise


def verify(request: Request, claim_id: str, spec: "int | str") -> str:
    current = read_claim(request, spec)
    if current is None:
        raise ClaimError("No GitHub claim found. Do not start or publish implementation work.")
    claim, sha = current
    if claim["claim_id"] != claim_id:
        raise busy(claim, spec)
    return sha


def release(request: Request, claim_id: str, spec: "int | str") -> None:
    current = read_claim(request, spec)
    if current is None:
        return
    claim, sha = current
    if claim["claim_id"] != claim_id:
        raise busy(claim, spec)
    try:
        # GitHub rejects the deletion if the blob changed after we read it.
        request("DELETE", claim_path(spec), {"message": f"chore(queue): release claim on spec {spec}", "sha": sha, "branch": CLAIM_BRANCH})
    except ApiError:
        current = read_claim(request, spec)
        if current is not None and current[0]["claim_id"] == claim_id:
            raise


# GitHub's closing keywords in a PR body ("Closes #12", "fixes: owner/repo#12"), as its closing references read them.
CLOSING_REFERENCE = re.compile(
    rf"\b(?:close[sd]?|fix(?:e[sd])?|resolve[sd]?):?\s+(?:{REPO[0]}/{REPO[1]})?#(\d+)\b", re.IGNORECASE
)
REPO_API = f"repos/{REPO[0]}/{REPO[1]}"
PAGE_SIZE = 100


def rest_get(path: str) -> "dict | list | None":
    """GET over GitHub's REST API (Claude cloud sessions refuse GraphQL); None when GitHub answers 404."""
    try:
        return github_request("GET", path)
    except ApiError as error:
        if error.status == 404:
            return None
        raise ClaimError(f"gh could not read GitHub ({path}): {error}") from error


def open_pulls() -> list[dict]:
    pulls: list[dict] = []
    for page in range(1, 100):
        batch = rest_get(f"{REPO_API}/pulls?{urlencode({'state': 'open', 'per_page': PAGE_SIZE, 'page': page})}")
        if not isinstance(batch, list):
            raise ClaimError("gh returned unreadable pull request data")
        pulls += batch
        if len(batch) < PAGE_SIZE:
            break
    return pulls


def pull_details(pull: dict, closes: list[int]) -> dict:
    """The fields `assess` reads, in `gh pr list --json` shape: mergeable, statusCheckRollup, labels."""
    number, sha = pull["number"], pull["head"]["sha"]
    detail = rest_get(f"{REPO_API}/pulls/{number}") or {}
    runs = rest_get(f"{REPO_API}/commits/{sha}/check-runs?{urlencode({'per_page': PAGE_SIZE})}") or {}
    statuses = rest_get(f"{REPO_API}/commits/{sha}/status") or {}
    conflicting = detail.get("mergeable_state") == "dirty" or detail.get("mergeable") is False
    checks = [{"conclusion": (run.get("conclusion") or "").upper() or None} for run in runs.get("check_runs", [])]
    checks += [{"state": (status.get("state") or "").upper()} for status in statuses.get("statuses", [])]
    return {
        "number": number,
        "closingIssuesReferences": [{"number": n} for n in closes],
        "mergeable": "CONFLICTING" if conflicting else "MERGEABLE" if detail.get("mergeable") else "UNKNOWN",
        "statusCheckRollup": checks,
        "labels": [{"name": item["name"]} for item in pull.get("labels") or []],
    }


def github_lookup(numbers: list[int]) -> tuple[dict[int, dict], list[dict]]:
    """The needed issues and the open PRs that close one of them, over REST only.

    Claude Code cloud sessions refuse GitHub GraphQL (and with it `gh pr list` and `gh issue view`), so every read
    here is a plain `gh api` REST call. A PR's closing references come from its body's closing keywords.
    """
    wanted = set(numbers)
    issues: dict[int, dict] = {}
    for number in sorted(wanted):
        issue = rest_get(f"{REPO_API}/issues/{number}")
        if not isinstance(issue, dict) or "pull_request" in issue:
            continue
        try:
            issues[number] = {
                "state": issue["state"].upper(),
                "reason": (issue.get("state_reason") or "").upper() or None,
                "labels": {item["name"] for item in issue["labels"]},
            }
        except (KeyError, TypeError, AttributeError) as error:
            raise ClaimError(f"gh returned unreadable issue data: {error}") from error
    prs = []
    for pull in open_pulls():
        closes = sorted({int(n) for n in CLOSING_REFERENCE.findall(pull.get("body") or "")} & wanted)
        if closes:
            prs.append(pull_details(pull, closes))
    return issues, prs


def read_roadmap() -> str:
    """docs/ROADMAP.md as on origin/main, so a stale local checkout cannot pick a finished item."""
    for command in (["fetch", "-q", "origin", "main"], ["show", "origin/main:docs/ROADMAP.md"]):
        response = subprocess.run(["git", *command], cwd=ROOT, text=True, capture_output=True, check=False)
        if response.returncode:
            raise ClaimError(f"git could not read the roadmap from origin/main: {response.stderr.strip()}")
    return response.stdout


def next_up_items(roadmap: str) -> list[tuple[str, int | None, list[int]]]:
    """Each "Next up" item as (its line, spec number, dependency spec numbers), parsed with check_docs' patterns."""
    section = check_docs.NEXT_UP.search(roadmap)
    items = []
    for number, text in check_docs.NEXT_UP_ITEM.findall(section.group(1)) if section else []:
        spec = check_docs.SPEC.search(text)
        dependencies = check_docs.DEPENDENCIES.search(text)
        deps = [int(d[1:]) for d in dependencies.group(1).split(", ")] if dependencies else []
        items.append((f"{number}. {text}", int(spec.group(1)) if spec else None, deps))
    return items


def needs_attention(pr: dict) -> bool:
    """Red CI or a merge conflict: nothing will merge this PR until a session fixes it."""
    checks = pr.get("statusCheckRollup") or []
    return pr.get("mergeable") == "CONFLICTING" or any(
        (check.get("conclusion") or check.get("state")) in BAD_CHECKS for check in checks
    )


def assess(spec: int, deps: list[int], issues: dict[int, dict], prs: list[dict]) -> tuple[str | None, int | None]:
    """(why the spec is not claimable or None, the open PR to continue or None)."""
    issue = issues.get(spec)
    if issue is None:
        return "its spec issue was not found", None
    if issue["state"] != "OPEN":
        return "its spec issue is not open", None
    if "ready" not in issue["labels"]:
        return "its spec is not labelled ready", None
    if "needs-owner" in issue["labels"]:
        return "its spec is labelled needs-owner", None
    for dep in deps:
        found = issues.get(dep)
        if found is None:
            return f"dependency #{dep} was not found", None
        if found["state"] != "CLOSED" or found["reason"] != "COMPLETED":
            return f"a dependency is not implemented yet (#{dep})", None
    own = [pr for pr in prs if spec in {ref["number"] for ref in pr.get("closingIssuesReferences") or []}]
    if any("awaiting-review" in {x.get("name") for x in pr.get("labels") or []} for pr in own):
        return "its PR is awaiting review", None  # review mode owns that PR, red CI included
    if own and not any(needs_attention(pr) for pr in own):
        return "an open pull request is on its way", None
    return None, next((pr["number"] for pr in own if needs_attention(pr)), None)


def next_claim(
    request: Request, lookup: Lookup, runner: str, roadmap: str, now: Clock = utc_now
) -> tuple[tuple | None, list[str]]:
    """Claims the first claimable "Next up" item.

    Returns (spec, claim_id) or (spec, claim_id, pr) or None, and why items were skipped. The PR is an open PR for
    the spec with red CI or conflicts: the session continues it.
    """
    refuse_legacy(request)
    items = next_up_items(roadmap)
    numbers = sorted({n for _, spec, deps in items for n in ([spec] if spec else []) + deps})
    issues, prs = lookup(numbers)
    skipped = []
    for line, spec, deps in items:
        reason, pr = ("no spec number", None) if spec is None else assess(spec, deps, issues, prs)
        if reason is None:
            try:
                claim_id = acquire(request, runner, spec, now)
            except ClaimBusy:
                reason = "another runner holds its claim"
            except ClaimError as error:
                reason = f"its claim could not be read or taken ({error})"
            else:
                # The world may have moved between the first lookup and the claim: look again before starting.
                try:
                    reason, pr = assess(spec, [], *lookup([spec]))
                except ClaimError as error:
                    reason = f"it could not be rechecked ({error})"
                if reason is None:
                    return ((spec, claim_id, pr) if pr else (spec, claim_id)), skipped
                try:
                    release(request, claim_id, spec)
                except ClaimError as error:
                    skipped.append(f"Could not release the claim on spec #{spec}: {error}")
                reason = f"{reason} after claiming"
        skipped.append(f"Skipped spec #{spec}: {reason}." if spec else f"Skipped {line[:60]}: {reason}.")
    return None, skipped


def prune(lookup: Lookup, roadmap: str) -> list[str]:
    """The "Next up" lines whose spec issue is closed, as finished or dropped."""
    items = next_up_items(roadmap)
    issues, _ = lookup(sorted({spec for _, spec, _ in items if spec}))
    return [line for line, spec, _ in items if spec in issues and issues[spec]["state"] == "CLOSED"]


def status(request: Request, now: Clock = utc_now) -> list[str]:
    try:
        listing = request("GET", CLAIM_LIST)
    except ApiError as error:
        if error.status == 404:
            return []
        raise
    lines = []
    for entry in sorted(listing, key=lambda e: e["name"]) if isinstance(listing, list) else []:
        found = re.fullmatch(r"spec-(\d+)|roadmap", entry["name"].removesuffix(".json"))
        if not found:
            continue
        spec = int(found[1]) if found[1] else "roadmap"
        try:
            current = read_claim(request, spec)
        except ClaimError as error:
            lines.append(f"{label(spec)}: unreadable claim ({error})")
            continue
        if current:
            claim = current[0]
            stale = " (stale: the next acquire clears it)" if is_stale(claim, now()) else ""
            lines.append(
                f"{label(spec)}: {claim['runner']}, started {claim['started_at']}, "
                f"last seen {last_seen(claim).isoformat()}{stale}"
            )
    return lines


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    commands = parser.add_subparsers(dest="action", required=True)
    commands.add_parser("acquire").add_argument("runner", choices=RUNNERS)
    commands.choices["acquire"].add_argument("spec", type=int)
    for name in ("verify", "heartbeat", "release"):
        commands.add_parser(name).add_argument("claim_id")
        commands.choices[name].add_argument("spec", type=int)
    commands.add_parser("next").add_argument("runner", choices=RUNNERS)
    commands.add_parser("acquire-roadmap").add_argument("runner", choices=RUNNERS)
    commands.add_parser("release-roadmap").add_argument("claim_id")
    commands.add_parser("prune")
    commands.add_parser("status")
    args = parser.parse_args()
    try:
        if args.action == "acquire":
            print(acquire(claim_request, args.runner, args.spec))
        elif args.action == "verify":
            verify(claim_request, args.claim_id, args.spec)
        elif args.action == "heartbeat":
            heartbeat(claim_request, args.claim_id, args.spec)
        elif args.action == "release":
            release(claim_request, args.claim_id, args.spec)
        elif args.action == "acquire-roadmap":
            print(acquire(claim_request, args.runner, "roadmap"))
        elif args.action == "release-roadmap":
            release(claim_request, args.claim_id, "roadmap")
        elif args.action == "next":
            claimed, skipped = next_claim(claim_request, github_lookup, args.runner, read_roadmap())
            for reason in skipped:
                print(reason, file=sys.stderr)
            if claimed is None:
                print("Nothing claimable.", file=sys.stderr)
                return 3
            print(*claimed)
        elif args.action == "prune":
            for line in prune(github_lookup, read_roadmap()):
                print(line)
        else:
            print("\n".join(status(claim_request)) or "No specs claimed.")
    except ClaimBusy as error:
        print(error, file=sys.stderr)
        return 3
    except ClaimError as error:
        print(error, file=sys.stderr)
        return 2
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
