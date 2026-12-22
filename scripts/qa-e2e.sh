#!/usr/bin/env bash
# Runs the cross-app E2E checks (app/src/androidTest/.../e2e) against one device or emulator.
#
# Usage: ANDROID_SERIAL=emulator-5554 scripts/qa-e2e.sh [--repeat N] [TestClassName[,TestClassName]]
#        scripts/qa-e2e.sh [--repeat N] --changed [base] [--dry-run]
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

repeat=1
changed=false
dry_run=false
base=origin/main
explicit_classes=
while [ "$#" -gt 0 ]; do
  case "$1" in
    --repeat)
      repeat=${2:?--repeat needs a count}
      shift
      ;;
    --changed)
      changed=true
      case "${2:-}" in
        ''|-*) ;;
        *) base=$2; shift ;;
      esac
      ;;
    --dry-run) dry_run=true ;;
    -*) echo "Unknown option: $1" >&2; exit 1 ;;
    *)
      if [ -n "$explicit_classes" ]; then
        echo "Pass at most one class argument (comma-separated for multiple classes)." >&2
        exit 1
      fi
      explicit_classes=$1
      ;;
  esac
  shift
done
if [[ ! "$repeat" =~ ^[1-9][0-9]*$ ]]; then
  echo "--repeat needs a positive integer." >&2
  exit 1
fi
if $changed && [ -n "$explicit_classes" ]; then
  echo "--changed takes a base ref instead of an explicit class selection." >&2
  exit 1
fi

cd "$(dirname "$0")/.."
test_package=dev.gaferneira.notificapp.e2e
test_dir=app/src/androidTest/kotlin/${test_package//./\/}
map_file=$test_dir/e2e-map.txt

# The map uses shell globs matched against the complete repo-relative path; * can span /.
# The first matching row owns a path. @smoke expands to the map's shared-code selection.
select_changed() {
  local merge_base path pattern mapped smoke= classes reason name complete=false
  merge_base=$(git merge-base "$base" HEAD) || {
    echo "Could not resolve a merge base with '$base'." >&2
    return 1
  }
  while read -r pattern mapped _ || [ -n "$pattern" ]; do
    if [ "$pattern" = @smoke ]; then
      smoke=$mapped
      break
    fi
  done < "$map_file"
  : "${smoke:?Missing @smoke selection in $map_file}"

  while IFS= read -r -d '' path; do
    if [ -z "$path" ]; then
      complete=true
      break
    fi
    case "$path" in
      docs/*|*.md|.claude/*|app/src/test/*|app/src/screenshotTest*/*) continue ;;
      "$test_dir"/*E2ETest.kt)
        # A removed or renamed-away class cannot be instrumented.
        if [ -f "$path" ]; then
          name=${path##*/}
          add_selection "${name%.kt}" "$path"
        else
          printf '  %s (removed; no runnable class)\n' "$path"
        fi
        continue
        ;;
    esac
    # Compose UI tests outside the E2E package do not affect these checks.
    case "$path" in
      "$test_dir"/*) ;;
      app/src/androidTest/*) continue ;;
    esac
    classes=
    reason=$path
    while read -r pattern mapped _ || [ -n "$pattern" ]; do
      case "$pattern" in ''|\#*|@smoke) continue ;; esac
      if [[ "$path" == $pattern ]]; then
        classes=$mapped
        break
      fi
    done < "$map_file"
    if [ -z "$classes" ]; then
      case "$path" in
        app/*) classes=@smoke; reason="$path (unmapped)" ;;
        *) continue ;;
      esac
    fi
    if [ "$classes" = @smoke ]; then
      classes=$smoke
      reason="$reason (@smoke)"
    fi
    add_selection "$classes" "$reason"
  done < <(
    git diff --name-only --no-renames -z "$merge_base" -- &&
      git ls-files --others --exclude-standard -z &&
      printf '\0'
  )
  if ! $complete; then
    echo "Could not read the changed paths." >&2
    return 1
  fi
}

selected=
add_selection() {
  local remaining=$1 reason=$2 name
  while [ -n "$remaining" ]; do
    name=${remaining%%,*}
    case ",$selected," in
      *",$name,"*) ;;
      *) selected="${selected:+$selected,}$name" ;;
    esac
    printf '  %s <- %s\n' "$name" "$reason"
    if [ "$remaining" = "$name" ]; then break; fi
    remaining=${remaining#*,}
  done
}

filter=(-e package "$test_package")
if $changed; then
  echo "Selecting E2E classes for changes since the merge base with $base:"
  select_changed
  if [ -z "$selected" ]; then
    echo "No E2E classes selected. The diff has no paths that select a runnable E2E check."
    exit 0
  fi
elif [ -n "$explicit_classes" ]; then
  selected=$explicit_classes
fi

if [ -n "$selected" ]; then
  qualified="$test_package.${selected//,/,${test_package}.}"
  filter=(-e class "$qualified")
fi
if $dry_run; then
  echo "Would run ${selected:-the full E2E suite} ($repeat run(s))."
  exit 0
fi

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

./gradlew :app:installDebug :app:installDebugAndroidTest :qa-fixture:installDebug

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
