# Cloud environment for Claude Code and Codex

Claude Code cloud sessions start on a fresh machine. Without a cached environment, every session downloads the
Android SDK, JDK 25 and about 1.3 GB of Gradle dependencies, then compiles everything and runs every test before
its first useful `fastCheck`. The cloud keeps a snapshot of what an environment's **setup script** installs and
reuses it for about seven days, but only when the script ends within about five minutes. The `SessionStart` hook
(`scripts/cloud_setup.sh` without arguments) is not cached, so it only checks and fills gaps.

## Set it up (once, by the owner)

In Claude Code on the web, open the environment the Piano Anchor sessions and scheduled tasks use, and set its
setup script to:

```bash
#!/bin/bash
# Piano Anchor: Android SDK, JDK 25, Gradle dependencies and build cache, kept in the environment snapshot.
dir="$(mktemp -d)"
git clone -q --depth 1 https://github.com/kaushikvapiwala/Piano-Anchor "$dir/Piano-Anchor" &&
  "$dir/Piano-Anchor/scripts/cloud_setup.sh" --env-setup
rm -rf "$dir"
exit 0
```

The script clones `main` itself, so it does not depend on where or whether the session's checkout exists yet.
`--env-setup` installs the SDK, writes the Gradle mirror and retry settings, then runs `fastCheck` until
`ENV_SETUP_BUDGET` seconds (default 270) have passed, and stops every daemon. Every task that finished is in the
Gradle build cache, so a session's first build reuses it for modules that have not changed since.

## GitHub access

Set `GH_TOKEN` as an environment variable in both the Claude Code and the Codex cloud environment: a
fine-grained personal access token limited to this repository, with read and write on contents, pull requests and
issues. Never commit it. If `gh auth status` fails, Claude falls back to the GitHub MCP tools; Codex stops with
`NEXT_TASK_STATUS: error — no GitHub auth`.

## Keeping it fresh

- The snapshot is rebuilt when the setup script or the allowed network hosts change, and after about seven days.
  Builds still work against an older snapshot; only modules changed since then rebuild.
- After a dependency or toolchain upgrade lands on `main`, edit the setup script (a comment line is enough) to
  rebuild the snapshot sooner.
- Use the same environment for scheduled tasks: each task picks its environment under "Cloud environment".

## Codex cloud

The Codex environment's own setup script installs JDK 25, the Android SDK and the Gradle distribution under
`/workspace/.piano-anchor-tools` (checksum-verified, with the proxy and `org.gradle.workers.max=4` written by
`activate.sh`), and runs `installGitHooks`. Keep that script; `cloud_setup.sh` is for Claude Code machines.
Codex caches the container after setup, so add two things to it:

1. Mark the machine as a cloud machine, so pre-push skips `ciBuild` (CI runs it on every PR). Add the line to the
   `activate.sh` heredoc, and also set `PIANO_ANCHOR_CLOUD=true` as an environment variable in the Codex
   environment, since `git push` may run in a shell that did not source `activate.sh`:

   ```bash
   export PIANO_ANCHOR_CLOUD=true
   ```

2. Warm the Gradle dependencies and build cache at the end, after `installGitHooks`. Otherwise every task
   downloads about 1.3 GB of dependencies and compiles every module before its first useful `fastCheck`, and
   fails if the agent phase has no internet access:

   ```bash
   # Warm dependencies (Robolectric's Android jar too) and the build cache; the cached container keeps them.
   timeout 1200 ./gradlew --console=plain --continue -q fastCheck ||
     echo "warm-up stopped or failed; the build cache keeps what finished"
   ./gradlew --stop
   ```

   Lower the timeout if setup hits Codex's own limit. Edit the script (a comment is enough) after a dependency
   or toolchain upgrade lands on `main`, so Codex rebuilds the cached container.
