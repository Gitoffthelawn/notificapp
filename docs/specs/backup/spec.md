# backup Specification

## Purpose

Defines the full-app backup file (encrypted by default; unencrypted only on explicit opt-out) and its restore: what it contains, how it is protected, how it is created and restored from Settings, how it opens from outside the app, and what Android's automatic backup does and does not take. It is separate from rule sharing (`rule-storage`): a shared rules file is untrusted input with fresh IDs and no secrets, a backup is trusted input restored as-is, secrets included. Scheduled automatic backups and merge restore are out of scope (follow-ups).

## Requirements

### Requirement: Backup file format

A backup SHALL be one file with the extension `.notificapp-backup` and MIME type `application/vnd.notificapp.backup`. It SHALL start with a plaintext header (magic `NOTIFICAPP-BACKUP`, container format version, then for an encrypted backup the KDF id and iteration count, random 16-byte salt, random nonce prefix, chunk size), followed by the AES-256-GCM encrypted content. Container version 1 is encrypted-only; version 2 adds an explicit `mode` byte (0 = unencrypted, 1 = password) and the optional plaintext password hint. Encrypted backups without a hint are still written as version 1; every v1 file SHALL keep restoring. For `mode 0` the zip content follows the header directly. The content SHALL be a zip with `manifest.json` as its first entry, then `webhooks.json` (including secrets), `rules.json` (rules with their target apps, conditions, actions and fields), `selected_apps.json`, `settings.json` (user preferences and dismissed suggestions) and, only when history is included, `history/notifications.json`, `history/executions.json` and `history/extracted_values.json`. Rows are the Room entities as stored, so IDs, active and dry-run state and webhook secrets are preserved. A notification row without a `category` (a backup made before it was stored) restores with an unknown kind. Queued webhook deliveries, the monitoring-paused flag (a device-level kill switch) and anything permission-related are NOT included.

Custom alarm sound files are excluded, so a restored rule whose copy is missing plays the default alarm sound until a sound is picked again.

The manifest SHALL record the archive format version, app version, Room schema version, creation time, whether history is included and the row count per section.

#### Scenario: A backup never exposes secrets
- GIVEN a webhook with an auth token
- WHEN a backup is created
- THEN the token does not appear in clear text anywhere in the file

#### Scenario: Restoring Quick actions configuration
- **GIVEN** a backup containing a rule with a Quick actions configuration
- **WHEN** the backup is restored
- **THEN** the action retains its type, ID, enabled state, button config, and body options

### Requirement: Encryption

Backups SHALL be encrypted unless the user explicitly opts out (see "Create a backup"). Whether a file is encrypted SHALL be read from the header's mode byte, never inferred from a decryption failure. An encrypted file opened without a password SHALL fail like a wrong password. An unencrypted file has no confidentiality or integrity protection: damage shows up as a corrupt archive, not as an authentication error.

The key SHALL be derived from the user's password with PBKDF2WithHmacSHA256 (at least 310,000 iterations, random salt per backup). The content SHALL be encrypted in independently authenticated 64 KiB AES-GCM chunks: the header is bound as additional authenticated data, the chunk index is bound through the nonce, and a final-chunk flag is authenticated so truncation is detected. Reading SHALL fail with a typed failure (never a crash) on a wrong password, a modified byte, a truncated file, a file that does not start with the magic, or a newer container version. A wrong password and a tampered file are intentionally indistinguishable. The password is never stored anywhere.

#### Scenario: Wrong password
- GIVEN a backup
- WHEN it is opened with another password
- THEN the user sees "Wrong password, or the file is damaged" and nothing changes

#### Scenario: Tampered or truncated file
- GIVEN a backup with one flipped byte, or cut short
- WHEN a restore is attempted
- THEN it fails, and the current data is untouched

### Requirement: Create a backup

Settings → Data → "Backup & restore" SHALL open a screen with two cards, "Create a backup" and "Restore a backup"; in the first the user creates a backup. The user chooses whether to include history (off by default, with an approximate count and size hint of what would be added), enters a password of at least 8 characters and confirms it, then picks a destination with the system document picker. "Create backup" SHALL stay disabled until the password is valid and confirmed. The screen SHALL warn that a forgotten password cannot be recovered.

The user MAY enter an optional password hint (at most 100 characters) under the password fields, with a note that it is saved unencrypted in the file and must not contain the password. A hint that equals or contains the password (case-insensitive) or exceeds the limit SHALL be rejected: the form shows the error and "Create backup" stays disabled, and the writer refuses it too. A blank hint means no hint. The hint is stored in plaintext in the container header (version 2), authenticated as part of the encrypted header, and shown on the restore password prompt.

