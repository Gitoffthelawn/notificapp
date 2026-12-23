# insights-dashboard Specification

## Purpose

Defines the Insights dashboard, the Data tab (bottom-nav label "Insights"): a compact, at-a-glance, on-device summary of what rules did over a selectable period, with drill-downs to the Inbox, Rule Details, Webhooks and the Extracted data browser. All figures exclude dry-run executions and update live as data changes. The screen is a single scrolling column: stats card, attention row (only with non-muted issues), activity card, breakdown card.

## Requirements

### Requirement: Period dropdown

The top bar SHALL offer a dropdown with the options "7 days", "30 days", "90 days" and "Custom range" (default 7 days). A preset covers the last N local calendar days, today included. "Custom range" SHALL open a date range picker (title "Select dates", Apply / Cancel) in which future days are not selectable; a single tapped day is a one-day range and Apply is disabled until a day is chosen. Applying SHALL select a custom period covering the first through the last chosen local day, inclusive; the dropdown then SHALL show the range as a localized short date range (for example "1/5/26 – 1/12/26") instead of a preset label. Every period-based figure SHALL be bounded on both ends (start of the first day, inclusive, to the start of the day after the last day, exclusive), and the Activity chart SHALL have exactly one bar per day of the range (bars are labeled with weekday names for ranges of up to 7 days, day of month otherwise). A custom range longer than 366 days SHALL keep its end day and have its start moved up to 366 days. The selected period SHALL survive process recreation (saved state). Selecting a different period SHALL recompute the period-based content, close the full-list sheet and dismiss the action breakdown sheet (its rows belong to the old period); selecting the already-selected period SHALL do nothing. The dropdown SHALL NOT be shown in the full-screen error state. Rule warnings use their own fixed windows and are unaffected by the selected period.

#### Scenario: Switching to 30 days
- GIVEN Insights shows the 7 day period
- WHEN the user opens the top-bar dropdown and selects "30 days"
- THEN the stats, activity chart and breakdown card reflect the last 30 local days

#### Scenario: Choosing a custom range
- GIVEN Insights shows the 7 day period
- WHEN the user selects "Custom range", picks Jan 5 to Jan 12 and taps Apply
- THEN the dropdown shows that range and every figure and the chart cover exactly Jan 5 through Jan 12 inclusive (8 bars)

#### Scenario: Selecting the current period
- GIVEN Insights shows the 7 day period
- WHEN the user selects "7 days" again
- THEN nothing is reloaded

### Requirement: Stats card

The screen SHALL show one card with four stats in a single row, in this order: Captured (notifications in the period), Handled (notifications processed by rules in the period), Actions (actions that succeeded or failed) and Values (extracted values). Each value SHALL be displayed in compact form (for example "12.5k", truncated rather than rounded up) and SHALL expose the full, locale-formatted number as its accessibility description. Captured opens the Inbox with all statuses, Handled opens the Inbox filtered to Processed, and Values opens the Extracted data browser; each destination is bounded from the period start for that visit (removable), so it lists exactly what the stat counted. Actions SHALL be tappable only when its count is above zero and then opens the action breakdown sheet listing every action type, grouped per rule and per type with the rules with the most failures first, scoped to the selected period. The stats card SHALL NOT show a "failed" line.

#### Scenario: Compact number with full accessibility value
- GIVEN 12,500 notifications were captured in the period
- WHEN Insights is displayed
- THEN the Captured stat shows "12.5k"
- AND its accessibility description is the full number "12,500"

#### Scenario: Handled drill-down
- GIVEN Insights is displayed
- WHEN the user taps Handled
- THEN the Inbox opens with the Processed filter, bounded from the period start

#### Scenario: Actions opens the breakdown
- GIVEN 10 actions ran in the period
- WHEN the user taps Actions
- THEN a bottom sheet "Actions by rule" lists the per-rule results of every action type

#### Scenario: Actions not tappable when nothing ran
- GIVEN no action succeeded or failed in the period
- WHEN Insights is displayed
- THEN the Actions stat is shown but is not tappable

