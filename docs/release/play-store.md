> **Deferred:** Play Store distribution is deferred; the first release is F-Droid only (see [RELEASING.md](../RELEASING.md)). This file is preparation for a later Play submission.

# Play Console preparation

Draft answers for the Play Console. Facts below were derived from the manifest and code at the time of writing (evidence paths in brackets). **Anything about Play policy is a pointer, not an assertion: verify in Play Console / Play policy docs before submitting.**

App id: `dev.gaferneira.notificapp` (`app/build.gradle.kts`). `minSdk 26`, `targetSdk 37`, `versionCode`/`versionName` from `version.properties`.

## 1. Permission justifications

Verify in Play Console whether each permission needs a declaration form (notification access, full-screen intent and foreground service types are commonly reviewed; confirm current requirements in the Policy > App content section).

### Notification listener access (`BIND_NOTIFICATION_LISTENER_SERVICE`)

Declared on `NotificappListenerService` [`app/src/main/AndroidManifest.xml`]. This is the core feature, not an add-on.

> Notificapp is a notification automation app. The user explicitly selects which apps to monitor and creates rules that act on those apps' notifications (dismiss, snooze, flash, alarm, send to a webhook the user configured) and extract fields such as amounts or tracking numbers. Notification Access is required to read those notifications and to dismiss or snooze them. Notifications from apps the user has not selected are ignored and never stored. All processing and storage happen on the device; nothing is sent to us or to third parties. Without this permission the app cannot function.

### USE_FULL_SCREEN_INTENT

Used by the alarm action: `AlarmService` raises `AlarmActivity` (`showWhenLocked`, `turnScreenOn`) as a call-style screen [`AndroidManifest.xml`, `core/notification/action/alarm/AlarmService.kt`].

> A user can attach an "Alarm" action to a rule (for example, a security-system or on-call notification). When that rule matches, the app rings an alarm and shows a full-screen Dismiss/Snooze screen, even when the device is locked, like an alarm clock or incoming call. The user creates and enables this action explicitly. The full-screen intent is used only for this alarm screen.

Note: the manifest itself says the permission is restricted on Android 14+. Verify in Play Console whether a declaration is required and which app category rules apply. The app has an in-app handling of the permission state; test it (see `manual-qa.md`).

### SYSTEM_ALERT_WINDOW

Optional "Display over other apps" access for the Open the notification and Open an app actions: on Android 10+ it lets `OpenNotificationActivity` start from the background [`AndroidManifest.xml`, `core/notification/action/opennotification/`, ADR 018].

> A user can attach an "Open the notification" or "Open an app" action to a rule. When that rule matches, the app opens the destination of the matched notification, as if the user had tapped it, or the main screen of the app the user picked. Android only lets a background app do this with Display over other apps. The access is optional and requested only from those actions' settings; without it the app posts an alert the user taps instead. The app does not draw overlays over other apps.

Verify in Play Console whether this access needs a declaration.

### FOREGROUND_SERVICE and FOREGROUND_SERVICE_MEDIA_PLAYBACK

`AlarmService` is declared with `foregroundServiceType="mediaPlayback"` and owns looping alarm audio plus vibration until the user dismisses or snoozes [`AndroidManifest.xml`, `AndroidAlarmPlayer.kt` uses `USAGE_ALARM`].

> The foreground service plays the alarm sound the user configured for a rule, continuously, until the user dismisses or snoozes it. It runs only while an alarm is ringing and shows an ongoing notification with Dismiss and Snooze actions. Media playback is the foreground service type that matches looping audio output. Demo video: trigger a rule with an alarm action, show the ringing screen and the ongoing notification.

Verify in Play Console whether a foreground-service-type declaration video is requested.

### POST_NOTIFICATIONS

> The app posts the ongoing alarm notification (with Dismiss/Snooze actions) while an alarm is ringing, and notifications for delivery and status features. The permission is requested at runtime on Android 13+.

### INTERNET, ACCESS_NETWORK_STATE, ACCESS_LOCAL_NETWORK

`INTERNET` is used by the webhook action only (OkHttp; `WebhookDeliveryWorker`, test-payload sender). `ACCESS_LOCAL_NETWORK` is declared for Android 17+ when targeting SDK 37, so webhooks can reach LAN hosts such as a Home Assistant instance [manifest comment, `PRIVACY.md`].

> Network access is used only to POST a webhook to a URL the user typed in, when a rule with a "Send webhook" action fires or when the user taps "Send test payload". Local network access lets the user target self-hosted LAN endpoints (for example Home Assistant). The app has no backend, no analytics, no update checks and no background calls to any server of ours. Failed deliveries are retried on-device using WorkManager.

`network_security_config.xml` permits cleartext HTTP globally, deliberately, because LAN webhook targets are commonly `http://`. Be ready to explain this if asked; verify in Play Console whether it raises any warning.

