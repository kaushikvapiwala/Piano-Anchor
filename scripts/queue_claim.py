#!/usr/bin/env python3
"""Claim one Piano Anchor spec at a time, per spec, using GitHub Contents.

Each spec has its own claim file, `.piano-anchor-queue-claims/spec-<N>.json` on the coordination branch, so
runners work on different independent specs at the same time. Commands: `acquire|verify|heartbeat|release
<runner|token> <spec>`, `status` (every claim), `next <runner>` (claim the first claimable "Next up" item of
`docs/ROADMAP.md` and print `<spec> <token>`; exit 3 when none is) and `prune` (print "Next up" lines whose spec
issue is closed, for the roadmap cleanup PR).

A claim goes stale when neither `started_at` nor `heartbeat_at` is newer than STALE_AFTER. The next `acquire`
deletes a stale claim (checked against its blob SHA) and creates its own, so a runner that crashed or hung no
longer blocks that spec. A runner that is still alive learns it lost the claim at its next `verify` and stops.
"""

from __future__ import annotations

import argparse
import base64
import json
import re
import subprocess
import sys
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
RUNNERS = ("codex", "claude-code")
Request = Callable[..., "dict | list"]
# Returns (issues, open PRs) as `gh ... --json` lists: issues carry number, state, labels; PRs number, body.
Lookup = Callable[[], "tuple[list[dict], list[dict]]"]
CLOSES = re.compile(r"\bcloses #(\d+)\b", re.IGNORECASE)
Clock = Callable[[], datetime]
# Long enough for one task between heartbeats; run-loop.sh sends one every 10 minutes.
STALE_AFTER = timedelta(minutes=90)


def claim_path(spec: int) -> str:
    return f"{CLAIM_DIR}/spec-{spec}.json"


def claim_get(spec: int) -> str:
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