### Requirement: Attention row

Below the stats card the screen SHALL show a single attention row, only when at least one of these holds: a webhook is failing (its last delivery status is Config error or Unreachable, or it has more than zero pending retries), at least one action failed in the period or at least one unmuted per-rule warning applies (see "Rule warnings"). Muted warnings alone never show the row. The row SHALL summarise only the non-empty parts in one line, for example "2 webhooks failing · 3 quiet rules · 1 rule warning · 4 failed actions · 2 muted" ("N rule warnings" counts every unmuted warning that is not a quiet rule). The row SHALL be hidden when none of these holds, even if warnings are muted. Tapping the row SHALL always open the "Needs attention" bottom sheet, which lists: one row for all failing webhooks (title with the count, subtitle with their names) that opens the webhook list; one row for failed actions that opens the action breakdown sheet for every action type; and one row per unmuted rule warning (rule name plus a reason line, with a leading icon per warning type and an overflow menu) that opens that rule's Rule Details. When any warning is muted the sheet SHALL continue, below the active issues, with a "Muted warnings" section listing each muted warning (rule name, reason line) with an "Unmute" button. Muting or unmuting keeps the sheet open; the sheet closes once no active issue remains. Choosing a row closes the Needs attention sheet before navigating or opening the next sheet. Webhook and failed-action rows are not per-rule and cannot be muted.

#### Scenario: Healthy dashboard
- GIVEN no webhook is failing, no rule warning applies and no action failed
- WHEN Insights is displayed
- THEN no attention row is shown

#### Scenario: Summary line
- GIVEN 2 webhooks are failing, 3 enabled rules have not run in 30 days and 4 actions failed in the period
- WHEN Insights is displayed
- THEN the attention row reads "2 webhooks failing · 3 quiet rules · 4 failed actions"

#### Scenario: Webhook with pending retries
- GIVEN a webhook has 2 queued failed deliveries but its last delivery was successful
- WHEN Insights is displayed
- THEN it counts as a failing webhook in the attention row

#### Scenario: Opening a rule warning
- GIVEN the Needs attention sheet is open with a rule warning listed
- WHEN the user taps that rule
- THEN the sheet closes and Rule Details for that rule opens

#### Scenario: Opening failed actions
- GIVEN the Needs attention sheet is open and an action failed
- WHEN the user taps the failed actions row
- THEN the sheet closes and the action breakdown sheet for every action type opens

#### Scenario: Opening failing webhooks
- GIVEN the Needs attention sheet is open and a webhook is failing
- WHEN the user taps the webhooks row
- THEN the sheet closes and the webhook list opens

### Requirement: Rule warnings

Per-rule warnings are independent of the selected period and each uses its own fixed window. A warning is identified by its type and rule. The types are:

- Quiet rule: an enabled rule last saved (the later of created and edited) more than 7 days ago with no non-dry-run execution since then, looking back at most 30 days. Reason: "No runs in the last N days", N being the days since that save (at least 1, capped at 30).
- Unmonitored app: an enabled include-mode rule with a target app that is missing from the selected apps or disabled there (exclude-mode and all-apps rules are never flagged). Reason: "Targets apps that are no longer monitored: A, B" (app name, or the package name when the app is not in the selected apps).
- Long dry run: an enabled rule in dry run whose last save (the later of created and edited) was more than 14 days ago. Dry run has no timestamp of its own, so the last save is used as "in dry run since"; any edit restarts the count. Reason: "In dry run for N days".
- Too broad: an enabled rule whose non-dry-run runs in the last 30 days exceed 30% of all notifications captured in those 30 days, only when at least 20 notifications were captured. Reason: "Matched P% of notifications in 30 days (M of T)".
- Failing actions: an existing rule with at least 3 failed action outcomes (non-dry-run executions) in the last 7 days. Reason: "N failed actions in the last 7 days".

