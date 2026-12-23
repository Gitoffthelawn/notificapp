## Purpose

Defines how a matched rule's actions are executed on-device: one `ActionExecutor` per `ActionType` (via Hilt multibindings), how action configuration is persisted, and how per-action results are recorded so execution history reflects what actually happened and keeps its meaning after the rule is edited or deleted.
## Requirements
### Requirement: Action config persistence
The system SHALL persist the `config` map of each `RuleAction` to the database so that action parameters (e.g., snooze duration) survive save/load cycles. The `RuleActionEntity` SHALL include a `config` TEXT column storing JSON-serialized `Map<String, String>`. Mappers SHALL round-trip the config without data loss.

#### Scenario: Snooze duration survives database round-trip
- **WHEN** a rule with a snooze action configured for 30 minutes is saved and then loaded
- **THEN** the loaded `RuleAction` has `config["snooze_duration_minutes"] == "30"`

#### Scenario: Action with empty config
- **WHEN** a rule with a dismiss action (no config) is saved and loaded
- **THEN** the loaded `RuleAction` has an empty `config` map

### Requirement: SBN key captured with notifications
The system SHALL capture and persist the `StatusBarNotification.key` when storing incoming notifications. The domain `Notification` model and `NotificationEntity` SHALL include an `sbnKey` field.

#### Scenario: SBN key stored on notification capture
- **WHEN** the `NotificappListenerService` receives a notification with SBN key `0|com.example|123|null|10042`
- **THEN** the persisted `Notification` has `sbnKey == "0|com.example|123|null|10042"`

### Requirement: Group summaries are not captured
The system SHALL NOT capture a notification that carries `FLAG_GROUP_SUMMARY`: it is not stored, no rule is evaluated against it and no action runs on it. Messaging apps post each message as a grouped child plus a summary repeating its text, so the child is captured and the summary adds nothing. Acting on the summary would also break snoozing: Android snoozes a group's summary together with its only child, and a summary re-processed at the release would snooze the whole group again (see "Snooze release is not immediately re-batched" in `docs/specs/snooze-scheduling/spec.md`). Trade-off: an app that flags a standalone notification as a group summary is not captured either.

#### Scenario: WhatsApp-style message
- **WHEN** an app posts a grouped child and then a group summary with the same title and text
- **THEN** only the child is captured and evaluated against rules
- **AND** the summary is skipped before normalization, leaving it in the shade untouched

### Requirement: Dismiss action execution
The system SHALL dismiss the Android notification when a matched rule has an enabled `DISMISS_NOTIFICATION` action. Dismissal SHALL use `NotificationListenerService.cancelNotification(sbnKey)`.

#### Scenario: Rule with dismiss action dismisses notification
- **WHEN** a notification matches a rule that has an enabled `DISMISS_NOTIFICATION` action
- **THEN** the system calls `cancelNotification()` with the notification's SBN key
- **AND** the notification is removed from the Android notification shade

#### Scenario: Non-clearable or no-longer-active notification is skipped
- **WHEN** the matched notification is ongoing / non-clearable (`StatusBarNotification.isClearable` is false) or is no longer in `activeNotifications`
- **THEN** the system does NOT call `cancelNotification()`
- **AND** the outcome is `SKIPPED`, not `SUCCESS`

#### Scenario: Disabled dismiss action is not executed
- **WHEN** a notification matches a rule that has a disabled `DISMISS_NOTIFICATION` action
- **THEN** the system does NOT call `cancelNotification()`
- **AND** the notification remains in the notification shade

### Requirement: Keep only the latest action execution
When a matched rule has an enabled `KEEP_LATEST` action, the system SHALL dismiss (`cancelNotification(sbnKey)`) the older notifications that are all of: active in the shade; of the same package as the new notification and in the action's scope; under another `sbnKey`; posted before it; clearable; not a group summary; and already matched by this same rule in a live run. It SHALL NOT touch the new notification.

- `keep_latest_scope` is `conversation` (default; absent or unknown means this) or `app`. A conversation is the one of "Mute only repeats": the package plus the `shortcutId`, else plus the normalized title; with neither, no conversation is known and nothing is dismissed. Both sides are read from the notifications themselves: the live ones through `activeNotifications`, as at capture.
- "Matched by this rule" is read from the stored executions, so it survives a restart. Only the latest notification stored under a key counts, so a key an app reused for something the rule did not match is left alone. Dry-run matches never count, and neither does a match whose history is gone.
- The new notification's execution is saved after its actions run, so only earlier matches are seen. An older post never dismisses a newer one; at the same post time the one with the larger `sbnKey` dismisses the other, so two can never dismiss each other.
- It runs with the other non-terminal actions, so it still runs when the new notification is then dismissed or snoozed.
- `SUCCESS` with reason `older_dismissed` when it dismissed some, `nothing_older` when there was none. `SKIPPED` when the listener is not connected, the notification has no `sbnKey`, or Android does not list the active notifications. `FAILED` when reading them or the history throws.
- Its cancels are listener cancels: they do not end an "only repeats" mute window. Dismissed notifications stay in the Inbox.

