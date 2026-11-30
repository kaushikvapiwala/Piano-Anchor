#!/usr/bin/env python3
"""Tests for the git hooks (.githooks/), the gitlink guard, docsCheck and the Claude Code hooks and settings (.claude/).

Run by `./gradlew hooksTest` (part of fastCheck). Git hooks run against throwaway repositories.
"""
from __future__ import annotations

import base64
import io
import json
import os
import subprocess
import sys
import tempfile
import time
import unittest
from concurrent.futures import ThreadPoolExecutor
from contextlib import redirect_stdout
from datetime import datetime, timedelta, timezone
from pathlib import Path
from threading import Barrier, Lock
from unittest import mock

ROOT = Path(__file__).resolve().parent.parent
# Inside a git hook (pre-commit runs fastCheck), git exports GIT_DIR, GIT_INDEX_FILE etc. Drop them so the
# throwaway repositories below never touch the real repository.
for _name in [n for n in os.environ if n.startswith("GIT_")]:
    del os.environ[_name]
# Cloud sessions turn the main-session Stop check off; the Stop-hook tests set these themselves when needed.
os.environ.pop("PIANO_ANCHOR_STOP_HOOK", None)
os.environ.pop("CLAUDE_CODE_REMOTE", None)
sys.path[:0] = [str(ROOT / ".claude" / "hooks"), str(ROOT / "scripts")]

import check_docs  # noqa: E402
import guard_paths  # noqa: E402
import queue_claim  # noqa: E402
import stop_fastcheck  # noqa: E402
from hooklib import failure_summary  # noqa: E402


def run(*args: str, cwd: Path) -> subprocess.CompletedProcess:
    return subprocess.run(args, cwd=cwd, capture_output=True, text=True)


class TempRepo(unittest.TestCase):
    def setUp(self) -> None:
        self.tmp = tempfile.TemporaryDirectory()
        self.repo = Path(self.tmp.name).resolve()
        run("git", "init", "-q", cwd=self.repo)
        run("git", "config", "user.name", "Ada Test", cwd=self.repo)
        run("git", "config", "user.email", "ada@example.com", cwd=self.repo)
        # Isolate from the developer's global git config (signing, global hooks).
        run("git", "config", "commit.gpgsign", "false", cwd=self.repo)
        run("git", "config", "core.hooksPath", ".no-hooks", cwd=self.repo)

    def tearDown(self) -> None:
        self.tmp.cleanup()


class CommitMsgHookTest(TempRepo):
    def check(self, message: str) -> subprocess.CompletedProcess:
        msg = self.repo / "MSG"
        msg.write_text(message)
        return run(str(ROOT / ".githooks" / "commit-msg"), str(msg), cwd=self.repo)

    def test_accepts_sign_off_matching_the_author(self) -> None:
        self.assertEqual(self.check("feat: x\n\nSigned-off-by: Ada Test <ada@example.com>\n").returncode, 0)

    def test_rejects_missing_sign_off(self) -> None:
        result = self.check("feat: x\n")
        self.assertEqual(result.returncode, 1)
        self.assertIn("git commit -s", result.stderr)

    def test_skips_merge_commits(self) -> None:
        run("git", "commit", "-q", "--allow-empty", "-m", "init", cwd=self.repo)
        head = run("git", "rev-parse", "HEAD", cwd=self.repo).stdout.strip()
        (self.repo / ".git" / "MERGE_HEAD").write_text(head + "\n")
        self.assertEqual(self.check("Merge branch 'main'\n").returncode, 0)

    def test_rejects_sign_off_by_someone_else(self) -> None:
        self.assertEqual(self.check("feat: x\n\nSigned-off-by: Bob <bob@example.com>\n").returncode, 1)


class GitlinkGuardTest(TempRepo):
    def guard(self) -> subprocess.CompletedProcess:
        return run(str(ROOT / "scripts" / "check_no_gitlinks.sh"), cwd=self.repo)

    def test_passes_without_gitlinks(self) -> None:
        (self.repo / "a.txt").write_text("a")
        run("git", "add", "a.txt", cwd=self.repo)
        self.assertEqual(self.guard().returncode, 0)

    def test_fails_when_a_nested_repository_is_staged(self) -> None:
        nested = self.repo / "nested"
        nested.mkdir()
        run("git", "init", "-q", cwd=nested)
        run("git", "-c", "user.name=A", "-c", "user.email=a@b", "commit", "-q", "--allow-empty", "-m", "x", cwd=nested)
        run("git", "add", "nested", cwd=self.repo)
        result = self.guard()
        self.assertEqual(result.returncode, 1)
        self.assertIn("nested", result.stderr)


class GuardPathsTest(unittest.TestCase):
    root = ROOT

    def reason(self, path: str) -> str | None:
        verdict = guard_paths.decide(path, self.root.resolve())
        return verdict[1] if verdict and verdict[0] == "deny" else None

    def asks(self, path: str) -> bool:
        verdict = guard_paths.decide(path, self.root.resolve())
        return verdict is not None and verdict[0] == "ask"

    def test_allows_repo_files(self) -> None:
        self.assertIsNone(self.reason(str(self.root / "README.md")))

    def test_allows_claude_home_and_temp_files(self) -> None:
        self.assertIsNone(self.reason(str(Path.home() / ".claude" / "plans" / "p.md")))
        self.assertIsNone(self.reason(os.path.join(tempfile.gettempdir(), "x.txt")))

    def test_denies_files_outside_the_repo(self) -> None:
        self.assertIn("outside the repository", self.reason(str(self.root.parent / "other.md")))
        self.assertIn("outside the repository", self.reason(str(self.root / ".." / "escape.md")))

    def test_denies_git_internals_and_generated_docs(self) -> None:
        self.assertIn(".git", self.reason(str(self.root / ".git" / "config")))
        self.assertIn("generated", self.reason(str(self.root / "docs" / "generated" / "ports.md")))

    def test_git_and_generated_checks_ignore_case(self) -> None:
        self.assertIsNotNone(self.reason(str(self.root / ".GIT" / "config")))
        self.assertIsNotNone(self.reason(str(self.root / "docs" / "Generated" / "ports.md")))

    def test_asks_before_editing_hooks_or_settings(self) -> None:
        self.assertTrue(self.asks(str(self.root / ".claude" / "settings.json")))
        self.assertTrue(self.asks(str(self.root / ".claude" / "hooks" / "guard_paths.py")))
        self.assertTrue(self.asks(str(self.root / ".githooks" / "pre-commit")))
        self.assertTrue(self.asks(str(Path.home() / ".claude" / "settings.json")))
        self.assertFalse(self.asks(str(Path.home() / ".claude" / "plans" / "settings.md")))
        self.assertFalse(self.asks(str(self.root / "README.md")))

    def test_main_prints_a_deny_decision(self) -> None:
        event = json.dumps({"tool_input": {"file_path": "/etc/hosts"}})
        out = io.StringIO()
        with mock.patch.dict(os.environ, {"CLAUDE_PROJECT_DIR": str(self.root)}):
            with mock.patch("sys.stdin", io.StringIO(event)), redirect_stdout(out):
                self.assertEqual(guard_paths.main(), 0)
        self.assertEqual(json.loads(out.getvalue())["hookSpecificOutput"]["permissionDecision"], "deny")

    def test_main_ignores_tools_without_a_path(self) -> None:
        out = io.StringIO()
        with mock.patch("sys.stdin", io.StringIO('{"tool_input": {}}')), redirect_stdout(out):
            self.assertEqual(guard_paths.main(), 0)
        self.assertEqual(out.getvalue(), "")


