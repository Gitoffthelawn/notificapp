# rules-list Specification

## Purpose

Defines the Rules screen (bottom-nav destination): how the list of rules is searched, filtered, grouped and displayed, its first-run explainer, and its loading, error and no-results states. Rule storage, the filter sheet's app picker, multi-select export and import are specified in `rule-storage` and `rule-app-scope`; the Rule Details screen is out of scope.

## Requirements

### Requirement: Search and status filter
The screen SHALL provide a search field matching rule name, description and category (case-insensitive), and a status filter with the values All, Enabled (every active rule, dry-run ones included), Dry run (active rules in dry run) and Disabled (inactive rules). The filter (status, categories, apps, sort) SHALL persist across restarts; the search query SHALL NOT. A persisted enum value this version does not know SHALL fall back to its default without resetting the other saved preferences.

#### Scenario: Dry run status keeps only active dry-run rules
- **GIVEN** an active live rule, an active dry-run rule and a disabled rule
- **WHEN** the status filter is Dry run
- **THEN** only the active dry-run rule is listed

#### Scenario: Enabled includes dry-run rules
- **GIVEN** an active live rule and an active dry-run rule
- **WHEN** the status filter is Enabled
- **THEN** both rules are listed

#### Scenario: Unknown saved status
- **GIVEN** saved filter settings hold a status value this version does not know
- **WHEN** the settings are read
- **THEN** the status is All and the other saved values are kept

### Requirement: Quick-filter chip row
When there are at least 2 rules in total, the screen SHALL show a chip row under the search field: status chips All, Active, Dry run, Off (single-select, each with its rule count), then one chip per category with its count (multi-select toggles) and an "Uncategorized" chip when some rule has no category. Counts SHALL be computed over all rules, not the filtered list. The chips SHALL be shortcuts into the same filter the filter sheet edits, so both always agree. When an app filter is set, the row SHALL end with a dismissible "N apps" chip that clears the app filter and the "also show rules that apply to all apps" toggle. With fewer than 2 rules the row SHALL be hidden.

#### Scenario: Status chip sets the status filter
- **GIVEN** the chip row is shown
- **WHEN** the user taps the "Dry run" chip
- **THEN** the status filter becomes Dry run and only matching rules are listed

#### Scenario: Category chips toggle independently
- **GIVEN** the category chips "Finance" and "Delivery"
- **WHEN** the user taps "Finance" and then "Delivery"
- **THEN** rules of either category are listed, and tapping "Finance" again removes it from the filter

#### Scenario: App chip clears the app filter
- **GIVEN** two apps are selected in the filter sheet
- **WHEN** the user taps the "2 apps" chip
- **THEN** the app filter is cleared

#### Scenario: Row hidden with a single rule
- **GIVEN** exactly one rule exists
- **WHEN** the screen is shown
- **THEN** the search field is shown and the chip row is not

