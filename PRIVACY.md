# Privacy Policy

Notificapp acts on your notifications — automating them and extracting data from them — **entirely on your device**. This document explains exactly what the app can see, what it stores, and what leaves your phone (spoiler: nothing, unless you set it up).

Because Notificapp is open source, you don't have to take any of this on faith — every claim below can be verified in the code.

## The permission we ask for, and why

Notificapp requests **Notification Access** (`BIND_NOTIFICATION_LISTENER_SERVICE`). This is a powerful, sensitive permission: it lets an app read the content of every notification on your device, which can include private messages, one-time passcodes (OTPs), and financial information.

Notificapp needs it for one purpose: reading the text of notifications **from the apps you explicitly select** so it can extract structured data using your rules.

## Optional: Display over other apps

**Display over other apps** (`SYSTEM_ALERT_WINDOW`) is optional and off by default. Notificapp works without it, and only you can turn it on, by allowing it manually in Android's settings.

It is used by two actions, "Open the notification" and "Open an app": on Android 10 and later, it lets a rule open the matched notification, or the app you chose, automatically. Without it, Notificapp shows an alert that you tap instead.

Notificapp does not use it to draw over other apps, read your screen, or collect any data. You can turn it off at any time in Android's settings.

## What we collect and where it lives

- **Notifications from monitored apps only.** Notifications from apps you haven't selected are ignored and never stored. Notifications without meaningful text content are skipped.
- **Everything stays on your device**, in a local database in the app's private storage. There is no cloud, no sync, no server — we don't operate any backend at all.
- **Extracted data** (the fields your rules pull out of notifications) is stored in the same local database.

## What we never do

- No sharing of your data unless you set it up: through a webhook, or through the actions described in [Actions that share data](#actions-that-share-data)
- No analytics, telemetry, automatic crash reporting, or tracking of any kind (the local crash report below is never sent by the app)
- No advertising, no third-party SDKs that phone home
- No accounts, no login, no cloud AI

## Actions that share data

No rule shares anything until you add one of these actions and turn the rule on:

- **Send webhook** sends data to the URL you configure. See [Network access](#network-access).
- **Send to another app** passes the values you choose, which can include the notification's text, to other apps on your phone. You can limit it to one app. Otherwise, any app listening for that broadcast can read them. What the receiving app does with the data, including sending it over the internet, is up to that app and its own privacy policy.
- **Send reply** (beta) answers a notification through the app that posted it, using the text you wrote. That text can include details from the notification. The app then sends it like any reply you type yourself, so it reaches the people in that conversation.

**Copy to clipboard** and the buttons in **Quick actions** (such as Share, Copy or Open link) can also hand text to other apps. Copy to clipboard runs when the rule matches; Quick actions buttons do nothing until you tap them.

If your phone has a screen lock, Notificapp asks for it before you turn on a rule that uses Send webhook or Send to another app. While one is on, it shows a "Forwarding active" notification.

## Network access

Notificapp requests three network-related permissions:

- **INTERNET**: used for exactly one thing, sending webhook requests to a URL *you* configure. A request is sent when a rule with a "Send webhook" action fires, when a queued delivery is retried, or when you tap "Send test payload" in the webhook editor. No other network traffic happens: no analytics, no update checks, no background calls to anything else.
- **ACCESS_NETWORK_STATE**: lets the app notice when the device's network changes, so a webhook delivery that could not reach its target is retried sooner. It reads connectivity state only and sends nothing.
- **ACCESS_LOCAL_NETWORK** (Android 17 and later): required by Android to reach hosts on your local network, such as a Home Assistant server at home. The webhook editor asks for it when you test or save a webhook; it is not used for anything else.

The destination URL, any custom headers, and the authentication method/value are entirely user-configured. Notificapp never sends data to a URL you didn't enter yourself, and there is no server of ours involved.

## Retry queue for webhook deliveries

When a rule with a "Send webhook" action fires, the delivery isn't sent inline — it's handed to a small on-device retry queue (`webhook_deliveries`) so a temporary network hiccup or a slow endpoint doesn't drop it silently. That queue is treated exactly like the webhook's own authentication value:

- **Encrypted at rest.** The queued payload (which can carry extracted notification data) lives in the same SQLCipher-encrypted database as everything else in the app — there is no separate, unencrypted staging file or cache.
- **Never logged.** The payload body, the destination URL, request headers, and the authentication value are never written to logs, exceptions, or crash output, in the queue or anywhere else in the delivery path. Log lines only ever reference the webhook's internal id, never its contents.
- **Local only, drained automatically.** A queued row is deleted as soon as delivery succeeds. If it fails, it's retried on-device (WorkManager). When the target can't be reached from the network you are on (for example a home server while you are away), the delivery is retried every 15 minutes with no limit on the number of attempts, and sooner when your device's network changes. When the server answers with an error, it is retried a limited number of times (after 1, 5 and 30 minutes) and then marked as failed. Requests rejected as misconfigured (for example a wrong URL or credentials) are not retried. Failed rows are tried again the next time you open the app. Nothing about the queue introduces a new network destination — deliveries only ever go to the URL you configured for that webhook.

## Local crash report

If the app crashes, it writes one plain-text report to a file in its private storage (`crash/last_crash_report.txt`, overwritten on each crash). It contains the time, the app version, the Android SDK version, the device manufacturer and model, the thread name and the stack trace. It never contains logs, rules or database contents, although a stack trace's error message could incidentally include text from the failing operation.

- **Stored only on your device.** The app never sends it anywhere, automatically or otherwise.
- **Shared only if you choose.** After a crash, Settings > About shows a "Last crash report" row with Share (it opens Android's share sheet so you decide where it goes) and Delete.

## Your controls

- **Choose monitored apps**: only apps you enable are captured; change the list anytime in Settings
- **Pause entirely**: revoke Notification Access in Android's system settings at any time
- **Delete your data**: remove captured notifications and extracted data from within the app, or clear all app data via Android settings — it's gone, because there was never a copy anywhere else
- **Export your data**: your extracted data is yours; export features keep it portable

## A note on sensitive notifications

Be deliberate about which apps you monitor. If you enable an app that delivers OTPs or private messages, that text will be stored in Notificapp's local database like any other notification. If your threat model includes someone with physical access to your unlocked device, prefer monitoring only the apps you need, and delete captured data you no longer use.

## Contact

Questions or concerns: open a [GitHub issue](../../issues), or for security matters see [SECURITY.md](SECURITY.md).
