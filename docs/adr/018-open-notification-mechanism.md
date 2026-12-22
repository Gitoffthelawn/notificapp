# ADR 018 – Open the Notification with a Focused Activity or a One-Tap Alert

## Status
Accepted

## Context

The Open the notification action uses the tap target attached to the matched notification. Android 10 and later limit activity launches from the background, and newer releases also require explicit opt-in when sending a `PendingIntent`. A blocked launch can fail silently, so an attempted send cannot reliably trigger a fallback.

An emulator spike tested activity targets with another app in front, with the screen off and with a PIN lock. The versions differed as follows.

| Mechanism | API 33 | API 34 | API 35 | API 36 | API 37 |
|---|---|---|---|---|---|
| Direct send with sender opt-in and Display over other apps allowed | Blocked | Blocked | Blocked | Opened with `ALLOW_ALWAYS` | Opened with `ALLOW_ALWAYS` |
| Notificapp activity with Display over other apps allowed | Opened | Opened | Opened | Opened | Opened |
| Tap a Notificapp alert carrying the original tap target | Opened | Opened | Opened | Opened | Opened |

The activity also opened after PIN entry, and the alert opened after tapping it and entering the PIN. The unlocked alert was tested without the permission on all five versions. The PIN alert was tested without the permission on API 34 and with it on the other versions. Results come from Google emulator images. Physical devices, OEM variants, real 2FA apps and API 26–32 were untested.

## Decision

### 1. Start a Notificapp activity when Android permits it

On API 29+ this requires Display over other apps (`SYSTEM_ALERT_WINDOW`). On API 26–28 the app uses the direct route without that grant. The activity waits for window focus before requesting keyguard dismissal or sending the original `PendingIntent` with sender opt-in. When a secure lock is active, the rule can ask the user to unlock or skip the action. The activity is transparent while unlocked and stays out of Recents.

### 2. Otherwise post an alert with the original tap target

The alert's `contentIntent` is the notification's original `PendingIntent`. SystemUI handles the tap and unlock. If the app or the alert channel cannot post notifications, the action skips. On API 31+ a known broadcast or service tap target can be sent without launching an activity or posting an alert.

### 3. Open an app uses the same two routes

The Open an app action reuses this mechanism with a different target: an immutable activity `PendingIntent` for the chosen package's launch intent, resolved when the rule runs. Both actions share the planner, capability, lock options and alert channel. The app alert's tag includes the chosen package, so one notification can keep an alert per destination. A package that is missing or has no launcher activity skips. On the automatic route the newest request replaces the previous one, because both actions share one activity, so a rule with both open actions ends on a single screen. The alert route shows both.

## Consequences

**Positive**

- `SYSTEM_ALERT_WINDOW` is optional. The editor explains the route this phone can take and lets the user save in every permission state.
- The one-minute expiry limits stale requests. A newer direct request replaces the one waiting for unlock.

**Negative**

- Automatic opening can interrupt the app in front. Without the special permission on API 29+, an activity target needs a tap and Notificapp must be able to post the alert.
- History shows “Requested” because Android does not confirm whether the target opened.

## Alternatives considered

- **Send the original `PendingIntent` from the background with sender opt-in.** API 33–35 blocked the launch even with Display over other apps enabled. API 36–37 opened with the permission and `ALLOW_ALWAYS`, which leaves the earlier versions uncovered.
- **Use a full-screen notification intent.** This only adds waking a locked phone to the alert route. Android 14+ makes it another special permission, and with the phone in use it still requires a tap.
