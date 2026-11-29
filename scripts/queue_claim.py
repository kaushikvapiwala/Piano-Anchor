#!/usr/bin/env python3
"""Acquire and release the shared Piano Anchor implementation claim using GitHub Contents."""

from __future__ import annotations

import argparse
import base64
import json
import re
import subprocess
import sys
from datetime import datetime, timezone
from typing import Callable
from urllib.parse import urlencode
from uuid import uuid4

CLAIM_BRANCH = "chore/queue-coordination"
CLAIM_PATH = "repos/kaushikvapiwala/Piano-Anchor/contents/.piano-anchor-queue-claim.json"
CLAIM_GET = f"{CLAIM_PATH}?{urlencode({'ref': CLAIM_BRANCH})}"
RUNNERS = ("codex", "claude-code")
Request = Callable[..., dict]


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


def read_claim(request: Request) -> tuple[dict, str] | None:
    try:
        file = request("GET", CLAIM_GET)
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


def busy(claim: dict) -> ClaimBusy:
    return ClaimBusy(f"Queue held by {claim['runner']} since {claim['started_at']}")


def acquire(request: Request, runner: str) -> str:
    token = uuid4().hex
    claim = {"runner": runner, "token": token, "started_at": datetime.now(timezone.utc).isoformat()}
    content = base64.b64encode((json.dumps(claim) + "\n").encode()).decode()
    try:
        # No blob SHA. GitHub accepts this only while the path is absent.
        request("PUT", CLAIM_PATH, {"message": "chore(queue): acquire claim", "content": content, "branch": CLAIM_BRANCH})
    except ApiError as error:
        current = read_claim(request)
        if current is None:
            raise error
        if current[0]["token"] != token:
            raise busy(current[0]) from error
        # The operation reached GitHub even though the response was lost.
    return token


def verify(request: Request, token: str) -> str:
    current = read_claim(request)
    if current is None:
        raise ClaimError("No GitHub claim found. Do not start or publish implementation work.")
    claim, sha = current
    if claim["token"] != token:
        raise busy(claim)
    return sha


def release(request: Request, token: str) -> None:
    current = read_claim(request)
    if current is None:
        return
    claim, sha = current
    if claim["token"] != token:
        raise busy(claim)
    try:
        # GitHub rejects the deletion if the blob changed after we read it.
        request("DELETE", CLAIM_PATH, {"message": "chore(queue): release claim", "sha": sha, "branch": CLAIM_BRANCH})
    except ApiError:
        current = read_claim(request)
        if current is not None and current[0]["token"] == token:
            raise


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    commands = parser.add_subparsers(dest="action", required=True)
    commands.add_parser("acquire").add_argument("runner", choices=RUNNERS)
    commands.add_parser("verify").add_argument("token")
    commands.add_parser("release").add_argument("token")
    commands.add_parser("status")
    args = parser.parse_args()
    try:
        if args.action == "acquire":
            print(acquire(github_request, args.runner))
        elif args.action == "verify":
            verify(github_request, args.token)
        elif args.action == "release":
            release(github_request, args.token)
        else:
            current = read_claim(github_request)
            print(str(busy(current[0])) if current else "Queue is unclaimed.")
    except ClaimBusy as error:
        print(error, file=sys.stderr)
        return 3
    except ClaimError as error:
        print(error, file=sys.stderr)
        return 2
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
