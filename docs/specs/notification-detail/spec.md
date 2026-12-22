# notification-detail Specification

## Purpose

Defines the Notification Detail screen: the full captured notification, an outcome-first summary of what the rules did, the rules that ran and (automatically) why the other rules covering the app did not, a read-only "re-run current rules" preview that can optionally refresh stored extracted data, and the actions available on the notification (open source app, re-run current rules, create rule, delete). All user-visible text is localized (EN/ES).

## Requirements

### Requirement: Load states
The screen SHALL show a layout-matched skeleton (notification card, outcome summary and a grouped card of rule rows, lit by one shimmer, announced as "Loading notification") while loading. IF the notification does not exist (NOT_FOUND) or was deleted while the screen was open (DELETED), it SHALL show the same friendly empty state, "This notification no longer exists", with a "Go back" action and no Retry. IF reading fails (ERROR), it SHALL show an error card ("Couldn't load this notification") with a "Retry" action that reloads. The overflow menu and every section SHALL only be available when the notification is loaded.

#### Scenario: Missing notification
- GIVEN the requested notification id does not exist
- WHEN the screen renders
- THEN "This notification no longer exists" and a "Go back" button are shown, with no Retry

#### Scenario: Deleted while open
- GIVEN the notification is shown and is then removed (retention, clear data)
- WHEN the observation emits no notification
- THEN the same "This notification no longer exists" state and "Go back" are shown

