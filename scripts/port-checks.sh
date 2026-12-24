#!/usr/bin/env bash
# The checks a port of an upstream release must pass: what .github/workflows/ci.yml verifies, with the iOS check over the
# whole workspace. Run by the port runner (scripts/port.mjs in org-408/dep-keeper) and by hand:
#
#   bash scripts/port-checks.sh
#
# Needs, and does not install: node and npm; cargo with rustfmt, clippy and the targets aarch64-apple-ios-sim and
# aarch64-linux-android; Xcode 27 (docs/TECH-NOTES.md §9); a JDK; gradle 8.14.3; ANDROID_HOME. A missing tool fails
# its step.
#
# Every step runs, also after a failure. The last lines are one per step, tab separated:
#   PORT_CHECK <name> <pass|fail> <seconds>
# Exit 0 only when every step passed. Works with macOS's bash 3.2.
set -u

root="$(git rev-parse --show-toplevel)" || exit 1
cd "${root}" || exit 1

summary=""
failed=0

# step <name> <command...>
step() {
  local name="$1" start="${SECONDS}" status=pass
  shift
  echo "==> ${name}"
  if ! "$@" </dev/null; then
    status=fail
    failed=1
  fi
  echo "<== ${name}: ${status} ($((SECONDS - start))s)"
  summary="${summary}PORT_CHECK\t${name}\t${status}\t$((SECONDS - start))\n"
}

# The Java plugins against Tauri's Android library (copied next to each plugin by the cargo-android step) and the
# Firebase SDK
gradle_compile() {
  local rc=0 name
  for name in analytics crashlytics messaging; do
    echo "--- ${name}"
    gradle -p "crates/tauri-plugin-firebase-${name}/android" compileDebugJavaWithJavac --no-daemon || rc=1
  done
  return "${rc}"
}

step npm-ci npm ci
step npm-verify npm run verify
step cargo-fmt cargo fmt --all --check
step cargo-clippy cargo clippy --workspace --all-targets -- -D warnings
step cargo-test cargo test --workspace
# --jobs 1: the plugins' SwiftPM downloads collide when their build scripts run at the same time (README, Development)
step swift-ios env IPHONEOS_DEPLOYMENT_TARGET=15.0 cargo check --workspace --target aarch64-apple-ios-sim --jobs 1
step cargo-android cargo check --workspace --target aarch64-linux-android
step gradle gradle_compile

printf '%b' "${summary}"
exit "${failed}"
