#!/usr/bin/env bash
# ProPR runs this before each implementation execution, as the unprivileged agent user.
# It installs the Android SDK into PROPR_CACHE_DIR and points Gradle at it.
# The JDK is a system package and must be added at the ProPR installation level.
set -euo pipefail

cd "$PROPR_WORKSPACE"

# Keep in sync with compileSdk in app/build.gradle.kts.
platform="platforms;android-36"
build_tools="build-tools;36.0.0"

tools_zip="commandlinetools-linux-15859902_latest.zip"
tools_sha256="4e4c464f145a7512b57d088ac6c278c03c9eea610886b35a5e0804e74eedf583"

if ! command -v java >/dev/null; then
  echo "Java is missing: add a JDK to the ProPR runtime packages (see docs/propr.md)." >&2
  exit 1
fi

sdk="$PROPR_CACHE_DIR/android-sdk"
sdkmanager="$sdk/cmdline-tools/latest/bin/sdkmanager"
mkdir -p "$sdk"

# Parallel tasks may share the cache.
exec 9>"$sdk/.lock"
flock 9

if [ ! -x "$sdkmanager" ]; then
  # Stage on the same filesystem so the final move is atomic.
  tmp="$(mktemp -d "$sdk/.tmp.XXXXXX")"
  trap 'rm -rf "$tmp"' EXIT
  curl -fsSL --retry 3 -o "$tmp/$tools_zip" "https://dl.google.com/android/repository/$tools_zip"
  echo "$tools_sha256  $tmp/$tools_zip" | sha256sum -c -
  unzip -q "$tmp/$tools_zip" -d "$tmp"
  rm -rf "$sdk/cmdline-tools/latest"
  mkdir -p "$sdk/cmdline-tools"
  mv "$tmp/cmdline-tools" "$sdk/cmdline-tools/latest"
fi

# `yes` exits with SIGPIPE once sdkmanager stops reading, so ignore its status.
{ yes || true; } | "$sdkmanager" --sdk_root="$sdk" --licenses >/dev/null
"$sdkmanager" --sdk_root="$sdk" "platform-tools" "$platform" "$build_tools" >/dev/null

# local.properties is git-ignored and each run starts from a fresh worktree.
echo "sdk.dir=$sdk" > local.properties