Limits: a notification that is snoozed at that moment (including a mute's momentary snooze) is not in the shade and stays; two matches processed at the same moment may both stay until the next one.

#### Scenario: Older one of the conversation
- **WHEN** a second notification of a conversation matches the rule while the first is still in the shade
- **THEN** the first is dismissed, the second stays and the outcome is `SUCCESS` with `older_dismissed`

#### Scenario: Another conversation
- **WHEN** the scope is `conversation` and the older notification belongs to another one
- **THEN** it stays

#### Scenario: Whole app
- **WHEN** the scope is `app`
- **THEN** every older notification of that app that the rule matched is dismissed

#### Scenario: Not matched by the rule
- **WHEN** an older notification of the conversation was never matched by this rule in a live run
- **THEN** it stays

#### Scenario: Dry run
- **WHEN** a dry-run rule with this action matches
- **THEN** nothing is dismissed

### Requirement: Mute notification action execution
The system SHALL silence a matching notification when a matched rule has an enabled `MUTE_NOTIFICATION` (BETA, no config) action: the notification leaves the shade for a moment and returns without sound. A listener cannot edit another app's notification, so it SHALL request `HINT_HOST_DISABLE_NOTIFICATION_EFFECTS` and then snooze the notification for 500 ms. Both steps are needed: on Android 14 the hint alone did not stop a sound that was already playing (the full 7.2 s were heard), while the hint plus the snooze left about 0.02 s of sound and the original returned silently after about 0.8 s (verified on Android 14 and 17).

The repost SHALL be marked as an expected release before the snooze, so it is neither captured nor processed again. The hint SHALL be released 500 ms after the repost is observed (Android decides the alert after notifying listeners), or 5 s after the request if no repost comes, and SHALL stay while any other muted notification is still to be reposted. It SHALL also be released when the listener disconnects or is destroyed, where Android still allows it. None of this blocks the pipeline.

A notification that is no longer live or not clearable (ongoing) SHALL be `SKIPPED` without expecting a repost, requesting the hint or snoozing. A request that throws SHALL be `FAILED`, dropping the expected release and the hint. `SUCCESS` means the mute was requested, not that Android honoured it. The mute executes at most once per notification (see "Two-phase action execution across matched rules").

Limitations: a very short sound may be heard; the hint is device-wide, so another alert arriving meanwhile is muted too; a notification that never reaches rule evaluation is not muted, including one skipped as a duplicate by the deduplicator, a recognised snooze release, and any notification while monitoring is paused; ongoing notifications are skipped; a sound played by a separate group summary may not be cut; a mute waiting for a snooze that lets the notification through runs late.

#### Scenario: Matching notification is muted and returns
- **WHEN** a notification matches a rule with an enabled `MUTE_NOTIFICATION` action
- **THEN** the hint is requested and the notification is snoozed for 500 ms
- **AND** the repost is not processed again
- **AND** the outcome is `SUCCESS`

#### Scenario: Hint release
- **WHEN** the muted notification is reposted and no other muted notification is pending
- **THEN** the hint is released 500 ms later

#### Scenario: Repost never comes
- **WHEN** no repost is observed
- **THEN** the hint is released 5 s after the request

#### Scenario: Mute skipped
- **WHEN** the listener is not connected, the notification has no `sbnKey`, is no longer live, or is ongoing
- **THEN** no hint is requested, nothing is snoozed and the outcome is `SKIPPED`

#### Scenario: Mute request fails
- **WHEN** requesting the mute throws
- **THEN** the outcome is `FAILED` and no repost is expected

#### Scenario: Duplicate is not muted
- **WHEN** the deduplicator skips a notification
- **THEN** no hint is requested for it

#### Scenario: Dry run
- **WHEN** a dry-run rule with a mute action matches
- **THEN** no hint is requested

### Requirement: Mute only repeats
A `MUTE_NOTIFICATION` action SHALL read `mute_mode` (`only_repeats`; absent or unknown means every match) and, for "only repeats", `mute_window_minutes` (default 10, clamped to 1..1440) and `mute_alert_after_read` (only `false` turns it off; absent or unknown is on). With "only repeats", the first notification of a conversation alerts and later ones within the window are muted.

- A conversation is the package plus the notification's `shortcutId` when present, else the package plus the normalized title, else the package. The `sbnKey` is not used, because some apps reuse one id for every conversation. The `shortcutId` is held in memory only: it is never stored, exported, shared or logged.
- The window is fixed and opened by the notification that alerted, per rule, action and conversation. A muted repeat does not extend it. A different window length starts fresh; a changed `mute_alert_after_read` applies to the open window without restarting it.
- With `mute_alert_after_read` on, the window also ends once a notification the conversation posted while it was open is gone because the user saw it, so the next message alerts and opens a new window. A click, a swipe or clear all ends it at once. A removal by the app (cancel, cancel all, cancelled group summary) ends it only if the conversation does not post again within 1 second, which is a refresh. A snooze (including the mute's own), a cancel by a notification listener (including this app's) and every other removal reason are ignored. An `sbnKey` shared by several conversations ends the windows of all of them. With it off, the window always lasts its whole length.
- "Every match" mutes are considered first. A notification that gets muted opens no window. One that stays audible (including when the mute is `SKIPPED` or `FAILED`) opens a window for every "only repeats" mute that has none. A first notification for one rule does not stop another rule's mute.
- A dismiss or snooze that removes the notification opens no window. Dry-run rules open none.
- A first match records `SUCCESS` with reason `first_alerted`, without requesting a mute. A muted repeat records `SUCCESS` with reason `repeat_muted`. An "only repeats" mute has no reason when the mute did not succeed, or when another mute silenced the notification.

Limits: the app only sees that the notification is gone, not that the chat was read, so swiping it away also ends the window, and reading the chat in an app that leaves its notification up does not. The windows live in memory, so after a process restart the next message may alert once more. A message identical to one seen recently is skipped as a duplicate and is therefore not muted.

#### Scenario: Second message of a conversation
- **WHEN** two notifications of one conversation match an "only repeats" mute within its window
- **THEN** only the second is muted
- **AND** a notification from another conversation is not

#### Scenario: Window elapses
- **WHEN** a match arrives after the window opened by the last audible one has elapsed
- **THEN** it is not muted and opens a new window

#### Scenario: Chat read
- **WHEN** the user opens or swipes away the notification of a conversation with an open window and `mute_alert_after_read` on
- **THEN** the next message of that conversation alerts and opens a new window

#### Scenario: App refreshes its notification
- **WHEN** the app removes the notification and posts the conversation again within 1 second
- **THEN** the window stays open and the message is muted

#### Scenario: Alert after read is off
- **WHEN** `mute_alert_after_read` is `false` and the user reads the chat within the window
- **THEN** the next message is still muted

#### Scenario: Removed notification
- **WHEN** a dismiss removes a notification that matched an "only repeats" mute
- **THEN** the next one of that conversation is not muted

### Requirement: Snooze action triggers scheduling
The system SHALL snooze or drop the Android notification when a matched rule has an enabled `SNOOZE_NOTIFICATION` action, using `NotificationListenerService.snoozeNotification(sbnKey, durationMs)` for delivery-delaying modes and `SystemNotificationController.cancel(sbnKey)` for the drop path (not `AlarmManager` — no separate scheduling infrastructure is involved). The action's `config` map SHALL determine behavior, based on `snooze_mode`:

- **`DURATION` mode (default):** the duration is read directly from `snooze_duration_minutes` in the config, defaulting to 15 minutes if not specified, converted to milliseconds.
- **`SCHEDULED` mode:** the duration is computed as the time remaining until the next configured checkpoint (see the `snooze-scheduling` capability for checkpoint computation). If the current match is recognized as the release of a previously scheduled checkpoint, the system SHALL NOT snooze it again — the notification is left to show as posted. If the current time falls outside a configured recurrence window, the system SHALL NOT snooze it — the notification passes through immediately.
- **`THROTTLE` mode:** the first match within the configured window SHALL post normally (no `snoozeNotification()` call); every subsequent match within that same window SHALL be dropped via `SystemNotificationController.cancel(sbnKey)` (never delayed, queued, or rescheduled). See the `snooze-scheduling` capability for window and scope semantics.

#### Scenario: Rule with duration-mode snooze action
- **WHEN** a notification matches a rule with an enabled `SNOOZE_NOTIFICATION` action in `DURATION` mode configured for 10 minutes
- **THEN** the system calls `snoozeNotification(sbnKey, 10 * 60_000L)`

#### Scenario: Snooze with default duration
- **WHEN** a notification matches a rule with an enabled `SNOOZE_NOTIFICATION` action in `DURATION` mode with no duration configured
- **THEN** the system snoozes for 15 minutes (default)

#### Scenario: Rule with scheduled-mode snooze action before the checkpoint
- **WHEN** a notification matches a rule with an enabled `SNOOZE_NOTIFICATION` action in `SCHEDULED` mode
- **AND** the current time is before the next configured checkpoint
- **THEN** the system snoozes the notification until that checkpoint

#### Scenario: Scheduled-mode release is not re-snoozed
- **WHEN** a notification reappears because a scheduled `SCHEDULED`-mode snooze checkpoint was reached
- **AND** the reappearance re-matches the same rule
- **THEN** the system does NOT call `snoozeNotification()` again for it
- **AND** the notification remains visible

#### Scenario: Scheduled-mode match outside the recurrence window
- **WHEN** a notification matches a rule with an enabled `SNOOZE_NOTIFICATION` action in `SCHEDULED` mode with a recurrence window configured
- **AND** the current time is outside that window
- **THEN** the system does NOT snooze the notification
- **AND** it remains visible as posted

#### Scenario: Disabled snooze action is not executed
- **WHEN** a notification matches a rule that has a disabled `SNOOZE_NOTIFICATION` action
- **THEN** the system does NOT call `snoozeNotification()`

#### Scenario: Throttle mode delivers the first match in a window
- **WHEN** a notification matches a rule with an enabled `SNOOZE_NOTIFICATION` action in `THROTTLE` mode
- **AND** no prior delivery is recorded for that action+app within the configured window
- **THEN** the notification posts normally
- **AND** the system does NOT call `snoozeNotification()` or `cancel()`

#### Scenario: Throttle mode drops a subsequent match in the same window
- **WHEN** a notification matches a rule with an enabled `SNOOZE_NOTIFICATION` action in `THROTTLE` mode
- **AND** a match for the same action+app already delivered inside the current window
- **THEN** the system calls `cancel(sbnKey)` for the new match
- **AND** it does NOT call `snoozeNotification()`

### Requirement: Throttle-suppressed matches are recorded with a distinct outcome
The system SHALL record a match suppressed by `THROTTLE` mode in `RuleExecution` history using a dedicated `ActionOutcome` value distinct from `SUCCESS`, `FAILED`, and `SKIPPED`, so the audit trail can distinguish "matched but muted by throttle" from other outcomes.

#### Scenario: Suppressed match is visible in execution history
- **WHEN** a match is dropped by an enabled `THROTTLE`-mode `SNOOZE_NOTIFICATION` action
- **THEN** a `RuleExecution` record is created for that match
- **AND** its action outcome is the throttle-suppressed value, not `SUCCESS`, `FAILED`, or `SKIPPED`

#### Scenario: Delivered throttle match records success
- **WHEN** a match is the first-through delivery of a `THROTTLE`-mode `SNOOZE_NOTIFICATION` action
- **THEN** the recorded action outcome is `SUCCESS`

### Requirement: Per-action results are a snapshot
The system SHALL record, on each `RuleExecution`, one action result per enabled action of the matched rule, in rule order, as `{actionId, type, outcome?, reason?}` in the single `rule_executions.action_results` JSON column (a DTO with stable `@SerialName`s). `type` is copied from the action at execution time, so history never depends on the current rule. `outcome` is absent for dry-run matches (nothing ran). `reason` is an optional stable snake_case code, absent unless the pipeline knows one (currently `superseded_by_dismiss` / `superseded_by_snooze` for `SUPPRESSED` terminal actions and mutes, `first_alerted` / `repeat_muted` for "only repeats" mutes, and `older_dismissed` / `nothing_older` for keep-latest). Decoding SHALL be tolerant (ADR 015): an entry with an unknown type or a malformed element is skipped, an unknown outcome name keeps the entry with no outcome, and malformed JSON yields no results; none of these ever fails the execution.

#### Scenario: History keeps the action type after the action is removed
- **GIVEN** an execution recorded a webhook action
- **WHEN** the action (or the whole rule) is later deleted
- **THEN** the execution still shows it as a webhook action with its recorded outcome

#### Scenario: Unknown values degrade gracefully
- **GIVEN** a stored result with an unknown action type, and another with an unknown outcome
- **WHEN** the execution is read
- **THEN** the first is skipped and the second is kept with no recorded outcome

### Requirement: Two-phase action execution across matched rules
When several rules match one notification, the system SHALL collect the enabled actions of every matched, non-dry-run rule and execute them in this order, each group rule by rule in match order and each rule's actions in list order, with its own rule's extracted fields:

1. The actions that need the notification live: `SEND_REPLY`, `TAP_NOTIFICATION_ACTION`, `OPEN_NOTIFICATION` and `QUICK_ACTIONS`.
2. At most one `MUTE_NOTIFICATION` (see "Mute only repeats"): the first enabled "every match" one in match order, else the first "only repeats" one for which the notification is a repeat. Every other enabled mute SHALL record the same outcome.
3. Every other non-terminal action.
4. At most one terminal action (**phase two**): if any matched rule has an enabled `DISMISS_NOTIFICATION`, only the first one in match order executes; otherwise only the first enabled `SNOOZE_NOTIFICATION` executes. Every other enabled terminal action SHALL NOT execute and SHALL be recorded as `ActionOutcome.SUPPRESSED` on the `RuleExecution` of the rule that owns it.

When a terminal action will execute, the mute SHALL NOT run before it. It runs afterwards only if the notification was left visible: a scheduled snooze outside its window, a delivered throttle match, or a dismiss or snooze that did not succeed. Since a snooze reports `SUCCESS` both when it snoozed and when it let the notification through, the decision SHALL rest on whether a release is expected. If the terminal action removed the notification (successful dismiss, issued snooze, throttle drop), the mutes SHALL be recorded as `SUPPRESSED` with the superseded reason.

An earlier failure SHALL NOT prevent later groups. Dry-run rules never reach the dispatcher, so their terminal actions suppress nothing. The planning is pure (`ActionPlan`); `ActionType.isTerminal` and `ActionType.needsLiveNotification` are defined once in the domain.

#### Scenario: Live actions run before the mute
- **WHEN** rule A lists a webhook, a reply and a mute, and rule B lists a mute
- **THEN** the reply runs, then one mute, then the webhook
- **AND** both mutes record the same outcome

#### Scenario: Mute with a dismiss
- **WHEN** a mute and a dismiss match and the dismiss succeeds
- **THEN** no mute is requested and it is recorded `SUPPRESSED` with `superseded_by_dismiss`

#### Scenario: Mute with a snooze that lets the notification through
- **WHEN** a mute matches with a scheduled snooze that is outside its window
- **THEN** the mute runs after the snooze action

#### Scenario: Dismiss listed before reply
- **WHEN** one rule lists `DISMISS_NOTIFICATION` before `SEND_REPLY`
- **THEN** the reply executes first and the dismiss executes after it

#### Scenario: Dismiss and snooze from different rules
- **WHEN** rule A has a dismiss and rule B has a snooze
- **THEN** only the dismiss executes and rule B's execution records the snooze as `SUPPRESSED`

#### Scenario: Suppressed actions record why
- **WHEN** a terminal action or a mute is recorded as `SUPPRESSED` because a terminal action won
- **THEN** its stored action result carries the reason `superseded_by_dismiss` (a dismiss won) or `superseded_by_snooze` (a snooze won)

#### Scenario: Several dismisses or snoozes
- **WHEN** two matched rules both dismiss (or, with no dismiss, both snooze)
- **THEN** only the first in match order executes and the other is recorded as `SUPPRESSED`

### Requirement: ActionExecutor interface
The system SHALL provide an `ActionExecutor` interface in the domain layer, with one implementation per `ActionType`, whose `execute(notification, action, extractedFields: ExtractedFields): ActionOutcome` runs a single `RuleAction` against a notification and returns its outcome. `extractedFields` carries the matched rule's extracted values (empty when the rule has no enabled `SAVE_DATA` action). `ActionDispatcher` looks up the executor for each action and calls it. The Android implementations SHALL be injected via Hilt.

An executor MAY hand an action off to a longer-lived component (for example, a foreground service) rather than completing all of the action's observable effects within the `execute` call. For such actions, an `ActionOutcome.SUCCESS` return SHALL mean "the action was successfully initiated," not "the action's effects have finished." The `CREATE_ALARM` executor works this way: it starts the alarm foreground service and returns, while the alarm continues ringing under that service's ownership.

#### Scenario: Multiple actions on same notification
- **WHEN** a notification matches a rule with both `SAVE_DATA` and `DISMISS_NOTIFICATION` actions enabled
- **THEN** the system executes all enabled actions for that rule match

#### Scenario: Action execution failure does not block other actions
- **WHEN** a dismiss action fails (e.g., notification already dismissed)
- **THEN** remaining actions for that rule match are still executed
- **AND** the failure is logged

### Requirement: Capture and redact notification buttons

The system SHALL store each eligible notification button's label and recognized Android semantic type in the order supplied by Android. Buttons with blank labels, contextual actions, and actions with any remote input SHALL be excluded. On Android 12 and later, actions whose pending intent opens an activity SHALL also be excluded.

#### Scenario: Capture a notification with mixed actions
- **GIVEN** a notification on Android 12 or later with Archive, a free-form Reply, a contextual suggestion, a choice-only input, an Open button that launches an activity, and Mark as read
- **WHEN** the notification is captured
- **THEN** the stored buttons contain only Archive and Mark as read in their original order

#### Scenario: Delete raw content after extraction
- **GIVEN** a captured notification with stored buttons and a matching rule that deletes raw content after successful extraction
- **WHEN** Notificapp redacts the notification
- **THEN** the notification's stored buttons are cleared along with its original text

### Requirement: Executors receive extracted fields with id, name and value
The system SHALL pass each executor the match's extracted values as `ExtractedFields`: a list of entries each carrying the field's stable `id`, its user-facing `name` and its `value`. `{{field.<id>}}` template tokens (Send-webhook TEMPLATE mode, Read aloud, Send reply) and a webhook's FIELDS-mode selections SHALL resolve by field **id**, so renaming a field does not break them. A token whose built-in name is unknown, or whose field id has no extracted value for this match, SHALL resolve to an empty string rather than failing the action. A webhook FIELDS payload SHALL key each extracted value by the field's current **name**, under the `fields` object.

#### Scenario: Token resolves by field id after a rename
- **GIVEN** a Read aloud template `{{field.f1}}` and a rule field with id `f1` that was renamed from "amount" to "total"
- **WHEN** the rule matches and extracts `42.00` for that field
- **THEN** the token resolves to `42.00`

#### Scenario: Unresolvable token becomes empty
- **WHEN** a template contains `{{field.missing}}` and no extracted field has id `missing`
- **THEN** the token is replaced by an empty string and the action still runs

#### Scenario: Alarm executor delegates to a longer-lived owner
- **WHEN** a notification matches a rule with an enabled `CREATE_ALARM` action
- **THEN** the executor starts the alarm foreground service and returns `ActionOutcome.SUCCESS`
- **AND** the alarm keeps ringing after `execute` has returned

### Requirement: Field persistence gated by the Extract-data action
The system SHALL persist a rule's extracted field values only when that rule has an enabled `SAVE_DATA` ("Extract data") action. When no enabled `SAVE_DATA` action is present on a matched rule, the system SHALL NOT persist extracted field values for that match, while still recording the rule execution and the outcomes of any other enabled actions.

The `SAVE_DATA` action's persistence effect is a pipeline concern: `SaveDataActionExecutor` SHALL remain a no-op that returns `ActionOutcome.SUCCESS`, and the gating SHALL be applied where the execution is saved (`ProcessNotificationUseCase` / `RuleExecutionRepository.saveExecution`), not inside `RuleEngine` or `FieldExtractor`, which SHALL remain action-agnostic pure Kotlin.

#### Scenario: Fields persisted when Extract-data action is enabled
- **WHEN** a notification matches a rule that has fields and an enabled `SAVE_DATA` action
- **THEN** the extracted field values are persisted with the rule execution

#### Scenario: Fields not persisted without an enabled Extract-data action
- **WHEN** a notification matches a rule that has fields but no `SAVE_DATA` action, or whose `SAVE_DATA` action is disabled
- **THEN** no extracted field values are persisted for that match
- **AND** the rule execution is still recorded

#### Scenario: Other actions still recorded when extraction is gated off
- **WHEN** a notification matches a rule with an enabled `CREATE_ALARM` action and no enabled `SAVE_DATA` action
- **THEN** the alarm action executes and its outcome is recorded on the rule execution
- **AND** no extracted field values are persisted

### Requirement: Send-webhook action execution
The system SHALL enqueue a webhook delivery when a matched rule has an enabled `SEND_WEBHOOK` action, via a `SendWebhookActionExecutor` bound into the `ActionExecutor` Hilt multibinding alongside the other per-type executors (mirrors `FlashAlertActionExecutor`). The executor SHALL build the payload from the action's `WebhookActionConfig` and enqueue a WorkManager `CoroutineWorker` for delivery; it SHALL NOT perform the HTTP call synchronously on the calling thread.

#### Scenario: Enabled webhook action enqueues delivery
- WHEN a notification matches a rule with an enabled `SEND_WEBHOOK` action
- THEN the executor builds the payload from the action's config
- AND enqueues a WorkManager delivery worker for that webhook

#### Scenario: Disabled webhook action is not executed
- WHEN a notification matches a rule that has a disabled `SEND_WEBHOOK` action
- THEN the executor does not build a payload or enqueue any delivery work

#### Scenario: Executor initiation returns success independent of delivery outcome
- WHEN the `SendWebhookActionExecutor` successfully enqueues the delivery work
- THEN it returns `ActionOutcome.SUCCESS`, meaning the action was successfully initiated
- AND the eventual HTTP delivery result (delivered, retried, queued) is tracked separately via the webhook's `lastDeliveryStatus`, not via this executor's return value

#### Scenario: Webhook action executes alongside other actions on the same match
- WHEN a notification matches a rule with both `SEND_WEBHOOK` and `DISMISS_NOTIFICATION` actions enabled
- THEN the system executes both enabled actions for that rule match

### Requirement: Read-aloud action execution
The system SHALL speak text via on-device text-to-speech when a matched rule has an enabled `READ_ALOUD` action, via a `ReadAloudActionExecutor` bound into the `ActionExecutor` multibinding. The spoken text SHALL be the action's `read_aloud_template` with each `{{token}}` replaced by a built-in notification value (`title`, `content`, `app_name`, `package_name`, `timestamp`, `raw_content`) or, for `{{field.<id>}}`, the extracted value of the field with that id. If the resolved text is blank (including an unset or blank template), the executor SHALL NOT speak and SHALL return `SKIPPED`. If speaking throws, the executor SHALL return `FAILED` (cancellation is rethrown).

#### Scenario: Template with built-in and field tokens is spoken
- **GIVEN** a `READ_ALOUD` action with template `Received {{field.amount}} from {{app_name}}`
- **WHEN** the rule matches with an extracted field of id `amount` and value `42.00`
- **THEN** the resolved text is spoken
- **AND** the outcome is `SUCCESS`

#### Scenario: Unset or blank template is skipped
- **WHEN** a `READ_ALOUD` action has no template, or a blank one
- **THEN** nothing is spoken and the outcome is `SKIPPED`

#### Scenario: Unresolved field token does not fail the action
- **WHEN** the template references a field id with no extracted value
- **THEN** that token resolves to an empty string and the remaining text is spoken

#### Scenario: Text-to-speech failure
- **WHEN** the text-to-speech controller throws while speaking
- **THEN** the outcome is `FAILED`

### Requirement: Copy-to-clipboard action execution
The system SHALL copy text to the system clipboard when a matched rule has an enabled `COPY_TO_CLIPBOARD` action, via a `ClipboardActionExecutor` bound into the `ActionExecutor` multibinding. The copied text SHALL be the action's `copy_to_clipboard_template` resolved with the same tokens as Read aloud. On Android 13+ the clip SHALL be marked sensitive so it is hidden from clipboard previews. If the resolved text is blank (including an unset or blank template), the executor SHALL NOT touch the clipboard and SHALL return `SKIPPED`. If copying throws, the executor SHALL return `FAILED` (cancellation is rethrown). Android 13+ shows its own "Copied" confirmation, so there the app SHALL NOT show one. On Android 12 and below, which show nothing, the controller SHALL show a short "Copied to clipboard" toast after a successful copy, never when the copy is `SKIPPED` or `FAILED`.

#### Scenario: Template with field token is copied
- **GIVEN** a `COPY_TO_CLIPBOARD` action with template `{{field.code}}`
- **WHEN** the rule matches with an extracted field of id `code` and value `482913`
- **THEN** `482913` is placed on the clipboard
- **AND** the outcome is `SUCCESS`

#### Scenario: Clip is marked sensitive on Android 13+
- **WHEN** a clip is copied on Android 13 or later
- **THEN** it carries the sensitive-content flag

#### Scenario: Unset, blank, or unresolved template is skipped
- **WHEN** the template is unset, blank, or resolves to blank text
- **THEN** the clipboard is left unchanged and the outcome is `SKIPPED`

#### Scenario: Clipboard failure
- **WHEN** the clipboard controller throws while copying
- **THEN** the outcome is `FAILED` and no toast is shown

#### Scenario: Confirmation toast on Android 12 and below
- **WHEN** the copy succeeds on Android 12 or below
- **THEN** the "Copied to clipboard" toast is shown

#### Scenario: No app toast on Android 13+
- **WHEN** the copy succeeds on Android 13 or later
- **THEN** only the system's own confirmation is shown, not an app toast

### Requirement: Send-reply action execution
The system SHALL reply to the source notification through its Android direct-reply (`RemoteInput`) action when a matched rule has an enabled `SEND_REPLY` (BETA) action, via a `NotificationReplyActionExecutor`. The reply text SHALL be the action's `send_reply_template` resolved with the same tokens as Read aloud. The action needs a live notification: it SHALL return `SKIPPED`, without error, when the notification has no `sbnKey` (for example the re-evaluate path), when the resolved text is blank, when the notification listener is not connected, or when the source notification exposes no reply action. It SHALL return `SUCCESS` only when the reply was dispatched, and `FAILED` only when dispatching throws (cancellation is rethrown).

#### Scenario: Reply dispatched
- **GIVEN** a `SEND_REPLY` action with template `Got {{field.amount}}`
- **WHEN** the rule matches a live notification that has a reply action and `amount` extracted as `42.00`
- **THEN** the controller is asked to reply to that notification's `sbnKey` with `Got 42.00`
- **AND** the outcome is `SUCCESS`

#### Scenario: Missing sbnKey is skipped
- **WHEN** the matched notification has no `sbnKey`
- **THEN** no reply is attempted and the outcome is `SKIPPED`

#### Scenario: Blank or unset template is skipped
- **WHEN** the resolved reply text is blank
- **THEN** no reply is attempted and the outcome is `SKIPPED`

#### Scenario: Listener not connected is skipped
- **WHEN** the system notification controller is not available
- **THEN** the outcome is `SKIPPED`

#### Scenario: Source app has no reply action
- **WHEN** the controller reports that the notification has no reply action
- **THEN** the outcome is `SKIPPED`, not `FAILED`

#### Scenario: Dispatch throws
- **WHEN** the controller throws while replying
- **THEN** the outcome is `FAILED`

### Requirement: Tap a notification button

For an enabled `TAP_NOTIFICATION_ACTION` (BETA), the system SHALL look up the live source notification by its `sbnKey` and use the same eligibility filter as [capture](#requirement-capture-and-redact-notification-buttons). Label and semantic type matching SHALL select the first eligible match in Android's order. Label matching SHALL use the same text matching semantics as rule conditions. Semantic type matching SHALL try the optional label fallback only when no eligible button has the requested type. Position SHALL count eligible buttons from 1 through 3. On Android 12 and later, the system SHALL check whether the matched button requires unlocking while the device is locked before sending its pending intent.

#### Scenario: First matching button dispatched
- **GIVEN** multiple eligible buttons that match the target
- **WHEN** the rule runs against the live notification
- **THEN** the system sends only the first matching button's pending intent and records `SUCCESS` once dispatch returns

#### Scenario: Position counts eligible buttons
- **GIVEN** a live notification with a text-input Reply, a contextual suggestion, then Mark as read and Archive
- **WHEN** the action targets position 1
- **THEN** the system dispatches Mark as read

#### Scenario: Semantic type with label fallback
- **GIVEN** an earlier eligible button matches the fallback label and a later one has the requested semantic type
- **WHEN** the action runs
- **THEN** the system dispatches the button with the requested type
- **AND** if the type is absent, it dispatches the first eligible label match

#### Scenario: Locked device and a button that requires unlocking
- **GIVEN** an Android 12 or later device is locked and the first eligible match requires authentication
- **WHEN** the action runs against the live notification
- **THEN** the system records `SKIPPED` without sending the matched button's pending intent or tapping any other button

#### Scenario: Tap skipped
- **WHEN** the source has no `sbnKey`, the target configuration is missing or invalid, the listener is disconnected, the notification is no longer live, the first eligible match is missing or has no pending intent, or the live lookup returns `RequiresUnlock`
- **THEN** the system sends nothing and records `SKIPPED`

#### Scenario: Dispatch fails
- **WHEN** sending the pending intent throws
- **THEN** the system records `FAILED`, with coroutine cancellation rethrown

### Requirement: Open the notification

`OPEN_NOTIFICATION` (BETA) SHALL capture the live notification's original body-tap target before terminal actions run. A missing target, departed source, or disconnected listener SHALL yield `SKIPPED`. From API 31 onward a non-activity target SHALL be sent immediately. Below API 31 the executor SHALL treat the target as an activity.

#### Scenario: An activity target is available

- **GIVEN** the phone is locked and the action's `locked_behavior` is `"skip"`
- **THEN** the action SHALL return `SKIPPED`, also when the screen is off with a secure lock set, because Android may still be locking
- **OTHERWISE** Android versions below API 29 or devices with Display over other apps granted SHALL use the direct activity
- **OTHERWISE** the action SHALL post a one-tap prompt if Notificapp's notification permission, app notification settings, and Open notifications channel allow it, and SHALL return `SKIPPED` if blocked

With `"skip"`, the direct activity SHALL check the lock again and close without asking to unlock if the phone locked in the meantime. The direct activity SHALL use the latest incoming target, send it at most once, and expire it after 60 seconds. While unlocked it SHALL stay transparent and wait for window focus before sending. While locked it SHALL provide Unlock and Not now, request keyguard dismissal after focus, and retry once after a quick cancellation. If a keyguard that is not device-locked (for example swipe-only) is still showing when no automatic attempt remains, it SHALL also provide Unlock and Not now instead of staying transparent. The prompt SHALL use the source's original tap target, expire after 60 seconds, and redact the source title in its public lock-screen version. The companion removal policy SHALL cancel it for user and source-app removals and retain it across rule-driven Dismiss and Snooze.

A successful send, direct handoff, or prompt post SHALL record `SUCCESS`. A dispatch exception SHALL record `FAILED`, and coroutine cancellation SHALL propagate. Keyguard cancellation after a direct handoff is logged without changing the recorded outcome.

### Requirement: Open an app

`OPEN_APP` (BETA, not outbound) SHALL open the launcher activity of the app chosen in its config (`open_app_package`, with `open_app_label` as the display name). The target SHALL be an immutable activity `PendingIntent` built from the package's launch intent when the rule runs. It SHALL use the same capture phase, direct or one-tap-alert planning, lock options and `locked_behavior` key as Open the notification, and SHALL NOT need the notification to have a tap target. A missing package, an app that is not installed or has no launcher activity, or a source without a notification key SHALL yield `SKIPPED`. A dispatch exception SHALL record `FAILED`, and coroutine cancellation SHALL propagate.

The alert and the unlock screen SHALL name the chosen app, not the source app. The alert's tag SHALL include the chosen package, so a rule with both open actions, or rules opening different apps for one notification, keep an alert each, and the companion removal policy SHALL cancel all of them under the same conditions. On the automatic route the newest request SHALL replace the previous one, so a rule with both open actions ends on a single screen; the alert route shows both.

#### Scenario: The chosen app is not installed

- **GIVEN** an imported rule whose app is not installed
- **WHEN** the rule runs
- **THEN** the action records `SKIPPED` and nothing opens

### Requirement: Quick actions companion notification

An enabled `QUICK_ACTIONS` action SHALL post a companion for the matched source notification before any terminal action. The companion SHALL use the source app name and nonblank title, the original body or the resolved body template, and up to three configured buttons in order. Templates SHALL resolve with the same built-in and extracted-field tokens as Read aloud. The action SHALL omit buttons whose required values do not resolve or whose target has no available handler. It SHALL record `SKIPPED` when no button remains or there is no source notification key, and `FAILED` when posting is blocked by notification permissions or channel settings.

The companion SHALL be a separate Notificapp notification on the Quick actions channel (default importance and silent by default). It SHALL replace any existing companion for the same source key and time out after 24 hours. An Original body tap SHALL use the source notification's available body tap target as of posting time. If the source later cancels that target, tapping it cannot open a destination. A Details body tap or button, or an Original tap with no source target at posting time, SHALL open Notification detail for the stored notification ID when initial setup is complete. A body tap or successful Copy SHALL cancel the companion. Direct activity buttons leave it visible after use.

Notificapp SHALL keep at most 40 companions visible. When posting a companion for a new source key would exceed 40, it SHALL remove the oldest companions first to make room.

Calendar SHALL open an event draft with the extracted date and optional time, using an all-day event when no usable time is available. Share SHALL open the system share sheet with resolved text, Copy SHALL put resolved text on the clipboard, Maps SHALL open a search for the resolved query, and Call SHALL prefill the dialer with the resolved digits. Open link SHALL open the resolved HTTP(S) URL. The scheme and authority SHALL be fixed in the template, and substituted token values SHALL be URL-encoded.

The listener SHALL cancel the companion when Android reports that the user or source app removed the source notification, including a tap that auto-cancels it, or when the source is removed because its group summary was cancelled. Listener cancellations (including listener clear-all), snoozes, and unrecognized reasons SHALL leave the companion subject to its normal timeout. The listener SHALL ignore removals from Notificapp's own package.

#### Scenario: Open Notification detail from the companion

- **GIVEN** initial setup is complete
- **WHEN** a companion tap targets Notification detail
- **THEN** the app opens Notification detail for the stored notification
- **AND** recreating the Activity does not repeat the navigation

#### Scenario: A detail tap arrives during setup

- **WHEN** a companion tap targets Notification detail during onboarding or initial app selection
- **THEN** setup continues and the request is discarded

#### Scenario: The user or source app removes the original

- **GIVEN** a source notification with a posted companion
- **WHEN** the user swipes it away, clears it with Clear all, or taps it and Android auto-cancels it, or the source app cancels it, or its group summary is cancelled and the source goes with it
- **THEN** the companion is removed

#### Scenario: A rule dismisses the original

- **WHEN** a Dismiss action removes the source after Quick actions posts a companion
- **THEN** the companion stays visible

#### Scenario: The original is snoozed

- **WHEN** the source notification is removed from the shade for a snooze
- **THEN** the companion stays visible

#### Scenario: The companion times out

- **GIVEN** the companion is still visible 24 hours after posting
- **THEN** Android removes it automatically

#### Scenario: Too many companions

- **GIVEN** 40 companions are visible
- **WHEN** a new source notification matches a Quick actions rule that posts a companion
- **THEN** the oldest companion is removed and the new one is posted

#### Scenario: Usable buttons are posted in order

- **GIVEN** a matching notification and a rule with Quick actions
- **WHEN** a configured button has a blank required value or no target handler
- **THEN** the companion contains the remaining buttons in their configured order
- **AND** a missing custom label uses the button kind's localized label

#### Scenario: No usable button or notifications blocked

- **WHEN** the action has no usable buttons
- **THEN** it records `SKIPPED` without attempting to post
- **WHEN** the action has a usable button but notifications are blocked
- **THEN** it records `FAILED`

### Requirement: Send to another app

An enabled `send_broadcast` action SHALL send an Android intent with the configured action and ordered string extras. Each extra value uses the shared notification and extracted-field template syntax. Explicit sends SHALL target the given package and include stopped packages. Implicit sends SHALL omit the package and stopped-packages flag.

Invalid configuration or an explicit package that Android cannot find SHALL result in `SKIPPED`. A broadcast refused by Android SHALL result in `FAILED`. A successful send SHALL record one outbound send, using the app label for explicit sends or naming the listeners for the intent action for implicit sends.

#### Scenario: An explicit destination is unavailable
- **GIVEN** a broadcast action with a package that Android cannot find
- **WHEN** a live rule executes the action
- **THEN** the outcome is skipped and the outbound send count stays the same
