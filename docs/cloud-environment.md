# Cloud environment for Claude Code sessions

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
