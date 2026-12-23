# rule-storage Specification

## Purpose

Defines how a rule's `RuleCondition` list is persisted and how the persisted shape relates to the rule-sharing wire format. Scoped to condition storage only — `rule_fields`, `rule_actions`, `rule_target_apps`, and `rules` metadata stay on the pre-existing normalized-table shape.

## Requirements

### Requirement: Condition persistence uses a JSON polymorphic column
The system SHALL persist a rule's `RuleCondition` list as a single JSON-serialized, polymorphically-discriminated column (kotlinx.serialization, `@SerialName` per subtype) rather than one row per condition in typed columns. Mappers SHALL round-trip every condition subtype (`ContentMatchCondition`, `NotificationKindCondition`, `DayOfWeekCondition`, `TimeRangeCondition`) without data loss. A `notification_kind` condition stores its `kinds` by wire name, as in a rule file; an unknown kind makes it the never-matching placeholder on read.

#### Scenario: Content condition round-trips through storage
- **WHEN** a rule with a `ContentMatchCondition` is saved and then loaded
- **THEN** the loaded condition has the same field, operator, and value as before saving

#### Scenario: Day-of-week condition round-trips through storage
- **WHEN** a rule with a `DayOfWeekCondition` is saved and then loaded
- **THEN** the loaded condition has the same `days` set as before saving

#### Scenario: Time-range condition round-trips through storage
- **WHEN** a rule with a `TimeRangeCondition` is saved and then loaded
- **THEN** the loaded condition has the same `start` and `end` values as before saving

#### Scenario: Mixed-family condition list round-trips in order
- **WHEN** a rule has a `DayOfWeekCondition`, a `TimeRangeCondition`, and a `ContentMatchCondition`, and is saved then loaded
- **THEN** all three conditions are present after loading with their original types and values preserved

### Requirement: Child order is persisted
The `rule_conditions`, `rule_actions` and `rule_fields` rows SHALL carry a `position` column holding the item's index in its owning list (rule conditions, rule actions, action fields). Mappers SHALL write the list index as `position`, and every list query SHALL `ORDER BY position, id`, so order never depends on SQLite rowid/insertion order. Saving a rule again with the same ids in a different order SHALL change the order read back.

#### Scenario: Reordered children reload in the new order
- **WHEN** a saved rule is saved again with the same conditions, actions and fields in a different order
- **THEN** reloading the rule (single, per-app and list queries) returns them in the new order

### Requirement: New condition types require no schema migration
Adding a new `RuleCondition` subtype (including a future device-state condition) SHALL require only a new sealed subtype, its evaluator, and a new `@SerialName` discriminator — no Room schema migration and no new entity/mapper.

#### Scenario: Storage schema is subtype-agnostic
- **WHEN** a new `RuleCondition` subtype is added to the sealed hierarchy
- **THEN** the `rule_conditions` JSON column's schema requires no migration to store it

### Requirement: Rule wire format supports polymorphic conditions
The rule-sharing wire format (`ConditionDto` / `RuleWireMapper`) SHALL represent each condition subtype with its own discriminated DTO shape, so exported rules preserve condition family and round-trip on import without loss.

#### Scenario: Exported rule with typed conditions re-imports identically
- **WHEN** a rule containing a `DayOfWeekCondition` and a `TimeRangeCondition` is exported to the wire format and re-imported
- **THEN** the re-imported rule's conditions match the originals in type and value

### Requirement: Condition combinator persists through storage round-trip
The system SHALL persist each rule's `conditionLogic` field (`ALL` or `ANY`) in the `rules` table, defaulting to `ALL`. Entity-to-domain mappers SHALL round-trip the value losslessly; rows with a missing or unrecognized combinator value SHALL default to `ALL`.

#### Scenario: Persisted rule round-trips its combinator
- **WHEN** a `Rule` with `conditionLogic = ANY` is mapped to its Room entity and back to a domain `Rule`
- **THEN** the resulting `Rule.conditionLogic` is `ANY`

#### Scenario: Rows without a combinator default to ALL
- **WHEN** a Room entity row has no explicit `condition_logic` value or an unrecognized string value
- **THEN** it maps to domain `conditionLogic = ALL`

### Requirement: Wire format encodes the combinator and defaults absent field to ALL
The rule-sharing wire format SHALL include the rule's `conditionLogic` field. Decoding a rule JSON payload lacking the combinator field SHALL default the decoded `Rule.conditionLogic` to `ALL`, providing forward compatibility for pre-change exports or hand-authored rules.

#### Scenario: Exporting a rule includes the combinator field
- **WHEN** a rule with `conditionLogic = ANY` is exported via the rule wire codec
- **THEN** the resulting JSON includes the combinator field set to `ANY`

