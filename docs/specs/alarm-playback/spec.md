# alarm-playback Specification

## Purpose
Defines how a fired `CREATE_ALARM` action rings, how it stops, and how the foreground service presents ringing and missed alarms. Only one alarm rings at a time.
## Requirements
### Requirement: Continuous playback loops while the alarm is active
When a matched rule triggers an enabled `CREATE_ALARM` action in continuous mode, the system SHALL loop the enabled sound and vibration until the alarm is dismissed, snoozed, stopped, or reaches its silence timeout.

#### Scenario: Alarm set to Never keeps ringing until dismissed
- **WHEN** a `CREATE_ALARM` action with no timeout fires in continuous mode
- **THEN** the alarm sound plays in a loop
- **AND** the sound continues past the length of a single playthrough
- **AND** it stops only once a dismiss, snooze, or stop request is received

#### Scenario: Vibration repeats while ringing
- **WHEN** a `CREATE_ALARM` action with vibration enabled fires
- **THEN** the device vibrates in a repeating pattern for as long as the alarm rings

#### Scenario: Vibration disabled
- **WHEN** a `CREATE_ALARM` action with vibration disabled fires
- **THEN** the alarm sound loops but the device does not vibrate

### Requirement: A custom sound picked from outside the system list is kept in app storage

When the user picks a custom sound from outside the system list, the app SHALL copy up to 20 MiB into private storage and store the copy's URI with the alarm action. The sheet SHALL show that the sound is being saved and disable confirmation while the copy is in progress. If copying fails, the sheet SHALL keep the picked URI and show a message. At process startup, the app SHALL remove unreferenced copies and leftover temporary files after it successfully reads all stored alarm sound references.

The app SHALL name the copy using the audio title when available, preserving a file extension from the provider's display name when it consists of one to five letters or digits after a dot following the base name. If the title is absent, blank, or unsupported by the provider, the app SHALL use the provider's display name when available. The alarm editor SHALL omit the copy's storage ID and file extension from the label.

#### Scenario: The saved custom sound survives an app restart
- **GIVEN** the user picked a custom sound from outside the system list and saved the rule
- **WHEN** the app restarts and the rule triggers an alarm
- **THEN** the private copy plays without the temporary read grant

#### Scenario: The custom sound cannot be copied
- **WHEN** a selected custom sound cannot be copied
- **THEN** the sheet shows a message that the sound may stop playing after the app restarts
- **AND** confirming the sheet keeps the original URI

#### Scenario: Startup removes unused copies
- **GIVEN** private copies are left over from discarded or edited rules, or an import left a temporary file
- **WHEN** the app starts and successfully reads the saved alarm actions
- **THEN** it deletes the unused files and keeps the copies referenced by saved actions

