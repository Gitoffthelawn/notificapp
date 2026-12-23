# rule-details Specification

## Purpose

Defines the read-only Rule Details screen opened from the Rules list: its layout, status toggle, dry-run "Go live" flow, activity tiles, the "How it works" When -> Do card with its Conditions and Actions bottom sheets, the health attention rows, the metadata footer and the top-bar actions (including "Test against a notification"). The rule check screen itself is in `rule-debugger`. Export, Duplicate and Delete semantics live in `rule-storage`; the rule model and app scope in `rule-conditions` and `rule-app-scope`.

## Requirements

### Requirement: Layout
The screen SHALL show, top to bottom: a hero card (name, category pill, description limited to two lines that expand on tap when it overflows, the status toggle row, in dry run the Go live row, and up to two health attention rows); an Activity block (only when statistics loaded); a "How it works" section; and a muted "Created ... · Updated ..." footer. A typical rule (one condition, a couple of actions, short description) SHALL fit a Pixel 7 at the default font scale without scrolling. All user-visible text SHALL come from string resources (en + es) and the UI SHALL use design tokens only.

#### Scenario: Typical rule fits without scrolling
- **GIVEN** an active rule with one condition, two actions and statistics
- **WHEN** the screen is shown on a default-size device
- **THEN** the hero, Activity block, DO step and footer are all visible without scrolling

### Requirement: Status toggle row
The hero SHALL contain one toggle row (shared `StatusToggleRow`, the whole row toggles with `Role.Switch`) with a toned icon and title: "Active" (green) when active and live, "Testing (dry run)" (amber, subtitle "Logged only, no actions run") when active in dry run, "Off" (amber) when inactive. The switch is on exactly when the rule is active. Toggling SHALL send `OnToggleActiveClicked`.

#### Scenario: Status per state
- **GIVEN** a rule that is active / active in dry run / inactive
- **WHEN** the screen is shown
- **THEN** the row reads Active / Testing (dry run) / Off and the switch is on / on / off

### Requirement: Go live row
WHEN the rule is in dry run, the hero SHALL show a compact attention row ("N test matches · Go live", or just "Go live" without test matches) that sends `OnGoLiveClicked`, which opens the confirmation dialog listing the enabled actions (and noting raw-content deletion when enabled). Confirming saves the rule with dry run off. The row SHALL NOT be shown for live rules.

#### Scenario: Dry-run rule offers Go live
- **GIVEN** a rule in dry run
- **WHEN** the user taps the Go live row
- **THEN** the confirmation dialog opens; confirming turns dry run off and the row disappears

### Requirement: Activity
The Activity block SHALL show three tiles (last 7 days, last 30 days, total) and a "Last matched ..." line ("Today HH:mm" for same-day matches). WHEN the rule never matched it SHALL show a compact "No matches yet" line instead of the tiles.

#### Scenario: Never matched
- **GIVEN** statistics with zero total matches
- **WHEN** the screen is shown
- **THEN** "No matches yet" is shown and no tiles are rendered

### Requirement: Activity log entry
The Activity block SHALL end with "View activity log", which opens the Activity log (`activity-log`) filtered to this rule, showing test-mode runs when the rule is in dry run.

#### Scenario: Open this rule's log
- **GIVEN** a rule with statistics
- **WHEN** the user taps "View activity log"
- **THEN** the log opens filtered to the rule

### Requirement: How it works
One card SHALL show the When -> Do anatomy of the rules explainer (shared `FlowStepRow`: a WHEN chip and a DO chip of equal width, a drawn arrow linking them). The WHEN step SHALL show the app scope as chips (All apps / Only these apps / All apps except; up to 6 apps with icons, then "+N more"), then the combinator line (ALL/ANY, only with more than one condition), up to two condition lines and a muted "+N more" line for the rest ("No conditions" when empty). The DO step SHALL show one chip per action (icon and label, always naming what the action does, never only one of its options; disabled actions muted and marked "Disabled") or "No actions". There is no summary sentence. Each step is one button: the WHEN step opens the Conditions bottom sheet and the DO step the Actions bottom sheet; which sheet is open is UI-local state and no ViewModel event is sent.

