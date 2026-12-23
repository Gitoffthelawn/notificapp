# rule-debugger Specification

## Purpose

Defines the Rule check ("rule trace") screen that answers "why did (or didn't) this rule run on this notification?" by replaying the current rule against a stored notification, its entry points, and the plain-text share. The static health checks that explain rules which never run live on Rule details (see `rule-details`). Nothing here records new data: the trace is recomputed on demand from the rule and the stored notification.

## Requirements

### Requirement: Replay, not recording
The trace SHALL be computed by replaying the CURRENT rule against the stored notification with the same engine and the same app-scope check used at capture time, so the trace and live matching cannot disagree. Time conditions SHALL be evaluated at the notification's arrival time (its timestamp and stored UTC offset), not "now". Nothing SHALL be persisted.

#### Scenario: Trace agrees with the engine
- **GIVEN** a rule and a stored notification
- **WHEN** the trace is built
- **THEN** its conditions step passes exactly when the engine would match that notification

### Requirement: Six steps in fixed order
The screen SHALL show six steps in this order: Captured, Rule state, App scope, Data extraction, Conditions, Actions. Each step has one outcome: Passed, Failed, Not checked, Info (cannot be judged) or Warning (something went wrong that does not stop the rule, e.g. one data field could not be extracted). Gates (rule off, app excluded) SHALL NOT stop the replay: later steps are still computed and marked "Wouldn't run: <gate>" naming the first failing gate. Extraction SHALL be "Not checked" when the conditions did not match. A failed data field SHALL be a Warning with the extractor's reason, never the first failure.

#### Scenario: Rule is off
- **GIVEN** an inactive rule whose conditions match the notification
- **WHEN** the trace is shown
- **THEN** Rule state is Failed, Conditions is Passed and marked "Wouldn't run: the rule is off", and Actions shows what would run

#### Scenario: Extraction warning
- **GIVEN** a matching rule with two data fields, one whose start anchor is not found
- **WHEN** the trace is shown
- **THEN** Extraction is a Warning ("1 of 2 extracted") and, once opened, shows the value that worked and the reason for the other

### Requirement: Verdict
The top card SHALL state one sentence derived from the first failing step, with "<rule> · <app>" underneath (separated by spaces around the dot): "The rule is off"; "This app is excluded by the rule's scope"; "Stopped at Conditions: <condition> didn't match" (generic wording when no single condition is to blame, "none of them matched" for ANY); "The rule matched, but an action failed"; "Can't tell: the notification's text was removed" when content checks could not be replayed; otherwise "The rule matched and ran", or "Matched. Dry run only records" in dry run.

#### Scenario: Condition fails
- **GIVEN** a rule with `Title contains "Payment"` and a notification titled "Pago recibido"
- **WHEN** the trace is shown
- **THEN** the verdict reads "Stopped at Conditions" naming the condition and the failing step is open by default

### Requirement: Conditions show what was seen
The Conditions step SHALL show the condition tree (ALL/ANY groups indented by depth). Each condition SHALL show what the notification actually had ("Saw: ..."). A kind-of-notification condition SHALL show the declared kind ("Saw: Message"), or "Not saved for this notification" when it is unknown. Conditions skipped by a short-circuit SHALL be "Not checked", not failed. Conditions that read the notification's text SHALL be "Can't tell: text removed" (Info) when a rule removed that text.

#### Scenario: Short-circuit
- **GIVEN** an ALL rule whose first condition fails
- **WHEN** the conditions are shown
- **THEN** the later conditions read "Not checked"

### Requirement: Banners
The screen SHALL show a notice when a rule removed the notification's text, and a notice when the rule was edited after the notification arrived (the trace uses the rule as it is now).

### Requirement: Actions step
When a real execution is recorded for this rule and notification, the Actions step SHALL show each recorded outcome (Done, Failed, Skipped, Suppressed). Otherwise it SHALL list the enabled actions as "Would run", "Record only" in dry run, or "Not checked" when the conditions did not match.

### Requirement: Entry points
The screen SHALL open from: Notification detail: a row under "Rules that ran" (why it ran), a row under "Rules that didn't run" (why not; the reason line is derived from this trace's verdict, computed for all candidate rules in one `TraceRuleUseCase.traceNotRun` pass; candidates include rules scoped to other apps whose conditions match, flagged "wrong app"); and Rule details overflow menu "Test against a notification" (picker of the most recent stored notifications from the rule's apps, newest first, each with the source app icon; at most 30). The top bar SHALL offer Back, Share and "Edit rule" (opens the rule editor). WHILE loading it SHALL show a layout-matched skeleton (verdict card and timeline rows, announced as "Loading the check"). A missing rule or notification SHALL show a friendly not-found empty state with Go back and no Retry; a failed load SHALL show an error card with Retry; Share and Edit SHALL be hidden until loaded.

#### Scenario: From notification detail
- **GIVEN** a stored notification and at least one rule
- **WHEN** the user taps a row under "Rules that ran" or "Rules that didn't run"
- **THEN** the rule check for that rule and notification opens

### Requirement: Share is redacted
Share SHALL send plain English text with the structure, outcomes and the rule's own configuration (rule name, source app name and package, condition wording, field names, action types). It SHALL NOT include notification content: no title, body, "Saw" values or extracted values.

#### Scenario: Share text
- **GIVEN** a trace of a notification titled "Pago recibido"
- **WHEN** the user taps Share
- **THEN** the text starts with "Notificapp rule check" and does not contain "Pago recibido"

### Requirement: Rule health checks
Rule details SHALL show up to two compact attention rows in the hero card for static findings, most blocking first, with a "+N more" button that opens a sheet listing all of them when there are more. Tapping a row runs its action. Findings: monitoring paused globally (opens Settings); a rule scoped to "Only these apps" that lists apps not currently monitored (opens app selection; All apps and "All except" never raise it); an invalid or unsupported regex in a condition or an enabled Extract data field, or an empty start or end anchor (opens the editor); an enabled rule with an enabled Open the notification or Open an app action when the phone can neither open it automatically nor post the alert (opens the editor); an enabled rule whose Open an app action names an app that is not installed or cannot be launched (opens the editor); idle: the rule is active and not in dry run, was created more than 14 days ago, has no matches in the last 30 days and at least one notification from its apps was stored in that window ("No matches in 30 days — check why", opens the "Test against a notification" picker). The dry-run "Go live" row is separate and never duplicated.

#### Scenario: Idle rule
- **GIVEN** an active rule created 20 days ago, no matches in 30 days, and a notification from its app stored yesterday
- **WHEN** Rule details opens
- **THEN** an attention row "No matches in 30 days — check why" is shown and opens the notification picker

#### Scenario: Unmonitored app
- **GIVEN** a rule scoped only to an app that is not monitored
- **WHEN** Rule details opens
- **THEN** a row says the app isn't monitored and opens app selection