#### Scenario: A restored rule refers to a missing copy
- **GIVEN** the user restores a backup containing a custom sound URI after reinstalling or on another device
- **WHEN** the restored rule triggers an alarm and its private copy is missing
- **THEN** the [existing fallback requirement](#requirement-unreadable-custom-sound-falls-back-to-the-default-alarm-sound) applies and the default alarm sound plays if available

### Requirement: Unreadable custom sound falls back to the default alarm sound
When a configured custom alarm sound cannot be prepared, the system SHALL try the user's default alarm sound and then the built-in default. If a default sound plays, the ongoing alarm notification SHALL indicate that the custom sound is unavailable. If no sound can be prepared, the alarm SHALL still vibrate and show its notification and ringing UI as configured. The rule editor SHALL show an unavailable label for a custom sound it cannot open.

#### Scenario: Custom sound is unreadable when the alarm rings
- **GIVEN** a custom alarm sound whose read access has expired and an alarm configured to show its ongoing notification
- **WHEN** the alarm rings and a default alarm sound can be prepared
- **THEN** the default alarm sound plays
- **AND** the ongoing notification says "Custom sound unavailable, playing the default alarm sound."

#### Scenario: No alarm sound can be prepared
- **WHEN** the alarm rings and none of the sound candidates can be prepared
- **THEN** the alarm vibrates and shows its notification and ringing UI as configured

#### Scenario: The rule editor opens an alarm with an unreadable custom sound
- **WHEN** the user edits an alarm with sound enabled and an unreadable custom sound
- **THEN** the sound row shows "Sound unavailable, the default alarm sound will play"

### Requirement: An unanswered alarm can silence itself

The `alarm_silence_after_seconds` action setting SHALL bound the entire ringing session, including any wait between repeat reminders. Positive values are clamped to 15 through 600 seconds. A missing setting or a value of zero means Never. A manual snooze starts a fresh timeout when the alarm rings again.

#### Scenario: A ringing alarm reaches its timeout
- **WHEN** an alarm remains unanswered for its configured duration
- **THEN** playback and vibration stop, pending repeats are canceled, and the ringing UI and ongoing notification close
- **AND** a real alarm leaves a silent, dismissible Missed alarm notification with the source message and timestamp when available
- **AND** tapping the Missed alarm notification opens Notificapp and removes it

#### Scenario: An alarm ends before its timeout
- **WHEN** an alarm is dismissed, snoozed, stopped by source dismissal, or replaced
- **THEN** its timeout is canceled
- **AND** it leaves no missed-alarm notification

#### Scenario: A preview reaches its timeout
- **WHEN** a preview reaches its configured duration
- **THEN** the preview ends without posting a missed-alarm notification

### Requirement: Alarm can re-ring at a repeat interval

The system SHALL support an optional repeat interval on a `CREATE_ALARM` action (`ALARM_REPEAT_INTERVAL_SECONDS_KEY`, config key `alarm_repeat_interval_seconds`, default `0` = off). When `0` or unset, the alarm SHALL ring continuously as described above. When `N > 0` (clamped to 10..3600 seconds), the alarm SHALL play one sound pass and one vibration pass, then fall silent for `N` seconds before each subsequent ring. A sound pass SHALL last at most its duration plus one second, capped at 60 seconds (also when the duration is unknown); a sound still playing then, such as a file that loops by itself, SHALL be stopped so the gap stays silent. The ongoing notification and full-screen UI SHALL remain while waiting between rings. Ending the ringing session SHALL cancel any pending re-ring.

#### Scenario: Repeat off keeps the continuous loop
- **GIVEN** a `CREATE_ALARM` action with no repeat interval (or `0`)
- **WHEN** the alarm fires
- **THEN** the sound loops continuously until stopped

#### Scenario: Repeat interval re-rings after one pass
- **GIVEN** a `CREATE_ALARM` action with repeat interval `300`
- **WHEN** the alarm fires
- **THEN** the sound and vibration play once and then stop
- **AND** the alarm rings again after 300 seconds of silence following completion of both enabled passes, until dismissed or snoozed

#### Scenario: Interval is clamped
- **GIVEN** a `CREATE_ALARM` action with repeat interval `5` or `99999`
- **WHEN** the alarm fires
- **THEN** the effective interval is `10` or `3600` seconds respectively

#### Scenario: Stop cancels the pending re-ring
- **GIVEN** a repeating alarm waiting for its next ring
- **WHEN** the user dismisses or snoozes it, or the source notification is dismissed
- **THEN** no further re-ring occurs

### Requirement: Alarm sound can be disabled

The system SHALL support an optional sound-enabled flag on a `CREATE_ALARM` action (`ALARM_SOUND_ENABLED_KEY`, default `true`). When disabled, the alarm SHALL ring without audio playback while all other ringing behavior (vibration, ongoing notification, full-screen UI) proceeds unchanged.

#### Scenario: Sound enabled (default)
- GIVEN a `CREATE_ALARM` action with sound enabled (or unset, using the default)
- WHEN the alarm fires
- THEN the configured alarm sound plays in a loop

#### Scenario: Sound disabled
- GIVEN a `CREATE_ALARM` action with sound explicitly disabled
- WHEN the alarm fires
- THEN no alarm audio plays
- AND vibration (if enabled) and the ongoing notification still behave normally

### Requirement: Vibration uses a selectable named pattern

The system SHALL let the user select a vibration pattern from a built-in named set (e.g. Basic call, Pulse, Long) per `CREATE_ALARM` action, stored via a pattern-id config key (`ALARM_VIBRATION_PATTERN_KEY`, default the existing pattern). The device SHALL vibrate using the selected pattern's `LongArray` for as long as the alarm rings, MUST NOT alter behavior when vibration is disabled, and MUST fall back to the default pattern if the stored pattern id is unrecognized (e.g. an imported rule).

#### Scenario: Selected pattern is used while ringing
- GIVEN a `CREATE_ALARM` action with vibration enabled and pattern "Pulse" selected
- WHEN the alarm fires
- THEN the device vibrates using the "Pulse" pattern in a repeating loop for as long as the alarm rings

#### Scenario: Unrecognized pattern id falls back to default
- GIVEN a `CREATE_ALARM` action whose stored pattern id does not match any known pattern (e.g. malformed import)
- WHEN the alarm fires with vibration enabled
- THEN the device vibrates using the default pattern instead of crashing or vibrating silently

### Requirement: Foreground service owns the alarm lifecycle
The system SHALL run the ringing alarm inside a started foreground service so playback survives independently of the notification-listener coroutine that triggered it. The service SHALL request audio focus while ringing, release audio focus and all audio/vibration resources when it stops, and SHALL stop itself once no alarm is ringing.

#### Scenario: Alarm playback is not tied to the triggering pipeline
- **WHEN** a `CREATE_ALARM` action fires from the notification pipeline
- **THEN** a foreground service is started to own the ringing
- **AND** the alarm continues ringing after the triggering coroutine completes

#### Scenario: Resources released on stop
- **WHEN** the ringing alarm is stopped (dismiss or snooze)
- **THEN** the service releases audio focus, stops the sound, and cancels vibration
- **AND** the foreground service stops itself

### Requirement: Ongoing alarm notification with Dismiss and Snooze
While an alarm is ringing, the system SHALL post an ongoing, non-user-dismissable notification on a dedicated high-importance "Alarms" notification channel. The notification SHALL expose a **Stop alarm** action and, when available, a **Snooze** action. The notification SHALL be removed when the alarm stops.

#### Scenario: Ongoing notification shown while ringing
- **WHEN** an alarm starts ringing
- **THEN** an ongoing notification appears on the "Alarms" channel
- **AND** it cannot be dismissed by swiping it away
- **AND** it identifies itself as an alarm and shows a Stop alarm action and, when available, a Snooze action
- **AND** tapping its body opens the alarm controls

#### Scenario: Notification removed when alarm stops
- **WHEN** the alarm is dismissed or snoozed
- **THEN** the ongoing notification is removed

### Requirement: Ongoing notification reflects the triggering notification
The ongoing alarm notification SHALL display information from the notification that triggered the alarm — at least its title and content text, plus the source app name — rather than static placeholder text, so the user can tell what the alarm is for. The re-ring after a snooze SHALL preserve the same information.

#### Scenario: Alarm notification shows the source notification content
- **WHEN** an alarm is triggered by a notification with title "Payment received" and text "You got $50"
- **THEN** the ongoing alarm notification identifies itself as an alarm and shows "Payment received" and "You got $50"
- **AND** identifies the source app

#### Scenario: Snoozed alarm re-rings with the same content
- **WHEN** an alarm triggered by a given notification is snoozed and later re-rings
- **THEN** the re-rung notification shows the same title, text, and source app

### Requirement: Dismiss stops the alarm
The system SHALL stop the ringing alarm when the user invokes the Dismiss action from the ongoing notification. Dismiss SHALL stop the sound and vibration, remove the ongoing notification, and stop the foreground service without scheduling any re-ring.

#### Scenario: User dismisses a ringing alarm
- **WHEN** the user taps Dismiss on the ongoing alarm notification
- **THEN** the sound and vibration stop
- **AND** the ongoing notification is removed
- **AND** no further alarm is scheduled

### Requirement: Snooze stops the alarm and re-rings later
The system SHALL stop the ringing alarm when the user invokes the Snooze action and SHALL re-ring the same alarm after a configurable snooze delay, subject to a configurable maximum snooze count. Snooze SHALL stop the current sound, vibration, and ongoing notification immediately, then start a fresh ringing alarm after the delay elapses. Snooze availability, duration, and max count are configured per `CREATE_ALARM` action via `ALARM_SNOOZE_ENABLED_KEY` (default `true`), `ALARM_SNOOZE_DURATION_MINUTES_KEY` (default 5, clamped `MIN_ALARM_SNOOZE_DURATION_MINUTES`..`MAX_ALARM_SNOOZE_DURATION_MINUTES`), and `ALARM_SNOOZE_MAX_COUNT_KEY` (default 3, clamped `MIN_ALARM_SNOOZE_MAX_COUNT`..`MAX_ALARM_SNOOZE_MAX_COUNT`, following the `FLASH_COUNT`/`FLASH_DURATION_MS` coercion pattern). The system SHALL track the number of snoozes already used for the current ringing alarm and SHALL persist that count across re-ring so it is not reset by rebuilding the alarm request. When the snooze count reaches the configured max, the Snooze action SHALL no longer be offered.

#### Scenario: User snoozes a ringing alarm
- **WHEN** the user taps Snooze on the ongoing alarm notification
- **THEN** the sound and vibration stop immediately
- **AND** the ongoing notification is removed
- **AND** the alarm rings again after the configured snooze delay elapses

#### Scenario: Snooze exhausted at max count
- **GIVEN** a `CREATE_ALARM` action with a configured max snooze count and the user has already snoozed that many times
- **WHEN** the alarm re-rings
- **THEN** the Snooze action is not offered on the ongoing notification or full-screen UI
- **AND** only Dismiss remains available

#### Scenario: Snooze disabled
- **GIVEN** a `CREATE_ALARM` action with snooze disabled
- **WHEN** the alarm fires
- **THEN** the ongoing notification and full-screen UI do not offer a Snooze action

#### Scenario: Alarm without snooze config defaults to 3 max snoozes
- **GIVEN** a `CREATE_ALARM` action with no snooze-related config keys present
- **WHEN** the rule is loaded and the alarm fires
- **THEN** snooze is enabled with the existing 5-minute delay behavior
- **AND** the max snooze count defaults to 3

### Requirement: Single active alarm
The system SHALL keep at most one alarm ringing at a time. When a `CREATE_ALARM` action fires while an alarm is already ringing, the system SHALL restart the ringing for the new request rather than stacking overlapping, independently unstoppable sounds.

#### Scenario: Second alarm while one is ringing
- **WHEN** a `CREATE_ALARM` action fires while an alarm is already ringing
- **THEN** the currently ringing sound is stopped before the new one starts
- **AND** only one alarm sound is audible

### Requirement: Alarm requires notification permission
The alarm's Dismiss and Snooze controls live only on the ongoing notification, so an alarm that cannot post its notification would ring with no way to stop it. The system SHALL therefore require notification permission for the alarm rather than ringing without it:

- When the user configures a `CREATE_ALARM` action, the system SHALL request the `POST_NOTIFICATIONS` runtime permission (Android 13+) and SHALL warn the user that the alarm will not ring without it.
- When a `CREATE_ALARM` action fires while app notifications are disabled, the system SHALL NOT start ringing (no sound, no vibration) and SHALL record the action outcome as `SKIPPED`.

#### Scenario: Permission requested when configuring an alarm action
- **WHEN** the user selects the Create Alarm action type while `POST_NOTIFICATIONS` is not granted (Android 13+)
- **THEN** the app requests the notification permission
- **AND** warns that the alarm will not ring without it

#### Scenario: Alarm does not ring when notifications are disabled
- **WHEN** a `CREATE_ALARM` action fires while the app's notifications are disabled
- **THEN** no alarm sound or vibration starts
- **AND** the action outcome is recorded as `SKIPPED`


#### Scenario: Alarm channel blocked
- **WHEN** the Alarms notification channel is blocked, including when a snoozed alarm would re-ring
- **THEN** no alarm sound or vibration starts
- **AND** a newly triggered action is recorded as `SKIPPED`
