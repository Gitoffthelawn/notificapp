# inbox Specification

## Purpose

Defines the Inbox: the list of captured notifications, newest first, grouped by day, each showing what the rules did with it, plus its search, quick filters and states. It does not cover the filter sheet's draft logic (see `InboxFilterBottomSheetViewModel`), notification detail (`notification-detail`) or the shared filtered-empty component (`filtered-list-empty-state`).

## Requirements

### Requirement: Day-grouped list

The system SHALL list notifications newest first, opening each calendar day (device time zone) with a header reading "Today", "Yesterday" or a locale-aware date ("Mon, 30 Nov", with the year when it is not the current one). Rows of one day MUST be drawn as one bordered card (rounded top and bottom, inset dividers between rows, no gaps or doubled edges). A row MUST show the time (locale short time), never the date.

#### Scenario: Rows under a day header
- **GIVEN** notifications captured today, yesterday and five days ago
- **WHEN** the Inbox is shown
- **THEN** three headers ("Today", "Yesterday", a date) each open their day's card
- **AND** every row shows only its time

### Requirement: Collapsed same-app runs

Inside each day the system SHALL fold only consecutive notifications of the same app into a run. A run of one MUST render as a normal row with no header. A run of two or more MUST be collapsed by default into one summary row: app icon, app name, the time span (earliest to latest, or the single time), "N notifications" with the latest notification's title (or content) and an expand chevron. Tapping the summary expands the run in place (the summary stays as a "Show less" header above all of the run's rows, drawn as one card); tapping it again collapses it. Tapping a notification row still opens its detail. When another app's notification sits between two notifications of an app, the second starts a new run (A, A, B, A shows [A x2 summary, B, A]); a day header always ends a run. Hidden rows of a collapsed run MUST leave no gap. Runs are computed at render time from already loaded neighbours (no page loads are triggered), so a run is never split by a page boundary that is already loaded. The expanded runs (keyed by their latest notification id) are kept in the screen state and survive configuration changes and process death.

#### Scenario: Interleaved apps
- **GIVEN** today's notifications, newest first, from apps A, A, B, A
- **WHEN** the Inbox is shown
- **THEN** a summary "A, 2 notifications" is followed by a plain row for B and a plain row for A

#### Scenario: Expanding a run
- **GIVEN** a collapsed run of three notifications
- **WHEN** the user taps its summary
- **THEN** the three rows show under a "Show less" summary, and tapping the summary again hides them

### Requirement: Multi-select and bulk actions

A long press on a row, or on a collapsed run summary (which selects every row of the run), SHALL start selection mode; while it is on, a tap toggles a row (a run summary toggles all its rows) instead of opening it, rows show a checkbox in place of the outcome indicator and selected rows are tinted. The top bar MUST become a contextual bar with a close button, "N selected" (N counts notifications, never runs), select all, delete and an overflow menu; back and close leave the mode, as does deselecting the last row or changing the search or filters. "Select all" selects the notifications currently loaded and matching the search and filters (paging keeps the rest of a long history out of memory), not every match in the database.

Delete SHALL ask "Delete N notifications?" and then remove the notifications together with their rule executions and extracted values, in one transaction (a failure removes none), and report the count in a snackbar. The overflow's "Show only this app" (replaces the app filter with that app, persisted like the filter sheet, and leaves selection) and "Stop monitoring <app>" (asks the same confirmation as Notification Detail, then removes the app from monitoring) MUST be enabled only when every selected notification comes from one app. A failed action keeps the selection and shows an error snackbar.

#### Scenario: Selecting a run
- **GIVEN** a collapsed run of three notifications from one app
- **WHEN** the user long-presses its summary
- **THEN** "3 selected" shows and the summary is checked

#### Scenario: Mixed apps
- **GIVEN** a selection from two apps
- **THEN** "Show only this app" and "Stop monitoring" are disabled

