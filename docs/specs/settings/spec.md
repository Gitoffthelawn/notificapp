# settings Specification

## Purpose

Defines Settings: a no-scroll hub (a bottom-nav tab) plus the Data & storage, About and Open-source licenses sub-screens.

## Requirements

### Requirement: Settings hub layout

The Settings hub SHALL fit a Pixel 7 at the default font scale without scrolling and stay scrollable at larger font scales. A monitoring status card appears above the General card (Monitored apps, Theme, Language), the Actions card (Alarms, Webhooks) and the More card (Data & storage, About). Group headers SHALL be announced as headings. All user-visible text SHALL come from English and Spanish string resources. While loading, the hub SHALL show a skeleton matching the layout. On failure it SHALL show the shared error card with a Retry action.

### Requirement: Alarm settings

The Actions card's Alarms row SHALL summarize whether the volume buttons stop a ringing alarm and SHALL open a bottom sheet with a "Stop with volume buttons" switch, enabled by default. The switch SHALL apply immediately and persist across restarts. Its description SHALL say it only works while the full-screen alarm is showing.

#### Scenario: Turn off volume-button stop
- GIVEN the volume-button switch is on
- WHEN the user opens Alarms and turns the switch off
- THEN the Alarms row reads "Volume buttons don't stop the alarm"
- AND pressing a volume button on the full-screen alarm does not stop it

### Requirement: Pause monitoring

The status card SHALL be a single toggle row (the shared `StatusToggleRow` design-system component, also used by Rule Details; the whole row toggles, `Role.Switch`) whose switch means "monitoring on" (checked when active, unchecked when paused; green track when on, amber when paused) and is bound, inverted, to the persisted global `monitoringPaused` preference, the same state controlled by the Quick Settings tile and the Home banner. While paused, new notifications SHALL NOT be captured, processed, or acted on.

#### Scenario: Pausing from Settings stops capture
- GIVEN monitoring is active
- WHEN the user turns the switch off
- THEN `monitoringPaused` is persisted as true and freshly posted notifications are not saved or processed

#### Scenario: State stays in sync across surfaces
- GIVEN monitoring is paused from the Quick Settings tile
- WHEN Settings or Home is shown
- THEN the switch is off and Home shows the paused banner

### Requirement: Monitoring status

The status card row SHALL show a toned status icon and title (Active green / Paused amber / No access red) with the monitored-apps count as subtitle; the switch stays usable in the No access state. Attention rows SHALL appear below it only when actionable: notification access revoked (opens the system notification-access settings) and battery optimization restricted (opens the system exemption settings). Both are re-evaluated on resume; when nothing needs fixing no attention row is shown.

#### Scenario: Battery row only when restricted
- GIVEN the system exempts the app from battery optimization
- WHEN the hub is shown
- THEN no battery attention row is displayed

#### Scenario: Revoked access
- GIVEN notification access was revoked
- WHEN the hub is shown
- THEN the pill reads "No notification access" and an attention row opens the system settings

### Requirement: General preferences

"Monitored apps" SHALL show the current count ("N apps" or "None") and open app selection. Theme (System / Light / Dark) and Language (System / English / Spanish) SHALL show their current value and open a bottom sheet listing the options with the current one marked selected; picking one persists it and applies it live, then closes the sheet.

### Requirement: Data & storage sub-screen

"Data & storage" (subtitle: database size and retention, e.g. "2.4 MB · Forever") SHALL open a sub-screen (top app bar with back, no bottom navigation) with: a storage overview as stat tiles (database size, notifications, rules, rule executions, extracted values); notification retention (30 days / 90 days / 1 year / Forever via a bottom sheet; the stored default stays Forever so existing installs never start deleting data; new installs get 90 days from onboarding, see `onboarding`), enforced on app start and immediately when changed (retention removes only the raw notifications; rule executions and extracted values stay until the user deletes them, see `data-deletion`); a "Backup & restore" row opening the encrypted backup screen (see `backup`); and a destructive "Clear all data" row behind a confirmation dialog (see `data-deletion`). Clear success and failure are reported in a snackbar on this screen.

### Requirement: About sub-screen

"About" (subtitle: app version; with an indicator dot while a crash report exists) SHALL open a sub-screen with a brand hero (logo, app name, version, description, tagline), a Privacy Policy link (external URL) and an Open-source licenses row.

### Requirement: In-app open-source licenses

The Open-source licenses row SHALL open an in-app screen (back navigation) listing the app's dependencies and their licenses, generated at build time by the AboutLibraries Gradle plugin. The generated data SHALL be reproducible (no timestamps, no network access during the build) and the screen SHALL work offline.

### Requirement: Local crash report

On an uncaught exception the app SHALL overwrite a single app-private file with a crash report (UTC timestamp, app versionName/versionCode, Android SDK, device manufacturer/model, thread name, stack trace) and then let the process die normally; it SHALL NOT include logs, rules, database data or notification content beyond what appears in the exception itself, and writing failures SHALL never throw from the handler. The About sub-screen SHALL show a "Last crash report" card only while a report exists, with a caption stating the report stays on the device and is shared only by choice, a "Share" action (system share sheet, `text/plain`, no hardcoded recipient) and a "Delete" action. Nothing is sent automatically; no permission or network code is involved.

#### Scenario: No crash, no card
- GIVEN no crash report exists
- WHEN the About sub-screen is shown
- THEN the "Last crash report" card is not displayed and the hub's About row has no indicator dot

#### Scenario: Sharing a report
- GIVEN a crash report exists
- WHEN the user taps Share
- THEN the system share sheet opens with the report text and nothing is sent unless the user picks a destination

#### Scenario: Deleting a report
- GIVEN a crash report exists
- WHEN the user taps Delete
- THEN the file is removed and the card disappears

#### Scenario: Writing fails
- GIVEN the report file cannot be written
- WHEN the app crashes
- THEN the handler swallows the failure and the previous default handler still runs
