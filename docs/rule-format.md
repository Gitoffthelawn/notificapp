# Rule Export Format

Notificapp rules (one or many, together with the webhooks they use) can be exported to a JSON file (or clipboard text) and imported back — by you, on another device, or by anyone using a rule you shared. This document specifies that format.

This format is a **wire format only** — the source of truth is the normalized Room tables (`rules`, `rule_conditions`, `rule_fields`, `rule_actions`, `rule_target_apps`). The DTOs in `core/rulesharing/dto/` (not the domain models) are the canonical definition of this format: every field carries an explicit `@SerialName`, so a domain-model rename never changes exported JSON. `core/rulesharing/RuleWireMapper.kt` maps between the two; `core/rulesharing/RuleJsonCodec.kt` encodes/decodes. A golden-file test (`app/src/test/resources/rule-export-v1.json`) locks this exact shape — the fixture is frozen at release v1, so any change to it that isn't a deliberate `schemaVersion` bump is a test failure, not a silent break for every rule file already exported by users.

## Envelope

Every exported file is a single JSON object:

```json
{
  "format": "notificapp-rules",
  "schemaVersion": 1,
  "webhooks": [ { ... } ],
  "rules": [ { ... } ]
}
```

- `format` — the constant `"notificapp-rules"`. Importers sniff it (a file picker or share target can't rely on extension or MIME type): a missing or different value fails the import with a "not a Notificapp rules file" error, before anything else is parsed.
- `schemaVersion` — an integer, currently `1`. A future breaking change should bump this; `RuleJsonCodec.decode` rejects any `schemaVersion` newer than the app understands with a clear error, rather than silently misinterpreting it.
- `webhooks` — the redacted webhooks used by the rules' `send_webhook` actions (see "`webhooks[]`" below). May be empty.
- `rules` — one or more exported rules, each matching the `Rule` domain model (`domain/model/Rule.kt`) field-for-field. An empty array is rejected.

## File type

| | |
|---|---|
| Extension | `.notificapp` |
| MIME type | `application/vnd.notificapp.rules+json` |
| Content | the JSON envelope above (UTF-8), at most 1 MB |

Save and Share both write `<name>.notificapp` with that MIME type. Notificapp opens such files from file managers, Drive, mail attachments and share targets (`VIEW`/`SEND` intent filters on the MIME type and on the `.notificapp` name). It deliberately does **not** register for `application/json`, `text/*` or generic binary types, so it is never offered for ordinary `.json` files. Because providers sometimes strip extensions or report generic types, every opened or picked file (the in-app picker accepts `*/*`) is content-sniffed with the `format` field described below. Encrypted app backups (a separate feature, see `docs/specs/backup/spec.md`) use `.notificapp-backup` / `application/vnd.notificapp.backup`.

## `rules[]` — a rule object

| Field                     | Type                                     | Notes                                                                                                                                                                                                                                                                                                                                                                    |
|---------------------------|------------------------------------------|--------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| `id`                      | string                                   | Ignored on import — a fresh ID is always generated, so importing the same file twice never collides with itself.                                                                                                                                                                                                                                                         |
| `name`                    | string                                   | Required; import is rejected if blank.                                                                                                                                                                                                                                                                                                                                   |
| `description`             | string?                                  | Optional.                                                                                                                                                                                                                                                                                                                                                                |
| `category`                | string?                                  | Optional.                                                                                                                                                                                                                                                                                                                                                                |
| `isActive`                | boolean                                  | Ignored on import — imported rules are always activated.                                                                                                                                                                                                                                                                                                                 |
| `isDryRun`                | boolean                                  | Ignored on import — **imported rules always start in dry-run mode**, regardless of what's in the file. This is a deliberate safety rule: you review what an imported rule would have done (via "Test against history" and its dry-run execution log) before trusting it to act on real notifications. See `docs/adr/` and the roadmap's Backtesting and Dry-Run section. |
| `deleteRawContentAfterExtraction` | boolean                          | Optional, defaults to `false` if absent. When `true`, once this rule matches and extracts data, the source notification's raw text (rawContent/content/title) is scrubbed - the notification row, its rule executions, and its extracted field values are all kept.                                                     |
| `targetApps`              | array of `{packageName, name}` \| `null` | `null` or an empty array means "all apps".                                                                                                                                                                                                                                                                                                                               |
| `isIncludeMode`           | boolean                                  | `true` = [targetApps] is an include-list (rule fires only for listed apps). `false` = exclude-list (rule fires for every app NOT listed). Ignored when `targetApps` is `null` or empty.                                                                                                                                                                                  |
| `conditionLogic`          | string                                   | `ALL` (default) = every condition must match (AND). `ANY` = at least one condition must match (OR). An unknown value (anything but `ALL`/`ANY`, case-sensitive) rejects the import with a typed error instead of silently becoming `ALL`; only an absent field defaults to `ALL`.                                                                                                                                                                                                                           |
| `conditions`              | array of condition objects               | See below. IDs are regenerated on import.                                                                                                                                                                                                                                                                                                                                |
| `actions`                 | array of action objects                  | See below. IDs are regenerated on import. Extraction fields are nested under the `save_data` action (see below) - there is no rule-level `fields` array.                                                                                                                                                                                                                 |
| `createdAt` / `updatedAt` | number (epoch ms)                        | Ignored on import — reset to the import time.                                                                                                                                                                                                                                                                                                                            |

## `webhooks[]` — redacted webhooks

```json
{
  "ref": "webhook-1",
  "name": "Ops hook",
  "url": "https://hooks.example.com/notify",
  "method": "POST",
  "headers": { "X-Env": "<REDACTED>" },
  "queryParams": { "key": "<REDACTED>" },
  "authType": "bearer",
  "authHeaderName": null
}
```

Webhooks are exported **without secrets**: the auth value is never written, and every header and query-parameter *value* is replaced by the placeholder `<REDACTED>` (names are kept, so the importer knows what to fill in). `authType` is `none`, `api_key` or `bearer`; `authHeaderName` is the API-key header name. Only webhooks actually used by an exported rule are included.

`ref` is a file-local identifier (`webhook-1`, `webhook-2`, ...) unrelated to the database id. A `send_webhook` action points at its webhook with the config entry `"webhook_ref": "<ref>"` instead of `webhook_id`. If the exporter could not load a rule's webhook, the action is exported without a target. On import such an action (no `webhook_ref`) is created **disabled** (`isEnabled = false`) and reported in `RuleImportResult.needsSetupActions`, which the import dialogs show as a warning; the user picks a webhook for it after importing.

**Import.** Decoding fails with a typed error when an action's `webhook_ref` is not defined in `webhooks` (dangling ref), or when a webhook has a blank name, a non-http(s) URL or an unknown `method`/`authType`. Resolution against local data (`core/rulesharing/RuleImportResolver`) then maps each ref: an existing local webhook with the same **URL and method** is reused untouched; otherwise the webhook is created in the **needs setup** state (empty credentials, placeholder header/query values). A needs-setup webhook never delivers: `SendWebhookActionExecutor` skips the action (`SKIPPED`, logged) until the user opens the webhook, enters the credentials and saves it. The import result reports how many webhooks still need setup.

**Bundled templates.** Rule templates under `app/src/main/assets/rules/` use the same format, with two additions: an action config value may contain the template-only marker `{{template.random_id}}`, replaced by a fresh random value (`notificapp-` + 32 hex characters) each time the template is opened, and the template's `webhooks` are resolved on Save as on import, except that a webhook with no credentials, headers or query parameters is created ready to deliver instead of "needs setup". The marker is never written to an exported file, and an imported file containing it is not resolved.

Note: the URL itself is exported as-is (it is needed to find an existing webhook to reuse). A webhook whose URL embeds a secret (e.g. a token in the path) therefore shares that part.

## `conditions[]` — `RuleCondition`

```json
{ "type": "content_match", "id": "...", "condition": "text_content", "operator": "contains", "values": ["Total"] }
```

`condition` is one of: `text_content`, `title`, `app_name`, `package_name`, `title_or_content`. `title_or_content` is satisfied when the operator holds for the title or for the content (each evaluated on its own, so a phrase split across them never matches; with `negate` it means "neither title nor content").
`operator` is one of: `contains`, `contains_word`, `starts_with`, `ends_with`, `equals`, `regex_match`. `contains_word` is a whole-word match: the value (matched literally) may not be glued to a letter, digit or combining mark on either side, so `pin` matches "Your PIN is 1234" but not "pinned"; multi-word values such as `verification code` work.
`negate` (optional, default `false`) inverts the result ("does not contain", "does not equal", ...). A missing title/content counts as empty text, so a negated condition on it matches.
`values` is a non-empty array of texts: the condition holds when ANY of them satisfies the operator (with `negate`: when NONE does), for every operator including `regex_match`. A `content_match` with no values or a blank entry, or a `regex_match` with an entry that is not a valid regular expression (or that uses lookarounds/backreferences, see below), fails the import (the whole rule is rejected with a clear message), including inside nested groups.
**Regex dialect.** Every user regex (`regex_match` values and the `regex` extraction method) is [RE2 syntax](https://github.com/google/re2/wiki/Syntax), run on RE2/J in time linear in the text (ADR 016). Lookarounds (`(?=`, `(?!`, `(?<=`, `(?<!`), backreferences (`\\1`) and possessive/atomic groups are not supported and are rejected on import with a dedicated message; capture groups, non-capturing groups, `(?i)`, `\\p{L}` and lazy quantifiers work.

`ignoreCase` (optional, default `true`) makes the comparison case-insensitive for every operator, including `regex_match`; `false` is exact-case. Before matching, both the notification text and non-regex values are normalized (Unicode NFC; NBSP and narrow NBSP become a plain space) and each value is trimmed; the stored `values` are never rewritten.

### `extracted_value` — conditions on extracted values

```json
{ "type": "extracted_value", "id": "...", "fieldId": "<id of a save_data field>", "comparator": "greater_than", "value": "500", "negate": false }
```

Compares a value this same rule extracts (its `save_data` fields). `comparator` is one of `greater_than`, `greater_or_equal`, `less_than`, `less_or_equal`, `equals` (NUMBER/CURRENCY: plain number with `.` as decimal point), `is_today`, `before`, `after`, `on` (DATE: `value` is an ISO `yyyy-MM-dd` date; `is_today` takes none), `contains`, `equals` (STRING, ignoring case), `is_true`, `is_false` (BOOLEAN) and `is_present` (any type: the extraction succeeded). A field whose extraction failed makes the condition false, `negate` included. Import rejects (typed failure) a `fieldId` that is not a field of the rule's `save_data` action, a comparator that does not fit the field's type, or a `value` that does not parse; `fieldId`s follow the field ids that import regenerates.

### `detected_value` — numbers and amounts found in the text

```json
{ "type": "detected_value", "id": "...", "detector": "amount", "source": "title_or_content", "occurrence": null, "comparator": "greater_than", "value": "500", "unit": "EUR", "negate": false }
```

Matches on a number or amount detected directly in the notification, without a `save_data` action and without storing anything. `detector` is `amount` (Smart amount detection) or `number` (Smart number detection); the value read is exactly what an equivalent smart field would extract. `source` is `title`, `text_content` or `title_or_content` (default; title and content are evaluated separately and never concatenated, `negate` applies to the combined result). `occurrence` (optional) is `null` for Auto, `N >= 1` for the Nth candidate in text order or `-1` for the last. `comparator` is one of `greater_than`, `greater_or_equal`, `less_than`, `less_or_equal`, `equals` (`value` is a plain number with `.` as decimal point) or `is_present` (`value` empty: "has an amount/number"). `unit` (optional) restricts matching to values with that canonical unit (an ISO currency code for `amount`, e.g. `GB`, `%`, `°C` for `number`); a value with a different, missing or ambiguous (`$`, `kr`) unit counts as nothing detected. Nothing detected makes the condition false, `negate` included. Import rejects (typed `InvalidDetectedValueCondition`) an unknown detector, source or comparator, an `occurrence` of 0 or below -1, or a numeric `value` that does not parse, at any group depth.

### `notification_kind` — what the app says the notification is

```json
{ "type": "notification_kind", "id": "...", "kinds": ["message", "call"] }
```

`kinds` holds any of `message`, `call`, `missed_call`, `email`, `reminder`, `event`, `alarm`, `promotion`, `social` and `not_specified` (the app declared no category, or one not listed here). The condition holds when the kind of the notification, taken from the category the source app declares, is one of them; an empty array never matches. An unknown value rejects the import. Notifications captured before the app stored the category have no kind and never match, also when a rule is tested against history. Additive to the format, so `schemaVersion` is unchanged; app versions without this condition reject such a file.

### `day_of_week` and `time_range` — schedule conditions

`day_of_week` carries `days`, English upper-case `java.time.DayOfWeek` names (`MONDAY` ... `SUNDAY`); `time_range` carries `start` and `end` as ISO `HH:mm` (or `HH:mm:ss`) local times (the range may cross midnight). A day name or time that does not parse rejects the import with a typed `InvalidSchedule` error.

### `group` — nested condition groups

```json
{
  "type": "group",
  "id": "...",
  "combinator": "ANY",
  "children": [
    { "type": "content_match", "id": "...", "condition": "text_content", "operator": "contains", "values": ["Total"] },
    { "type": "day_of_week", "id": "...", "days": ["SATURDAY", "SUNDAY"] }
  ]
}
```

A `group` condition nests its own `children` array (any mix of `content_match`, `day_of_week`, `time_range`, or another `group`), combined by its own `combinator` (`ALL`/`ANY`, same semantics as the rule-level `conditionLogic`; unknown values reject the import, same as above). A group with an empty `children` array never matches (fail-closed) and rejects the import with a typed `EmptyGroup` error, at any depth; only the rule's top-level `conditions` may be empty (global rule). This is additive to the wire format, but this app version's editor treats an imported group as **read-only**: it survives being loaded and re-saved untouched, is shown as a summary row ("Group: N conditions (ALL/ANY)"), and can be removed but not edited or created from the UI.

**Depth limit:** nesting deeper than **5 levels** (the top-level `conditions` array is level 1, each `children` array is one level deeper) is rejected on import with a clear error. This bounds what would otherwise be an unbounded-recursion import file - a hand-crafted rule with thousands of nested groups - from becoming a stack-overflow denial of service on decode.

## `actions[]` — `RuleAction`

```json
{ "id": "...", "type": "save_data", "isEnabled": true, "config": {}, "fields": [] }
```

`type` is one of: `save_data`, `dismiss_notification`, `snooze_notification`, `create_alarm`, `flash_alert`, `send_webhook`, `read_aloud`, `send_reply`, `copy_to_clipboard`, `tap_notification_action`, `quick_actions`, `send_broadcast`, `open_notification`, `open_app`, `mute_notification`, `keep_latest`. Unlike `conditions[].condition`/`.operator` and `fields[].method.type`, an unrecognized `type` here does not fail the import — that one action (and any `fields` it nests) is dropped and reported to the user, and the rest of the rule still imports. This lets a rule exported from a newer app version (with an action type this version doesn't have yet) still import in a degraded but usable form.

`config` is a free-form `Map<String, String>` whose keys depend on `type` (e.g. `snooze_duration_minutes` for `snooze_notification`, `flash_count`/`flash_duration_ms` for `flash_alert`, `read_aloud_template` for `read_aloud`, `send_reply_template` for `send_reply`) — see the constants in `domain/model/RuleAction.kt`.

For `create_alarm`, `alarm_silence_after_seconds` is the maximum duration of an unanswered ringing session. A missing value or `"0"` means Never. Positive values are clamped to 15 through 600 seconds. The setting travels with exported rules.

**Device-local config is never exported.** Config keys that only mean something on the exporting device are stripped from every shared file (single list: `core/rulesharing/DeviceLocalActionConfig`): `webhook_id` (replaced by `webhook_ref`), and for `create_alarm` the custom `alarm_sound_uri` and `alarm_background_image_uri` (`content://` URIs the importer cannot read; a dangling `alarm_background_type: IMAGE` is dropped too). An imported alarm therefore uses the default sound and background; this needs no report because both fall back to defaults. In-editor drafts (process-death restore) keep the config verbatim.

`read_aloud`'s `read_aloud_template` config value is a plain-text string spoken via on-device text-to-speech, using the same `{{token}}` placeholder syntax as `send_webhook`'s TEMPLATE-mode `webhook_template` (built-in notification tokens, e.g. `{{title}}`/`{{app_name}}`, plus `{{field.<fieldId>}}` for an extracted field) — see `WEBHOOK_TOKEN_REGEX`/`WEBHOOK_FIELD_ID_PREFIX` in `domain/model/WebhookActionConfig.kt`. Unlike the webhook template, the resolved value is spoken as-is, with no JSON escaping.

`send_reply` is **BETA**: it replies to the source notification via its Android direct-reply (`RemoteInput`) action, with `send_reply_template` resolved through the same `{{token}}` placeholder syntax as `read_aloud`. It only works on apps that expose a RemoteInput reply action on their notification — on any other app it silently does nothing (an `ActionOutcome.SKIPPED`, visible in the notification detail's per-action outcomes, never a crash). Beta action types are excluded from the "every action type has a curated starter template" guarantee (see `domain/model/BETA_ACTION_TYPES`).

`mute_notification` is **BETA**. It suppresses notification sound and vibration and snoozes the source notification for a moment, after which it returns to the shade. Its config is optional:

| Key | Value |
|---|---|
| `mute_mode` | `only_repeats` mutes only the later notifications of a conversation; absent or unknown mutes every match |
| `mute_window_minutes` | With `only_repeats`: how long after an audible notification the next ones are muted, `1` to `1440` (default `10`; out-of-range values are clamped) |
| `mute_alert_after_read` | With `only_repeats`: unless `"false"`, the window also ends once the conversation's notification is gone because the user saw it. Absent or unknown means on. The app only sees that the notification is gone, not that it was read |

`keep_latest` dismisses the older notifications the rule matched when a new one arrives. Its config is optional:

| Key | Value |
|---|---|
| `keep_latest_scope` | `app` covers every older match of the rule from that app; absent or unknown covers the new notification's conversation only |

`tap_notification_action` is **BETA** and targets one button on the live source notification. Its config is written by `domain/model/TapNotificationActionConfig.kt`. All config values are strings.

| Key | Value |
| --- | --- |
| `tap_action_mode` | `label`, `type`, or `position` |
| `tap_action_label_values` | A JSON-encoded non-empty array of strings, e.g. `["Mark as read","Mark read"]` stored as a single string |
| `tap_action_label_operator` | The enum name, e.g. `EQUALS` or `CONTAINS` |
| `tap_action_label_ignore_case` | `"true"` or `"false"` |
| `tap_action_semantic_type` | `mark_as_read`, `mark_as_unread`, `delete`, `archive`, `mute`, `unmute`, `thumbs_up`, `thumbs_down`, or `call` |
| `tap_action_position` | `"1"`, `"2"`, or `"3"`, counting eligible buttons |

Label mode writes all three `tap_action_label_*` keys. Type mode writes `tap_action_semantic_type` and includes all three label keys only when a label fallback is configured. Position mode writes `tap_action_position` alongside the mode.

### Send to another app

`send_broadcast` uses the existing string config map in schema version 1. Its target package travels with exports and backups.

| Key | Value |
| --- | --- |
| `broadcast_preset` | `automation`, `home_assistant`, `ntfy`, or `custom`. Missing or unknown values use `custom`. |
| `broadcast_action` | Android intent action. Defaults to `dev.gaferneira.notificapp.RULE_MATCHED` when absent. |
| `broadcast_package` | Optional Android package. Missing or blank values make the broadcast implicit. |
| `broadcast_extras` | A JSON array stored as one string, e.g. `[{"key":"title","value":"{{title}}"}]`. Array order is preserved and malformed JSON reads as an empty list. |

Each extra is sent as a string after resolving the shared notification and extracted-field tokens. On import `{{field.<fieldId>}}` tokens in extra values follow the fresh field IDs. The ntfy preset uses `io.heckel.ntfy.SEND_MESSAGE` and requires package `io.heckel.ntfy` plus non-blank `topic` and `message` templates. Optional ntfy keys include `base_url`, `title`, `tags`, `priority`, and `delay`.

`open_notification` is **BETA** and uses the original notification's body-tap target. Its `locked_behavior` config is `"ask"` or `"skip"`. An absent or unknown value uses `"ask"`. The setting travels with exports and backups. The device chooses direct launch or a one-tap prompt at runtime.

`open_app` is **BETA** and opens an app's launcher activity. Its config has `open_app_package` (required; an action without it is skipped on import), `open_app_label` (the app's name, shown even when the app is not installed) and the same `locked_behavior`.

### Quick actions

The `quick_actions` config uses the existing string map in schema version 1. Its companion notification configuration supports these keys.

| Key | Value |
| --- | --- |
| `qa.body_tap` | `original` or `details`. Missing or unrecognized values default to `original`. |
| `qa.text` | Optional body template. A missing or blank value selects the original notification text. |
| `qa.button.<i>.kind` | One of the kinds below. Slots `0` through `2` are read in index order. A slot with a missing or unrecognized kind is skipped. |
| `qa.button.<i>.label` | Optional custom label. A missing or blank value selects the kind's default label. |

Each parameter below is stored under `qa.button.<i>.<param>`.

| Kind | Parameters |
| --- | --- |
| `calendar` | `title` template, `date_field`, optional `time_field`, and `duration_minutes` (defaults to `60`). |
| `share`, `copy` | `text` template. |
| `maps` | `query` template. |
| `dial` | `number` template. |
| `open_link` | `url` template with a user-supplied HTTP or HTTPS host. Runtime URL handling will encode substituted values. |
| `details` | No parameters. Counts toward the three-button limit when explicitly configured. |

Calendar selectors store `field.<fieldId>` values. On import those selectors and the `{{field.<fieldId>}}` template references follow the fresh extraction field IDs. Rules that also dismiss the source notification carry a separate `dismiss_notification` action.

`fields` is only ever non-empty on the `save_data` action - it carries that action's extraction fields (see below). Every other action type has an empty `fields` array.

## `fields[]` — `RuleField` (nested under the `save_data` action)

```json
{
  "id": "...",
  "name": "Amount",
  "fieldType": "currency",
  "isRequired": false,
  "method": { "type": "text_after_keyword", "keyword": "Total: ", "maxLength": null },
  "unit": "SEK",
  "source": "content"
}
```

`fieldType` is one of: `string`, `number`, `date`, `currency`, `boolean`.

An unrecognized or unsupported `method.type` (e.g. `fixed_position`, `json_path`) does not fail the import: that one field is dropped and its name is reported in `RuleImportResult.skippedFields`, which the import dialogs surface as a warning next to the skipped-actions one.

`unit` (optional, default `null`) is the field's default unit: an ISO 4217 code for `currency` (uppercased on import), free-form text for `number` (e.g. `km`, `GB`, `%`). It is used when the extracted text carries no unambiguous unit (an unambiguous currency symbol such as `€` always wins; `$` and `kr` are ambiguous). Other field types ignore it.

`source` (optional, default `"content"`) selects the text the `method` runs on: `title` (the notification title), `content` (the body) or `title_and_content` (title on line 1, body below, blank parts omitted). Unknown or absent values import as `content`.

`method` is a tagged union on its `type` field — one of:

| `type`                 | Extra fields               |
|------------------------|----------------------------|
| `text_between_anchors` | `startAnchor`, `endAnchor`, `ignoreCase?` |
| `regex`                | `pattern`, `captureGroup`  |
| `text_after_keyword`   | `keyword`, `maxLength?`, `ignoreCase?` |
| `text_before_keyword`  | `keyword`, `ignoreCase?`   |
| `line_extraction`      | `lineNumber`               |
| `split_by_delimiter`   | `delimiter`, `takeIndex`   |
| `contains_text`        | `terms`, `ignoreCase?`     |
| `smart_amount`         | `occurrence?`              |
| `smart_date`           | `occurrence?`              |
| `smart_number`         | `occurrence?`              |
| `smart_time`           | `occurrence?`              |
| `smart_code`           | (none)                     |

**Occurrence.** `smart_amount`, `smart_date`, `smart_number` and `smart_time` take an optional integer `occurrence`: absent or `null` is Auto (the default heuristic), `N >= 1` the Nth candidate in text order, `-1` the last. A file without the option decodes as Auto. An out-of-range value extracts nothing.

**Unsupported methods.** The `fixed_position` and `json_path` methods are not supported (they cannot behave the same in the editor preview and at runtime). Any `method.type` this version does not recognize - those two, or a type from a newer app - makes the importer drop *that field only* (logged, not fatal); the rest of the rule imports normally. The same applies to rows already stored in the database: a field whose stored method cannot be decoded is skipped when the rule loads. Re-add such a field with another method (e.g. Text between anchors or Regex) after importing.

`ignoreCase` (optional, default `true`) on `text_between_anchors`, `text_after_keyword` and `text_before_keyword` makes anchor/keyword matching case-insensitive; `false` matches exactly. Positions are always reported against the original text.

`contains_text` yields `"true"` when any non-blank entry of `terms` occurs in the text and `"false"` otherwise (meant for `boolean` fields). `ignoreCase` is optional and defaults to `true`.

## Full example

A rule that extracts a payment amount from bank notifications and saves it, exported from the app:

```json
{
  "format": "notificapp-rules",
  "schemaVersion": 1,
  "webhooks": [],
  "rules": [{
    "id": "b3f1e2b0-6c7b-4b8e-9b0a-000000000000",
    "name": "Bank payment received",
    "description": null,
    "category": "Finance",
    "isActive": true,
    "isDryRun": false,
    "deleteRawContentAfterExtraction": false,
    "isIncludeMode": true,
    "conditionLogic": "ALL",
    "targetApps": [
      { "packageName": "com.bank.example", "name": "Example Bank" }
    ],
    "conditions": [
      { "id": "c1", "condition": "text_content", "operator": "contains", "values": ["Payment received"] }
    ],
    "actions": [
      {
        "id": "a1",
        "type": "save_data",
        "isEnabled": true,
        "config": {},
        "fields": [
          {
            "id": "f1",
            "name": "Amount",
            "fieldType": "currency",
            "isRequired": false,
            "method": { "type": "smart_amount" }
          }
        ]
      }
    ],
    "createdAt": 1751500000000,
    "updatedAt": 1751500000000
  }]
}
```

## Import safety

These rules apply on every import, regardless of what the source file contains:

1. **Fresh identity** — the rule and every nested condition/action (and its fields) get a newly generated ID. Importing the same file twice creates two independent rules, never a collision.
2. **Dry-run by default** — `isDryRun` is always forced to `true`. You get to see what an imported rule would have matched and extracted before it can dismiss, snooze, alert, or otherwise act on a real notification.
3. **Schema version check** — if `schemaVersion` is newer than this app version understands, import is rejected with an explicit error rather than guessing at an unfamiliar shape.
4. **Webhooks arrive without credentials** — reused by URL+method or created as "needs setup" and inactive until configured (see `webhooks[]`).
5. **Unrecognized actions are skipped, not fatal** — see the `actions[]` section above. Everything else in the rule (conditions, remaining actions and their fields) still imports.