class StopFastCheckTest(TempRepo):
    """Uses a fake gradlew that fails while a file named FAIL exists and counts its runs."""

    def setUp(self) -> None:
        super().setUp()
        gradlew = self.repo / "gradlew"
        gradlew.write_text(
            "#!/bin/sh\necho run >> runs.log\n"
            "if [ -f FAIL ]; then printf '* What went wrong:\\nboom\\n* Try:\\n'; exit 1; fi\n"
        )
        gradlew.chmod(0o755)
        (self.repo / ".gitignore").write_text("runs.log\n")
        run("git", "add", ".", cwd=self.repo)
        run("git", "commit", "-q", "-m", "init", cwd=self.repo)

    def stop(self, event: str = "{}", env: dict[str, str] | None = None, build_running: bool = False) -> tuple[int, str]:
        err, out = io.StringIO(), io.StringIO()
        self.stdout = out
        with mock.patch.dict(os.environ, {"CLAUDE_PROJECT_DIR": str(self.repo), **(env or {})}):
            with mock.patch("sys.stdin", io.StringIO(event)), mock.patch("sys.stderr", err), redirect_stdout(out):
                with mock.patch.object(stop_fastcheck, "other_build_running", return_value=build_running):
                    return stop_fastcheck.main(), err.getvalue()

    def state_file(self) -> Path:
        return self.repo / ".git" / "claude-fastcheck"

    def test_subagent_only_skips_the_main_session_stop(self) -> None:
        env = {"PIANO_ANCHOR_STOP_HOOK": "subagent-only"}
        for event in ("{}", '{"hook_event_name": "Stop"}'):
            self.assertEqual(self.stop(event, env)[0], 0)
        self.assertEqual(self.runs(), 0)
        self.assertFalse(self.state_file().exists())

    def test_subagent_only_still_checks_subagent_stops(self) -> None:
        env = {"PIANO_ANCHOR_STOP_HOOK": "subagent-only"}
        for event in ('{"agent_id": "a1"}', '{"hook_event_name": "SubagentStop", "agent_id": "a1"}'):
            self.assertEqual(self.stop(event, env)[0], 0)
        self.assertEqual(self.runs(), 1)
        self.assertTrue(self.state_file().exists())

    def test_cloud_sessions_skip_the_main_session_stop_by_default(self) -> None:
        self.assertEqual(self.stop('{"hook_event_name": "Stop"}', {"CLAUDE_CODE_REMOTE": "true"})[0], 0)
        self.assertEqual(self.runs(), 0)

    def test_cloud_sessions_still_check_subagent_stops(self) -> None:
        self.assertEqual(self.stop('{"agent_id": "a1"}', {"CLAUDE_CODE_REMOTE": "true"})[0], 0)
        self.assertEqual(self.runs(), 1)

    def test_all_turns_the_main_session_stop_back_on_in_the_cloud(self) -> None:
        env = {"CLAUDE_CODE_REMOTE": "true", "PIANO_ANCHOR_STOP_HOOK": "all"}
        self.assertEqual(self.stop('{"hook_event_name": "Stop"}', env)[0], 0)
        self.assertEqual(self.runs(), 1)

    def pre_commit(self) -> int:
        with mock.patch("sys.argv", ["stop_fastcheck.py", "pre-commit"]), mock.patch("os.getcwd", return_value=str(self.repo)):
            with mock.patch.object(Path, "cwd", return_value=self.repo), redirect_stdout(io.StringIO()):
                return stop_fastcheck.main()

    def test_pre_commit_skips_a_tree_that_already_passed(self) -> None:
        self.assertEqual(self.stop()[0], 0)
        self.assertEqual(self.pre_commit(), 0)
        self.assertEqual(self.runs(), 1)

    def test_pre_commit_pass_lets_the_stop_hook_skip(self) -> None:
        self.assertEqual(self.pre_commit(), 0)
        self.assertEqual(self.stop()[0], 0)
        self.assertEqual(self.runs(), 1)

    def test_pre_commit_reruns_after_a_change_and_blocks_on_failure(self) -> None:
        self.assertEqual(self.pre_commit(), 0)
        (self.repo / "FAIL").write_text("")
        self.assertNotEqual(self.pre_commit(), 0)
        self.assertNotEqual(self.pre_commit(), 0)
        self.assertEqual(self.runs(), 3)

    def test_running_gradle_build_skips_the_check_without_state(self) -> None:
        self.assertEqual(self.stop(build_running=True)[0], 0)
        self.assertIn("another Gradle build is running", self.stdout.getvalue())
        self.assertEqual(self.runs(), 0)
        self.assertFalse(self.state_file().exists())
        self.assertEqual(self.stop()[0], 0)
        self.assertEqual(self.runs(), 1)

    def test_detector_ignores_idle_daemons_and_our_own_tree(self) -> None:
        root = Path("/nonexistent-root")
        ps = f"{os.getpid()} java GradleWrapperMain\n77 java -cp x GradleDaemon\n"
        done = subprocess.CompletedProcess([], 0, stdout=ps)
        with mock.patch("subprocess.run", return_value=done):
            self.assertFalse(stop_fastcheck.other_build_running(root))

    def test_detector_finds_a_wrapper_client(self) -> None:
        ps = "99999991 java -classpath gradle-wrapper.jar org.gradle.wrapper.GradleWrapperMain fastCheck\n"
        with mock.patch("subprocess.run", return_value=subprocess.CompletedProcess([], 0, stdout=ps)):
            with mock.patch.object(stop_fastcheck, "own_ancestors", return_value=set()):
                with mock.patch.object(stop_fastcheck, "runs_in", return_value=True):
                    self.assertTrue(stop_fastcheck.other_build_running(self.repo))
                with mock.patch.object(stop_fastcheck, "runs_in", return_value=False):
                    self.assertFalse(stop_fastcheck.other_build_running(self.repo))

    def test_runs_in_checks_the_process_directory_where_it_can(self) -> None:
        # The test process itself works in a temp dir, never inside a fresh repo root elsewhere.
        if Path("/proc/self").exists():
            self.assertFalse(stop_fastcheck.runs_in(os.getpid(), Path("/nonexistent-root")))
            self.assertTrue(stop_fastcheck.runs_in(os.getpid(), Path(os.getcwd())))
        else:
            self.assertTrue(stop_fastcheck.runs_in(os.getpid(), Path("/nonexistent-root")))

    def runs(self) -> int:
        log = self.repo / "runs.log"
        return len(log.read_text().splitlines()) if log.exists() else 0

    def test_passing_check_is_not_rerun_until_files_change(self) -> None:
        self.assertEqual(self.stop()[0], 0)
        self.assertEqual(self.stop()[0], 0)
        self.assertEqual(self.runs(), 1)
        (self.repo / "new.txt").write_text("x")
        self.assertEqual(self.stop()[0], 0)
        self.assertEqual(self.runs(), 2)

    def test_failing_check_blocks_with_the_gradle_error(self) -> None:
        (self.repo / "FAIL").write_text("")
        code, err = self.stop()
        self.assertEqual(code, 2)
        self.assertIn("boom", err)

    def test_unchanged_failing_tree_is_reported_once(self) -> None:
        (self.repo / "FAIL").write_text("")
        self.assertEqual(self.stop()[0], 2)
        self.assertEqual(self.stop()[0], 0)
        self.assertEqual(self.stop()[0], 0)  # a later turn
        self.assertEqual(self.runs(), 1)

    def test_commit_of_a_checked_tree_is_not_rechecked(self) -> None:
        (self.repo / "new.txt").write_text("x")
        self.assertEqual(self.stop()[0], 0)
        run("git", "add", "new.txt", cwd=self.repo)
        run("git", "commit", "-q", "-m", "add", cwd=self.repo)
        self.assertEqual(self.stop()[0], 0)
        self.assertEqual(self.runs(), 1)

    def test_failure_reported_to_a_subagent_still_blocks_the_main_session(self) -> None:
        (self.repo / "FAIL").write_text("")
        subagent = '{"agent_id": "a1", "agent_type": "implementer"}'
        self.assertEqual(self.stop(subagent)[0], 2)
        self.assertEqual(self.stop(subagent)[0], 0)
        self.assertEqual(self.stop()[0], 2)

    def test_allows_stop_outside_a_git_repository(self) -> None:
        with tempfile.TemporaryDirectory() as plain:
            with mock.patch.dict(os.environ, {"CLAUDE_PROJECT_DIR": plain}):
                out = io.StringIO()
                with mock.patch("sys.stdin", io.StringIO("{}")), redirect_stdout(out):
                    self.assertEqual(stop_fastcheck.main(), 0)
        self.assertIn("no usable git repository", out.getvalue())

    def test_changed_retry_after_a_block_reruns_the_check(self) -> None:
        (self.repo / "FAIL").write_text("")
        self.assertEqual(self.stop()[0], 2)
        (self.repo / "FAIL").unlink()
        self.assertEqual(self.stop()[0], 0)
        self.assertEqual(self.runs(), 2)


