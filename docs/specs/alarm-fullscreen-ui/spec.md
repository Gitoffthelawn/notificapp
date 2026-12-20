# alarm-fullscreen-ui Specification

## Purpose
Defines the full-screen, call-style presentation of a ringing alarm: lock-screen display, large controls, per-alarm presentation and background options, and the fallback to the notification when full-screen intent is unavailable.
## Requirements
### Requirement: Ringing alarm presents a full-screen call-style UI
While an alarm is ringing, the system SHALL present a full-screen, phone-call-style UI (`AlarmActivity`) launched via a full-screen intent attached to the ongoing alarm notification. The full-screen UI SHALL be shown in addition to — not instead of — the ongoing notification, so the notification remains the fallback surface. The `AlarmScreenContent`'s root `Surface` SHALL render the alarm action's configured background: the current app theme background when the type is `NONE` or unset, the selected preset color/gradient when `PRESET`, or the persisted custom image (via Coil `AsyncImage`) when `IMAGE`. If an `IMAGE` background fails to load (e.g. permission revoked, file deleted), the surface SHALL fall back to the theme background rather than failing to render.

#### Scenario: Full-screen alarm shown when the alarm rings
- **WHEN** an alarm starts ringing and the full-screen intent can be presented
- **THEN** the full-screen call-style `AlarmActivity` is displayed
- **AND** the ongoing alarm notification is still posted

#### Scenario: Full-screen alarm renders the configured preset background
- GIVEN a `CREATE_ALARM` action configured with a `PRESET` background
- WHEN the alarm rings and the full-screen UI is shown
- THEN the `AlarmScreenContent` surface renders the selected preset color/gradient

#### Scenario: Full-screen alarm renders the configured custom image background
- GIVEN a `CREATE_ALARM` action configured with an `IMAGE` background whose URI is still accessible
- WHEN the alarm rings and the full-screen UI is shown
- THEN the `AlarmScreenContent` surface renders the persisted image

#### Scenario: Image background fails to load
- GIVEN a `CREATE_ALARM` action configured with an `IMAGE` background whose URI is no longer accessible
- WHEN the alarm rings and the full-screen UI is shown
- THEN the surface falls back to the theme background
- AND the alarm still rings and remains stoppable via Dismiss/Snooze

### Requirement: Full-screen alarm shows over the lock screen and wakes the screen
The full-screen alarm SHALL display over the lock screen and turn the screen on when it appears, so the user sees it without unlocking the device. While it is shown, it SHALL keep the screen on (on every supported Android version) until the alarm is dismissed, snoozed or stops ringing.

#### Scenario: Alarm rings while the device is locked with the screen off
- **WHEN** an alarm rings while the device is locked and the screen is off
- **THEN** the screen turns on
- **AND** the full-screen alarm is shown over the lock screen without requiring the user to unlock first

#### Scenario: Screen stays on while the alarm keeps ringing
- **WHEN** the full-screen alarm keeps ringing longer than the device's screen timeout
- **THEN** the screen does not dim or turn off
- **AND** once the alarm is dismissed or snoozed, the normal screen timeout applies again

### Requirement: Full-screen alarm shows the triggering notification content and large controls
The full-screen alarm SHALL display the triggering notification's title, content text, and source app name, alongside prominent **Dismiss** and **Snooze** controls sized for a call-style screen.

#### Scenario: Full-screen alarm reflects what triggered it
- **WHEN** an alarm triggered by a notification with title "Payment received", text "You got $50", from app "Bank" is shown full-screen
- **THEN** the full-screen UI shows "Payment received", "You got $50", and identifies "Bank"
- **AND** shows large Dismiss and Snooze controls

### Requirement: Full-screen controls drive the same stop path
Dismiss and Snooze on the full-screen alarm SHALL reuse the existing `AlarmService` stop path (the same `ACTION_DISMISS` / `ACTION_SNOOZE` handling as the notification actions), with no separate stop logic. After acting, the full-screen UI SHALL close.

#### Scenario: Dismiss from the full-screen UI
- **WHEN** the user taps Dismiss on the full-screen alarm
- **THEN** the alarm sound and vibration stop via `AlarmService`
- **AND** the full-screen UI closes
- **AND** no re-ring is scheduled

#### Scenario: Snooze from the full-screen UI
- **WHEN** the user taps Snooze on the full-screen alarm
- **THEN** the alarm stops via `AlarmService` and a re-ring is scheduled
- **AND** the full-screen UI closes

### Requirement: Full-screen surface stays in sync with the alarm state
When a ringing alarm stops for any reason — dismissed or snoozed from the notification, or replaced by a new ring — an open full-screen `AlarmActivity` SHALL close itself so it never lingers over a stopped alarm.

#### Scenario: Alarm dismissed from the notification while full-screen is open
- **WHEN** the full-screen alarm is showing and the user dismisses the alarm from the ongoing notification instead
- **THEN** the alarm stops
- **AND** the open full-screen alarm UI closes