Encryption SHALL stay on by default. A "Create unencrypted backup" option SHALL hide the password and hint fields and show a warning that the file will contain notification content, extracted data and webhook credentials readable by anyone who has it; "Create backup" SHALL stay disabled until the user ticks an acknowledgement. Toggling the option resets the acknowledgement, and after a successful backup the option returns to off. Creating SHALL run off the main thread with a progress indicator, block other actions while it runs, and remove a half-written file if it fails. The passwords SHALL be cleared after a successful backup.

#### Scenario: Password rules
- GIVEN the create form
- WHEN the password is shorter than 8 characters or the confirmation differs
- THEN the error is shown under the field and "Create backup" is disabled

#### Scenario: Hint rules
- GIVEN the create form with password "hunter2-hunter2"
- WHEN the hint is "it is HUNTER2-hunter2" or longer than 100 characters
- THEN the error is shown under the hint and "Create backup" is disabled

#### Scenario: Unencrypted opt-out
- GIVEN "Create unencrypted backup" is ticked
- WHEN the acknowledgement is not ticked
- THEN "Create backup" is disabled
- AND once acknowledged the backup is written with header mode 0 and no password

#### Scenario: Backup with history
- GIVEN "Include history" is on
- WHEN a backup is created
- THEN notifications, rule executions and extracted values are written in chunks, so a large history is not held in memory at once

### Requirement: Restore a backup

The user SHALL choose a file (system picker accepting any file, or a backup opened from outside the app), after which the app reads the plaintext header and rejects anything that is not a backup without asking for a password. For an encrypted backup the password prompt shows the hint when the file has one. An unencrypted backup SHALL NOT ask for a password: its preview is shown right away. After the password is entered the screen SHALL show a preview from the manifest: creation date and app version, the counts of rules, webhooks and monitored apps as three stat tiles, and whether and how much history is included. A destructive warning SHALL state that restoring replaces everything currently in the app. If history is present, "Restore history too" SHALL default to on. Restoring SHALL require a confirmation dialog that states current data will be replaced. A backup with a newer container format version or a newer database schema version than the app SHALL be rejected with an "update the app" message before anything is changed.

#### Scenario: Preview before anything changes
- GIVEN a valid backup and its password
- WHEN the user unlocks it
- THEN the preview is shown and no data has changed yet

#### Scenario: Replace all
- GIVEN a confirmed restore
- WHEN it runs
- THEN every table (rules, webhooks, monitored apps, dismissals, and all history) is emptied and refilled from the backup in a single database transaction, IDs and active, dry-run and "needs setup" state are kept, and webhook secrets are restored
- AND history comes back only if the backup has it and the user left "Restore history too" on; otherwise history ends up empty, because it would reference rules that were replaced
- AND preferences are applied after the transaction commits, except the monitoring-paused flag, which keeps this device's value
- AND the user lands on Home with a confirmation message

#### Scenario: Older history entries without buttons
- GIVEN a v1 backup with notification history that predates button capture
- WHEN the user restores the history
- THEN those notifications are restored with empty button lists

#### Scenario: Atomic failure
- GIVEN a backup that fails partway (a later chunk is damaged, an entry is malformed, rows violate the schema)
- WHEN restore runs
- THEN the transaction rolls back and the previous data is intact

### Requirement: Backups open from outside the app

Intent filters SHALL let Notificapp open a backup from a file manager, Drive or a share target: `VIEW` with the custom MIME type, `VIEW` with `content`/`file` schemes matching the `.notificapp-backup` extension (including names with extra dots), and `SEND` for the custom MIME type only. The app SHALL NOT filter on `application/zip`, `application/octet-stream` or a bare `*/*`. A backup opened this way (by MIME type or file name) SHALL land on the Backup screen, above Settings, holding the file as the one to restore. During onboarding it SHALL show the "finish setting up" message instead.

### Requirement: Android automatic backup

Nothing Notificapp stores SHALL be included in Android cloud backup or device-to-device transfer (`data_extraction_rules.xml`, and `backup_rules.xml` before Android 12). The database holds webhook secrets and notification content and is encrypted with SQLCipher under a passphrase wrapped by a non-exportable Android Keystore key, so a copy restored on another device could not be opened; the wrapped passphrase (shared preferences) and the DataStore preferences (which would not match a missing database) are excluded for the same reason. Moving to a new phone is done with the encrypted backup above.

### Requirement: Limits

A backup SHALL NOT be scheduled automatically, and restore SHALL NOT merge with existing data (follow-ups).

### Requirement: Restore broadcast configuration

Backup and restore SHALL preserve the `send_broadcast` action and its configuration, including its target package and ordered extras.

#### Scenario: Restoring a broadcast rule
- **GIVEN** a backup with a broadcast action targeting an explicit package
- **WHEN** the backup is restored
- **THEN** the action retains the package and the original order of its extras