class PrePushHookTest(TempRepo):
    """Uses a fake gradlew that records each run, so no real build starts."""

    ZERO = "0" * 40
    SHA = "a" * 40

    def setUp(self) -> None:
        super().setUp()
        gradlew = self.repo / "gradlew"
        gradlew.write_text("#!/bin/sh\necho \"$@\" >> runs.log\n")
        gradlew.chmod(0o755)

    def push(self, *lines: str, **env: str) -> int:
        stdin = "".join(line + "\n" for line in lines)
        base = {k: v for k, v in os.environ.items() if k not in ("CLAUDE_CODE_REMOTE", "PIANO_ANCHOR_CLOUD")}
        base.update(env)
        result = subprocess.run(
            [str(ROOT / ".githooks" / "pre-push"), "origin", "url"],
            cwd=self.repo,
            input=stdin,
            text=True,
            capture_output=True,
            env=base,
        )
        return result.returncode

    def test_skips_the_build_in_a_cloud_session(self) -> None:
        self.assertEqual(self.push(f"refs/heads/x {self.SHA} refs/heads/x {self.ZERO}", CLAUDE_CODE_REMOTE="true"), 0)
        self.assertEqual(self.builds(), [])

    def test_skips_the_build_in_a_codex_cloud_task(self) -> None:
        self.assertEqual(self.push(f"refs/heads/x {self.SHA} refs/heads/x {self.ZERO}", PIANO_ANCHOR_CLOUD="true"), 0)
        self.assertEqual(self.builds(), [])

    def test_documented_codex_setup_marks_the_cloud_and_warms_the_build(self) -> None:
        script = (ROOT / "scripts" / "codex_setup.sh").read_text()
        self.assertIn("export PIANO_ANCHOR_CLOUD=true", script)
        self.assertIn("fastCheck", script)
        self.assertIn("timeout 600 ./gradlew --console=plain -q warmDependencies", script)
        self.assertIn("timeout 1200 ./gradlew --console=plain --continue -q fastCheck", script)
        self.assertIn("scripts/codex_setup.sh", (ROOT / "docs" / "cloud-environment.md").read_text())

    def test_antigravity_environment_runs_the_shared_setup_under_home(self) -> None:
        install = json.loads((ROOT / ".agents" / "environment.json").read_text())["install"]
        self.assertIn('PIANO_ANCHOR_TOOLS="$HOME/.piano-anchor-tools"', install)
        self.assertIn("bash scripts/codex_setup.sh --refresh", install)
        self.assertIn("antigravity", queue_claim.RUNNERS)

    def test_ci_and_setup_share_the_gradle_build_cache_artifact(self) -> None:
        ci = (ROOT / ".github" / "workflows" / "ci.yml").read_text()
        setup = (ROOT / "scripts" / "codex_setup.sh").read_text()
        self.assertIn("name: gradle-build-cache", ci)
        self.assertIn("gradle-build-cache.tar", ci)
        self.assertIn("gh run download", setup)
        self.assertIn("gradle-build-cache", setup)

    def test_setup_sources_the_tools_before_bashrc_returns_for_non_interactive_shells(self) -> None:
        tools = self.repo / "tools"
        home = self.repo / "home"
        home.mkdir()
        (home / ".bashrc").write_text("case $- in\n    *i*) ;;\n      *) return;;\nesac\n")
        script = (ROOT / "scripts" / "codex_setup.sh").read_text()
        loop = script[script.index('for rc in "$HOME/.bashrc"'):]
        loop = loop[: loop.index("done\n") + len("done\n")]
        snippet = f'set -euo pipefail\ntools_dir="{tools}"\ntmp="$(mktemp -d)"\n{loop}{loop}'
        subprocess.run(["bash", "-c", snippet], check=True, env={**os.environ, "HOME": str(home)})
        lines = (home / ".bashrc").read_text().splitlines()
        self.assertEqual(lines[0], f"[ -f {tools}/activate.sh ] && . {tools}/activate.sh")
        self.assertEqual(sum(f"{tools}/activate.sh" in line for line in lines), 1)
        self.assertEqual(lines[1], "case $- in")

    def test_hooks_load_the_codex_tools_when_the_shell_skipped_bashrc(self) -> None:
        for hook in ("pre-commit", "pre-push"):
            text = (ROOT / ".githooks" / hook).read_text()
            self.assertIn('[ "${PIANO_ANCHOR_CLOUD:-}" = "true" ] && [ -f /workspace/.piano-anchor-tools/activate.sh ]', text)
            self.assertIn(". /workspace/.piano-anchor-tools/activate.sh", text)

    def builds(self) -> list[str]:
        log = self.repo / "runs.log"
        return log.read_text().splitlines() if log.exists() else []

    def test_runs_ci_build_when_pushing_a_branch(self) -> None:
        self.assertEqual(self.push(f"refs/heads/x {self.SHA} refs/heads/x {self.ZERO}"), 0)
        self.assertEqual(self.builds(), ["--quiet ciBuild"])

    def test_skips_the_build_when_every_ref_is_a_deletion(self) -> None:
        self.assertEqual(self.push(f"(delete) {self.ZERO} refs/heads/x {self.SHA}", f"(delete) {self.ZERO} refs/heads/y {self.SHA}"), 0)
        self.assertEqual(self.builds(), [])

    def test_runs_the_build_when_a_deletion_is_mixed_with_a_push(self) -> None:
        self.push(f"(delete) {self.ZERO} refs/heads/x {self.SHA}", f"refs/heads/y {self.SHA} refs/heads/y {self.ZERO}")
        self.assertEqual(self.builds(), ["--quiet ciBuild"])


class CloudSetupTest(TempRepo):
    script = str(ROOT / "scripts" / "cloud_setup.sh")

    def setup_run(self, **env: str) -> subprocess.CompletedProcess:
        base = {k: v for k, v in os.environ.items() if k != "CLAUDE_CODE_REMOTE"}
        base.update(HOME=str(self.repo), **env)
        return subprocess.run([self.script], cwd=self.repo, env=base, capture_output=True, text=True, timeout=60)

    def test_is_registered_as_a_session_start_hook(self) -> None:
        hooks = json.loads((ROOT / ".claude" / "settings.json").read_text())["hooks"]
        commands = [h["command"] for entry in hooks["SessionStart"] for h in entry["hooks"]]
        self.assertTrue(any("scripts/cloud_setup.sh" in c for c in commands))

    def test_points_git_at_the_repo_hooks_in_the_cloud(self) -> None:
        # The cloud path installs the Android SDK, too heavy for a unit test; guard the line that matters.
        self.assertIn('git -C "$ROOT" config core.hooksPath .githooks', Path(self.script).read_text())

    def test_documented_setup_script_runs_the_env_setup_mode(self) -> None:
        # The setup script lives in the cloud environment settings; the doc carries the text to paste.
        self.assertIn("scripts/cloud_setup.sh\" --env-setup", (ROOT / "docs" / "cloud-environment.md").read_text())

    def test_env_setup_stays_inside_the_snapshot_window_and_stops_daemons(self) -> None:
        # The cloud caches the setup only when it ends within about five minutes, with no process writing caches.
        text = Path(self.script).read_text()
        self.assertIn("${ENV_SETUP_BUDGET:-270}", text)
        self.assertIn('timeout "$budget" ./gradlew fastCheck', text)
        self.assertIn("./gradlew --stop", text)
        self.assertIn("./gradlew warmDependencies", text)

    def test_does_nothing_outside_the_cloud(self) -> None:
        before = (ROOT / "local.properties").read_bytes() if (ROOT / "local.properties").exists() else None
        result = self.setup_run()
        self.assertEqual(result.returncode, 0)
        self.assertEqual(result.stdout + result.stderr, "")
        self.assertFalse((self.repo / "android-sdk").exists())
        after = (ROOT / "local.properties").read_bytes() if (ROOT / "local.properties").exists() else None
        self.assertEqual(before, after)

    def test_gradle_retry_and_cloud_memory_settings_are_written_once(self) -> None:
        for _ in range(2):
            self.setup_run(CLAUDE_CODE_REMOTE="true", ANDROID_REPO_BASE="http://127.0.0.1:1")
        lines = (self.repo / ".gradle" / "gradle.properties").read_text().splitlines()
        self.assertEqual(
            lines,
            [
                "systemProp.org.gradle.internal.repository.max.retries=6",
                "systemProp.org.gradle.internal.repository.initial.backoff=2000",
                "kotlin.compiler.execution.strategy=in-process",
                "org.gradle.workers.max=2",
                "org.gradle.jvmargs=-Xmx3g -Dfile.encoding=UTF-8",
            ],
        )

    def test_writes_the_maven_mirror_init_script_idempotently_before_any_download(self) -> None:
        init = self.repo / ".gradle" / "init.d" / "cloud-maven-mirror.init.gradle.kts"
        for _ in range(2):
            self.setup_run(CLAUDE_CODE_REMOTE="true", ANDROID_REPO_BASE="http://127.0.0.1:1")
            text = init.read_text()
            self.assertIn("https://maven-central.storage-download.googleapis.com/maven2/", text)
            self.assertIn("repo.maven.apache.org", text)
            self.assertIn("repo1.maven.org", text)
            init.write_text("stale")  # the second run must overwrite it

    def test_writes_no_init_script_outside_the_cloud(self) -> None:
        self.setup_run(ANDROID_REPO_BASE="http://127.0.0.1:1")
        self.assertFalse((self.repo / ".gradle" / "init.d").exists())

    def test_finds_the_jdk_when_java_prints_a_picked_up_line_first(self) -> None:
        bin_dir = self.repo / "bin"
        bin_dir.mkdir()
        java = bin_dir / "java"
        java.write_text(
            "#!/bin/sh\necho 'Picked up JAVA_TOOL_OPTIONS: -Xmx1g' >&2\n"
            "echo 'openjdk version \"21.0.2\" 2024-01-16' >&2\n"
        )
        java.chmod(0o755)
        path = f"{bin_dir}:{os.environ['PATH']}"
        result = self.setup_run(CLAUDE_CODE_REMOTE="true", ANDROID_REPO_BASE="http://127.0.0.1:1", PATH=path)
        self.assertNotIn("no JDK", result.stdout)
        java.write_text("#!/bin/sh\necho 'openjdk version \"11.0.2\"' >&2\n")
        result = self.setup_run(CLAUDE_CODE_REMOTE="true", ANDROID_REPO_BASE="http://127.0.0.1:1", PATH=path)
        self.assertIn("no JDK >= 17", result.stdout)

    def test_reports_a_download_failure_without_blocking_the_session(self) -> None:
        result = self.setup_run(CLAUDE_CODE_REMOTE="true", ANDROID_REPO_BASE="http://127.0.0.1:1")
        self.assertEqual(result.returncode, 0)
        self.assertIn("download of http://127.0.0.1:1/", result.stdout)
        self.assertIn("fastCheck will fail", result.stdout)
        self.assertFalse((self.repo / "android-sdk" / "cmdline-tools" / "latest").exists())


