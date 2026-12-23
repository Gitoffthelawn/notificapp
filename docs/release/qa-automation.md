# Android QA automation plan

The [notification fixture](../../qa-fixture/README.md) and end-to-end checks below run against a local emulator. See [manual QA](manual-qa.md) for the release checklist.

## Use a real notification fixture

Build a small, separately installable Android app for QA with its own package and launcher entry. It should use [Android's normal notification APIs](https://developer.android.com/develop/ui/compose/notifications/create-notification), create a notification channel, and request posting permission where required. The fixture also has one button per bundled rule template (and `action=post_template --es template <asset name>`), posting the text the template's golden sample uses, so a tester can trigger each template by hand. Start with three controls: **Post bank alert**, **Send five chat alerts**, and **Clear test alerts**. Use only synthetic text and make it possible to give each run a distinct marker. Do not ship the fixture with Notificapp, connect it to real accounts, or add production test hooks.

Select the fixture from Notificapp's app picker and grant Notificapp notification access on the test device. This exercises the real path from a separate posting app through Android's [notification listener](https://developer.android.com/reference/android/service/notification/NotificationListenerService) to Notificapp's rules and storage. `adb shell cmd notification post` is useful for a quick platform probe, but [AOSP attributes the post to the shell caller's package](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/android14-release/services/core/java/com/android/server/notification/NotificationShellCmd.java). Notificapp's picker only lists launchable apps, so that command isn't the fixture for the normal app-selection flow.

For tap-action checks, run `scripts/qa-fixture.sh emulator-5554 post_buttons marker QA-TAP` with your emulator serial.
The `QA Inbox` notification has Reply (text input), Mark as read and Archive in that order. Position 1 should dispatch
Mark as read. Assert `Button tapped for QA-TAP: Mark as read` under the `QaFixture` logcat tag and `Tapped: Mark as read`
in the shade.

## Use the smallest test layer that proves the behavior

| Layer | What it should prove |
| --- | --- |
| Existing JVM tests | Matching, extraction, action precedence, overnight windows, and DST with a controlled clock. |
| Existing AndroidJUnitRunner + [Compose UI tests](https://developer.android.com/develop/ui/compose/testing) | Rule editing, dry-run, Inbox search, and the display of extracted records. |
| [UI Automator](https://developer.android.com/training/testing/other-components/ui-automator) | Cross-app and system steps: launching the fixture, using Android Settings, or checking the notification shade. |
| [Gradle-managed emulator](https://developer.android.com/studio/test/managed-devices) | Run a small end-to-end suite in CI after it passes reliably on one local emulator. Start with isolated app state and explicitly provision permissions. |
| Signed release on a real Pixel and Samsung | Locked-screen audio, reboot recovery, and background restrictions. Emulator passes don't replace these device checks. |

Prefer the native test stack over adding Maestro as the main suite: the repo already has an instrumentation runner and Compose tests, and UI Automator can cover the system UI those tests can't. Keep broad logic coverage in JVM tests and only a few flows in the cross-app suite.

## Run the end-to-end checks

The checks live in `app/src/androidTest/kotlin/dev/gaferneira/notificapp/e2e/`. Use an emulator for E2E runs.

```bash
scripts/qa-e2e.sh --changed --dry-run                                         # preview the selection, no emulator or build
ANDROID_SERIAL=emulator-5554 scripts/qa-e2e.sh --changed                     # affected checks on a branch
ANDROID_SERIAL=emulator-5554 scripts/qa-e2e.sh --changed test/qa-fixture     # use the parent of a stacked branch
ANDROID_SERIAL=emulator-5554 scripts/qa-e2e.sh --repeat 3 DismissWithEvidenceE2ETest  # a new or changed check
ANDROID_SERIAL=emulator-5554 scripts/qa-e2e.sh                               # full suite on main after merging
```

Run the affected checks once on the branch. Use `--repeat 3` only for checks added or changed by the diff. Run the full suite once on `main` after merging, or once after a batch of merges.

The branch selector compares the working tree with its merge base with `origin/main` by default, including uncommitted and untracked files. It prints the paths that select each class and runs those classes together in one instrumentation call per run. A changed E2E test file selects its own class. Other paths use the first matching glob in [e2e-map.txt](../../app/src/androidTest/kotlin/dev/gaferneira/notificapp/e2e/e2e-map.txt). Shared paths and unmapped app paths select the map's `@smoke` set. Docs, unit tests, Compose UI tests, screenshot tests and `.claude` select no checks.

Each run starts from the home screen with the shade closed and saves its instrument output, logcat and failure screenshots/UI dumps under `build/e2e/<timestamp>/run-<n>/`. The runner treats both a test failure and a reported cleanup failure as a failed run.

The script installs the debug app, its test APK and the fixture, then runs the tests with `am instrument`. `connectedAndroidTest` uninstalls the app and its data afterwards. The tests grant notification access and posting permission through shell commands and select the fixture in the app picker. Before and after each test, the runner uses the debug app's Hilt repositories to delete rules whose names start with `QA E2E`, clears the fixture's shade notifications and deletes stored fixture notifications whose title or content contains a `QA-E2E-XXXXXX` marker. Notification deletion also removes the associated rule executions and extracted values. Cleanup polls for late captures until the matching rows have stayed absent for a short window and fails if it times out. The dismiss check explicitly deletes its own rule and control notification through the UI. On failure the runner saves a screenshot and UI dump to the app's external files directory under `e2e-failures/`.

E2E devices must have screen lock disabled. Saving outbound rules, including webhooks and broadcasts, prompts for device credentials when a screen lock is configured. Setup also fails if it finds an active rule outside the suite, including a dry-run rule, because it could act on the fixture's alerts.

The E2E runner skips the test if it finds an existing rule editor. Leave any draft you encounter during manual QA open and report it. Use [the fixture script](../../qa-fixture/README.md#intent-extras) with an explicit device serial for synthetic text. After moving a slider, find the sheet's confirmation button again by its displayed label before tapping.

## Compose preview screenshot tests

JVM-only (Layoutlib, no device or emulator) screenshot tests built on AGP test suites; the standalone `com.android.compose.screenshot` plugin is unmaintained and not used. The suite is `screenshotTest`, configured in `app/build.gradle.kts` (`testOptions.screenshotTests`) and enabled by two experimental flags in `gradle.properties`. Sources live in `app/src/screenshotTest/kotlin/.../screenshot/`:

- `component/Shot<Component>.kt`: one `@PreviewTest` per `core/designsystem/component` component, light and dark, with its states grouped into a single compact image.
- `ScreenSmokeShots.kt`: a few light-only whole-screen shots (Settings hub at Pixel 7 size, proving it fits without scrolling; Rule details; empty Inbox). Every shot must not depend on the date or time zone it renders in: fixtures use fixed timestamps and absolute times render in UTC. Screens that show a relative time ("3 hours ago", e.g. Notification detail) are covered by their Compose UI tests and the component shots instead.

```bash
./gradlew testDebugScreenshotTestDefaultTestSuite     # validate against the references (fails on any pixel diff)
./gradlew updateDebugScreenshotTestDefaultTestSuite   # re-record the references
```

References are committed under `app/src/screenshotTestDefaultDebug/reference/`; the failure report with diffs is `app/build/reports/tests/testDebugScreenshotTestDefaultTestSuite/index.html`.

| Change | What to do |
| --- | --- |
| Intended visual change to a design-system component, token or theme | Run `update`, review the changed images in the PR, commit them. |
| New component | Add a `Shot<Component>.kt` (light and dark), run `update`, commit the new images. |
| Change to Settings, Rule details or Inbox layout | Run `update` and review the three smoke images. |
| No visual intent (logic, refactor, other screens) | Run `validate` only; a failure is a regression to fix, not to re-record. |

The reference PNGs are marked `binary linguist-generated` in `.gitattributes` (no text diffs, collapsed in GitHub PR diffs; no Git LFS).

Fixtures must be deterministic: no `System.currentTimeMillis()` or other wall-clock data (screens format dates and times), otherwise the image changes with the minute it is rendered. Time zone can still shift formatted times between machines; re-record on the same setup as CI if that ever shows up.

## End-to-end checks

1. **Bank notification to typed record.** Post a synthetic alert and find it in Inbox. Create an extraction rule from that notification. Post a second alert with a unique marker and assert that the Data tab shows its typed amount, currency, and merchant. The currency is part of the typed amount value (for example `EUR 17.25`), not a separate field.
2. **Dismiss with evidence, then rule check.** Create a Dismiss rule from a bank alert, then post a matching alert and a non-matching control with distinct markers. Verify that only the matching alert is absent from the shade, and that Notificapp records its dismiss outcome: the notification detail's summary shows the merged `Dismiss, Succeeded` chip, and the QA rule's "Rules that ran" row opens a trace whose Actions step shows what was recorded. Check the control remains visible so a notification-permission or posting failure can't make the test pass. Then open the control in the Inbox and the QA rule from its "Rules that didn't run" row (the rule covers the fixture app, so it is listed with its reason). Assert the rule check screen says it stopped at Conditions, names the rule and app in the subtitle, and that the failing condition shows what the notification had (`Saw: "QA Weather"`). Finally, delete the control notification and the QA rule through their detail menus and verify both are gone.
3. **Duration snooze.** Follow the matching notification key through a one-minute Android snooze and release. Verify that it stays active, the control remains visible, and the Inbox shows one recorded execution.
4. **Grouped snooze.** Track the fixture's distinct child and summary keys. Verify that both reappear and stay active and that the Inbox captures only the child.
5. **Alarm start and stop.** Verify that the alarm foreground service and the alarm audio start. Tap the alarm notification to open its controls, dismiss it, and verify that the service and audio stop.
6. **Send reply.** Use `post_reply` and check the fixture receipt and Android notification update for the exact reply. Verify the recorded outcomes for a notification with direct reply, a matching notification without it, and the updated reply text.
7. **Tap a notification button.** Use `post_buttons` and check the fixture receipt and shade update for a matching target. Check that targeting Reply by label produces a skipped outcome and that the editor lists Mark as read and Archive among the buttons seen.
8. **Send webhook.** Receive a marker-bearing POST at an emulator-local HTTP listener and verify that the notification details say **Accepted for delivery**. The test removes its own webhook and uses an ephemeral port.
9. **Quick actions (`QuickActionsE2ETest`).** Import and activate a fixture-scoped rule, then post a synthetic code. Verify that the companion shows the source app and original title, with only the localized Copy and Share buttons. The Dial button is omitted because its template yields no digits. Verify that rule-driven Dismiss keeps the companion and that clearing the original from the fixture removes it. Tap Copy in the shade and read back the extracted code with Notificapp in the foreground.

10. **Send to another app (`SendBroadcastE2ETest`).** Create a Custom broadcast rule through the editor, search for the QA fixture as its explicit destination, and verify that it receives the default title, text, app and package extras. Check that the **Forwarding active** notification appears while the rule is enabled and clears after the rule is deleted.

11. **Open the notification (`OpenNotificationE2ETest`).** Import a fixture-scoped rule, go Home or lock the phone, and only then have the fixture post from the background.

    - With overlay access allowed, press Home and verify that `Opened <marker>` appears without a tap.
    - With overlay access denied, verify that the target stays closed until you tap the **Tap to open Notificapp QA Fixture** row in the shade.
    - With overlay access allowed and **Do nothing** selected, post while locked with a temporary PIN. Verify that the target stays closed and that the notification detail records **Skipped** after unlocking.
    - With overlay access allowed and **Ask me to unlock** selected, verify that the PIN prompt appears automatically and that entering the PIN opens the target.

    The class skips devices with an existing secure lock. Cleanup clears the temporary PIN, wakes and dismisses keyguard, resets the overlay app-op to its default, and cancels any remaining open-notification alerts.

12. **Open an app (`OpenAppE2ETest`).** Have the fixture post from the background after pressing Home or locking the phone.

    - With overlay access allowed, create the rule in the editor, choosing the QA fixture in the app picker. Verify that the fixture's launcher screen appears without a tap, and not the notification's target.
    - With overlay access denied, verify that nothing opens until you tap the alert.
    - With **Do nothing** selected, post while locked with a temporary PIN. Verify that nothing opens and that the notification detail records **Skipped**.

    Same device requirements and cleanup as check 11.

13. **Mute (`MuteE2ETest`).** Create a Mute rule from a vibrating fixture notification (`post_vibrate`), then post a matching one. Verify that the listener logs its removal by a snooze, that it returns and stays in the shade, and that the Inbox shows one execution with a successful mute. A second test saves a "Mute only repeats" rule and posts messages with `post_message`: the first of a conversation stays, the second (same notification id) is snoozed, and another sender's first stays. The check cannot hear: verify by hand on a device that the sound and vibration are cut. Finally the fixture clears its notifications, as a chat app does once a chat is read, and the next message of the first conversation stays too.
14. **Keep only the latest (`KeepLatestE2ETest`).** Create a Keep only the latest rule from a fixture notification, then post two matching notifications with different titles and wait until the Inbox shows both as handled. Post a third with the first one's title: the first leaves the shade, while the third and the one with the other title stay.
15. **Kind of notification (`NotificationKindE2ETest`).** Import a Dismiss rule on one title and kind = Message. Post that title without a category (`post_vibrate`), then as a message (`post_message`, which declares `CATEGORY_MESSAGE`). Verify that only the message is dismissed.

Settings navigation (hub, Data & storage, About, licenses, theme sheet) is no longer an end-to-end check: it needs no second app or system UI, so it is covered by the Compose UI tests (`SettingsScreenContentTest` and siblings) and the Settings hub screenshot test (`ShotSettingsHubFitsPixel7`, proving the About row fits without scrolling). The rule check is folded into check 2 because both share the same setup.

## Writing reliable checks

These came from debugging real flaky runs; follow them in new checks.

- **Tap what is clickable.** In the notification shade, a synthetic click on a notification's title text never fires its content intent; tap the enclosing `com.android.systemui:id/expandableNotificationRow` (see `AlarmStartStopE2ETest.openAlarmNotification`).
- **Re-tap until the next screen shows.** A tap on a screen that is still settling (a tab switch, a details screen opening) can be swallowed. Use `E2eUi.clickUntil { find target } expected`, not `click` followed by `require`.
- **Go back with `E2eUi.backUntil`.** A keyboard still closing from the previous screen (e.g. Inbox search) takes the Back press, and the current screen stays.
- **Look the object up again when it went stale.** Retrying `click()` on a `UiObject2` that threw `StaleObjectException` fails every time; put the lookup *inside* `retryOnStale { }`.
- **Type through `E2eUi.type`.** It looks the field up again when the screen redraws between finding it and typing.
- **Wait for a sheet before scrolling it.** A swipe while it is still sliding in can land outside and close it; `require` something inside the sheet first.
- **Recognise a screen by what cannot scroll away.** Match a screen by its title (e.g. the webhook editor's "New webhook"/"Edit webhook"), not by a form field that a scrolled form hides; otherwise cleanup thinks it already left the screen. Match something only that screen has. For example, `NotificappRobot.awaitRulesList` waits for the Rules search placeholder because the previous screen can also contain an `EditText`.
- **Expect a fresh install.** With no rules and nothing captured, Insights shows its empty state and no stat tiles, so a step that navigates through a tile must handle that state (the Captured tile is available once the fixture notification has been stored).
- **Expand Inbox groups before opening a notification.** A collapsed group includes the newest title in its preview, so a marker can match the group as well as a notification row. The Inbox helper excludes group summaries from marker matches and expands them to find the notification.
- **Own every rule that runs.** Rules already on the device also act on fixture notifications and break per-rule counts; `E2eRule` fails setup when a rule the suite did not create is active (dry run included). Turn those off rather than counting around them.
- **A Home press can land late.** It may be processed after the next `startActivity` and send the app back; `NotificappRobot.launch` re-sends its intent until the app is in the foreground.
- **Leave failure state visible.** Helpers must not tidy up (press Home, close the shade) when the check throws; `E2eRule` saves the screenshot first and then closes the shade before cleanup.
- **Prove the app side by hand when a tap does nothing.** Before changing app code, trigger the state and tap manually; if the app reacts, the problem is the test's interaction, not the app.
- **Read the platform log around the step.** `ActivityTaskManager: START u0 ...` in `logcat.txt` tells whether a tap launched an activity at all.
- `am start` printing *"Activity not started, its current task has been brought to the front"* for the fixture is harmless: the fixture is `singleTop` and still receives the command (`QaFixture` logs `Command ... success=true`).

Wait for observable state with a bounded timeout rather than fixed sleeps. Clear fixture notifications and isolate test rules and data between runs. On failures, keep screenshots or targeted logs from the synthetic-only environment. Use the same fixture for the synthetic notifications in the [manual release checklist](manual-qa.md).