#### Scenario: Recently saved rule is not quiet yet
- GIVEN an enabled rule was created or edited 2 days ago and has not run since
- WHEN Insights is displayed
- THEN it is not a quiet-rule warning
- AND it becomes one once 7 days have passed since that save without a run, with a reason "No runs in the last N days" (N the days since that save, never more than 30)

#### Scenario: Quiet rule independent of the period
- GIVEN an enabled rule has not run in 30 days
- WHEN Insights is displayed with either period
- THEN it is listed as a quiet rule

#### Scenario: Rule on an app that is no longer monitored
- GIVEN an include-mode rule targets an app the user removed from the monitored apps
- WHEN Insights is displayed
- THEN a warning for that rule names the unmonitored app

#### Scenario: Rule too broad
- GIVEN 40 notifications were captured in the last 30 days and a rule ran for 13 of them
- WHEN Insights is displayed
- THEN a warning reads "Matched 33% of notifications in 30 days (13 of 40)"
- AND with only 19 captured notifications no rule is flagged

#### Scenario: Repeated action failures
- GIVEN a rule had 3 failed actions in the last 7 days
- WHEN Insights is displayed
- THEN a failing-actions warning is listed for it, but not for a rule with 2

### Requirement: Muting warnings

Every rule warning row SHALL have an overflow menu with "Mute for 30 days" and "Mute always". A mute is keyed by warning type and rule and stored on-device in the user preferences (`mutedWarnings`: type, rule id, optional mute end; none means forever; an additive field with an empty default, included in backups). A muted warning is removed from the Needs attention list and the attention summary and counted in "N muted"; a mute of one type never hides another type of the same rule. A timed mute SHALL stop applying once its end passes, so the warning reappears on its own (the end is checked against the clock resolved when the dashboard is observed, so it takes effect the next time Insights is opened or re-observed). Muting again replaces the earlier mute of the same warning and drops expired mutes. Mutes whose rule was deleted, or whose warning no longer applies, are inert and simply never shown. The "Muted warnings" section of the Needs attention sheet SHALL list every muted warning that currently applies, with its reason line and an "Unmute" button. A failed mute or unmute shows a transient error and changes nothing.

#### Scenario: Muting for 30 days
- GIVEN the Needs attention sheet lists a warning for rule "Bank"
- WHEN the user opens its menu and chooses "Mute for 30 days"
- THEN the warning leaves the list and "1 muted" appears
- AND it returns on its own after 30 days if it still applies

#### Scenario: Muting always and unmuting
- GIVEN the user chose "Mute always" for a warning
- WHEN the user taps "Unmute" in the sheet's muted section
- THEN the warning is listed again in Needs attention

#### Scenario: Only muted warnings remain
- GIVEN every warning is muted and nothing else needs attention
- WHEN Insights is displayed
- THEN no attention row is shown

### Requirement: Activity log entry
As its last element, below the breakdown card, the dashboard SHALL show one "Activity log" row that opens the unfiltered Activity log (`activity-log`). It is not shown in the global empty state.

#### Scenario: Open the log
- **GIVEN** the dashboard with data
- **WHEN** the user taps "Activity log"
- **THEN** the Activity log opens with no filters

### Requirement: Activity chart card

The screen SHALL show a card titled "Activity" with a bar chart of daily counts, exactly one bar per day of the period, oldest first, zero-filled, with a dropdown in the card header to choose the metric: Notifications (default; matches the Captured stat), Handled (matches the Handled stat), Rule runs (non-dry-run executions) and Actions failed (failed action outcomes per day). Switching the metric is client-side and SHALL NOT reload data or clear other state. A summary line SHALL show the total, the daily average and the peak day for the metric, or a metric-specific "none in this period" message when the series is all zero. The chart SHALL have an accessibility description giving total and peak day (or "none"), and tapping a bar SHALL show that day's value; a bar selected on one metric is not kept when the metric changes. The card SHALL be hidden if the selected metric has no trend data.