FAKE_ADB = """#!/bin/sh
echo "$*" >> "$FAKE_ADB_DIR/calls.txt"
[ "$1" = "-s" ] && shift 2
case "$*" in
    get-state) echo "${FAKE_ADB_STATE:-device}" ;;
    "shell getprop ro.product.model") echo "Pixel 9" ;;
    "shell getprop"*) echo "x" ;;
    "shell dumpsys package"*) printf '    versionCode=1 minSdk=29\\r\\n    versionName=0.0.0-dev\\r\\n' ;;
    "shell dumpsys midi") echo "MIDI Manager State" ;;
    "shell pidof"*) printf '100\\r\\n' ;;
    "logcat -v threadtime")
        echo $$ > "$FAKE_ADB_DIR/logcat.pid"
        echo "11-15 10:00:00.000   100   101 I PianoAnchorMidi: device added"
        echo "11-15 10:00:00.001   200   201 D BluetoothGatt: connect"
        echo "11-15 10:00:00.002   300   301 E AndroidRuntime: FATAL EXCEPTION: main (another app)"
        echo "11-15 10:00:00.003  1000  1001 I ActivityManager: Start proc 400:app.pianoanchor/u0a1 for x"
        echo "11-15 10:00:00.004   400   400 E AndroidRuntime: FATAL EXCEPTION: main"
        exec sleep 30 ;;
    "logcat -b crash -d") echo "crash line" ;;
    "shell screenrecord"*)
        [ -n "$FAKE_SCREENRECORD_FAILS" ] && exit 1
        touch "$FAKE_ADB_DIR/recorded"
        echo $$ > "$FAKE_ADB_DIR/screenrecord.pid"
        exec sleep 30 ;;
    "shell pkill -INT screenrecord") [ -f "$FAKE_ADB_DIR/screenrecord.pid" ] && kill "$(cat "$FAKE_ADB_DIR/screenrecord.pid")" ;;
    "shell ls "*) [ -f "$FAKE_ADB_DIR/recorded" ] && printf '/sdcard/piano-anchor-capture-1.mp4\\r\\n' ;;
    "pull "*) set -- $*; touch "$3/$(basename "$2")" ;;
esac
"""


def alive(pid: int) -> bool:
    try:
        os.kill(pid, 0)
    except ProcessLookupError:
        return False
    return True


class CaptureSessionTest(unittest.TestCase):
    script = str(ROOT / "scripts" / "capture_session.sh")

    def setUp(self) -> None:
        self.tmp = tempfile.TemporaryDirectory()
        self.dir = Path(self.tmp.name)
        adb = self.dir / "adb"
        adb.write_text(FAKE_ADB)
        adb.chmod(0o755)
        self.calls = self.dir / "calls.txt"
        self.out = self.dir / "session"

    def tearDown(self) -> None:
        self.tmp.cleanup()

    def capture(self, *args: str, **env: str) -> subprocess.CompletedProcess:
        """Runs a session and presses Enter once the fake logcat has written its lines (or the script has ended)."""
        base = dict(os.environ, ADB=str(self.dir / "adb"), FAKE_ADB_DIR=str(self.dir), **env)
        command = [self.script, "-o", str(self.out), *args]
        pipes = {"stdin": subprocess.PIPE, "stdout": subprocess.PIPE, "stderr": subprocess.PIPE}
        with subprocess.Popen(command, env=base, text=True, **pipes) as process:
            log = self.out / "logcat.txt"
            for _ in range(200):
                if process.poll() is not None or (log.exists() and "FATAL EXCEPTION: main\n" in log.read_text()):
                    break
                time.sleep(0.05)
            stdout, stderr = process.communicate("\n", timeout=60)
        return subprocess.CompletedProcess(command, process.returncode, stdout, stderr)

    def test_collects_the_session_into_the_folder(self) -> None:
        result = self.capture("--no-video")
        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertEqual(
            sorted(p.name for p in self.out.iterdir()),
            ["app.txt", "crash.txt", "device.txt", "logcat.txt", "midi.txt"],
        )
        self.assertIn("BluetoothGatt", (self.out / "logcat.txt").read_text())
        device = (self.out / "device.txt").read_text()
        self.assertIn("Pixel 9", device)
        self.assertIn("versionName=0.0.0-dev", device)
        self.assertNotIn("\r", device)
        self.assertEqual((self.out / "crash.txt").read_text(), "crash line\n")

    def test_app_lines_are_the_apps_processes_and_tags(self) -> None:
        self.capture("--no-video")
        app = (self.out / "app.txt").read_text().splitlines()
        # pid 100 runs at the start, pid 400 was started during the session; pids 200 and 300 are other processes.
        self.assertEqual([line.split()[2] for line in app], ["100", "400"])

    def test_stops_logcat_when_done(self) -> None:
        self.capture("--no-video")
        self.assertFalse(alive(int((self.dir / "logcat.pid").read_text())))

    def test_clears_logcat_before_capturing(self) -> None:
        self.capture("--no-video")
        calls = self.calls.read_text().splitlines()
        self.assertLess(calls.index("logcat -c"), calls.index("logcat -v threadtime"))

    def test_passes_the_serial_to_every_adb_call(self) -> None:
        self.capture("--no-video", "-s", "R5CT")
        self.assertTrue(all(c.startswith("-s R5CT ") for c in self.calls.read_text().splitlines()))

    def test_stops_and_pulls_the_screen_recording(self) -> None:
        result = self.capture()
        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertTrue((self.out / "piano-anchor-capture-1.mp4").exists())
        self.assertFalse(alive(int((self.dir / "screenrecord.pid").read_text())))
        self.assertIn("shell rm -f /sdcard/piano-anchor-capture-1.mp4", self.calls.read_text())

    def test_gives_up_on_a_screen_recording_that_keeps_failing(self) -> None:
        base = dict(os.environ, ADB=str(self.dir / "adb"), FAKE_ADB_DIR=str(self.dir), FAKE_SCREENRECORD_FAILS="1")
        # Stdin stays open (no Enter yet), so only the give-up rule can end the loop.
        with subprocess.Popen(
            [self.script, "-o", str(self.out)], stdin=subprocess.PIPE, stderr=subprocess.PIPE, env=base, text=True
        ) as process:
            assert process.stderr is not None
            self.assertIn("keeps failing", process.stderr.readline())
            process.communicate("\n", timeout=30)
        self.assertEqual(self.calls.read_text().count("shell screenrecord"), 3)

    def test_stops_when_no_device_is_ready(self) -> None:
        result = self.capture(FAKE_ADB_STATE="unauthorized")
        self.assertEqual(result.returncode, 1)
        self.assertIn("no device ready", result.stderr)
        self.assertFalse(self.out.exists())

    def test_rejects_an_unknown_option(self) -> None:
        self.assertEqual(self.capture("--nope").returncode, 2)

    def test_writes_into_a_git_ignored_folder(self) -> None:
        self.assertIn("captures/", (ROOT / ".gitignore").read_text().splitlines())


class SettingsTest(unittest.TestCase):
    """The implementer subagent must face the same fastCheck gate as the main session; scouts must not."""

    @classmethod
    def setUpClass(cls) -> None:
        cls.hooks = json.loads((ROOT / ".claude" / "settings.json").read_text())["hooks"]

    def test_implementer_subagent_stop_runs_the_stop_hook(self) -> None:
        (entry,) = self.hooks["SubagentStop"]
        self.assertEqual(entry["hooks"], self.hooks["Stop"][0]["hooks"])
        self.assertRegex("implementer", entry["matcher"])
        self.assertNotRegex("Explore", entry["matcher"])
        self.assertNotRegex("general-purpose", entry["matcher"])

    def test_unattended_runs_may_commit_and_push_but_not_rewrite_history(self) -> None:
        # Auto mode's classifier refused `git commit` in a scheduled run; explicit rules let the loop finish.
        permissions = json.loads((ROOT / ".claude" / "settings.json").read_text())["permissions"]
        for rule in ("Bash(git add:*)", "Bash(git commit:*)", "Bash(git push -u origin:*)"):
            self.assertIn(rule, permissions["allow"])
        for rule in ("Bash(git push --force:*)", "Bash(git push -f:*)", "Bash(git push origin main:*)"):
            self.assertIn(rule, permissions["deny"])


class DocsCheckTest(TempRepo):
    def problems(self, doc: str) -> list[str]:
        (self.repo / ".gitignore").write_text("secret.properties\n")
        (self.repo / "secret.properties").write_text("")
        (self.repo / "DOC.md").write_text(doc)
        with mock.patch.object(check_docs, "ROOT", self.repo):
            return check_docs.check_references(check_docs.git("ls-files", "--others", "--exclude-standard"))

    def test_skips_ignored_paths_even_next_to_a_path_outside_the_repo(self) -> None:
        # git check-ignore aborts the whole batch on `../x`, which once made every ignored path "missing".
        self.assertEqual(self.problems("`../Research/` and `secret.properties`\n"), [])

    def test_reports_a_missing_path(self) -> None:
        self.assertEqual(self.problems("`missing.md`\n"), ["DOC.md: backticked path `missing.md` does not exist"])


