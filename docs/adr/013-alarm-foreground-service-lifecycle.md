# ADR 013 – Foreground Service Owns Alarm Lifecycle; Executor Delegates

## Status
Accepted

## Context
The `CREATE_ALARM` action (ADR 010) needs a user-visible lifecycle that lasts until dismissal, snooze, a stop request, or the configured silence timeout. A coroutine on the listener's scope, cancelled on listener disconnect and with no stop handle, cannot provide one. The alarm is also the app's self-posted ongoing notification and foreground service.

## Decision
1. **A started foreground `AlarmService` owns the ring.** `AlarmActionExecutor` does not play audio; it delegates through the narrow `AlarmController` seam, whose Android implementation (`AndroidAlarmController`) calls `startForegroundService`. The service owns looping playback, repeating vibration, the ongoing notification with Dismiss and Snooze actions, and the stop and snooze paths. Commands are one-way intents (`ACTION_START`, `ACTION_DISMISS`, `ACTION_SNOOZE`, `ACTION_STOP_FOR_SOURCE`), not binding. `AlarmActivity` is the full-screen, phone-call-style UI raised over the lock screen; its Dismiss and Snooze buttons drive the same service stop path and never own the ring.
2. **Completion semantics:** for an executor that hands off to a longer-lived owner, `ActionOutcome.SUCCESS` means "successfully initiated", not "effects finished". The executor returns `SKIPPED` when the alarm cannot be started safely and `SUPPRESSED` when a per-action cooldown window is still open.
3. **Looping via `MediaPlayer` (`isLooping = true`)** rather than `Ringtone.setLooping` (API 28+), for one code path across the supported range (minSdk 26). `AndroidAlarmPlayer` is bound `@Singleton` so `stop()` acts on the same player `play()` started. Audio focus (`USAGE_ALARM`) is held while ringing and abandoned on stop.
4. **Foreground-service type `mediaPlayback`**, the honest typed category for an audio-playing service.
5. **Snooze re-ring** uses inexact `AlarmManager.setAndAllowWhileIdle`, which fires through Doze without `SCHEDULE_EXACT_ALARM`. The re-ring is a `PendingIntent` carrying the captured sound and vibration options. Snooze is per action (enabled flag, duration in minutes, maximum count); when snooze is disabled or exhausted, snooze stops the alarm instead. Dismissing the triggering notification cancels the ring and any pending re-ring (`ACTION_STOP_FOR_SOURCE`).
6. **A stoppable alarm or no alarm.** Dismiss and Snooze live on the ongoing notification, so the alarm refuses to ring when app notifications or the Alarms channel are disabled (`AndroidAlarmController.start` returns `false`, the executor reports `SKIPPED`, and the service re-checks for the snooze re-ring path), rather than ringing with no way to stop it.
7. **The service owns the silence timeout.** Finite sessions hold a bounded partial wake lock so the timeout can run with the screen off. The service releases the lock on stop, replacement, or destruction. Timeout stops the same playback and UI as dismissal and posts a silent missed-alarm notification for real alarms. Snoozing starts a fresh timeout on the next ring.

## Consequences

**Positive:**
- Alarms have visible stop controls and can silence themselves after a per-rule duration.
- Playback lifetime is independent of the notification pipeline, so listener disconnects do not orphan a ring.
- The `AlarmController` seam keeps `AlarmActionExecutor` a pure unit test.

**Negative:**
- Foreground-service start restrictions and permissions (`FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MEDIA_PLAYBACK`, `POST_NOTIFICATIONS`, `USE_FULL_SCREEN_INTENT`) must be verified on device across API levels.
- The `@Singleton` scope of `AndroidAlarmPlayer` is load-bearing but not compiler-enforced.
- Service, notification and `AlarmManager` wiring is framework code with thin unit coverage and relies on manual on-device verification.
- "SUCCESS means initiated" is a convention for future delegating actions, not a type-level guarantee.
