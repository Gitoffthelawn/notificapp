# Notificapp

**Take control of your Android notifications.**

[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg)](LICENSE)
[![Platform](https://img.shields.io/badge/Platform-Android-3DDC84.svg)](https://developer.android.com)
[![Release](https://img.shields.io/github/v/release/gaferneira/notificapp)](https://github.com/gaferneira/notificapp/releases/latest)
[![F-Droid](https://img.shields.io/f-droid/v/dev.gaferneira.notificapp?logo=fdroid)](https://f-droid.org/packages/dev.gaferneira.notificapp/)

Rules that act on your notifications automatically: dismiss the noise, snooze things until later, get alerted for what matters. And unlike other notification tools, Notificapp can also **read** them: it extracts the data inside (amounts, tracking numbers, dates) into a structured dataset you own. **If this notification, then that.** All on your device.

<a href="https://f-droid.org/packages/dev.gaferneira.notificapp/"><img src="https://fdroid.gitlab.io/artwork/badge/get-it-on.png" alt="Get it on F-Droid" height="80"></a>
<a href="https://github.com/gaferneira/notificapp/releases/latest"><img src="docs/media/download-apk.png" alt="Download the APK from GitHub Releases" height="80"></a>

| Rule details | Extracted data | Rule templates | Insights |
|:---:|:---:|:---:|:---:|
| <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/1_rule_details.jpg" width="200" alt="Rule details: which apps trigger the rule, its conditions and what it does"> | <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/2_extracted_data.jpg" width="200" alt="Extracted data: amounts pulled from payment notifications, grouped by day"> | <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/3_rule_templates.jpg" width="200" alt="Rule templates for finance, reminders and noise control"> | <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/4_insights.jpg" width="200" alt="Insights: captured notifications per day and runs per rule"> |

<p align="center"><img src="docs/media/demo.gif" width="280" alt="Demo: a bank alert becomes a row with amount, date and merchant, then a total and a CSV/JSON export"></p>

## What you can do

- **Track spending from your bank's notifications**: every *"You paid €12.50 at…"* becomes a row (amount, merchant, date). No bank API, no third-party finance app.
- **Keep every tracking number**: carrier, code and status from delivery notifications, in one searchable place.
- **Silence the noise**: auto-dismiss promo spam, snooze the group chat until after work.
- **Bridge notifications to other tools**: send extracted data to Home Assistant or any server with a webhook, or to Tasker and other apps on your phone.
- **Never miss a critical alert**: flash the camera light or ring an alarm, even on silent.
- **Own your data**: browse, filter and export it as CSV or JSON anytime.

## How it works

1. **Select apps to monitor**: only notifications from apps you enable are captured.
2. **Create a rule from a real notification**: match on app, text, or a detected amount (e.g. "amount > 500"), or start from a template.
3. **Choose what happens**: pick one or more of the [14 actions](#actions).
4. **Rules run automatically** as notifications arrive. Test them against past notifications or in dry-run mode first.

## Actions

A rule can run one or more of these when a notification matches:

| Action | What it does |
|--------|--------------|
| **Handle the notification** | |
| Dismiss notification | Removes it from the notification shade |
| Snooze notification | Hides it and brings it back after a delay or at set times, or lets one through and holds the rest for a while |
| Tap a notification button (beta) | Presses one of its buttons, such as "Mark as read" or "Archive" |
| Open the notification (beta) | Opens what you'd get by tapping it, automatically or with one tap |
| Open an app (beta) | Opens the main screen of an app you choose, automatically or with one tap |
| Send reply (beta) | Replies with your text, in apps that support direct reply |
| **Get my attention** | |
| Create alarm | Rings and vibrates, with an optional full-screen alarm, its own snooze and repeat reminders |
| Flash alert | Blinks the camera flash |
| Read aloud | Speaks a message built from the notification's data, using on-device text-to-speech |
| Quick actions | Posts a notification with up to 3 buttons: copy, share, call, open a link, open in maps, add to calendar or details |
| **Capture & share** | |
| Extract data | Saves amounts, dates, codes and other fields as structured records you can search, total and export |
| Copy to clipboard | Copies text from the notification, such as a one-time code |
| Send webhook | Sends the data to your own server or service with an HTTP POST |
| Send to another app | Passes the data to Tasker, Home Assistant, ntfy or any app that receives Android broadcasts |

**Rules match on** the app, title, text (including regular expressions), a number or amount, an extracted value, the day of the week or the time of day. See [Capabilities](docs/capabilities.md) for every option and limit.

## Install

- **[F-Droid](https://f-droid.org/packages/dev.gaferneira.notificapp/)** (recommended): automatic updates through the F-Droid client.
- **[GitHub Releases](https://github.com/gaferneira/notificapp/releases/latest)**: the signed APK, for manual installs.

Both ship the same developer-signed APK (F-Droid verifies it with a reproducible build), so you can switch between them without reinstalling or losing data.

After installing, grant Notification Access when prompted. Requires Android 8.0+.

## Privacy

Notification access is one of Android's most sensitive permissions: it can see private messages and one-time codes. Notificapp's answer:

- **Everything stays on your device**: an encrypted local database, no cloud, no account, no sync
- Only apps you explicitly select are captured
- No analytics, no telemetry, no third-party SDKs
- Network use is opt-in: webhooks to *your* servers, configured per rule ([ADR 012](docs/adr/012-local-first-network-policy.md))
- Fully open source under GPL-3.0, so all of the above is auditable

Details in [PRIVACY.md](PRIVACY.md).

## Building from source

Requirements: Android Studio (latest stable), JDK 17+ (release builds use JDK 21, see [RELEASING.md](docs/RELEASING.md)).

```bash
git clone https://github.com/gaferneira/notificapp.git
cd notificapp
./gradlew assembleDebug
```

The APK is in `app/build/outputs/apk/debug/`.

## Contributing

Contributions are welcome, **including from non-programmers**:

- 📖 Start with [CONTRIBUTING.md](CONTRIBUTING.md)
- 🧩 **Know an app worth automating or extracting data from?** Open a [rule request](../../issues/new?template=rule_request.yml). Community rules are the heart of this project.
- 🐛 [Report bugs](../../issues/new?template=bug_report.yml) · 💡 [Suggest features](../../issues/new?template=feature_request.yml)
- 🌍 **Translations**: available in English and Spanish. Want your language? Open an [issue](../../issues/new/choose).
- 🔒 Security issues: see [SECURITY.md](SECURITY.md) (never public issues)

## Support the project

Notificapp is free, ad-free and has no tracking, and it will stay that way. If it saves you time, you can buy me a coffee:

<a href="https://buymeacoffee.com/gaferneira"><img src="https://cdn.buymeacoffee.com/buttons/v2/default-yellow.png" alt="Buy Me A Coffee" height="50"></a>

Starring the repo and sharing the rules you build help just as much.

## Documentation

| Doc | Contents |
|-----|----------|
| [Capabilities](docs/capabilities.md) | Every shipped feature: conditions, extraction methods, actions, screens |
| [Roadmap](docs/roadmap.md) | Product direction, what's next, what's out of scope |
| [Architecture](docs/ARCHITECTURE.md) | MVI + feature-first structure, rule pipeline, coding standards |
| [ADRs](docs/adr/) | Architecture decision records |
| [Releasing](docs/RELEASING.md) | Versioning, release script, F-Droid reproducible builds |
| [Privacy](PRIVACY.md) | What the app can see, stores, and (never) sends |

## Tech stack

Kotlin · Jetpack Compose + Material 3 · MVI · Hilt · Room + SQLCipher · Navigation3 · Paging3 · Coroutines/Flow · JUnit 5 + Kotest + MockK

## License

[GPL-3.0](LICENSE): free to use, study, modify, and share; forks stay open source.