class NextUpOrderTest(unittest.TestCase):
    ROADMAP = (
        "# Roadmap\n\n## Next up\nIntro [#1] text.\n\n"
        "1. **A** (spec #10): first.\n"
        "2. **B** (spec #11) [#10, #5]: depends on A and on finished #5;\n"
        "   a continuation line [#12] is not a dependency list.\n"
        "3. **C** (follow-up of #3; no spec).\n"
        "4. **D** (spec #12) [#11]: last.\n\n"
        "## Later\n1. **E** (spec #13) [#99]\n"
    )

    def test_accepts_dependencies_on_earlier_and_finished_items(self) -> None:
        self.assertEqual(check_docs.check_next_up(self.ROADMAP), [])

    def test_reports_a_dependency_on_a_later_item(self) -> None:
        roadmap = self.ROADMAP.replace("1. **A** (spec #10): first.", "1. **A** (spec #10) [#12]: first.")
        self.assertEqual(
            check_docs.check_next_up(roadmap),
            ["docs/ROADMAP.md: Next up item 1 (spec #10) depends on #12, which is item 4, not an earlier item"],
        )

    def test_reports_a_dependency_on_itself(self) -> None:
        roadmap = self.ROADMAP.replace("4. **D** (spec #12) [#11]", "4. **D** (spec #12) [#11, #12]")
        self.assertEqual(
            check_docs.check_next_up(roadmap),
            ["docs/ROADMAP.md: Next up item 4 (spec #12) depends on #12, which is item 4, not an earlier item"],
        )

    def test_reports_items_out_of_sequence(self) -> None:
        roadmap = self.ROADMAP.replace("3. **C**", "5. **C**")
        self.assertEqual(
            check_docs.check_next_up(roadmap), ["docs/ROADMAP.md: Next up item 5 should be numbered 3"]
        )

    def test_the_real_roadmap_passes(self) -> None:
        self.assertEqual(check_docs.check_next_up((ROOT / "docs" / "ROADMAP.md").read_text(encoding="utf-8")), [])


class PluginRepositoriesTest(unittest.TestCase):
    """Every build resolves plugins from Maven Central before the Plugin Portal: the portal redirects Maven Central
    artifacts to repo.maven.apache.org, which bypasses the cloud mirror in scripts/cloud_setup.sh and fails on 429."""

    def test_every_settings_file_lists_maven_central_before_the_plugin_portal(self) -> None:
        for settings in sorted(ROOT.glob("**/settings.gradle.kts")):
            if "build" in settings.relative_to(ROOT).parts[:-1]:
                continue
            text = settings.read_text(encoding="utf-8")
            block = text[text.find("pluginManagement") :] if "pluginManagement" in text else ""
            with self.subTest(settings=str(settings.relative_to(ROOT))):
                self.assertIn("mavenCentral()", block, "no pluginManagement repositories with mavenCentral()")
                self.assertLess(block.index("mavenCentral()"), block.index("gradlePluginPortal()"))


class FailureSummaryTest(unittest.TestCase):
    def test_keeps_only_what_went_wrong_sections(self) -> None:
        output = "noise\n* What went wrong:\nTask :a failed\n\n* Try:\n> help\n* What went wrong:\nTask :b failed\n"
        self.assertEqual(failure_summary(output), "Task :a failed\n\nTask :b failed")

    def test_falls_back_to_the_tail(self) -> None:
        self.assertEqual(failure_summary("x" * 10 + "end", limit=3), "end")

    def test_keeps_failed_tests_and_compiler_errors_printed_before_the_report(self) -> None:
        output = (
            "Picked up JAVA_TOOL_OPTIONS: -Dx\n"
            "...Picked up _JAVA_OPTIONS: -Dy\n"
            "Successfully generated html at file:///r/detekt.html\n"
            "e: /src/A.kt:3:1 Unresolved reference 'b'.\n"
            "ATest > fails() FAILED\n    AssertionFailedError: expected: <1> but was: <2>\n\n"
            "FAILURE: Build failed with an exception.\n\n"
            "* What went wrong:\nThere were failing tests.\n\n* Try:\n> help\n"
        )
        self.assertEqual(
            failure_summary(output),
            "There were failing tests.\n\n"
            "...e: /src/A.kt:3:1 Unresolved reference 'b'.\n"
            "ATest > fails() FAILED\n    AssertionFailedError: expected: <1> but was: <2>",
        )

    def test_keeps_the_start_of_long_details(self) -> None:
        output = "first error\n" + "x" * 50 + "\nFAILURE: Build failed.\n* What went wrong:\nboom\n* Try:\n"
        self.assertEqual(failure_summary(output, limit=20), "boom\n\nfirst error\nxx")


class ClaudeSettingsEnvTest(unittest.TestCase):
    """Claude Code sessions run Gradle quietly: a passing fastCheck otherwise prints ~1,300 task lines (~20k tokens)."""

    def test_gradle_runs_quiet_in_claude_sessions(self) -> None:
        env = json.loads((ROOT / ".claude" / "settings.json").read_text())["env"]
        self.assertIn("-Dorg.gradle.logging.level=quiet", env["GRADLE_OPTS"].split())


START = datetime(2026, 1, 1, tzinfo=timezone.utc)


class FakeGitHubClaim:
    """Models create-only paths with version-checked update and deletion on a single GitHub branch."""

    def __init__(self) -> None:
        self.files: dict[str, dict] = {}
        self.sequence = 0
        self.lock = Lock()
        self.lose_next_put = False
        self.lose_next_delete = False

    def file(self, spec: int) -> dict | None:
        return self.files.get(queue_claim.claim_path(spec))

    def request(self, method: str, endpoint: str, body: dict | None = None) -> dict | list:
        with self.lock:
            if method == "GET":
                if endpoint == queue_claim.CLAIM_LIST:
                    if not self.files:
                        raise queue_claim.ApiError(404, "missing")
                    return [{"name": path.rsplit("/", 1)[1]} for path in self.files]
                path = endpoint.split("?")[0]
                assert endpoint == f"{path}?ref={queue_claim.CLAIM_BRANCH.replace('/', '%2F')}"
                if path not in self.files:
                    raise queue_claim.ApiError(404, "missing")
                return dict(self.files[path])
            assert body is not None
            assert endpoint.startswith(queue_claim.CLAIM_DIR + "/") or endpoint == queue_claim.LEGACY_PATH
            assert body["branch"] == queue_claim.CLAIM_BRANCH
            current = self.files.get(endpoint)
            if method == "PUT" and "sha" in body:
                if current is None or body["sha"] != current["sha"]:
                    raise queue_claim.ApiError(409, "version changed")
                self.sequence += 1
                self.files[endpoint] = {"sha": str(self.sequence), "content": body["content"]}
                return {"content": dict(self.files[endpoint])}
            if method == "PUT":
                if current is not None:
                    raise queue_claim.ApiError(409, "already occupied")
                self.sequence += 1
                self.files[endpoint] = {"sha": str(self.sequence), "content": body["content"]}
                if self.lose_next_put:
                    self.lose_next_put = False
                    raise queue_claim.ApiError(None, "response lost")
                return {"content": dict(self.files[endpoint])}
            assert method == "DELETE"
            if current is None or body["sha"] != current["sha"]:
                raise queue_claim.ApiError(409, "version changed")
            del self.files[endpoint]
            if self.lose_next_delete:
                self.lose_next_delete = False
                raise queue_claim.ApiError(None, "response lost")
            return {}


SPEC = 7


