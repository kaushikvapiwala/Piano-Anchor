#!/usr/bin/env bash
# Codex and Antigravity cloud environment for Piano Anchor (docs/cloud-environment.md): JDK 25, Android SDK and the
# Gradle distribution under the tools directory (all checksum-verified), Gradle settings for a small cloud machine,
# git hooks and a warm Gradle cache. The tools directory is PIANO_ANCHOR_TOOLS, by default
# /workspace/.piano-anchor-tools (Codex); Antigravity's .agents/environment.json points it under $HOME.
#   bash scripts/codex_setup.sh            # v1: the environment's setup script (bump this number to rebuild the cache)
#   bash scripts/codex_setup.sh --refresh  # the maintenance script on a cached container: settings, hooks, dependencies
set -euo pipefail

MODE=setup
if [ "${1:-}" = "--refresh" ]; then MODE=refresh; fi

repo="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
tools_dir="${PIANO_ANCHOR_TOOLS:-/workspace/.piano-anchor-tools}"
mkdir -p "$tools_dir"
tools_dir="$(cd "$tools_dir" && pwd)"
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
cd "$repo"

if [ ! -x "$tools_dir/jdk-25/bin/java" ]; then
    jdk=https://github.com/adoptium/temurin25-binaries/releases/download/jdk-25.0.5.1%2B2/OpenJDK25U-jdk_x64_linux_hotspot_25.0.5.1_2.tar.gz
    curl -fsSL "$jdk.sha256.txt" -o "$tmp/jdk.sha256"
    curl -fsSL "$jdk" -o "$tmp/jdk.tar.gz"
    printf '%s  %s\n' "$(awk 'NR == 1 {print $1}' "$tmp/jdk.sha256")" "$tmp/jdk.tar.gz" | sha256sum -c -
    mkdir -p "$tools_dir/jdk-25"
    tar xzf "$tmp/jdk.tar.gz" -C "$tools_dir/jdk-25" --strip-components=1
fi

# The git hooks source activate.sh with /bin/sh, which has no BASH_SOURCE, so the paths are written in.
cat > "$tools_dir/activate.sh" <<ACTIVATE
export PIANO_ANCHOR_CLOUD=true
export PIANO_ANCHOR_TOOLS=$tools_dir
export JAVA_HOME=$tools_dir/jdk-25
export ANDROID_HOME=$tools_dir/android-sdk
export ANDROID_USER_HOME=$tools_dir/android-user
export GRADLE_USER_HOME=$tools_dir/gradle-home
ACTIVATE
cat >> "$tools_dir/activate.sh" <<'ACTIVATE'
export PATH="$JAVA_HOME/bin:$PATH"
python3 - <<'PY'
import os
from pathlib import Path
from urllib.parse import urlsplit

props = [
    "org.gradle.workers.max=2",
    "kotlin.compiler.execution.strategy=in-process",
    "org.gradle.jvmargs=-Xmx3g -Dfile.encoding=UTF-8",
    "systemProp.javax.net.ssl.trustStore=/etc/ssl/certs/java/cacerts",
    "systemProp.org.gradle.internal.repository.max.retries=6",
    "systemProp.org.gradle.internal.repository.initial.backoff=2000",
]
for scheme in ("http", "https"):
    proxy = urlsplit(os.getenv(f"{scheme}_proxy") or os.getenv(f"{scheme.upper()}_PROXY") or "")
    if proxy.hostname:
        props.extend([
            f"systemProp.{scheme}.proxyHost={proxy.hostname}",
            f"systemProp.{scheme}.proxyPort={proxy.port or 80}",
        ])
no_proxy = os.getenv("no_proxy") or os.getenv("NO_PROXY") or ""
hosts = "|".join(host.strip() for host in no_proxy.split(",") if host.strip())
if hosts:
    props.extend([f"systemProp.http.nonProxyHosts={hosts}", f"systemProp.https.nonProxyHosts={hosts}"])
home = Path(os.environ["GRADLE_USER_HOME"])
home.mkdir(parents=True, exist_ok=True)
config = home / "gradle.properties"
contents = "\n".join(props) + "\n"
if not config.exists() or config.read_text() != contents:
    config.write_text(contents)
PY
ACTIVATE
source "$tools_dir/activate.sh"

# Maven Central answers 429 on shared cloud egress IPs, so route it to Google's public mirror (outside the repo).
mkdir -p "$GRADLE_USER_HOME/init.d"
cat >"$GRADLE_USER_HOME/init.d/cloud-maven-mirror.init.gradle.kts" <<'KTS'
// Written by scripts/codex_setup.sh in cloud sessions only: Maven Central 429s on shared cloud egress IPs.
val mirror = "https://maven-central.storage-download.googleapis.com/maven2/"
val central = setOf("repo.maven.apache.org", "repo1.maven.org")

fun RepositoryHandler.useMirror() =
    withType<MavenArtifactRepository>().configureEach { if (url.host in central) setUrl(mirror) }

gradle.beforeSettings {
    pluginManagement.repositories.useMirror()
    dependencyResolutionManagement.repositories.useMirror()
}
gradle.allprojects {
    repositories.useMirror()
    buildscript.repositories.useMirror()
}
KTS