#### Scenario: Deleting
- **GIVEN** two selected notifications
- **WHEN** the user taps delete and confirms "Delete 2 notifications?"
- **THEN** both are removed with their extracted data and selection mode ends

### Requirement: Compact row and outcome indicator

Each row SHALL show the app icon, the title (one line) with the time, and "App · content preview" (one line). A trailing indicator MUST show what the rules did, with icon and label together: handled (green check, "N rules"), dry run only (amber flask, "Dry run"), any failed action (red alert, "Failed"). A notification no rule touched MUST show no indicator. Precedence: failed, then handled, then dry run only. Tapping a row opens Notification Detail.

#### Scenario: Failed action wins
- **GIVEN** a notification handled by one rule whose action failed
- **WHEN** the Inbox is shown
- **THEN** its row shows "Failed" and not "1 rule"

#### Scenario: Dry run only
- **GIVEN** a notification matched only by rules in dry-run mode
- **WHEN** the Inbox is shown
- **THEN** its row shows "Dry run" and it counts as not handled for the status filter

### Requirement: Outcome loaded with the page

The outcome summary (applied rule count, any failed action, dry run only) MUST come from the paging query itself, with no per-row lookup and no schema change.

### Requirement: Quick filters

The system SHALL show a chip row: All / Handled / Not handled (single-select, applying and persisting the same filter as the filter sheet), followed by a dismissible chip for an active "Since" date and for each selected app. Each dismissible chip MUST describe itself as "Remove filter <label>" and remove only that filter. The top bar MUST show "Inbox", a back arrow, a search button and a filter button badged with the number of active filter dimensions.

#### Scenario: Choosing Handled
- **GIVEN** the Inbox with no status filter
- **WHEN** the user taps "Handled"
- **THEN** "Handled" is selected and only handled notifications are listed

#### Scenario: Removing the app chip
- **GIVEN** the Inbox filtered to one app
- **WHEN** the user taps the app chip
- **THEN** the app filter is cleared and the other filters stay

### Requirement: Search in the top bar

Tapping the search button SHALL replace the title with a focused search field. The field SHALL stay visible while it has a query. The bar's back arrow and system back SHALL first close the search and clear its query, and only leave the Inbox once it is closed. Coming back to the Inbox with a search in progress MUST NOT open the keyboard.

#### Scenario: Closing the search
- **GIVEN** the Inbox searched for "parcel"
- **WHEN** the user goes back
- **THEN** the search closes, every notification is listed again and the Inbox stays open

### Requirement: States

The Inbox SHALL show a layout-matched skeleton while loading, an error card with Retry when the first page fails (a failed later page shows a tappable retry row under the list), "No notifications yet" when nothing was captured and no filter or search is active, and "Nothing matches your filters" with "Clear filters" otherwise. While notification access is off, an attention row at the top MUST open the system settings to turn it on.

#### Scenario: Access revoked
- **GIVEN** notification access is off
- **WHEN** the Inbox is shown
- **THEN** the attention row "Notification access is off. Tap to turn it on." is visible

### Requirement: Editable Since date

The filter sheet SHALL include a "Since" section showing the current lower date bound (or "Any date") with a date picker to change it (the start of the picked day, device time zone) and a control to remove it. The bound is seeded by the route (e.g. Home's "Last 7 days" tiles), applies with the rest of the sheet's draft, and is never persisted with the saved filter. Clear all in the sheet MUST reset it together with status and apps, and the sheet's live count MUST honor the drafted date.

#### Scenario: Changing the date
- **GIVEN** the Inbox opened from "Last 7 days"
- **WHEN** the user picks another date in the filter sheet and applies
- **THEN** the Since chip shows the new date and the list only has notifications from that day on

#### Scenario: Clearing the date
- **GIVEN** an active Since date
- **WHEN** the user taps Clear all in the sheet, or the chip's remove control
- **THEN** the date bound is gone and no Since chip is shown
