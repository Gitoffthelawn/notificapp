---
name: e2e-debug
description: "Trigger: E2E check fails, flaky UI Automator test, qa-e2e.sh failure, AlarmStartStop/Snooze/SendReply/Webhook E2E. Find whether the app or the test is wrong."
license: GPL-3.0
metadata:
  author: "gaferneira"
  version: "1.0"
---

## Activation Contract

Use when a check under `app/src/androidTest/.../e2e/` fails or flakes on an emulator. Not for JVM unit, Compose UI or screenshot tests.

## Hard Rules

- Emulator only (`ANDROID_SERIAL`), never a personal phone. Data on the QA emulator may be changed.
- Never change app code until a manual reproduction shows the app is wrong.
- Revert every temporary test edit (`git checkout -- <file>`) before reporting; confirm with `git status`.
- Leave the device on the launcher with the shade closed (`cmd statusbar collapse`, HOME).
- A new or changed check is stable only after `scripts/qa-e2e.sh --repeat 3 <Class>` passes 3/3.

## Decision Gates

| Symptom in `build/e2e/<ts>/run-<n>/` | Likely cause | Next step |
|---|---|---|
| `Timed out … waiting for <screen>` after a tap | tap swallowed while screen settles | `E2eUi.clickUntil` |
| `StaleObjectException` in a retry | stale object re-clicked | look it up inside `retryOnStale { }` |
| Tap ran, no `ActivityTaskManager: START` in logcat | tapped a non-clickable node | tap the clickable ancestor (shade: `expandableNotificationRow`) |
| `Cleanup failed` only | leftover state | read its stack trace; fix the robot step, rerun |
| No test output, `Can't find service` | emulator rebooting | wait for `sys.boot_completed=1`, unlock, rerun |
| `qa-e2e.sh` exits "not connected or has not finished booting" | emulator closed or still booting | `emulator -avd <name>`, wait for boot, unlock, rerun |
| Every test fails "Timed out waiting for Notificapp to come to the foreground", `dumpsys window` shows `isKeyguardShowing=true`, `screencap` is black (same byte size each time) | emulator display hung on the lockscreen; swipe, `KEYCODE_WAKEUP` and `wm dismiss-keyguard` do not help | `adb -s <serial> reboot`, wait for `sys.boot_completed=1`, `input keyevent 82`, `svc power stayon true`, rerun |
| "rule(s) not created by the E2E suite are active", or a rule-execution count is off | a device rule also acts on fixture notifications | turn the other rules off in the Rules tab, rerun |
| Failure in an E2E helper that is already fixed on `main` | branch cut before the fix merged | rebase onto `main` first, then rerun |
| Feature step fails, app side unproven | unknown | manual reproduction (step 3) |

## Known Flaky Checks

Check here before debugging. Run affected classes on the branch with `--changed [base]` and reserve `--repeat 3` for new or changed checks. Run the full suite once on `main` per batch of merges.

- `BankAlertToTypedRecordE2ETest` (confirmed on `main`, 2026-12-21; ~1 in 3 runs): times out on "main tabs" (`NotificappRobot.launch()`) or "bottom tab 'Insights'" while the app is already on the tabs; the UI dump has the bottom-nav nodes but no label text (label bounds 12 px tall, mid-animation). Not caused by a branch: rerun the class individually to see if the failure recurs.

## Execution Steps

1. Run `ANDROID_SERIAL=<serial> scripts/qa-e2e.sh <Class>`; open the newest `build/e2e/<ts>/run-<n>/`.
2. Read `instrument.txt` (first assertion), `e2e-failures/*.png|xml` (screen at failure), `logcat.txt` around it (`QaE2e`, `QaFixture`, `ActivityTaskManager`, the feature's tag).
3. Manual reproduction: temporarily replace the failing interaction with a log line plus a long `device.wait(...)`, ask the user to do the step by hand, rerun, then revert.
4. If the app reacts by hand, fix the test interaction; else fix the app on its feature branch with a failing test first.
5. Re-run the affected class. Verify new or changed checks with `--repeat 3`. Add any new reliability rule to `docs/release/qa-automation.md`.

## Screen-lock prompts (outbound safeguards)

- Set a PIN with `adb shell locksettings set-pin 1234` (clear: `locksettings clear --old 1234`); approve with `input text 1234` + `keyevent 66`.
- The credential prompt is a secure window: `screencap` returns an empty PNG; read it with `uiautomator dump`.
- The first BACK only closes the PIN keyboard; a second BACK cancels the prompt.

## Output Contract

Return: failing step, evidence (file + log line), verdict (app bug / test bug / environment), fix and commit, verification result, and confirmation that temporary edits are reverted.

## References

- `docs/release/qa-automation.md` — runner, checks, "Writing reliable checks".
- `app/src/androidTest/kotlin/dev/gaferneira/notificapp/e2e/E2eUi.kt` — `clickUntil`, `retryOnStale`, `poll`.
- `app/src/androidTest/kotlin/dev/gaferneira/notificapp/e2e/E2eRule.kt` — setup, failure capture, cleanup.
