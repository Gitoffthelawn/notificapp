#!/usr/bin/env bash
# Runs the cross-app E2E checks (app/src/androidTest/.../e2e) against one device or emulator.
#
# Usage: ANDROID_SERIAL=emulator-5554 scripts/qa-e2e.sh [--repeat N] [TestClassName]
#
# Installs the debug app, its test APK and the QA fixture with `installDebug` (keeps existing app
# data) and runs the tests with `am instrument`. It deliberately avoids `connectedAndroidTest`,
# which uninstalls the app afterwards. Tests only create and delete rules named "QA E2E ...", and
# also delete the QA-marker notifications the fixture posted (with their rule history and extracted data).
#
# --repeat N runs the selection N times (use 3 for a new or changed check before calling it stable).
# Every run's instrument output, logcat and failure screenshots/UI dumps are saved under
# build/e2e/<timestamp>/run-<n>/. A run counts as failed when a test fails or its cleanup failed
# (a leftover "QA E2E" rule or notification would leak into the next run).
set -euo pipefail

if [ -z "${ANDROID_SERIAL:-}" ]; then
  echo "Set ANDROID_SERIAL to the target device (see 'adb devices'). Use an emulator, not a personal phone." >&2
  exit 1
fi

# Fail before building when the device is gone or still booting (an emulator can close mid-session).
if [ "$(adb -s "$ANDROID_SERIAL" get-state 2>/dev/null || true)" != "device" ] ||
  [ "$(adb -s "$ANDROID_SERIAL" shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" != "1" ]; then
  echo "$ANDROID_SERIAL is not connected or has not finished booting (see 'adb devices')." >&2
  echo "Start the emulator with 'emulator -avd <name>' ('emulator -list-avds'), wait for boot, unlock it, then rerun." >&2
  exit 1
fi

repeat=1
if [ "${1:-}" = "--repeat" ]; then
  repeat=${2:?--repeat needs a count}
  shift 2
fi

cd "$(dirname "$0")/.."

./gradlew :app:installDebug :app:installDebugAndroidTest :qa-fixture:installDebug

filter=(-e package dev.gaferneira.notificapp.e2e)
if [ $# -gt 0 ]; then
  filter=(-e class "dev.gaferneira.notificapp.e2e.$1")
fi

adb_() { adb -s "$ANDROID_SERIAL" "$@"; }
failures_dir=/sdcard/Android/data/dev.gaferneira.notificapp/files/e2e-failures
out_root="build/e2e/$(date +%Y%m%d-%H%M%S)"
failed_runs=0

for run in $(seq 1 "$repeat"); do
  dir="$out_root/run-$run"
  mkdir -p "$dir"
  # Start every run from the home screen with the shade closed and no stale failure artifacts.
  adb_ shell cmd statusbar collapse >/dev/null 2>&1 || true
  adb_ shell input keyevent KEYCODE_HOME
  adb_ shell rm -rf "$failures_dir"
  adb_ logcat -c

  output=$(adb_ shell am instrument -w "${filter[@]}" \
    dev.gaferneira.notificapp.test/androidx.test.runner.AndroidJUnitRunner) || true
  echo "$output" >"$dir/instrument.txt"
  adb_ logcat -d -v threadtime >"$dir/logcat.txt"
  adb_ pull "$failures_dir" "$dir/" >/dev/null 2>&1 || true

  cleanup_failures=$(grep -c "QaE2e.*Cleanup failed" "$dir/logcat.txt" || true)
  if grep -q "^OK (" <<<"$output" && [ "$cleanup_failures" -eq 0 ]; then
    echo "run $run/$repeat: PASS"
  else
    failed_runs=$((failed_runs + 1))
    echo "run $run/$repeat: FAIL ($(grep -E '^(OK|Tests run)' <<<"$output" | head -1), cleanup failures: $cleanup_failures)"
    grep -m3 -E "AssertionError|Exception:" <<<"$output" | sed 's/^/    /' || true
  fi
done

echo
echo "Artifacts: $out_root"
if [ "$failed_runs" -gt 0 ]; then
  echo "$failed_runs of $repeat run(s) failed. See instrument.txt, logcat.txt and e2e-failures/ per run." >&2
  exit 1
fi
