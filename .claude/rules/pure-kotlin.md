---
paths:
  - "app/src/main/kotlin/dev/gaferneira/notificapp/core/extraction/**"
  - "app/src/main/kotlin/dev/gaferneira/notificapp/core/notification/**"
  - "app/src/main/kotlin/dev/gaferneira/notificapp/domain/**"
  - "app/src/main/kotlin/dev/gaferneira/notificapp/features/notification/**"
---

# Pure-Kotlin core (extraction, domain, normalization)

- `domain/**` and `core/extraction` are pure Kotlin: no Android imports.
- `RuleMatcher`, `FieldExtractor`, `RuleEngine`: zero I/O, zero coroutines, zero `core.data` / `domain.repository` imports.
- `NotificationNormalizer` is pure too (takes `RawNotificationData`); only `RawNotificationReader` in `features/notification/` touches Android `StatusBarNotification` / `PackageManager` APIs.
- Hot paths run per notification: hoist `Regex`, `SimpleDateFormat` and similar out of per-item code.
- `NotificappListenerService` is an `@AndroidEntryPoint` with field injection (ADR 004).