class GitClaimBackendTest(unittest.TestCase):
    """`claim_request` against a real bare remote: two clones stand for two runners."""

    def git(self, cwd: Path, *args: str) -> None:
        subprocess.run(["git", *args], cwd=cwd, check=True, capture_output=True)

    def clone(self, name: str) -> Path:
        path = Path(self.scratch.name) / name
        self.git(Path(self.scratch.name), "clone", "-q", str(self.remote), name)
        return path

    def setUp(self) -> None:
        self.scratch = tempfile.TemporaryDirectory()
        self.addCleanup(self.scratch.cleanup)
        self.remote = Path(self.scratch.name) / "remote.git"
        self.git(Path(self.scratch.name), "init", "-q", "--bare", str(self.remote))
        seed = Path(self.scratch.name) / "seed"
        seed.mkdir()
        self.git(seed, "init", "-q", "-b", queue_claim.CLAIM_BRANCH)
        (seed / "README").write_text("coordination\n")
        self.git(seed, "add", "README")
        self.git(seed, "-c", "user.name=t", "-c", "user.email=t@t", "commit", "-q", "-m", "seed")
        self.git(seed, "push", "-q", str(self.remote), queue_claim.CLAIM_BRANCH)
        self.first, self.second = self.clone("first"), self.clone("second")

    def request(self, checkout: Path, *args: object) -> "dict | list":
        with mock.patch.object(queue_claim, "ROOT", checkout):
            return queue_claim.claim_request(*args)

    def test_two_runners_claim_the_same_spec_but_only_one_wins(self) -> None:
        winner = queue_claim.acquire(lambda *a: self.request(self.first, *a), "codex", SPEC)
        with self.assertRaises(queue_claim.ClaimBusy):
            queue_claim.acquire(lambda *a: self.request(self.second, *a), "claude-code", SPEC)
        queue_claim.verify(lambda *a: self.request(self.second, *a), winner, SPEC)

    def test_runners_claim_different_specs_on_the_same_branch(self) -> None:
        queue_claim.acquire(lambda *a: self.request(self.first, *a), "codex", 7)
        queue_claim.acquire(lambda *a: self.request(self.second, *a), "claude-code", 8)
        lines = queue_claim.status(lambda *a: self.request(self.first, *a))
        self.assertEqual([line.split(":")[0] for line in lines], ["Spec #7", "Spec #8"])

    def test_heartbeat_and_release_round_trip(self) -> None:
        request = lambda *a: self.request(self.first, *a)  # noqa: E731
        claim = queue_claim.acquire(request, "codex", SPEC)
        queue_claim.heartbeat(request, claim, SPEC)
        queue_claim.release(request, claim, SPEC)
        self.assertEqual(queue_claim.status(request), [])
        queue_claim.acquire(lambda *a: self.request(self.second, *a), "claude-code", SPEC)

    def test_a_stale_sha_is_a_conflict_and_a_missing_path_is_404(self) -> None:
        with self.assertRaises(queue_claim.ApiError) as missing:
            self.request(self.first, "GET", queue_claim.claim_path(SPEC) + "?ref=x")
        self.assertEqual(missing.exception.status, 404)
        with self.assertRaises(queue_claim.ApiError) as stale:
            self.request(self.first, "DELETE", queue_claim.claim_path(SPEC), {"message": "m", "sha": "0" * 40})
        self.assertEqual(stale.exception.status, 409)

    def test_an_unreachable_remote_is_unconfirmed_not_busy(self) -> None:
        self.git(self.first, "remote", "set-url", "origin", str(self.remote) + "-gone")
        with self.assertRaises(queue_claim.ApiError) as error:
            self.request(self.first, "GET", queue_claim.claim_path(SPEC))
        self.assertIsNone(error.exception.status)


class QueueClaimTest(unittest.TestCase):
    def setUp(self) -> None:
        self.github = FakeGitHubClaim()

    def acquire(self, runner: str = "codex", spec: int = SPEC, **kwargs) -> str:
        return queue_claim.acquire(self.github.request, runner, spec, **kwargs)

    def test_one_of_two_simultaneous_runners_gets_the_claim(self) -> None:
        start = Barrier(2)

        def acquire(runner: str) -> str | None:
            start.wait()
            try:
                return self.acquire(runner)
            except queue_claim.ClaimBusy:
                return None

        with ThreadPoolExecutor(max_workers=2) as pool:
            tokens = list(pool.map(acquire, ("codex", "claude-code")))
        self.assertEqual(sum(token is not None for token in tokens), 1)
        queue_claim.verify(self.github.request, next(token for token in tokens if token is not None), SPEC)

    def test_two_runners_claim_two_different_specs_at_once(self) -> None:
        start = Barrier(2)

        def acquire(args: tuple[str, int]) -> str:
            start.wait()
            return self.acquire(*args)

        with ThreadPoolExecutor(max_workers=2) as pool:
            first, second = pool.map(acquire, (("codex", 7), ("claude-code", 8)))
        queue_claim.verify(self.github.request, first, 7)
        queue_claim.verify(self.github.request, second, 8)

    def test_second_acquire_of_the_same_spec_is_busy(self) -> None:
        self.acquire("codex")
        with self.assertRaises(queue_claim.ClaimBusy):
            self.acquire("claude-code")
        self.acquire("claude-code", spec=8)

    def test_claim_records_its_spec(self) -> None:
        self.acquire()
        claim = json.loads(base64.b64decode(self.github.file(SPEC)["content"]))
        self.assertEqual(claim["spec"], SPEC)

    def test_a_token_does_not_open_another_spec(self) -> None:
        token = self.acquire(spec=7)
        with self.assertRaises(queue_claim.ClaimError):
            queue_claim.verify(self.github.request, token, 8)

    def test_old_owner_cannot_release_a_replacement_claim(self) -> None:
        old = self.acquire("codex")
        queue_claim.release(self.github.request, old, SPEC)
        new = self.acquire("claude-code")
        with self.assertRaises(queue_claim.ClaimBusy):
            queue_claim.release(self.github.request, old, SPEC)
        queue_claim.verify(self.github.request, new, SPEC)

    def test_wrong_owner_cannot_verify_or_release(self) -> None:
        token = self.acquire("codex")
        for operation in (queue_claim.verify, queue_claim.release):
            with self.assertRaises(queue_claim.ClaimBusy):
                operation(self.github.request, "wrong", SPEC)
        queue_claim.verify(self.github.request, token, SPEC)

    def test_recovers_own_claim_when_create_response_is_lost(self) -> None:
        self.github.lose_next_put = True
        token = self.acquire("codex")
        queue_claim.verify(self.github.request, token, SPEC)

    def test_recovers_when_delete_response_is_lost(self) -> None:
        token = self.acquire("codex")
        self.github.lose_next_delete = True
        queue_claim.release(self.github.request, token, SPEC)
        self.assertIsNone(self.github.file(SPEC))

    def test_fails_closed_when_github_is_unavailable(self) -> None:
        def unavailable(method: str, endpoint: str, body: dict | None = None) -> dict:
            raise queue_claim.ApiError(None, "network unavailable")

        with self.assertRaises(queue_claim.ApiError):
            queue_claim.acquire(unavailable, "codex", SPEC)
        with self.assertRaises(queue_claim.ApiError):
            queue_claim.verify(unavailable, "token", SPEC)

    def held(self, started_at: str, spec: int = SPEC) -> None:
        claim = {"runner": "codex", "spec": spec, "claim_id": "old", "started_at": started_at}
        content = base64.b64encode(json.dumps(claim).encode()).decode()
        self.github.files[queue_claim.claim_path(spec)] = {"sha": "1", "content": content}

    def test_claim_file_with_the_old_token_key_is_still_read(self) -> None:
        claim = {"runner": "codex", "spec": SPEC, "token": "old", "started_at": START.isoformat()}
        content = base64.b64encode(json.dumps(claim).encode()).decode()
        self.github.files[queue_claim.claim_path(SPEC)] = {"sha": "1", "content": content}
        queue_claim.verify(self.github.request, "old", SPEC)
        queue_claim.heartbeat(self.github.request, "old", SPEC, now=lambda: START)
        written = json.loads(base64.b64decode(self.github.file(SPEC)["content"]))
        self.assertEqual(written["claim_id"], "old")
        self.assertNotIn("token", written)

    def test_recent_claim_is_not_taken_over(self) -> None:
        self.held(START.isoformat())
        with self.assertRaises(queue_claim.ClaimBusy):
            self.acquire("claude-code", now=lambda: START + timedelta(minutes=89))
        queue_claim.verify(self.github.request, "old", SPEC)

    def test_stale_claim_is_taken_over_and_its_owner_stops(self) -> None:
        self.held(START.isoformat())
        new = self.acquire("claude-code", now=lambda: START + timedelta(minutes=91))
        queue_claim.verify(self.github.request, new, SPEC)
        for operation in (queue_claim.verify, queue_claim.heartbeat, queue_claim.release):
            with self.assertRaises(queue_claim.ClaimBusy):
                operation(self.github.request, "old", SPEC)

    def test_heartbeat_keeps_a_long_claim_fresh(self) -> None:
        token = self.acquire("codex", now=lambda: START)
        queue_claim.heartbeat(self.github.request, token, SPEC, now=lambda: START + timedelta(minutes=80))
        with self.assertRaises(queue_claim.ClaimBusy):
            self.acquire("claude-code", now=lambda: START + timedelta(minutes=160))
        queue_claim.verify(self.github.request, token, SPEC)

    def test_unreadable_time_counts_as_stale(self) -> None:
        self.held("not a time")
        new = self.acquire("claude-code")
        queue_claim.verify(self.github.request, new, SPEC)

    def test_one_of_two_runners_takes_over_a_stale_claim(self) -> None:
        self.held(START.isoformat())
        start = Barrier(2)

        def acquire(runner: str) -> str | None:
            start.wait()
            try:
                return self.acquire(runner, now=lambda: START + timedelta(hours=3))
            except queue_claim.ClaimBusy:
                return None

        with ThreadPoolExecutor(max_workers=2) as pool:
            tokens = list(pool.map(acquire, ("codex", "claude-code")))
        self.assertEqual(sum(token is not None for token in tokens), 1)
        queue_claim.verify(self.github.request, next(token for token in tokens if token is not None), SPEC)

    def test_release_is_conditioned_on_the_version_just_verified(self) -> None:
        old = self.acquire("codex")
        new = ""

        def replace_before_delete(method: str, endpoint: str, body: dict | None = None) -> dict:
            nonlocal new
            if method == "DELETE":
                queue_claim.release(self.github.request, old, SPEC)
                new = self.acquire("claude-code")
            return self.github.request(method, endpoint, body)

        queue_claim.release(replace_before_delete, old, SPEC)
        queue_claim.verify(self.github.request, new, SPEC)

    def test_status_lists_every_claim_and_flags_stale_ones(self) -> None:
        self.assertEqual(queue_claim.status(self.github.request), [])
        self.held(START.isoformat(), spec=9)
        self.held((START + timedelta(hours=2)).isoformat(), spec=3)
        lines = queue_claim.status(self.github.request, now=lambda: START + timedelta(hours=3))
        self.assertEqual(len(lines), 2)
        self.assertTrue(lines[0].startswith("Spec #3: codex, started"))
        self.assertNotIn("stale", lines[0])
        self.assertTrue(lines[1].startswith("Spec #9: codex") and "stale" in lines[1])