#### Scenario: Importing a payload without the combinator field defaults to ALL
- **WHEN** a rule JSON payload lacking the combinator field is imported
- **THEN** the decoded `Rule.conditionLogic` is `ALL`

#### Scenario: Importing an unknown combinator is rejected
- **WHEN** a rule JSON payload has a `conditionLogic` (or a group `combinator`) other than `ALL`/`ANY`
- **THEN** the import fails with a typed `UnknownCombinator` failure rather than defaulting to `ALL` (storage loading stays lenient)

#### Scenario: Importing a malformed day or time is rejected
- **WHEN** an imported `day_of_week` condition has a day name that is not a `DayOfWeek`, or a `time_range` has a `start`/`end` that is not a valid time
- **THEN** the import fails with a typed `InvalidSchedule` failure, never an untyped exception

#### Scenario: Fields with an unsupported extraction method are dropped and reported
- **WHEN** an imported `save_data` action has a field whose `method.type` this app version cannot run
- **THEN** that field is dropped, the rest of the rule imports, and the field's name is listed in the import result's `skippedFields`, which the import dialogs show as a warning (like skipped actions)

#### Scenario: Round-trip through export then import preserves the combinator
- **WHEN** a rule with `conditionLogic = ANY` is exported and the resulting JSON is immediately re-imported
- **THEN** the re-imported rule has `conditionLogic = ANY`

### Requirement: Sharing format carries rules and their redacted webhooks
The rule-sharing wire format SHALL be an envelope `{ format: "notificapp-rules", schemaVersion: 1, webhooks: [...], rules: [...] }` holding one or more rules plus the webhooks their `send_webhook` actions use. Each exported webhook SHALL carry a file-local `ref`, and each `send_webhook` action SHALL reference it through `webhook_ref` instead of the database `webhook_id`. Exported webhooks SHALL be redacted: the auth value is never written and every header and query-parameter value is replaced by a placeholder (names are kept). Device-local action config SHALL NOT be exported: `webhook_id`, and for `create_alarm` the `alarm_sound_uri` / `alarm_background_image_uri` (a custom-image background type is reset to the default). On import, a `send_webhook` action with no webhook reference SHALL be created disabled and listed in the import result's `needsSetupActions`, which the import dialogs show as a warning; an alarm without custom sound/background uses the defaults. See `docs/rule-format.md`.

#### Scenario: Round trip of several rules sharing a webhook
- **WHEN** two rules that use the same webhook are encoded together and decoded again
- **THEN** both rules are returned and the webhook appears once, as a needs-setup requirement

#### Scenario: Secrets never appear in the output
- **WHEN** a rule using a webhook with a bearer token, a secret header value and a secret query value is encoded
- **THEN** none of those strings appears anywhere in the encoded JSON

#### Scenario: Dangling webhook reference is rejected
- **WHEN** an action's `webhook_ref` is not defined in the file's `webhooks`
- **THEN** decoding fails with a typed dangling-reference failure

#### Scenario: Foreign or newer files are rejected
- **WHEN** the JSON lacks `format: "notificapp-rules"`, or declares a newer `schemaVersion`
- **THEN** decoding fails with a wrong-format, respectively unsupported-version, failure

### Requirement: Sharing preserves Quick actions configuration
Rule export and import SHALL preserve the `quick_actions` type and its config map in schema version 1. Field ID regeneration SHALL update Quick actions template tokens and calendar field selectors.

#### Scenario: Importing a Quick actions rule
- **GIVEN** a shared rule with Quick actions and calendar selectors that reference the rule's extracted fields
- **WHEN** the rule is imported
- **THEN** the button config and body options are preserved and field references point to the newly imported fields

### Requirement: Import resolves webhooks and reports setup needs
On import, each file webhook SHALL be matched to an existing local webhook with the same URL and HTTP method, which is reused unchanged; otherwise it SHALL be created in the "needs setup" state. Rule actions SHALL be re-pointed at the resolved local webhook ids, imported rules SHALL keep receiving fresh identities and forced dry-run, and the result SHALL report how many used webhooks still need setup.

#### Scenario: Existing webhook is reused
- **WHEN** a file's webhook has the same URL and method as a local webhook
- **THEN** no webhook is created and the imported action targets the local one

#### Scenario: Unknown webhook is created as needs-setup
- **WHEN** a file's webhook matches no local webhook
- **THEN** a webhook with empty credentials and `needsSetup = true` is created and the success message reports it