### Requirement: Grouped cards and rows
Rules SHALL be shown in rounded cards with hairline dividers between rows. The category sort and the enabled-first sort SHALL show one card per group under a header with the group name and its rule count (rules without a category form the "Uncategorized" group); every other sort SHALL show a single card with no header. Each row SHALL show an icon (the app's icon for a single-app include-mode rule, otherwise a category icon), the rule name with a "Dry run" pill when the rule is in dry run, the app scope plus category, an activity line, and an enable switch. The rule name SHALL be shown in full, wrapping to several lines when needed; the other lines SHALL be single-line with ellipsis so the switch is never pushed off-screen. A disabled rule SHALL be visually muted and announced as "Off".

#### Scenario: Category grouping
- **GIVEN** rules in categories Finance and Delivery and the category sort
- **WHEN** the list is shown
- **THEN** each category has its own card under a header "<category> · <count>"

#### Scenario: Flat sort
- **GIVEN** the name A-Z sort
- **WHEN** the list is shown
- **THEN** all rules are in one card with no group header

#### Scenario: Toggle from the row
- **WHEN** the user flips a row's switch
- **THEN** that rule's active state is toggled without opening the rule

### Requirement: Per-rule activity line
Each row SHALL show one activity line derived from the rule's recorded executions (live and dry-run alike): "Matched N× this week · <time ago>" when the rule matched at least once in the last 7 days, "Last matched <time ago>" when its last match is older than that, and "No matches yet" when it has none. A failure to load activity SHALL leave the list usable, showing "No matches yet".

#### Scenario: Recent matches
- **GIVEN** a rule with 3 matches in the last 7 days, the latest 2 hours ago
- **THEN** its row reads "Matched 3× this week · 2 hours ago"

#### Scenario: Only old matches
- **GIVEN** a rule whose last match was 20 days ago and none since
- **THEN** its row reads "Last matched" followed by the relative time

#### Scenario: Never matched
- **GIVEN** a rule with no executions
- **THEN** its row reads "No matches yet"

### Requirement: Quiet rules
An enabled rule that is not in dry run SHALL show a "Quiet" pill next to its name while Insights lists it as a quiet rule: saved at least 7 days ago and with no live run in the last 30 days. A quiet-rule warning muted in Insights SHALL NOT show the pill. The check MUST be one query for the whole list. If it fails, no pill is shown.

#### Scenario: Rule without recent runs
- **GIVEN** an enabled rule saved 10 days ago that has never run
- **THEN** its row shows "Quiet"

#### Scenario: Muted warning
- **GIVEN** the user muted that rule's warning in Insights
- **THEN** its row does not show "Quiet"

### Requirement: First-run explainer
When no rule exists at all, the screen SHALL show a scrollable explainer instead of a list: what rules are, what When (conditions) and Do (actions) mean, what a rule can match, what it can do (one tile per action type, each sized to show its full description), how to try one safely (test against history, dry run), and a closing "Get started" card that explains rules are created from the bottom bar's create button (from a template, from scratch or from a notification), with a hint pointing at that button (the bottom bar's own arrow bounces above it). The explainer SHALL NOT offer create or import buttons of its own, and the search field and chip row SHALL NOT be shown.

#### Scenario: Points at the create button
- **GIVEN** no rules exist
- **WHEN** the user scrolls to the end of the explainer
- **THEN** a "Get started" card explains how to create a rule and points at the bottom bar's create button
- **AND** no other create or import action is offered

### Requirement: Loading, error and no-results states
While rules load, the screen SHALL show a layout-matched skeleton (search pill, chip row, section header, a card of rows) that appears after a 150 ms delay, with the loading description exposed to accessibility at once. If loading fails, the screen SHALL show an error card with a Retry action that reloads the rules. When rules exist but the search or filters hide all of them, the screen SHALL show "No matching rules" with a "Clear filters" action that resets the search and every filter dimension but keeps the sort.

#### Scenario: Retry
- **GIVEN** loading failed
- **WHEN** the user taps "Retry"
- **THEN** the rules are loaded again

#### Scenario: Clear filters
- **GIVEN** a search or filter hides every rule
- **WHEN** the user taps "Clear filters"
- **THEN** the search and all filters are reset, the sort is kept, and the full list is shown

### Requirement: Multi-select mode
A long press on a row SHALL start multi-select: switches become checkboxes, the top bar shows the selected count with Select all (every rule currently shown, so search and filters apply) and Delete actions plus an overflow menu with Enable, Disable, Save and Share, and Back or the close action leaves the mode.

#### Scenario: Selection top bar
- **GIVEN** the user long-pressed a rule
- **THEN** the top bar shows "1 selected" and rows show checkboxes instead of switches

#### Scenario: Bulk delete
- **GIVEN** several rules are selected
- **WHEN** the user taps Delete
- **THEN** a dialog asks "Delete N rules?"; confirming deletes them (with their related data) in one transaction, leaves the mode and shows "N rules deleted", and cancelling keeps rules and selection

#### Scenario: Bulk enable or disable
- **GIVEN** several rules are selected
- **WHEN** the user picks Enable or Disable from the overflow menu
- **THEN** all selected rules are updated in one transaction, the mode ends and a snackbar reports the count

#### Scenario: Bulk action fails
- **WHEN** a bulk delete, enable or disable fails
- **THEN** nothing is changed, an error snackbar is shown and the selection is kept so the user can retry