ROADMAP = """# Roadmap

## Next up
Intro line.
1. **A** (spec #10): done long ago, still listed.
2. **B** (spec #11) [#10]: depends on a closed spec.
3. **C** (spec #12) [#13]: depends on an open spec.
4. **D** (spec #14): busy.
5. **E** (spec #15): needs the owner.
6. **F** (spec #16): not ready.
7. **G** (spec #17): has an open PR.
8. **H** (spec #18): free.

## Owner device checks
"""


def issue(state: str = "OPEN", *labels: str, reason: str | None = None) -> dict:
    return {"state": state, "reason": reason or ("COMPLETED" if state == "CLOSED" else None), "labels": set(labels)}


ISSUES = {
    10: issue("CLOSED", "spec", "ready"),
    11: issue("OPEN", "spec", "ready"),
    12: issue("OPEN", "spec", "ready"),
    13: issue("OPEN", "spec", "ready"),
    14: issue("OPEN", "spec", "ready"),
    15: issue("OPEN", "spec", "ready", "needs-owner"),
    16: issue("OPEN", "spec"),
    17: issue("OPEN", "spec", "ready"),
    18: issue("OPEN", "spec", "ready"),
}


def pr(number: int, closes: int, mergeable: str = "MERGEABLE", *conclusions: str) -> dict:
    return {
        "number": number,
        "closingIssuesReferences": [{"number": closes}],
        "mergeable": mergeable,
        "statusCheckRollup": [{"conclusion": c} if c else {"status": "IN_PROGRESS"} for c in conclusions],
    }


PRS = [pr(90, 17, "MERGEABLE", "SUCCESS"), {"number": 91, "closingIssuesReferences": [], "mergeable": "UNKNOWN"}]