### Requirement: Export saves to a file or shares, for one or many rules
Rule Details SHALL offer "Save to file" (system create-document picker) and "Share" (share sheet) as separate actions, and the Rules list SHALL offer the same two actions for a multi-selection (long press starts selection; tapping toggles; emptying the selection or Back leaves the mode), exporting all selected rules and the webhooks they use into one file. Both paths SHALL write `<sanitized rule name>.notificapp` (`notificapp-rules.notificapp` for several rules) with MIME `application/vnd.notificapp.rules+json`; the file is written off the main thread through an injected IO dispatcher.

#### Scenario: Save to file writes the chosen document
- **WHEN** the user taps "Save to file" and picks a location
- **THEN** the encoded rule is written to that URI and a confirmation is shown; cancelling the picker writes nothing

#### Scenario: Multi-select export
- **WHEN** the user selects several rules and taps Save or Share
- **THEN** one file containing all of them (and their webhooks) is written and the selection mode ends

### Requirement: Exports that include webhooks or ntfy topics need confirmation
When the file to export includes at least one webhook, the app SHALL show a confirmation dialog listing each webhook (name and URL) and warning that URLs are shared as-is (they can embed tokens) and that auth and header values are never included. When the file includes the topic of a broadcast to ntfy, the dialog SHALL also list each topic and warn that anyone who knows it can read its messages. Cancelling SHALL abort the export without writing anything.

#### Scenario: Sharing a rule that sends to ntfy
- **WHEN** the user shares a rule with a broadcast to ntfy and no webhook
- **THEN** the dialog lists the topic and nothing is written until the user confirms

#### Scenario: Cancelling the webhook warning
- **WHEN** the user cancels the confirmation
- **THEN** no file is picked, written or shared

### Requirement: Importing a multi-rule file selects which rules to import
When a decoded file holds more than one rule, the app SHALL show a selection step listing the rules (all checked by default, with select all) before importing, importing only the checked rules and only the webhooks those rules use. Confirming with nothing checked SHALL do nothing. A single-rule file keeps the preview-and-confirm flow.

#### Scenario: Partial import
- **WHEN** a three-rule file is opened and one rule is unchecked
- **THEN** only the two checked rules are saved, and a webhook used only by the unchecked rule is not created

### Requirement: Rules files open from outside the app
Notificapp SHALL register as a handler for its own file type only: `VIEW` for MIME `application/vnd.notificapp.rules+json` and for names ending in `.notificapp` (content and file schemes, including names with extra dots), and `SEND` for that MIME type. It SHALL NOT register for `application/json`, `text/*`, `application/octet-stream` or `*/*` without that name restriction, so it is never offered for a plain `.json` file. An incoming file's uri (`VIEW` data, `SEND` `EXTRA_STREAM`) SHALL be read off the main thread and fed into the same import flow as the in-app picker (preview, or selection for several rules, forced dry-run), after navigating to the Rules screen. While the user has not finished onboarding the file SHALL NOT be imported and a message SHALL ask to finish setup and open it again. Every opened file is content-sniffed through the envelope `format` field: a file without it fails with the "not a Notificapp rules file" message, and an unreadable or oversized file (over 1 MB) fails with a read error message. The in-app "Import from file" picker SHALL accept any file type (`*/*`) and rely on the same sniffing.

#### Scenario: Open a rules file from a file manager
- **WHEN** the user opens `weekly.notificapp` with Notificapp after setup
- **THEN** the Rules screen shows the import preview (or selection) for its rules

#### Scenario: Plain JSON is not offered, and not accepted
- **WHEN** the user opens a plain `.json` file
- **THEN** Notificapp is not listed as a handler; and if the same content is picked in-app without the `format` field, the import fails with the wrong-format message

#### Scenario: Opened before onboarding is complete
- **WHEN** a rules file is opened while onboarding is unfinished
- **THEN** nothing is imported and a message asks the user to finish setup and open the file again

### Requirement: Duplicate rule
Rule Details SHALL offer "Duplicate", which saves a same-device copy named "<name> (copy)" with fresh IDs for the rule and all nested conditions/fields/actions, keeping the original's active and dry-run state and its `webhook_id` references, and then opens the copy.

#### Scenario: Duplicating a live rule
- **WHEN** a live rule is duplicated
- **THEN** the copy is live too, uses the same webhook, and shares no ID with the original

### Requirement: Sharing preserves broadcast configuration

Rule export and import SHALL preserve the `send_broadcast` type, including the target package and ordered extra templates in the schema version 1 config map. Field ID regeneration SHALL update template tokens in extra values.

#### Scenario: Importing broadcast actions
- **GIVEN** a shared rule with an explicit ntfy broadcast and an implicit automation broadcast
- **WHEN** the file is imported
- **THEN** both actions keep their targeting and extra templates