### Requirement: User can choose the alarm presentation style per alarm
When configuring a `CREATE_ALARM` action, the user SHALL be able to choose whether that alarm uses the full-screen, call-style UI or only the ongoing notification. The choice SHALL be persisted with the action's config and honored at ring time: a notification-only alarm SHALL NOT attach a full-screen intent. Tapping the ongoing notification SHALL open the alarm controls regardless of this setting.

#### Scenario: Alarm configured for notification only
- **WHEN** the user turns off the full-screen (call-style) option for an alarm action and the alarm later rings
- **THEN** only the ongoing notification is shown
- **AND** no full-screen UI is raised

#### Scenario: Alarm configured for full-screen
- **WHEN** the user leaves the full-screen (call-style) option on for an alarm action and the alarm later rings
- **THEN** the full-screen UI is presented (subject to the platform's full-screen-intent permission)

### Requirement: User can configure the alarm background when full-screen is enabled

When configuring a `CREATE_ALARM` action, the rule editor SHALL show an "Alarm background" section only while the full-screen (call-style) option is enabled for that action; the section SHALL be hidden when full-screen is disabled. The section SHALL let the user choose between built-in preset color/gradient swatches and a custom image from the device gallery, stored via a background-type config key (`ALARM_BACKGROUND_TYPE_KEY`: `NONE` | `PRESET` | `IMAGE`, default `NONE`), a preset-id key (`ALARM_BACKGROUND_PRESET_KEY`) when type is `PRESET`, and a persisted image URI key (`ALARM_BACKGROUND_IMAGE_URI_KEY`) when type is `IMAGE`.

#### Scenario: Background section hidden when full-screen is off
- GIVEN a `CREATE_ALARM` action being configured with the full-screen option turned off
- WHEN the user views the alarm options
- THEN the "Alarm background" section is not shown

#### Scenario: Background section shown when full-screen is on
- GIVEN a `CREATE_ALARM` action being configured with the full-screen option turned on
- WHEN the user views the alarm options
- THEN the "Alarm background" section is shown with preset swatches and a custom-image option

#### Scenario: User selects a preset swatch
- GIVEN the "Alarm background" section is visible
- WHEN the user selects a preset color/gradient swatch
- THEN the background type is stored as `PRESET` with the selected preset id
- AND no image URI is persisted

### Requirement: Custom background image is picked via a persistable document contract

The system SHALL let the user pick a custom background image using `ActivityResultContracts.OpenDocument()` and SHALL call `takePersistableUriPermission` on the returned URI immediately after selection, so the image remains readable by the alarm at ring time even after the app process has been killed or the device rebooted. Transient-access picker contracts (e.g. `GetContent`, `PickVisualMedia`) SHALL NOT be used for this picker.

#### Scenario: User picks a custom gallery image
- GIVEN the "Alarm background" section is visible
- WHEN the user picks an image via the document picker
- THEN the background type is stored as `IMAGE` with the selected URI
- AND persistable read permission is taken on that URI

#### Scenario: Custom image survives app restart and reboot
- GIVEN a `CREATE_ALARM` action configured with a custom background image
- WHEN the app process is killed (or the device rebooted) and the alarm later fires
- THEN the full-screen alarm UI successfully loads and displays the previously selected image

### Requirement: Degrade to the notification when full-screen intent is unavailable
On Android versions where `USE_FULL_SCREEN_INTENT` is a restricted permission (14+) and it has not been granted, the system SHALL still ring the alarm and SHALL still surface the ongoing Dismiss/Snooze notification; the full-screen UI is a best-effort enhancement and its absence SHALL NOT prevent the alarm from being seen or stopped.

#### Scenario: Full-screen permission not granted
- **WHEN** an alarm rings while `USE_FULL_SCREEN_INTENT` is not granted
- **THEN** the alarm still rings
- **AND** the ongoing notification with Dismiss and Snooze is still shown
- **AND** the app does not crash from the missing permission

### Requirement: Volume buttons can dismiss a full-screen alarm

The global volume-button shortcut SHALL be enabled by default. While the full-screen alarm activity has focus and the shortcut is enabled, pressing either hardware volume key SHALL dismiss the ringing alarm without changing device volume. Repeated key-down events from a held key SHALL NOT dismiss a subsequent alarm. With the shortcut disabled, while no alarm is ringing, or before the setting has loaded, the system handles volume keys as usual.

### Requirement: Recreating the alarm screen keeps the alarm ringing

A configuration change such as a rotation SHALL recreate the full-screen alarm without dismissing it. Only leaving the screen for good (for example removing it from Recents) SHALL dismiss a ringing alarm.

#### Scenario: Rotate while ringing
- **GIVEN** the full-screen alarm is ringing
- **WHEN** the user rotates the device
- **THEN** the alarm keeps ringing and the screen shows it again
