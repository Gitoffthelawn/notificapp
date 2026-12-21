# Manual device QA, release build

Run on the **signed, minified release build** (`./gradlew assembleRelease`, R8 + resource shrinking enabled), not debug. R8 problems (missing keep rules for serialization, WorkManager workers, Hilt, SQLCipher) usually only show here.

Record device model, Android version, build hash and date for each pass. See the [Android QA automation plan](qa-automation.md) for the notification fixture and emulator tests; keep the physical-device checks until their coverage is demonstrated.

## Test matrix

- [ ] Primary device on Android 14+ (full-screen intent rules); include a Pixel and a Samsung in the core workflow pass
- [ ] Android 13 device (POST_NOTIFICATIONS runtime prompt)
- [ ] Android 17 device or preview (ACCESS_LOCAL_NETWORK prompt)
- [ ] `minSdk 26` (Android 8.0) device or emulator smoke test
- [ ] Samsung and Xiaomi devices (OEM background restrictions)
- [ ] A device with a camera flash

## Install, onboarding, permissions

- [ ] Clean install of the release APK launches; onboarding completes.
- [ ] Notification access grant flow works and the listener starts without a restart.
- [ ] POST_NOTIFICATIONS prompt appears on Android 13+; denial is handled without a crash and the alarm still behaves sensibly.
- [ ] Privacy link in onboarding and Settings opens the policy.
- [ ] Android 17: ACCESS_LOCAL_NETWORK prompt appears when a webhook targets a LAN host; deny and allow both behave sensibly.

## Notification listener lifecycle

- [ ] After a **reboot**, the listener reconnects and a rule fires without opening the app.
- [ ] After an **app update** (install release over a previous build), the listener reconnects and rules still fire.
- [ ] Quick Settings tile pauses and resumes monitoring; paused means no rule fires.
- [ ] Revoking notification access in system settings is handled gracefully.
- [ ] Battery optimization: with defaults, the listener survives several hours of idle.
- [ ] Samsung: app not put to sleep (Sleeping apps / Deep sleeping apps), rules still fire after idle.
- [ ] Xiaomi: with and without Autostart/background restrictions, rules still fire; in-app battery guidance (`util/BatteryOptimization.kt`) is shown and its intent opens a real settings screen.

## Rules and extraction (release build smoke test)

- [ ] Create a rule with conditions and extraction fields; a real notification matches and values are extracted and displayed.
- [ ] Regex-based extraction works (RE2J, ADR 016) under R8.
- [ ] Rule export, share via share sheet, and import from a `.notificapp` file opened from a file manager.
- [ ] Notifications from unselected apps are not stored.

## Core workflows and rule diagnostics

Use synthetic notification text; record the Android outcome and what Notificapp shows separately. Note when the app cannot explain a missing event rather than recording an inferred cause.

- [ ] **First rule from history**: use a captured test message, add two keyword conditions, verify `ANY` and `ALL` against matching and non-matching examples, see a real dry-run match without side effects, then enable the rule and confirm the live action. Record time to the first proven match.
- [ ] **Quiet a noisy app after hours**: send a burst inside and outside the configured overnight window, with matching and non-matching notifications. Check expected tray behavior, that Dismiss wins over Snooze when both match, and that an app-filtered Inbox search can find a just-dismissed notification.
- [ ] **Priority alert and listener recovery**: repeat the locked-screen alarm and reboot/reconnect checks above and below on both devices. Compare observed behavior with the recorded outcome; check the visible monitoring/access state if capture stops.
- [ ] **Bank alert to spending record**: feed synthetic alerts with amount, currency and merchant; verify the typed row, totals without mixing currencies, and CSV/JSON export. With raw-content deletion enabled, confirm the original text is gone but the structured record remains.

## Actions

- [ ] Dismiss action removes the notification.
- [ ] **Snooze, duration**: the notification returns after the chosen time.
- [ ] **Snooze, scheduled time**: returns at the chosen clock time.
- [ ] **Snooze, overnight window**: a window crossing midnight (for example 22:00 to 07:00) behaves correctly inside and outside the window.
- [ ] Snooze across a DST change (optional).
- [ ] **Torch (flash)** action blinks the torch on a device with a flash; on a device without one it is skipped without a crash.
- [ ] **Read aloud**: speech is actually **audible** on the speaker with the configured TTS engine; with no TTS engine installed, behavior is graceful.
- [ ] **Alarm** rings (audio looping, vibration) with the screen off and the device locked.
- [ ] **Alarm full-screen on Android 14+**: with the full-screen intent permission granted, the call-style screen shows over the lock screen; with it **revoked**, the app degrades (heads-up/ongoing notification with Dismiss/Snooze) and any in-app prompt to grant it works.
- [ ] Alarm Dismiss and Snooze from both the full-screen UI and the notification; the foreground service stops afterwards.
- [ ] Alarm audio and vibration behave with Do Not Disturb on (record the result).
- [ ] **Tap a notification button (BETA)**: scope a live rule to the QA fixture and match `New message` in the notification text. Use **Post message with buttons** (`post_buttons`) to seed the editor and confirm that Buttons seen offers Mark as read and Archive. With a fresh marker for each post, try the Archive label, the Mark as read semantic type, and position 1 (Mark as read). Check that the shade shows `Tapped: <label>` and Notificapp records success. Target Reply by exact label and verify that the action is skipped and the notification stays as posted.

