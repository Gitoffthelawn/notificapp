# ADR 010 – Action Execution via ActionExecutor Multibindings

## Status
Accepted

## Context
Rule actions (dismiss, snooze, reply, flash, alarm, read aloud, save data, send webhook) must be added without editing an OS-bound service, must report truthfully what happened, and some need the live `NotificationListenerService` instance, which Hilt cannot inject elsewhere.

## Decision
1. **One `ActionExecutor` per `ActionType`**, registered with Hilt multibindings (`@Binds @IntoMap @ActionTypeKey(...)` in `core/di/ActionModule.kt`). The contract is `suspend execute(notification, action, extractedFields): ActionOutcome` (`domain/action/ActionExecutor.kt`). `ActionDispatcher` looks up the executor for each enabled action: a missing executor yields `SKIPPED`, an exception yields `FAILED`, never a crash or silent no-op. Adding an action type is one class plus one binding.
2. **`SystemNotificationController`** is a narrow interface (`cancel`, `snooze`, `isDismissable`, `reply`, `mute`, `liveNotifications`) implemented by the listener service and published to a `@Singleton` `SystemNotificationControllerHolder` while connected. System-dependent executors read the holder and return `SKIPPED` when the listener is not connected, so they test with fakes.
3. **Outcomes** are `SUCCESS`, `FAILED`, `SKIPPED` and `SUPPRESSED` (matched but intentionally dropped, for example a throttle or cooldown window still open, or a terminal action that lost to another). `RuleExecution.actionResults` stores one `ActionResult {actionId, type, outcome, reason}` per enabled action in the JSON column `rule_executions.action_results`; `reason` is an optional stable snake_case code (for example `superseded_by_dismiss`). Actions run before the execution is saved, so the record reflects what happened; dry-run rules execute nothing and record no outcomes.
4. **Two-phase execution** is planned by the pure `ActionPlan` across all matched rules: phase one runs every rule's enabled non-terminal actions; phase two runs at most one terminal action (dismiss or snooze): the first dismiss in match order wins, otherwise the first snooze, and every other terminal action is recorded `SUPPRESSED` without running. Inside phase one, the actions that look up the live notification (`LIVE_NOTIFICATION_ACTION_TYPES`) run first, then one mute, then the rest, because a mute removes the notification for a moment. With a terminal action, the mute runs after it and only if the notification is still visible.

   A mute needs two steps: the listener hint that disables notification effects, and a 500 ms snooze. On Android 14 the hint alone did not stop a sound already playing (all 7.2 s were heard); with the snooze under 0.03 s were heard and the original returned silently after about 0.8 s (also verified on a Pixel 11 with Android 17, where a 3 s vibration never started). The hint is held until shortly after the repost (5 s at most). Not covered: duplicates and snooze releases never reach the actions, ongoing notifications cannot be snoozed, a separate group summary may play its own sound, and a mute waiting for a pass-through snooze runs late.
5. **Action configuration is schemaless**: `RuleAction.config: Map<String, String>`, so new action types need no schema change. It is accessed only through typed readers per action type (for example `getSnoozeDurationMinutes()`), never raw key lookups at call sites.
6. **Delegating executors** (alarm, webhook) return `SUCCESS` meaning "successfully initiated", not "effects finished" (ADR 013).

## Consequences

**Positive:**
- New actions are additive; no service surgery.
- Execution history is truthful, and failures and skips are visible to the user.
- Executors unit-test with fakes; `ActionModuleTest` guards that every `ActionType` has a binding.

**Negative:**
- Multibinding indirection is less discoverable than a `when` block (mitigated by listing all bindings in `ActionModule`).
- System-dependent executors must handle a disconnected listener (by design).
- Stringly-typed config trades compile-time safety for flexibility; the typed-reader convention is discipline, not enforcement.