#### Scenario: Entry points for a notification removed by retention
- GIVEN an execution or extracted record whose notification retention already removed
- WHEN it is listed in Home's Recent activity or the Data browser
- THEN it stays listed (app and capture time come from the execution's snapshot) but is not tappable, so Notification Detail is never opened for a notification that no longer exists

#### Scenario: Read failure
- GIVEN reading the notification fails
- WHEN the screen renders
- THEN an error message and "Retry" are shown and Retry reloads

### Requirement: Compact notification header
The top bar SHALL read "Notification". Under it a compact card SHALL show the source app icon, app name, the absolute localized date and time plus a relative time, the title and the content. Content longer than three lines SHALL be cut and toggle by tapping it (expanded text is selectable). The raw payload SHALL NOT be shown. IF the content was removed by a rule after extraction, the card SHALL say "Content removed by rule <name> after extraction" (generic wording when the rule is unknown) instead of text.

#### Scenario: Long content
- GIVEN content that exceeds three lines
- WHEN the card renders
- THEN it is truncated and tapping it expands, tapping again collapses

#### Scenario: Redacted content
- GIVEN a rule removed the content after extraction
- WHEN the card renders
- THEN the explanatory message replaces title and content

### Requirement: Outcome summary
Below the header a card SHALL state in one sentence what happened: "No rule handled this notification", "Handled by N rules" or, when some executions were dry runs, "Handled by N rules · M in dry run" (all dry runs: "N rules matched in dry run: nothing was executed"). N SHALL equal the number of rows in "Rules that ran" (every execution, deleted rules and dry runs included). Under it, one chip per action type that really ran, merged across executions: the label with a check on success, "<label>, <outcome>" with its icon for Failed, Skipped or Suppressed. A failure SHALL win over a success of the same type, and dry runs SHALL add no chip. A successful Send webhook action SHALL show "Accepted for delivery" rather than implying the later network delivery succeeded; the same wording SHALL be used in its action icon description. Icons and words SHALL carry the outcome, never color alone.

An Open an app action SHALL be labelled “Open <app name>” in chips and rows, with one chip per chosen app. A successful Open the notification or Open an app action SHALL use “Requested” as its outcome. If any real execution recorded that outcome, the summary SHALL display “Android doesn't tell Notificapp whether the app really opened.” once below the outcome chips.

#### Scenario: Merged chips
- GIVEN two rules ran Dismiss, one succeeded and one failed
- WHEN the summary renders
- THEN a single "Dismiss, Failed" chip is shown

#### Scenario: More than one rule requests opening
- GIVEN two rules recorded a successful Open the notification action
- WHEN the summary renders
- THEN one chip shows “Requested” and one line below it explains that Android does not report whether the app opened

### Requirement: Data saved
WHEN any execution stored extracted values, a "Data saved" section SHALL list each field name once with its value, with no type chips. A value saved by a rule that still exists SHALL be a button (chevron, "View all data from this rule"): tapping it SHALL open the Data browser pre-filtered to that rule (`OnOpenSavedDataClicked(ruleId)` navigates to `Routes.dataBrowser(ruleId)`), and long-pressing SHALL copy the value ("Copy value"). A value whose rule was deleted SHALL be plain selectable text. The browser filters by rule only (not by field). IF several rules saved different values under the same field name, every value SHALL be listed with "From <rule>". The section SHALL be hidden when nothing was saved.

#### Scenario: Open saved data
- GIVEN rule A saved Amount 42 on this notification
- WHEN the user taps the Amount value
- THEN the Data browser opens filtered to rule A

#### Scenario: Conflicting values
- GIVEN rule A saved Amount 42 and rule B saved Amount 43
- WHEN the section renders
- THEN both values show, each with its rule name

### Requirement: Rules that ran
A "Rules that ran" section SHALL list the stored executions, most recent first, as rows of one grouped card: rule name, a status pill (Ran, Dry run, Failed when a real action failed, Deleted rule), and one icon per action tinted by its outcome (description "<action>, <outcome>"). Tapping a row SHALL open the rule check for that rule and notification (`OnOpenRuleTraceClicked`). The row of a deleted rule SHALL show "This rule no longer exists" and SHALL NOT be tappable. Actions SHALL show the label of the type recorded in the execution's snapshot.

#### Scenario: Open why it ran
- GIVEN an execution of an existing rule
- WHEN the user taps its row
- THEN the rule check opens

#### Scenario: Deleted rule
- GIVEN an execution whose rule no longer exists
- WHEN the row renders
- THEN it shows "Deleted rule" and is not tappable

### Requirement: Rules that didn't run
After the notification and its executions load, the screen SHALL automatically trace (one `TraceRuleUseCase.traceNotRun` pass) every rule whose app scope includes this notification's app or explicitly excludes it, plus every rule scoped to OTHER apps only whose conditions match this notification when replayed with the app scope ignored, that has no execution for it, and list them under "Rules that didn't run" with a one-line reason: "Matches, but <app> isn't in its apps" (the wrong-app rules, listed first as the most actionable; other out-of-scope rules stay hidden), "The rule is off", "The rule excludes <app>", "<condition> didn't match" (the first failing condition), for an ANY rule "None matched: <first condition> +N more", "Matches now: the rule changed since" or "Matches now, but didn't run then", "Can't tell: the text was removed" (redacted), or "It didn't run". A rule with no app scope (all apps) whose conditions simply did not match SHALL NOT be listed individually: it is counted in one quiet line under the list, "N other rules didn't match" (omitted when N is 0), and tapping that line expands the rows. Rules explicitly scoped to this app that did not match, rules that match now, and the other reasons above stay listed. The first five rows SHALL show, then a "+N more" button expands and "Show less" collapses. The rows (and the quiet list when expanded) SHALL be ordered by an internal, never displayed "match ratio", highest first: the share of the rule's leaf conditions that passed for this notification (a rule that matches now or has no conditions is 100%; skipped conditions count as not passed; off, excluded and wrong-app rules are ranked by their conditions too), with ties keeping the original order. Tapping a row opens its rule check. The analysis SHALL refresh when the screen is shown again (e.g. after editing a rule) and after executions change. WHILE it runs the section SHALL show two skeleton rows under its header; IF it fails the section SHALL show a compact inline "Couldn't check rules" row with Retry and the rest of the screen SHALL be unaffected.

#### Scenario: Reasons
- GIVEN a covering rule that is off and one whose condition did not match
- WHEN the section renders
- THEN each row shows its own reason and tapping it opens the rule check

#### Scenario: Wrong app
- GIVEN a rule limited to other apps whose conditions match this notification, and one limited to other apps that does not match
- WHEN the section renders
- THEN only the matching rule shows, first, as "Matches, but <app> isn't in its apps", and tapping it opens the rule check (App scope failed)

#### Scenario: All-apps rule that did not match
- GIVEN an all-apps rule whose conditions do not match, a rule scoped to this app that does not match, and a rule that matches now but has no execution
- WHEN the section renders
- THEN the scoped rule and the match-now rule are listed with their reasons, and "1 other rule didn't match" shows quietly, expanding to the all-apps rule on tap

#### Scenario: More than five
- GIVEN seven rules did not run
- WHEN the section renders
- THEN five rows and "+2 more" show, and tapping it shows all seven

### Requirement: Empty state and Create rule
WHEN no rule ran and no rule covers the app, the section SHALL show "No rules cover <app>" and its hint text, without a button of its own. When no rule ran, the outcome summary card ("No rule handled this notification") SHALL show a primary "Create rule from this notification" button that opens the rule editor pre-filled from the notification; the overflow menu SHALL then omit "Create rule from this". When some rule ran, there SHALL be no such button and the overflow menu SHALL offer "Create rule from this". When some rule ran and nothing is left to explain, the section SHALL be hidden. There SHALL be no floating button.

#### Scenario: No rules cover the app
- GIVEN a notification no rule covers
- WHEN the screen renders
- THEN the empty state text is shown and the summary card offers "Create rule from this notification"

### Requirement: Re-run current rules
The overflow item "Re-run current rules" SHALL run the read-only preview, showing its progress in the menu item ("Re-running rules…", never a full-screen loader). It SHALL be disabled while a preview or update is running. The result SHALL appear in a modal bottom sheet stating that nothing is saved and actions are not run, listing for every currently matching rule its name, a dry-run badge when applicable, each field as Unchanged, Changed (was/now), New or Removed, and the actions it would run (informational). A match with no stored execution SHALL be labeled "Matches now, not recorded". Recorded rules that no longer match SHALL be listed under "No longer matching". IF the content was removed, or evaluation fails, the sheet SHALL show the corresponding message (with "Try again" for failures). Dismissing the sheet SHALL clear the preview.

#### Scenario: Preview with changes
- GIVEN the current rules extract different values than those stored
- WHEN the user chooses "Re-run current rules"
- THEN a sheet shows each field's change and the sheet's primary button is enabled

#### Scenario: Redacted content
- GIVEN the content was removed by a rule
- WHEN the user chooses "Re-run current rules"
- THEN the sheet explains there is nothing to test against

### Requirement: Update extracted data
"Update extracted data" SHALL be enabled only when applying the preview would change stored data. Tapping it SHALL open a confirmation stating how many stored values will be replaced and that actions will not run. On confirmation it SHALL show progress, then close the preview and show "Extracted data updated"; on failure it SHALL show an error message and keep the preview open.

#### Scenario: Confirm update
- GIVEN a preview with two changed fields on a recorded execution
- WHEN the user taps "Update extracted data" and confirms
- THEN the confirmation said two values would be replaced and no actions run, and the stored values are updated

### Requirement: Top bar menu and effects
The top bar SHALL have a back button and an overflow menu with "Open app" (only when the source app has a launcher activity), "Re-run current rules", "Create rule from this", "Stop monitoring <App>" / "Start monitoring <App>" and "Delete notification" (confirmation dialog; on success the screen navigates back). Open-app failure and update/delete failures SHALL be reported with a localized snackbar. Touch targets SHALL be at least 48dp and icons SHALL have content descriptions where they carry meaning.

#### Scenario: Stop monitoring the app
- GIVEN the notification's app is monitored (an enabled entry in the monitored apps list)
- WHEN the user chooses "Stop monitoring <App>" and confirms the dialog (new notifications from the app will no longer be captured or processed by rules; already captured ones stay)
- THEN only that app is removed from the monitored list (selecting all apps stores one entry per app, so there is no separate "all apps" mode), a snackbar offers Undo, and Undo restores the entry

#### Scenario: Start monitoring the app
- GIVEN the notification's app is not monitored
- WHEN the user chooses "Start monitoring <App>"
- THEN the app is added to the monitored list, with a snackbar and Undo

#### Scenario: Delete
- GIVEN the overflow menu
- WHEN the user chooses Delete and confirms
- THEN the notification is deleted together with its rule executions and extracted values, and the screen closes

### Requirement: Localization
All visible text SHALL come from string resources (EN and ES), enforced by `architectureCheck` rule 9 over `features/notificationdetail/ui`, which also takes colors, spacing and sizes from design tokens only (rule 13). Relative times SHALL be formatted with the app language.
