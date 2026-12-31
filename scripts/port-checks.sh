#!/usr/bin/env bash
# The checks a port of an upstream release must pass: what .github/workflows/ci.yml verifies, with the iOS check over the
# whole workspace, and the example app on an iOS Simulator. Run by the port runner (scripts/port.mjs in
# org-408/dep-keeper) and by hand:
#
#   bash scripts/port-checks.sh
#
# Needs, and does not install: node and npm; cargo with rustfmt, clippy and the targets aarch64-apple-ios-sim and
# aarch64-linux-android; Xcode 27 (docs/TECH-NOTES.md §9) with an iOS Simulator runtime; a JDK; gradle 8.14.3;
# ANDROID_HOME. A missing tool fails its step. (`tauri ios init` in tester-ios installs xcodegen and the like with
# Homebrew when they are missing.)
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

# The example app (examples/firebase-tester) on an iOS Simulator: it links the plugins into an app, starts it and calls
# them. Without a Firebase test project the app skips its "firebase" checks, so only the "plugin" ones count here.
# It runs on a simulator made for this step, so that nobody else's is touched and no earlier state is left in the app.
tester_ios() {
  local app_dir="${root}/examples/firebase-tester" app_id=com.org408.firebasetester app picked rc=0
  rm -rf "${app_dir}/src-tauri/gen/apple" # generated and ignored; an old one may name old files
  # CI=true: Xcode Cloud sets CI=TRUE, which tauri's --ci does not take
  (cd "${app_dir}" && CI=true npx tauri ios init --ci && CI=true npx tauri ios build --debug --target aarch64-sim) || return 1
  app="$(find "${app_dir}/src-tauri/gen/apple/build" -maxdepth 4 -name 'firebase-tester.app' | head -1)"
  [ -n "${app}" ] || {
    echo "firebase-tester.app was not built"
    return 1
  }
  # The newest iOS runtime and an iPhone it supports
  picked="$(xcrun simctl list runtimes available -j | python3 -I -c '
import json, sys
runtimes = [r for r in json.load(sys.stdin)["runtimes"] if r["identifier"].rsplit(".", 1)[-1].startswith("iOS-")]
runtimes.sort(key=lambda r: [int(n) for n in r["version"].split(".")], reverse=True)
for r in runtimes:
    phones = [t["identifier"] for t in r["supportedDeviceTypes"] if t["productFamily"] == "iPhone"]
    if phones:
        print(phones[0], r["identifier"])
        break
else:
    sys.exit("no available iOS Simulator runtime")
')" || return 1
  tester_device="$(xcrun simctl create "port-checks-$$" "${picked% *}" "${picked#* }")" || return 1
  echo "simulator: ${tester_device} (${picked})"
  tester_ios_run "${tester_device}" "${app}" "${app_id}" || rc=1
  delete_tester_device
  return "${rc}"
}

# Also on exit, for a run that is interrupted
tester_device=""
delete_tester_device() {
  [ -n "${tester_device}" ] || return 0
  xcrun simctl shutdown "${tester_device}" >/dev/null 2>&1
  xcrun simctl delete "${tester_device}"
  tester_device=""
}
trap delete_tester_device EXIT

# tester_ios_crash <device>: print where the app crashed, from macOS's crash report. Fails when there is none
tester_ios_crash() {
  python3 -I - "$1" <<'PY'
import glob, json, os, sys

for path in glob.glob(os.path.expanduser("~/Library/Logs/DiagnosticReports/firebase-tester*.ips")):
    try:
        with open(path) as f:
            report = json.loads(f.read().split("\n", 1)[1])
    except (OSError, ValueError, IndexError):
        continue  # still being written
    if sys.argv[1] not in report.get("procPath", ""):
        continue
    print("the app crashed:", json.dumps(report.get("exception")), json.dumps(report.get("asi")))
    crashed = next((t["frames"] for t in report["threads"] if t.get("triggered")), [])
    # lastExceptionBacktrace: where an Objective-C exception was thrown
    for frame in (report.get("lastExceptionBacktrace") or crashed)[:40]:
        print("  ", report["usedImages"][frame["imageIndex"]].get("name"), frame.get("symbol"))
    sys.exit(0)
sys.exit(1)
PY
}

# tester_ios_run <device> <.app> <bundle id>: start the app and read the report it writes
tester_ios_run() {
  local device="$1" app="$2" app_id="$3" data report tries=0
  xcrun simctl bootstatus "${device}" -b >/dev/null || return 1
  xcrun simctl install "${device}" "${app}" || return 1
  xcrun simctl launch "${device}" "${app_id}" || return 1
  data="$(xcrun simctl get_app_container "${device}" "${app_id}" data)" || return 1
  report="${data}/Library/Application Support/${app_id}/report.json"
  until [ -s "${report}" ]; do
    if tester_ios_crash "${device}"; then
      return 1
    fi
    tries=$((tries + 1))
    if [ "${tries}" -gt 90 ]; then
      echo "no report after 180 seconds: the app did not start or a call never answered. Its last log lines:"
      xcrun simctl spawn "${device}" log show --last 4m --style compact --predicate 'process == "firebase-tester"' 2>/dev/null | tail -40
      return 1
    fi
    sleep 2
  done
  sleep 1 # the app writes the report in one go; do not read it half way
  python3 -I - "${report}" <<'PY'
import json, sys

with open(sys.argv[1]) as f:
    results = json.load(f)["results"]
skipped = [r for r in results if str(r.get("detail")).startswith("skipped")]
ran = [r for r in results if r not in skipped]
failed = [r for r in ran if not r["ok"]]
print(f"firebase-tester: {len(ran)} ran, {len(failed)} failed, {len(skipped)} skipped (no Firebase test project)")
for r in failed:
    print("FAILED", r["name"], json.dumps(r.get("detail")))
sys.exit(1 if failed or not ran else 0)
PY
}

step npm-ci npm ci
step npm-verify npm run verify
step cargo-fmt cargo fmt --all --check
step cargo-clippy cargo clippy --workspace --all-targets -- -D warnings
step cargo-test cargo test --workspace
# What is packaged builds on its own: the last check before the version is published without a person (release.yml does
# not build). --allow-dirty: a port is checked before it is committed
step cargo-package cargo publish --workspace --dry-run --locked --allow-dirty
# --jobs 1: the plugins' SwiftPM downloads collide when their build scripts run at the same time (README, Development)
step swift-ios env IPHONEOS_DEPLOYMENT_TARGET=15.0 cargo check --workspace --target aarch64-apple-ios-sim --jobs 1
step cargo-android cargo check --workspace --target aarch64-linux-android
step gradle gradle_compile
# After swift-ios: that step leaves the plugins' SwiftPM downloads in the cache, one plugin at a time
step tester-ios tester_ios

printf '%b' "${summary}"
exit "${failed}"