- [ ] **Quick actions targets**: on an emulator with target apps installed, post synthetic notifications with extracted values. Configure up to three buttons at a time and verify Calendar opens a draft with the expected date, time and title, Maps searches for the right query, Call opens the dialer with the expected number, Open link opens the configured URL with the encoded value, and Share opens the share sheet with the expected text. Paste after tapping Copy and confirm the exact text. Confirm Copy removes the companion and direct activity buttons leave it posted.
- [ ] **Quick actions body and order**: verify the body opens the source destination in Original mode, falls back to Notification detail when the source has no tap target, and always opens Notification detail in Details mode. Verify the companion disappears after a body tap. Add and reorder a Details button, confirm it opens the stored notification, and verify it only appears when configured. Confirm a button with a missing value or no target app is omitted and the remaining buttons keep their order and labels.
- [ ] **Quick actions lifecycle**: verify the companion is a separate Notificapp notification and swiping the original removes it. Repost with the same source key and verify the companion updates. Enable **Also dismiss it** and verify the rule removes the original after posting the companion, which stays until body tap, successful Copy or the 24-hour timeout. Repeat with dry run on and verify the match is recorded without posting a companion.
- [ ] **Quick actions template and compatibility**: use the Delivery updates starter template with a matching synthetic notification and verify Share and Copy use the extracted tracking number. Import a rule export and restore a backup from before Quick actions, and verify the restored rules still load and run.

## Webhooks and WorkManager

- [ ] "Send test payload" succeeds against a test endpoint; the payload content is correct.
- [ ] Each **auth method** sends the correct header (check on the receiving server): none, plus every auth type the editor offers (for example bearer, basic, custom header).
- [ ] Custom headers are sent.
- [ ] HTTP (cleartext, LAN) and HTTPS targets both work.
- [ ] **Retry after offline to online**: enable airplane mode, fire a rule with a webhook action, confirm it queues; disable airplane mode and confirm delivery happens without opening the app (WorkManager, `WebhookDeliveryWorker`). Repeat with the receiver down, then up.
- [ ] Retry schedule roughly follows the documented backoff; a permanently failing target does not retry forever or crash.
- [ ] Retry sweep (`WebhookRetrySweepWorker`) delivers items left over after the app is force-stopped and reopened.
- [ ] **Retention cleanup**: set a short retention window, confirm old notifications are deleted. Note: `EnforceRetentionUseCase` is invoked from `MainActivity` and the settings actions, not from a WorkManager job in the code reviewed. Confirm whether cleanup runs only when the app is opened and whether that is intended.

## Backup and restore

- [ ] Create a backup in Settings > Backup & restore with a password; the file is created and shareable.
- [ ] The backup **contains webhook credentials**: restore it and confirm webhook URL, headers and auth value work again (send test payload).
- [ ] Wrong password is rejected with a clear error; a corrupted file is rejected without a crash.
- [ ] **Restore onto a FRESH install** (uninstall, reinstall, onboard, restore): rules, monitored apps, webhooks, settings and history all return, and rules fire.
- [ ] Opening a `.notificapp-backup` from a file manager routes to the Backup screen.
- [ ] Android automatic backup/device transfer does not carry app data (by design, `data_extraction_rules.xml`).

## Settings, theme, language

- [ ] Dark theme toggle from Settings applies immediately and persists across restart.
- [ ] Language switch to **Spanish** (in-app and Android 13+ per-app language): all screens translated, no truncated or English leftovers, plurals and dates fine.
- [ ] **Crash report share flow** on a real device: trigger or use an existing report, share it through the share sheet, confirm the content contains no notification text or secrets, and delete works.
- [ ] Clear all collected data works.

## Release-build specifics

- [ ] No `ClassNotFoundException`/serialization errors in logcat during the sections above.
- [ ] App size and startup are sensible; no debug logging of payloads or URLs (privacy policy says they are never logged): grep logcat during webhook tests.
- [ ] Installed APK is signed with the intended key (`apksigner verify --print-certs`).

## Known limitations

- **App picker lists only launchable apps.** `PackageManagerInstalledAppsProvider` uses `queryIntentActivities` with the `MAIN`/`LAUNCHER` intent, so apps with no launcher icon (many system apps and services) cannot be selected and therefore cannot be monitored. Product decision for the developer: accept and document, or add a "show system apps"/manual package entry option. Not changed by this checklist.