#### Scenario: Zero-activity days appear
- GIVEN a 7 day period where one day had no captured notifications
- WHEN the chart is displayed with the Notifications metric
- THEN 7 bars are shown and that day's bar has zero height

#### Scenario: Switching metric
- GIVEN the chart shows Notifications
- WHEN the user selects "Actions failed" in the card dropdown
- THEN the bars, the summary line and the accessibility description describe failed actions per day

#### Scenario: Empty metric
- GIVEN no action failed in the period
- WHEN the user selects "Actions failed"
- THEN the summary reads "No failed actions in this period" and all bars have zero height

### Requirement: Breakdown card

The screen SHALL show one card with four tabs, Rules, Apps, Actions and Values (Rules selected by default), and the selected tab's first 4 rows. Selecting a tab SHALL only change the visible list. When the selected tab has no rows the card SHALL show a tab-specific empty message ("No rule runs in this period", "No notifications in this period", "No action results in this period", "No extracted values in this period"). Rows:

- Rules: rules by run count in the period (non-dry-run), busiest first, showing "N runs"; tapping a row opens Rule Details, except for a deleted rule (its history is listed, with a muted title and a "Deleted rule" subtitle, but it is not tappable).
- Apps: source apps by captured notifications in the period, most first, with the app icon and the count; tapping a row opens the Inbox for that app with all statuses, bounded from the period start.
- Actions: one row per action type that has outcomes in the period (taken from each execution's recorded action snapshot, so edited or deleted actions still count) showing only the non-zero counts among succeeded, failed and skipped (suppressed counts as skipped), failed in the error color; tapping a row opens the action breakdown sheet for that type.
- Values: one row per numeric or currency extraction field in the period, titled "Rule · Field", with the number of values and the sum (sums are per field and never mixed across fields); tapping a row opens the Extracted data browser pre-filtered to that rule and bounded from the period start.

Rows that open something (every row except those of a deleted rule, on the Rules and Values tabs and in the sheets) SHALL end with a chevron. Rows of a deleted rule SHALL show a muted title and "Deleted rule" as (the end of) their subtitle, and keep their counts.

A "See all" row SHALL be shown at the bottom of the card when the selected tab has more than 4 rows, and always on the Values tab. On Rules, Apps and Actions, "See all" opens a bottom sheet (titles "Top rules", "Top apps", "Actions") listing every row of that tab, where the data holds up to 50 rules and up to 50 apps; choosing a row in the sheet closes it first, then behaves as the card row. On Values, "See all" opens the Extracted data browser with no filter (no rule and no period bound).

#### Scenario: First four rows
- GIVEN 8 rules ran in the period
- WHEN Insights is displayed with the Rules tab selected
- THEN the 4 busiest rules are listed followed by a "See all" row

#### Scenario: Deleted rule row
- GIVEN a rule ran in the period and was deleted afterwards
- WHEN Insights is displayed with the Rules tab selected
- THEN its row shows the rule's name muted with "Deleted rule" below it and its run count
- AND the row has no chevron and tapping it does nothing

#### Scenario: See all on Rules
- GIVEN 8 rules ran in the period
- WHEN the user taps "See all" on the Rules tab
- THEN a "Top rules" bottom sheet lists all 8 rules
- AND tapping one closes the sheet and opens its Rule Details

#### Scenario: No See all for short lists
- GIVEN 3 apps captured notifications in the period
- WHEN the user selects the Apps tab
- THEN 3 rows are listed and there is no "See all" row

#### Scenario: Cap of 50
- GIVEN 70 apps captured notifications in the period
- WHEN the user taps "See all" on the Apps tab
- THEN the sheet lists the 50 apps with the most notifications

#### Scenario: Outcomes per type
- GIVEN a webhook action succeeded 3 times and failed once
- WHEN the user selects the Actions tab
- THEN the Webhook row shows "3 succeeded · 1 failed"

#### Scenario: Values drill-down
- GIVEN rule "Bank" has a currency field "Amount" with values in the period
- WHEN the user selects the Values tab and taps its row
- THEN the Extracted data browser opens filtered to rule "Bank" and bounded from the period start

#### Scenario: Values See all
- GIVEN the Values tab is selected
- WHEN the user taps "See all"
- THEN the Extracted data browser opens with no filter

#### Scenario: Empty tab
- GIVEN no extracted values exist in the period
- WHEN the user selects the Values tab
- THEN "No extracted values in this period" is shown

### Requirement: Action breakdown sheet

The action breakdown sheet SHALL list, per rule that produced action results in the selected period, the counts of succeeded, failed and skipped actions (non-zero counts only, suppressed counted as skipped), most failures first. When opened for a single action type it SHALL be titled with that type and list only that type's results; when opened for every type it SHALL be titled "Actions by rule" and prefix each row with the action type. It SHALL update live while open, show "No action results in this period" when empty, and tapping a rule row SHALL close the sheet and open that rule's Rule Details. The sheet is opened from the Actions stat, the Actions tab rows and the failed actions row of the Needs attention sheet, and replaces any open full-list or attention sheet.

#### Scenario: Rule drill-down from the sheet
- GIVEN the action breakdown sheet lists rule "Bank"
- WHEN the user taps "Bank"
- THEN the sheet closes and Rule Details for "Bank" opens

### Requirement: Removed sections

The screen SHALL NOT show a "Browse extracted data" button, a separate "Webhook health" section, a separate "Quiet rules" section, a period toggle, an "N failed" line under the Actions stat, or a "top 5" limit on rules and apps. Webhook and rule problems surface only through the attention row; the Extracted data browser is reached through the Values stat, the Values tab rows and the Values "See all".

#### Scenario: No standalone browse button
- GIVEN Insights shows content
- WHEN the user scrolls to the end of the screen
- THEN the breakdown card is the last element and no "Browse extracted data" button is present

### Requirement: Global empty state

When no rule exists and the period has no captured or handled notifications, actions or extracted values, the screen SHALL show an empty state instead of the stats, attention row, activity and breakdown cards: a dimmed, non-interactive ghost of the dashboard (hidden from accessibility services), a card titled "Insights appear once your first rule runs" with a short explanation and a hint with the coral create button inline ("Tap + to create your first rule"). The bottom bar's own arrow points at the create button (see the home-dashboard spec). The empty state has no action of its own.

#### Scenario: Fresh install
- GIVEN no rules exist and nothing was captured
- WHEN the user opens Insights
- THEN the ghost dashboard and the explanation card are shown
- AND no stat, chart or breakdown is announced or tappable

### Requirement: Loading and error states

Until the first result arrives the screen SHALL show a loading skeleton (shimmering placeholders laid out like the stats, activity and breakdown cards, announced to accessibility services as "Loading insights"; the placeholder blocks appear only after a short delay so quick loads do not flash). While a period switch or retry is loading and a snapshot is already on screen, the previous snapshot is kept and faded, and the period dropdown shows a small spinner in place of its chevron. If the first load fails the screen SHALL show a full-screen error card ("Couldn't load your insights", with a reassuring message) with a Retry button that reloads the data, and the period dropdown is hidden. While a retry loads, the card stays on screen and the button shows a spinner and is disabled. If a refresh fails while a snapshot is on screen, the dashboard SHALL be kept and a transient error message shown instead of the full-screen error.

#### Scenario: Loading skeleton
- GIVEN the first load has not finished
- WHEN Insights is displayed
- THEN the skeleton is shown instead of the dashboard

#### Scenario: Retry after failure
- GIVEN the first load failed and the error is shown
- WHEN the user taps Retry
- THEN the error card stays with a spinning, disabled Retry button, and on success the dashboard replaces it

#### Scenario: Refresh failure keeps the dashboard
- GIVEN the dashboard is displayed
- WHEN switching the period fails to load
- THEN the previous dashboard stays and an error message is shown transiently
