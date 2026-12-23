# activity-log Specification

## Purpose

Defines the Activity log screen: a technical, local, read-only list of rule executions answering "what did my rules do, and why?". It does not show notification title or text, export anything, search by text, or list notifications no rule matched (the Inbox does). The per-run explanation is the Rule check (`rule-debugger`).

## Requirements

### Requirement: One row per execution
The screen SHALL list every recorded rule execution, newest first, paged and grouped by day, including runs that extracted nothing. A row SHALL show the time, the source app's icon and name, the rule name, a "Test mode" mark for dry runs, and each recorded action with its outcome and, when recorded, its reason in the Rule check wording. Rule name, app name and action type SHALL come from the execution's own snapshot. A row SHALL NOT show or log notification title or text.

#### Scenario: Reason replaces the outcome word
- **GIVEN** a run whose "only repeats" mute silenced the notification
- **WHEN** the log is shown
- **THEN** the line reads "Mute repeats (10 min) · Repeat from this conversation: silenced", with an outcome glyph described as the outcome

#### Scenario: Outcome is not colour alone
- **GIVEN** actions with different outcomes
- **WHEN** the log is shown
- **THEN** each has its own glyph shape and its outcome or reason in text

### Requirement: Current rule details only while they exist
The "only repeats" window SHALL be shown only while the rule and that action still exist and the action is still an "only repeats" mute; otherwise the plain action name is shown. Rows SHALL NOT query the database individually.

#### Scenario: Deleted rule
- **GIVEN** a run of a rule that was later deleted
- **WHEN** the log is shown
- **THEN** the row keeps the rule name and reads "Mute"

### Requirement: Runs without details
A run with no readable action results SHALL show "Ran, no details recorded"; an action without a recorded outcome SHALL show "No details recorded" ("Would run" for a dry run). Neither SHALL look like a failure.

#### Scenario: Older data
- **GIVEN** an execution with no recorded results
- **WHEN** the log is shown
- **THEN** the row says it ran with no details recorded

### Requirement: Filters
The screen SHALL filter by rule (current rules), apps (those with recorded runs), result (Done, Failed, Skipped, Suppressed: the same words the rows use) and "Show test-mode (dry run) runs", off by default. A run matches a result when any of its actions has it. Filtering SHALL happen in the database query. Filters last for the visit only, are never saved as preferences, and can all be cleared.

#### Scenario: Mixed run
- **GIVEN** a run with one successful and one failed action
- **WHEN** the user filters by Failed (or by Done)
- **THEN** the run is listed

### Requirement: Empty and error states
WHEN nothing was ever recorded the screen SHALL say there is no activity yet. WHEN filters match nothing it SHALL offer "Clear filters". WHEN only test-mode runs exist and the filters are the defaults it SHALL say so and offer to show them. A failed load SHALL offer a retry.

#### Scenario: Only test-mode runs
- **GIVEN** only dry-run executions and default filters
- **WHEN** the log opens
- **THEN** it offers "Show test-mode runs"

### Requirement: Opening a run
Tapping a row SHALL open the Rule check for that notification and rule. WHEN the rule or notification was deleted the row SHALL stay, not be clickable, and say which one was deleted ("Rule deleted" or "Notification deleted").

#### Scenario: Notification removed by retention
- **GIVEN** a run whose notification was deleted
- **WHEN** the user taps the row
- **THEN** nothing opens

### Requirement: Entry points
The log SHALL open from the "Activity log" row on Insights (unfiltered) and from "View activity log" on Rule details (filtered to that rule, with test-mode runs shown when the rule is in dry run). Home's "See all" and the bottom bar are not entry points.

#### Scenario: From a dry-run rule
- **GIVEN** a rule in dry run
- **WHEN** the user taps "View activity log" on its details
- **THEN** the log lists that rule's runs, test-mode runs included