#### Scenario: Steps summarise conditions and actions
- **GIVEN** a rule with four conditions (ANY) and two actions, one disabled
- **WHEN** the screen is shown
- **THEN** the WHEN step shows the scope, "Any condition can match", the first two conditions and "+2 more"; the DO step shows two action chips, the disabled one muted and marked

#### Scenario: Conditions sheet
- **GIVEN** a rule with two conditions combined with ALL (or ANY)
- **WHEN** the user taps the WHEN step
- **THEN** the sheet lists every condition with its operator and values, headed by "All conditions must match" ("Any condition can match" for ANY); the logic line is omitted for a single condition

#### Scenario: Actions sheet
- **GIVEN** a rule with an enabled "Extract data" action with fields and a disabled action
- **WHEN** the user taps the DO step
- **THEN** the sheet lists each action with its label and description, the disabled one marked "Disabled", and the extracted fields (required ones marked) under "Extract data"

### Requirement: Health checks
Below the status toggle (and the Go live row in dry run) the hero card SHALL show at most two attention rows for the findings of `rule-debugger` "Rule health checks", most blocking first; with more findings a "+N more" button SHALL open a sheet listing all of them. Tapping a row or a sheet entry sends `OnHealthIssueClicked`, which opens Settings (paused), app selection (unmonitored apps), the editor (invalid regex, empty anchor, cannot open notifications, app to open not installed) or the notification picker (idle). A healthy rule shows no rows. Monitored apps and the paused flag SHALL update the rows live.

An enabled rule with an enabled Open the notification or Open an app action SHALL show “It can't open anything: Notificapp's own notifications are off” when the phone can neither open an activity automatically nor post the alert. The finding SHALL be ordered after invalid patterns and empty anchors, before Idle. The check requires a loaded capability. An available alert is sufficient when Display over other apps is off. The checks SHALL run again when the screen resumes, so turning notifications on in the editor or in system settings clears the row on return.

An enabled rule with an enabled Open an app action whose app cannot be launched SHALL show “<app> isn't installed, so it can't be opened”, after the finding above and before Idle.

#### Scenario: More than two findings
- **GIVEN** four findings
- **WHEN** the screen is shown
- **THEN** two rows and "+2 more" are shown, and "+2 more" opens a sheet with all four

#### Scenario: Findings clear live
- **GIVEN** a row about an unmonitored app
- **WHEN** the user monitors that app
- **THEN** the row disappears without reloading

### Requirement: Test against a notification
The overflow menu entry "Test against a notification" SHALL open a bottom sheet listing the most recent stored notifications (at most 30, newest first) from the apps the rule's scope covers, each with its source app icon, title (app name when blank) and "app · time". Loading, empty and failed (with Retry) states SHALL be shown. Choosing one sends `OnNotificationChosen`, closes the sheet and opens the rule check.

#### Scenario: Pick a notification
- **GIVEN** the open picker with notifications
- **WHEN** the user taps one
- **THEN** `OnNotificationChosen(id)` is sent

### Requirement: Top bar
The top bar SHALL offer Back, Edit (`OnEditClicked`) and an overflow menu ("More options") with Test against a notification, Save to file, Share, Duplicate and Delete (in the error color). Edit and the menu SHALL be hidden until a rule is loaded. Delete sends `OnDeleteClicked`, which shows a confirmation dialog; confirming sends `OnDeleteConfirmed`.

#### Scenario: Delete from the overflow menu
- **GIVEN** a loaded rule
- **WHEN** the user opens More options, taps Delete and confirms
- **THEN** `OnDeleteClicked` then `OnDeleteConfirmed` are sent

### Requirement: Editing keeps the rule's status and creation date
Saving an edited rule SHALL keep its on/off state and its "Created" date; only "Updated" changes. New rules start active.

#### Scenario: Editing a switched-off rule
- **GIVEN** an inactive rule created last week
- **WHEN** the user edits it and saves
- **THEN** the rule is still inactive and still shows last week as its creation date

### Requirement: Loading and error states
While the rule loads the screen SHALL show a progress indicator without Edit or the menu. WHEN loading fails it SHALL show the error message with a Retry action that sends `OnRetryClicked`. Statistics failing to load SHALL only hide the Activity block.

#### Scenario: Load error
- **GIVEN** loading the rule failed
- **WHEN** the user taps Retry
- **THEN** `OnRetryClicked` is sent
