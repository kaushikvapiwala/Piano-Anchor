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
`--env-setup` installs the SDK, writes the Gradle mirror, retry and memory settings, runs `fastCheck` until
`ENV_SETUP_BUDGET` seconds (default 270) have passed, then `warmDependencies` with the time left (skipped under
30 seconds), and stops every daemon. Every task that finished is in the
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

`scripts/codex_setup.sh` does the whole Codex setup: JDK 25, the Android SDK and the Gradle distribution under
`/workspace/.piano-anchor-tools` (all checksum-verified), an `activate.sh` there that sets `JAVA_HOME`,
`ANDROID_HOME`, `GRADLE_USER_HOME` and `PIANO_ANCHOR_CLOUD=true` and rewrites the Gradle user properties
(`org.gradle.workers.max=2`, `kotlin.compiler.execution.strategy=in-process`,
`org.gradle.jvmargs=-Xmx3g -Dfile.encoding=UTF-8`, trust store and proxy), a line in `~/.bashrc` and
`~/.profile` that sources `activate.sh` for later shells, `installGitHooks`, then `warmDependencies` and a timed
`fastCheck` warm-up. Set in the Codex environment:

- Setup script: `bash scripts/codex_setup.sh   # v1`. After a merged change to the script, a dependency or a
  toolchain upgrade, bump the comment number so Codex rebuilds the cached container.
- Maintenance script (runs on a cached container): `bash scripts/codex_setup.sh --refresh`. It rewrites
  `activate.sh`, ensures the shell lines, installs the git hooks and re-runs `warmDependencies` (quick when cached);
  it skips the `fastCheck` warm-up.
- Environment variables: `PIANO_ANCHOR_CLOUD=true` (pre-push then skips `ciBuild`, which CI runs) and `GH_TOKEN`.
  Also set the paths `activate.sh` exports, since a shell that reads neither `~/.bashrc` nor `~/.profile` misses it
  (the git hooks source `activate.sh` themselves when `PIANO_ANCHOR_CLOUD=true`, but other commands do not):
  `JAVA_HOME=/workspace/.piano-anchor-tools/jdk-25`, `ANDROID_HOME=/workspace/.piano-anchor-tools/android-sdk`,
  `ANDROID_USER_HOME=/workspace/.piano-anchor-tools/android-user` and
  `GRADLE_USER_HOME=/workspace/.piano-anchor-tools/gradle-home`.

The Kotlin daemon fails writing under a read-only `~/.local/share/kotlin`, and four Robolectric workers exhausted
8 GiB, hence the in-process compiler and two workers. Test tasks set no `maxParallelForks` or `maxHeapSize`, so each
worker runs one test JVM and the worker cap alone bounds memory.

## After an interrupted build

A cancelled or timed-out build can leave orphaned Gradle and test JVMs that hold memory. Free them before the next
build:

```bash
./gradlew --stop
pkill -f GradleWorkerMain
```