### VIBRATE

> Used for the vibration pattern of the alarm action, repeating while the alarm rings.

### Other manifest items worth knowing

- `<queries>` with `MAIN`/`LAUNCHER` intent: lists launchable apps for the app picker (`PackageManagerInstalledAppsProvider`). This is not `QUERY_ALL_PACKAGES`. Verify in Play Console whether the broad intent query needs justification.
- `TTS_SERVICE` query: Read aloud action (`AndroidTtsController`).
- `camera.flash` feature is `required="false"`: the torch action checks availability at runtime (`FlashAlertActionExecutor`). No CAMERA permission is declared.
- `BIND_QUICK_SETTINGS_TILE`: Quick Settings tile to pause monitoring (`MonitoringTileService`).

## 2. Data safety form (draft)

Re-check each answer against the live Play form; its wording changes. "Collected" in Play's definition means data transmitted off the device, so the on-device handling below is expected to be declared as not collected. Verify that interpretation in the Play Console help.

| Question | Draft answer | Evidence |
|---|---|---|
| Does the app collect or share user data? | No data is collected by the developer. Data leaves the device only to user-entered webhook URLs, on user-triggered actions. Verify in Play Console how to declare user-directed transfers to a destination the user chose. | `PRIVACY.md`; `WebhookDeliveryWorker.kt` |
| Notification content | Read and stored on device only (local database). Not sent to the developer. May be included in a webhook payload to the URL the user configured. | `features/notification/NotificappListenerService`; `core/notification/ProcessNotificationUseCase.kt` |
| Analytics / advertising / tracking SDKs | None | `gradle/libs.versions.toml` (no Firebase, GMS, ads, analytics); `PRIVACY.md` |
| Crash reporting | None sent. A crash report is written to app-private storage (`filesDir/crash/last_crash_report.txt`) and shared only when the user taps share in Settings. | `core/di/CrashModule.kt`, `core/crash/FileCrashReportStore.kt`, `SettingsViewModel.kt` |
| Data encrypted in transit | Webhook delivery uses whatever scheme the user enters. HTTPS if the user enters https; cleartext HTTP is permitted for LAN targets. Do not claim "all data encrypted in transit". | `res/xml/network_security_config.xml` |
| Data encrypted at rest | Yes, the Room database is SQLCipher-encrypted with a passphrase wrapped by an Android Keystore key. Backups are password-encrypted. | `core/data/local/security/DatabasePassphraseProvider.kt`, `core/di/DatabaseModule.kt`, `core/backup/BackupCrypto.kt` |
| Can users request data deletion? | Yes, in-app: clear captured data (Settings), retention window, or clear app data / uninstall. No server-side copy exists. | `core/notification/ClearCollectedDataUseCase.kt`, `EnforceRetentionUseCase.kt`, `PRIVACY.md` |
| Automatic cloud backup | Excluded entirely (database, shared prefs, files). Users move data with the in-app encrypted backup file. | `res/xml/data_extraction_rules.xml`, `backup_rules.xml` |
| Account creation | None | no auth code; `PRIVACY.md` |
| Credentials stored | Webhook auth values are stored in the encrypted database. A user-created backup contains them, encrypted with the user's password. | `core/backup/`, `docs/specs/backup/spec.md` |

Caveat: the privacy statement says the retry queue is "retried again the next time you open the app" and drains via WorkManager; confirm the code still matches before publishing the policy.

## 3. Content rating and target audience

- No user-generated content shared between users, no ads, no purchases, no location, no accounts [manifest; dependencies]. Answer the IARC questionnaire in Play Console honestly; verify the resulting rating there.
- Target audience: not designed for children. Choose an adult/general audience age group and avoid "appeals to children" signals; verify in Play Console (Families policy applies if children are targeted).
- Category suggestion: Tools or Productivity (verify).
- The app reads private notification content by design; the store description should say so plainly.

## 4. Privacy policy URL

- Source file: `PRIVACY.md` at the repo root (linked from README, onboarding and Settings per `docs/roadmap.md`).
- Play needs a public URL. Use the file's rendered URL on the default branch, for example `https://github.com/<owner>/<repo>/blob/main/PRIVACY.md` once the repo is public. The owner/repo path is not verified here; confirm the final URL and that it is reachable without login.
- The in-app link must point to the same URL.

## 5. Store listing assets

- Text: `fastlane/metadata/android/en-US/short_description.txt`, `full_description.txt` exist. Spanish listing text does not exist (the app ships `es`, see `res/xml/locales_config.xml`).
- Missing: screenshots (`fastlane/metadata/android/en-US/images/` is empty), feature graphic, hi-res icon. Check current required sizes in Play Console.
- Upload automation: `fastlane/Fastfile` lane `deploy_play_internal` skips metadata and images; the first upload for the app id must be manual (see `docs/RELEASING.md`).