def read_claim(request: Request, spec: int) -> tuple[dict, str] | None:
    try:
        file = request("GET", claim_get(spec))
    except ApiError as error:
        if error.status == 404:
            return None
        raise
    try:
        claim = json.loads(base64.b64decode(file["content"]))
        sha = file["sha"]
        if not isinstance(sha, str) or not sha or not all(
            isinstance(claim[name], str) and claim[name] for name in ("runner", "token", "started_at")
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


def busy(claim: dict, spec: int) -> ClaimBusy:
    return ClaimBusy(f"Spec #{spec} held by {claim['runner']} since {claim['started_at']}, last seen {last_seen(claim).isoformat()}")


def encode(claim: dict) -> str:
    return base64.b64encode((json.dumps(claim) + "\n").encode()).decode()


def create(request: Request, claim: dict) -> None:
    # No blob SHA. GitHub accepts this only while the path is absent.
    request("PUT", claim_path(claim["spec"]), {"message": f"chore(queue): acquire claim on spec {claim['spec']}", "content": encode(claim), "branch": CLAIM_BRANCH})


def acquire(request: Request, runner: str, spec: int, now: Clock = utc_now) -> str:
    token = uuid4().hex
    claim = {"runner": runner, "spec": spec, "token": token, "started_at": now().isoformat()}
    for attempt in range(2):
        try:
            create(request, claim)
            return token
        except ApiError as error:
            current = read_claim(request, spec)
            if current is None:
                if attempt == 0 and error.status is not None:
                    continue  # Released between our create and read: try once more.
                raise error
            held, sha = current
            if held["token"] == token:
                return token  # The operation reached GitHub even though the response was lost.
            if attempt == 1 or not is_stale(held, now()):
                raise busy(held, spec) from error
            try:
                # Checked deletion: GitHub rejects it if the stale claim was replaced after we read it.
                request("DELETE", claim_path(spec), {"message": f"chore(queue): clear stale claim on spec {spec}", "sha": sha, "branch": CLAIM_BRANCH})
            except ApiError:
                pass  # Another runner cleared or replaced it; the next create decides.
    raise AssertionError("unreachable")


def heartbeat(request: Request, token: str, spec: int, now: Clock = utc_now) -> None:
    """Refreshes `heartbeat_at` on our own claim (checked update), so it does not go stale."""
    current = read_claim(request, spec)
    if current is None:
        raise ClaimError("No GitHub claim found. Do not start or publish implementation work.")
    claim, sha = current
    if claim["token"] != token:
        raise busy(claim, spec)
    content = encode({**claim, "heartbeat_at": now().isoformat()})
    try:
        request("PUT", claim_path(spec), {"message": f"chore(queue): heartbeat on spec {spec}", "content": content, "sha": sha, "branch": CLAIM_BRANCH})
    except ApiError:
        current = read_claim(request, spec)
        if current is None or current[0]["token"] != token or current[1] == sha:
            raise


def verify(request: Request, token: str, spec: int) -> str:
    current = read_claim(request, spec)
    if current is None:
        raise ClaimError("No GitHub claim found. Do not start or publish implementation work.")
    claim, sha = current
    if claim["token"] != token:
        raise busy(claim, spec)
    return sha


def release(request: Request, token: str, spec: int) -> None:
    current = read_claim(request, spec)
    if current is None:
        return
    claim, sha = current
    if claim["token"] != token:
        raise busy(claim, spec)
    try:
        # GitHub rejects the deletion if the blob changed after we read it.
        request("DELETE", claim_path(spec), {"message": f"chore(queue): release claim on spec {spec}", "sha": sha, "branch": CLAIM_BRANCH})
    except ApiError:
        current = read_claim(request, spec)
        if current is not None and current[0]["token"] == token:
            raise


def gh_json(*args: str) -> list[dict]:
    try:
        response = subprocess.run(["gh", *args], text=True, capture_output=True, timeout=60, check=False)
        if response.returncode:
            raise ClaimError(f"gh could not list GitHub issues or pull requests: {response.stderr.strip()}")
        return json.loads(response.stdout)
    except (OSError, subprocess.TimeoutExpired, ValueError) as error:
        raise ClaimError(f"gh could not list GitHub issues or pull requests: {error}") from error


def github_lookup() -> tuple[list[dict], list[dict]]:
    return (
        gh_json("issue", "list", "--state", "all", "--json", "number,state,labels", "--limit", "500"),
        gh_json("pr", "list", "--state", "open", "--json", "number,body", "--limit", "200"),
    )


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


def next_claim(
    request: Request, lookup: Lookup, runner: str, roadmap: str, now: Clock = utc_now
) -> tuple[tuple[int, str] | None, list[str]]:
    """Claims the first claimable "Next up" item. Returns (spec, token) or None, and why items were skipped."""
    issues, prs = lookup()
    state = {issue["number"]: issue["state"].upper() for issue in issues}
    labels = {issue["number"]: {label["name"] for label in issue.get("labels", [])} for issue in issues}
    in_review = {int(n) for pr in prs for n in CLOSES.findall(pr.get("body") or "")}
    skipped = []
    for line, spec, deps in next_up_items(roadmap):
        if spec is None:
            reason = "no spec number"
        elif state.get(spec) != "OPEN":
            reason = "its spec issue is not open"
        elif "ready" not in labels[spec]:
            reason = "its spec is not labelled ready"
        elif "needs-owner" in labels[spec]:
            reason = "its spec is labelled needs-owner"
        elif any(state.get(dep) != "CLOSED" for dep in deps):
            reason = "a dependency is not implemented yet"
        elif spec in in_review:
            reason = "an open pull request closes it"
        else:
            try:
                return (spec, acquire(request, runner, spec, now)), skipped
            except ClaimBusy:
                reason = "another runner holds its claim"
        skipped.append(f"Skipped spec #{spec}: {reason}." if spec else f"Skipped {line[:60]}: {reason}.")
    return None, skipped


def prune(lookup: Lookup, roadmap: str) -> list[str]:
    """The "Next up" lines whose spec issue is closed (implemented on main)."""
    state = {issue["number"]: issue["state"].upper() for issue in lookup()[0]}
    return [line for line, spec, _ in next_up_items(roadmap) if spec is not None and state.get(spec) == "CLOSED"]


def status(request: Request, now: Clock = utc_now) -> list[str]:
    try:
        listing = request("GET", CLAIM_LIST)
    except ApiError as error:
        if error.status == 404:
            return []
        raise
    lines = []
    for entry in sorted(listing, key=lambda e: e["name"]) if isinstance(listing, list) else []:
        found = re.fullmatch(r"spec-(\d+)\.json", entry["name"])
        current = read_claim(request, int(found[1])) if found else None
        if current:
            claim = current[0]
            stale = " (stale: the next acquire clears it)" if is_stale(claim, now()) else ""
            lines.append(f"Spec #{found[1]}: {claim['runner']}, started {claim['started_at']}, last seen {last_seen(claim).isoformat()}{stale}")
    return lines


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    commands = parser.add_subparsers(dest="action", required=True)
    commands.add_parser("acquire").add_argument("runner", choices=RUNNERS)
    commands.choices["acquire"].add_argument("spec", type=int)
    for name in ("verify", "heartbeat", "release"):
        commands.add_parser(name).add_argument("token")
        commands.choices[name].add_argument("spec", type=int)
    commands.add_parser("next").add_argument("runner", choices=RUNNERS)
    commands.add_parser("prune")
    commands.add_parser("status")
    args = parser.parse_args()
    try:
        if args.action == "acquire":
            print(acquire(github_request, args.runner, args.spec))
        elif args.action == "verify":
            verify(github_request, args.token, args.spec)
        elif args.action == "heartbeat":
            heartbeat(github_request, args.token, args.spec)
        elif args.action == "release":
            release(github_request, args.token, args.spec)
        elif args.action == "next":
            claimed, skipped = next_claim(
                github_request, github_lookup, args.runner, (ROOT / "docs/ROADMAP.md").read_text(encoding="utf-8")
            )
            for reason in skipped:
                print(reason, file=sys.stderr)
            if claimed is None:
                print("Nothing claimable.", file=sys.stderr)
                return 3
            print(*claimed)
        elif args.action == "prune":
            for line in prune(github_lookup, (ROOT / "docs/ROADMAP.md").read_text(encoding="utf-8")):
                print(line)
        else:
            print("\n".join(status(github_request)) or "No specs claimed.")
    except ClaimBusy as error:
        print(error, file=sys.stderr)
        return 3
    except ClaimError as error:
        print(error, file=sys.stderr)
        return 2
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