# Later shells (the agent phase) may not inherit this environment, so they source it themselves. The line goes first:
# Ubuntu's ~/.bashrc returns early in non-interactive shells (agent commands read it through BASH_ENV).
for rc in "$HOME/.bashrc" "$HOME/.profile"; do
    line="[ -f $tools_dir/activate.sh ] && . $tools_dir/activate.sh"
    if ! grep -qsF "$tools_dir/activate.sh" "$rc"; then
        { echo "$line"; cat "$rc" 2>/dev/null || true; } >"$tmp/rc"
        cat "$tmp/rc" >"$rc"
    fi
done

sdkmanager="$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager"
if [ ! -x "$sdkmanager" ]; then
    curl -fsSL https://dl.google.com/android/repository/commandlinetools-linux-16111833_latest.zip -o "$tmp/android-tools.zip"
    printf '%s  %s\n' e025545c62a8e64c7559119566a569fb1dec5f60 "$tmp/android-tools.zip" | sha1sum -c -
    mkdir -p "$ANDROID_HOME/cmdline-tools"
    rm -rf "$ANDROID_HOME/cmdline-tools/latest"
    unzip -q "$tmp/android-tools.zip" -d "$tmp"
    mv "$tmp/cmdline-tools" "$ANDROID_HOME/cmdline-tools/latest"
fi
if [ ! -f "$ANDROID_HOME/platforms/android-37.0/android.jar" ] ||
   [ ! -x "$ANDROID_HOME/build-tools/36.0.0/aapt2" ] ||
   [ ! -x "$ANDROID_HOME/platform-tools/adb" ]; then
    { yes 2>/dev/null || true; } | "$sdkmanager" --sdk_root="$ANDROID_HOME" --licenses
    { yes 2>/dev/null || true; } | "$sdkmanager" --sdk_root="$ANDROID_HOME" \
        'platform-tools' 'platforms;android-37.0' 'build-tools;36.0.0'
fi
test -f "$ANDROID_HOME/platforms/android-37.0/android.jar"
test -x "$ANDROID_HOME/build-tools/36.0.0/aapt2"
test -x "$ANDROID_HOME/platform-tools/adb"

# Put the verified distribution into the cache location selected by the tracked wrapper URL.
distribution_url=$(sed -n 's/^distributionUrl=//p' gradle/wrapper/gradle-wrapper.properties | tr -d '\\')
case "$distribution_url" in
    https://services.gradle.org/distributions/gradle-*-bin.zip) ;;
    *) echo "Unexpected Gradle wrapper distribution URL" >&2; exit 1 ;;
esac
dist_file=$(basename "$distribution_url")
dist_key=$(python3 - "$distribution_url" <<'PY'
import hashlib
import sys

value = int.from_bytes(hashlib.md5(sys.argv[1].encode()).digest(), "big")
digits = ""
while value:
    value, remainder = divmod(value, 36)
    digits = "0123456789abcdefghijklmnopqrstuvwxyz"[remainder] + digits
print(digits or "0")
PY
)
dist_cache="$GRADLE_USER_HOME/wrapper/dists/$(basename "$dist_file" .zip)/$dist_key"
if [ ! -f "$dist_cache/$dist_file.ok" ]; then
    mkdir -p "$dist_cache"
    upstream="https://downloads.gradle.org/distributions/$dist_file"
    curl -fsSL "$upstream.sha256" -o "$tmp/gradle.sha256"
    curl -fsSL "$upstream" -o "$tmp/$dist_file"
    printf '%s  %s\n' "$(awk 'NR == 1 {print $1}' "$tmp/gradle.sha256")" "$tmp/$dist_file" | sha256sum -c -
    mv "$tmp/$dist_file" "$dist_cache/$dist_file"
fi

# Seed the Gradle build cache from the latest successful main CI run so fresh VMs hit FROM-CACHE on unchanged modules.
build_cache="$GRADLE_USER_HOME/caches/build-cache-1"
if [ ! -f "$build_cache/.ci-seeded" ] && command -v gh >/dev/null 2>&1; then
    if run_id="$(gh run list --workflow ci.yml --branch main --status success -L 1 --json databaseId -q '.[0].databaseId' 2>/dev/null)" && [ -n "$run_id" ]; then
        mkdir -p "$tmp/cache-artifact"
        if gh run download "$run_id" -n gradle-build-cache -D "$tmp/cache-artifact" 2>/dev/null && [ -f "$tmp/cache-artifact/gradle-build-cache.tar" ]; then
            mkdir -p "$build_cache"
            tar xf "$tmp/cache-artifact/gradle-build-cache.tar" -C "$build_cache"
            touch "$build_cache/.ci-seeded"
        fi
    fi
fi

./gradlew --console=plain installGitHooks

# Every dependency, the Android test classpaths included (fastCheck never resolves them), then the build cache.
timeout 600 ./gradlew --console=plain -q warmDependencies ||
  echo "dependency warm-up failed; fastCheck below still fetches what it needs"
if [ "$MODE" = setup ]; then
    timeout 1200 ./gradlew --console=plain --continue -q fastCheck ||
      echo "warm-up stopped or failed; the build cache keeps what finished"
fi
./gradlew --stop
