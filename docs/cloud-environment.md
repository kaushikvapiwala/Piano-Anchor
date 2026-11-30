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

## Keeping it fresh

- The snapshot is rebuilt when the setup script or the allowed network hosts change, and after about seven days.
  Builds still work against an older snapshot; only modules changed since then rebuild.
- After a dependency or toolchain upgrade lands on `main`, edit the setup script (a comment line is enough) to
  rebuild the snapshot sooner.
- Use the same environment for scheduled tasks: each task picks its environment under "Cloud environment".

## Codex cloud

Codex cloud tasks have the same cold start: a fresh container with no Android SDK, JDK 25 or Gradle caches.
Codex runs the environment's setup script inside the checkout and caches the resulting container, so the same
`--env-setup` mode applies. Codex runs no Claude Code hooks; the git hooks still apply.

In Codex, open the environment the Piano Anchor tasks use and set:

- **Environment variable** `PIANO_ANCHOR_CLOUD=true`. Pre-push then skips `ciBuild`, as in Claude cloud sessions,
  because CI runs it on every PR. Pre-commit still runs `fastCheck`, skipping a tree that already passed.
- **Setup script**:

  ```bash
  ENV_SETUP_BUDGET=900 ./scripts/cloud_setup.sh --env-setup
  ```

  The budget is longer than Claude's because a Codex task's agent phase may have no internet access: every
  dependency, the JDK and the Robolectric jar must be in the container before it starts. Lower it if setup hits
  Codex's own time limit; the build cache keeps whatever finished.
- **Agent internet access**: allow at least Maven Central (or its Google mirror), `dl.google.com` and the
  Gradle plugin portal, or a dependency change on `main` fails offline until the container is rebuilt.

Codex rebuilds the cached container when the setup script or environment settings change, so edit the script
(a comment is enough) after a dependency or toolchain upgrade lands on `main`.