class QueueNextTest(unittest.TestCase):
    def setUp(self) -> None:
        self.github = FakeGitHubClaim()
        self.asked: list[list[int]] = []

    def lookup(self, issues: dict = ISSUES, prs: list[dict] = PRS) -> queue_claim.Lookup:
        def look(numbers: list[int]) -> tuple[dict, list[dict]]:
            self.asked.append(numbers)
            return {n: v for n, v in issues.items() if n in numbers}, prs

        return look

    def pick(self, roadmap: str = ROADMAP, **kwargs) -> tuple[tuple | None, list[str]]:
        return queue_claim.next_claim(self.github.request, self.lookup(**kwargs), "codex", roadmap)

    def test_claims_the_first_claimable_item_and_says_why_it_skipped_the_others(self) -> None:
        queue_claim.acquire(self.github.request, "claude-code", 11)
        claimed, skipped = self.pick()
        self.assertEqual(claimed[0], 14)
        self.assertEqual(
            skipped,
            [
                "Skipped spec #10: its spec issue is not open.",
                "Skipped spec #11: another runner holds its claim.",
                "Skipped spec #12: a dependency is not implemented yet (#13).",
            ],
        )

    def test_skips_each_unclaimable_kind_and_claims_the_free_item(self) -> None:
        claimed, skipped = self.pick()
        self.assertEqual(claimed[0], 11)  # depends only on closed #10
        self.assertEqual(len(claimed), 2)
        queue_claim.verify(self.github.request, claimed[1], 11)
        self.assertEqual(skipped, ["Skipped spec #10: its spec issue is not open."])

    def test_skips_open_dependency_needs_owner_not_ready_open_pr_and_busy_specs(self) -> None:
        roadmap = ROADMAP.replace("2. **B** (spec #11) [#10]: depends on a closed spec.\n", "")
        queue_claim.acquire(self.github.request, "claude-code", 14)
        claimed, skipped = self.pick(roadmap)
        self.assertEqual(claimed[0], 18)
        self.assertEqual(
            skipped,
            [
                "Skipped spec #10: its spec issue is not open.",
                "Skipped spec #12: a dependency is not implemented yet (#13).",
                "Skipped spec #14: another runner holds its claim.",
                "Skipped spec #15: its spec is labelled needs-owner.",
                "Skipped spec #16: its spec is not labelled ready.",
                "Skipped spec #17: an open pull request is on its way.",
            ],
        )

    def test_two_runners_get_two_different_specs(self) -> None:
        first, _ = self.pick()
        second, _ = queue_claim.next_claim(self.github.request, self.lookup(), "claude-code", ROADMAP)
        self.assertEqual((first[0], second[0]), (11, 14))

    def test_nothing_claimable_returns_none(self) -> None:
        claimed, skipped = self.pick(issues={10: issue("CLOSED", "spec", "ready")})
        self.assertIsNone(claimed)
        self.assertEqual(len(skipped), 8)
        self.assertIn("Skipped spec #11: its spec issue was not found.", skipped)

    def test_an_item_without_a_spec_is_skipped(self) -> None:
        claimed, skipped = self.pick("## Next up\n1. **X**: no spec yet.\n")
        self.assertIsNone(claimed)
        self.assertEqual(len(skipped), 1)

    def test_prune_lists_lines_of_closed_specs_of_any_reason(self) -> None:
        issues = {**ISSUES, 14: issue("CLOSED", "spec", reason="NOT_PLANNED")}
        self.assertEqual(
            queue_claim.prune(self.lookup(issues), ROADMAP),
            [
                "1. **A** (spec #10): done long ago, still listed.",
                "4. **D** (spec #14): busy.",
            ],
        )

    def test_looks_up_only_the_specs_and_dependencies_of_the_items(self) -> None:
        self.pick()
        self.assertEqual(self.asked[0], [10, 11, 12, 13, 14, 15, 16, 17, 18])

    def test_a_pr_with_failing_checks_is_claimable_and_reported(self) -> None:
        for broken in (pr(90, 17, "MERGEABLE", "SUCCESS", "FAILURE"), pr(90, 17, "CONFLICTING", "SUCCESS")):
            self.github.files.clear()
            claimed, _ = self.pick(prs=[broken])
            self.assertEqual(claimed[0], 11)
            roadmap = "## Next up\n1. **G** (spec #17): has a PR.\n"
            claimed, _ = self.pick(roadmap, prs=[broken])
            self.assertEqual((claimed[0], claimed[2]), (17, 90))
            self.assertEqual(len(claimed), 3)

    def test_a_pr_awaiting_review_is_not_claimable_even_with_red_ci(self) -> None:
        roadmap = "## Next up\n1. **G** (spec #17): has a PR.\n"
        for state, check in (("MERGEABLE", "FAILURE"), ("CONFLICTING", "SUCCESS")):
            broken = {**pr(90, 17, state, check), "labels": [{"name": "awaiting-review"}]}
            claimed, skipped = self.pick(roadmap, prs=[broken])
            self.assertIsNone(claimed)
            self.assertEqual(skipped, ["Skipped spec #17: its PR is awaiting review."])

    def test_failed_status_context_cancelled_and_timed_out_checks_count(self) -> None:
        for check in ({"state": "FAILURE"}, {"conclusion": "CANCELLED"}, {"conclusion": "TIMED_OUT"}, {"conclusion": "ACTION_REQUIRED"}):
            self.assertTrue(queue_claim.needs_attention({"statusCheckRollup": [check]}))
        self.assertFalse(queue_claim.needs_attention({"statusCheckRollup": [{"status": "IN_PROGRESS"}, {"conclusion": "SKIPPED"}]}))
        self.assertFalse(queue_claim.needs_attention({"mergeable": "UNKNOWN"}))

    def test_a_pending_pr_keeps_its_spec_with_its_own_session(self) -> None:
        roadmap = "## Next up\n1. **G** (spec #17): has a PR.\n"
        claimed, skipped = self.pick(roadmap, prs=[pr(90, 17, "MERGEABLE", None)])
        self.assertIsNone(claimed)
        self.assertEqual(skipped, ["Skipped spec #17: an open pull request is on its way."])

    def test_a_dependency_closed_as_not_planned_is_not_implemented(self) -> None:
        issues = {**ISSUES, 10: issue("CLOSED", "spec", reason="NOT_PLANNED")}
        claimed, skipped = self.pick(issues=issues)
        self.assertEqual(claimed[0], 14)
        self.assertIn("Skipped spec #11: a dependency is not implemented yet (#10).", skipped)

    def test_a_missing_dependency_is_not_implemented(self) -> None:
        claimed, skipped = self.pick("## Next up\n1. **B** (spec #11) [#99]: x.\n")
        self.assertIsNone(claimed)
        self.assertEqual(skipped, ["Skipped spec #11: dependency #99 was not found."])

    def test_a_spec_that_stopped_being_claimable_is_released_and_skipped(self) -> None:
        calls = 0

        def changing(numbers: list[int]) -> tuple[dict, list[dict]]:
            nonlocal calls
            calls += 1
            issues, prs = self.lookup()(numbers)
            if calls == 2:  # the recheck after claiming spec 11
                prs = [pr(95, 11, "MERGEABLE", "SUCCESS")]
            return issues, prs

        claimed, skipped = queue_claim.next_claim(self.github.request, changing, "codex", ROADMAP)
        self.assertEqual(claimed[0], 14)
        self.assertIsNone(self.github.file(11))
        self.assertIn("Skipped spec #11: an open pull request is on its way after claiming.", skipped)

    def test_an_unreadable_claim_skips_that_spec_only(self) -> None:
        self.github.files[queue_claim.claim_path(11)] = {"sha": "1", "content": base64.b64encode(b"nonsense").decode()}
        claimed, skipped = self.pick()
        self.assertEqual(claimed[0], 14)
        self.assertTrue(any(line.startswith("Skipped spec #11: its claim could not be read or taken") for line in skipped))

    def test_status_reports_an_unreadable_claim_and_keeps_going(self) -> None:
        self.github.files[queue_claim.claim_path(2)] = {"sha": "1", "content": base64.b64encode(b"nonsense").decode()}
        queue_claim.acquire(self.github.request, "codex", 3)
        lines = queue_claim.status(self.github.request)
        self.assertTrue(lines[0].startswith("Spec #2: unreadable claim"))
        self.assertTrue(lines[1].startswith("Spec #3: codex"))

    def test_the_old_global_claim_blocks_acquire_and_next(self) -> None:
        self.github.files[queue_claim.LEGACY_PATH] = {"sha": "1", "content": ""}
        with self.assertRaises(queue_claim.ClaimBusy):
            queue_claim.acquire(self.github.request, "codex", 11)
        with self.assertRaises(queue_claim.ClaimBusy):
            self.pick()
        with self.assertRaises(queue_claim.ClaimBusy):
            queue_claim.acquire(self.github.request, "codex", "roadmap")

    def test_the_roadmap_claim_is_exclusive_listed_and_releasable(self) -> None:
        token = queue_claim.acquire(self.github.request, "codex", "roadmap")
        with self.assertRaises(queue_claim.ClaimBusy):
            queue_claim.acquire(self.github.request, "claude-code", "roadmap")
        self.assertTrue(queue_claim.status(self.github.request)[0].startswith("Roadmap cleanup: codex"))
        queue_claim.release(self.github.request, token, "roadmap")
        queue_claim.acquire(self.github.request, "claude-code", "roadmap")

    def test_cli_roadmap_commands(self) -> None:
        out = io.StringIO()
        with mock.patch.object(queue_claim, "claim_request", self.github.request), redirect_stdout(out):
            with mock.patch.object(sys, "argv", ["queue_claim", "acquire-roadmap", "codex"]):
                self.assertEqual(queue_claim.main(), 0)
            token = out.getvalue().strip()
            with mock.patch.object(sys, "argv", ["queue_claim", "release-roadmap", token]):
                self.assertEqual(queue_claim.main(), 0)
        self.assertEqual(self.github.files, {})

    def test_cli_next_prints_spec_and_token_and_reads_origin_main(self) -> None:
        out = io.StringIO()
        with mock.patch.object(queue_claim, "github_lookup", self.lookup()), mock.patch.object(
            queue_claim, "claim_request", self.github.request
        ), mock.patch.object(queue_claim, "read_roadmap", lambda: ROADMAP), mock.patch.object(
            sys, "argv", ["queue_claim", "next", "codex"]
        ), mock.patch.object(sys, "stderr", io.StringIO()), redirect_stdout(out):
            self.assertEqual(queue_claim.main(), 0)
        spec, token = out.getvalue().split()
        queue_claim.verify(self.github.request, token, int(spec))

    def test_cli_exits_3_when_nothing_is_claimable(self) -> None:
        with mock.patch.object(queue_claim, "github_lookup", self.lookup(issues={})), mock.patch.object(
            queue_claim, "claim_request", self.github.request
        ), mock.patch.object(queue_claim, "read_roadmap", lambda: ROADMAP), mock.patch.object(
            sys, "argv", ["queue_claim", "next", "codex"]
        ), mock.patch.object(sys, "stderr", io.StringIO()):
            self.assertEqual(queue_claim.main(), 3)

    def test_read_roadmap_fetches_then_shows_origin_main(self) -> None:
        done = subprocess.CompletedProcess([], 0, stdout="ROADMAP", stderr="")
        with mock.patch.object(subprocess, "run", return_value=done) as run:
            self.assertEqual(queue_claim.read_roadmap(), "ROADMAP")
        self.assertEqual(
            [call.args[0] for call in run.call_args_list],
            [["git", "fetch", "-q", "origin", "main"], ["git", "show", "origin/main:docs/ROADMAP.md"]],
        )

    def fake_rest(self, routes: dict) -> tuple[list[str], object]:
        calls: list[str] = []

        def request(method: str, path: str, body: dict | None = None) -> object:
            calls.append(path)
            for prefix, answer in routes.items():
                if path.startswith(prefix):
                    if isinstance(answer, Exception):
                        raise answer
                    return answer
            raise queue_claim.ApiError(404, "not found")

        return calls, request

    def test_github_lookup_reads_issues_and_linked_prs_over_rest_only(self) -> None:
        api = queue_claim.REPO_API
        calls, request = self.fake_rest({
            f"{api}/issues/10": {"number": 10, "state": "closed", "state_reason": "completed", "labels": [{"name": "spec"}]},
            f"{api}/issues/12": {"number": 12, "state": "open", "state_reason": None, "labels": [], "pull_request": {}},
            f"{api}/pulls?": [
                {"number": 90, "body": "Adds it.\n\nCloses #10", "head": {"sha": "abc"}, "labels": [{"name": "awaiting-review"}]},
                {"number": 91, "body": "Fixes #99", "head": {"sha": "def"}, "labels": []},
                {"number": 92, "body": None, "head": {"sha": "ghi"}, "labels": []},
            ],
            f"{api}/pulls/90": {"mergeable": False, "mergeable_state": "dirty"},
            f"{api}/commits/abc/check-runs": {"check_runs": [{"conclusion": "failure"}, {"conclusion": None}]},
            f"{api}/commits/abc/status": {"statuses": [{"state": "success"}]},
        })
        with mock.patch.object(queue_claim, "github_request", request):
            issues, prs = queue_claim.github_lookup([10, 11, 12])
        self.assertEqual(issues, {10: {"state": "CLOSED", "reason": "COMPLETED", "labels": {"spec"}}})
        self.assertEqual(prs, [{
            "number": 90,
            "closingIssuesReferences": [{"number": 10}],
            "mergeable": "CONFLICTING",
            "statusCheckRollup": [{"conclusion": "FAILURE"}, {"conclusion": None}, {"state": "SUCCESS"}],
            "labels": [{"name": "awaiting-review"}],
        }])
        self.assertTrue(queue_claim.needs_attention(prs[0]))
        self.assertFalse(any("graphql" in path for path in calls))

    def test_closing_reference_matches_github_keywords_only(self) -> None:
        body = "Closes #1, fixes: kaushikvapiwala/Piano-Anchor#2, Resolved #3. See #4; other/repo#5; prefixes #6"
        self.assertEqual(queue_claim.CLOSING_REFERENCE.findall(body), ["1", "2", "3"])

    def test_github_lookup_pages_through_open_pulls(self) -> None:
        pull = {"number": 1, "body": "", "head": {"sha": "s"}, "labels": []}
        pages = [[pull] * queue_claim.PAGE_SIZE, [pull]]

        def request(method: str, path: str, body: dict | None = None) -> object:
            return pages.pop(0)

        with mock.patch.object(queue_claim, "github_request", request):
            self.assertEqual(queue_claim.github_lookup([]), ({}, []))
        self.assertEqual(pages, [])

    def test_github_lookup_reports_unreadable_or_failed_reads(self) -> None:
        api = queue_claim.REPO_API
        for routes in (
            {f"{api}/issues/10": {"state": None, "labels": []}},
            {f"{api}/issues/10": queue_claim.ApiError(500, "boom")},
            {f"{api}/pulls?": {"message": "odd"}},
        ):
            with self.subTest(routes=routes), mock.patch.object(
                queue_claim, "github_request", self.fake_rest(routes)[1]
            ), self.assertRaises(queue_claim.ClaimError):
                queue_claim.github_lookup([10])


if __name__ == "__main__":
    unittest.main()
