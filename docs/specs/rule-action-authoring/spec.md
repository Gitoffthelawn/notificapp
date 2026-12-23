# rule-action-authoring Specification

## Purpose

Defines the Rule Editor's action-authoring workflow: type-picker bottom sheet for adding actions, per-type configuration sheets (snooze, alarm, flash, mute, extract-data; none for dismiss), one-action-per-type constraint, and special handling for extract-data as a hosted field-extraction module with draft management and field-persistence gating.
## Requirements
### Requirement: Add action via type-picker bottom sheet
The Rule Editor SHALL let the user add an action by first choosing its type from a bottom sheet. The "Add action" affordance SHALL open an "Add action" bottom sheet with action types grouped into "Handle the notification", "Get my attention", and "Capture & share", in that order. Selecting an available type SHALL dismiss the picker and then either open a type-scoped configuration sheet (for types with configuration) or add the action directly (for types with no configuration).

The group headers SHALL stay visible while their actions scroll, and tapping a header SHALL collapse or expand its group. Every group SHALL start expanded. The app SHALL remember the collapsed groups in memory until its process ends, and SHALL NOT save them. A collapsed group SHALL show how many actions it holds.

#### Scenario: A collapsed group stays collapsed
- **WHEN** the user collapses "Get my attention" and opens the picker again
- **THEN** its actions are hidden and its header shows the number of actions

#### Scenario: Opening the type picker
- **WHEN** the user taps "Add action"
- **THEN** the bottom sheet shows the three action sections

#### Scenario: Selecting a configurable type opens its configuration sheet
- **WHEN** the user taps a configurable action type (snooze, alarm, flash, or extract data) in the type-picker bottom sheet
- **THEN** the picker closes
- **AND** that type's own bottom sheet opens for configuration

#### Scenario: Selecting a no-config type adds it directly
- **WHEN** the user taps a type with no configuration (dismiss) in the type-picker bottom sheet
- **THEN** the picker closes
- **AND** the action is added to the rule with no bottom sheet shown

### Requirement: Each action type owns its configuration surface
Each action type SHALL own its own configuration surface so per-type logic is isolated, rather than sharing one bottom sheet that branches by type. Types with no configuration (dismiss) SHALL NOT present a bottom sheet. Snooze, alarm, flash, read aloud, copy to clipboard, send reply, tap a notification button, Open the notification, Open an app, Quick actions, and mute SHALL each present their own type-scoped sheet. Editing an action SHALL open (or, for no-config types, not open) the same surface used when adding it.

#### Scenario: Dismiss has no configuration sheet
- **WHEN** the user adds or taps a dismiss action
- **THEN** no configuration bottom sheet is shown

#### Scenario: Configurable types present their own sheet
- **WHEN** the user adds a snooze, alarm, flash, read aloud, copy to clipboard, send reply, tap a notification button, Open the notification, Open an app, Quick actions, or mute action
- **THEN** a bottom sheet dedicated to that type is shown

### Requirement: Action sheets keep in-progress edits across recreation
An action configuration sheet (including the Extract-data sheet and its nested Add field and Matching logic sheets) SHALL keep the user's unsaved values when the device rotates or the activity is otherwise recreated (dark mode, language, window resize). After the user saves or dismisses a sheet, opening a sheet again SHALL start from the action's saved values, or from defaults when adding.

#### Scenario: Rotating with a sheet open
- **WHEN** the device rotates or the app is recreated while an action sheet is open with unsaved edits
- **THEN** the sheet keeps the in-progress values

#### Scenario: Reopening after save or dismiss
- **WHEN** the user saves or dismisses a sheet and opens a sheet again
- **THEN** it starts from the action's saved values, or from defaults when adding a new action

### Requirement: Alarm requests notification permission on commit
The alarm action's sheet SHALL request notification permission when the user commits the action (taps its confirm/"Add" button), not when the sheet is opened or the type is selected.

#### Scenario: Permission requested on add, not on open
- **WHEN** the user opens the alarm sheet with notification permission missing
- **THEN** no permission request is triggered by opening the sheet
- **WHEN** the user then taps the sheet's confirm button
- **THEN** the notification permission request is triggered

### Requirement: One action per type
A rule SHALL contain at most one action of each `ActionType`. The type-picker bottom sheet SHALL list every action type. Types already configured on the rule SHALL be disabled and marked with an "Added" indicator. When every type is already configured, the "Add action" affordance SHALL be disabled or hidden. The ViewModel SHALL reject adding a second action of an already-configured type.

#### Scenario: Configured types are disabled in the picker
- **WHEN** the rule already has a `CREATE_ALARM` action and the user opens the picker
- **THEN** `CREATE_ALARM` is listed under "Get my attention", disabled and marked "Added"

#### Scenario: Add affordance unavailable when all types configured
- **WHEN** the rule has one action of every available type
- **THEN** the "Add action" affordance is disabled or hidden

### Requirement: Edit existing action in its type-scoped sheet
Tapping an existing configurable action card SHALL open the bottom sheet for that action's type, pre-populated with its current configuration. The action's type SHALL be fixed while editing (no type switching). Tapping a no-config action (dismiss) SHALL do nothing.

#### Scenario: Editing preserves type
- **WHEN** the user taps an existing snooze action card
- **THEN** the snooze configuration sheet opens with the action's current duration
- **AND** no option to change the action type is presented

### Requirement: Mute notification sheet
The BETA sheet SHALL say, in one short text that holds for both modes, that muted notifications disappear for a moment and then return to the shade without sound. Below it, "Which ones?" SHALL offer "Every match" (the default, also for an action with no mode) and "Only repeats" ("The first one alerts you. More from the same conversation stay silent."), with a window picker (the duration presets and a custom slider, default 10 minutes) and, under it, a switch row "Alert again after I read the chat" ("Off: stays silent for the whole time."), on by default, both shown only for the latter. The whole row SHALL toggle, with a switch role and state. There SHALL be a visible note that a brief sound may be heard first, because Android plays the alert before Notificapp can react, and that another alert arriving at the same moment may be muted too.

The alternative SHALL be folded behind the question "Need complete silence?", collapsed when the sheet opens. Expanded, it SHALL say that the user sets the app's notifications to Silent in Android settings, that this affects every notification in the chosen category and not only the rule's matches, and that it does not need this action.

For a rule limited to specific apps (include mode), the expanded part SHALL depend on how many there are. With one app, it names the app and a single "Open <app> settings" button opens its notification settings. With several, it SHALL say that each app has its own setting and show one compact row per app (icon and name); only the first three show until "Show all (N)" is tapped. For an all-apps or exclude rule it SHALL offer one button to the general app notification settings (the app list before Android 13). If a settings screen cannot be opened, a fallback settings screen SHALL open.

Add or Update SHALL add or keep the action. "Every match" stores no configuration; "Only repeats" stores the mode and window, and `mute_alert_after_read` only when the switch is off. Dismissing the sheet SHALL add nothing.

#### Scenario: Rule limited to one app
- **WHEN** the user expands the question for a rule limited to one app
- **THEN** the copy names the app and one button opens its notification settings

#### Scenario: Rule limited to several apps
- **WHEN** the user expands the question for a rule limited to five apps
- **THEN** it says each app has its own setting and shows three rows and "Show all (5)"

#### Scenario: All apps or all except some
- **WHEN** the user expands the question for a rule that applies to all apps, or to all apps except some
- **THEN** a single general settings button is shown

#### Scenario: Dismissing adds nothing
- **WHEN** the user picks Mute notification and dismisses the sheet
- **THEN** the rule has no mute action

#### Scenario: Editing reopens the sheet
- **WHEN** the user taps an existing mute action, or picks Mute notification again
- **THEN** the sheet opens with an Update button

#### Scenario: Cards and summaries name the mode
- **WHEN** a rule has an "only repeats" mute with a 10-minute window
- **THEN** its action card says "Repeats, 10 min", and rule details, the rule summary and the rule check say "Mute repeats (10 min)"

### Requirement: Keep only the latest sheet
The sheet SHALL say in one line that older notifications the rule matched leave the shade when a new one arrives, and offer two single choices: "Each conversation" ("Other chats stay."), the default and also for an action with no scope, and "The whole app" ("Only its newest notification stays, even from other chats."). The conversation choice stores no configuration; the app one stores `keep_latest_scope`. It has no Beta badge. The action is in "Handle the notification", and picking it again opens the existing one. Its action card names the scope only for "The whole app".

#### Scenario: Default scope
- **WHEN** the user picks "Keep only the latest" and adds it
- **THEN** the action is saved with no configuration

#### Scenario: Dismissing adds nothing
- **WHEN** the user picks it and dismisses the sheet
- **THEN** the rule has no such action

### Requirement: The throttle snooze is legacy
The Snooze sheet SHALL offer "Let the first through, remove the rest" only when the action being edited already uses it. For such an action it SHALL show a short suggestion with a button that replaces the action, in the editor draft only, with a Mute "only repeats" of the same window; a rule that already has a Mute gets that one updated instead of a second. Nothing is stored until the user saves the rule, and no rule is converted automatically.

#### Scenario: New Snooze action
- **WHEN** the user adds a Snooze action
- **THEN** the throttle option is not offered

#### Scenario: Switching a legacy throttle
- **WHEN** the user edits a throttle action and takes the switch
- **THEN** the draft has a Mute "only repeats" with the same window in its place

### Requirement: Extract-data action hosts field extraction
The `SAVE_DATA` action SHALL be presented as "Extract data". Its configuration sheet SHALL host the data-extraction module — the list of extraction fields with add, edit, and remove, plus auto-generate. The Rule Editor SHALL NOT show a standalone data-extraction section outside this action. While the sheet is open, the field list SHALL be edited on a **draft** that is independent of the rule; the rule's committed fields SHALL NOT change until the sheet is confirmed.

#### Scenario: Extract-data sheet shows the field module
- **WHEN** the user opens the "Extract data" action sheet
- **THEN** the sheet shows the extraction fields with add, edit, remove, and auto-generate controls

#### Scenario: No standalone extraction section
- **WHEN** the Rule Editor logic step is shown
- **THEN** there is no separate "And then" / data-extraction section outside the Extract-data action

#### Scenario: Editing the field list does not touch the rule until confirmed
- **WHEN** the user adds, edits, removes, or auto-generates fields inside the open Extract-data sheet
- **THEN** the rule's committed fields and its list of actions are unchanged until the user confirms the sheet

The Extract data sheet SHALL show a single short description and a labeled "Suggest fields" button next to "Add field" (shown when a sample notification exists; otherwise the browse-history picker takes its place). The control SHALL run the smart detectors on the effective sample (content first, title as fallback) and propose a localized-name field for each detected amount (currency marker required), date, time, code, and quantity (unit required, not overlapping the amount). It SHALL append only suggestions whose extraction method is not already in the draft, SHALL NOT remove or replace existing fields, and SHALL show a "nothing to suggest" error when no new suggestion exists.

#### Scenario: Suggest fields keeps the user's fields
- **WHEN** the draft already has a smart-amount field and the user taps suggest on a sample containing an amount and a date
- **THEN** the existing field is unchanged and only a Date field is appended

### Requirement: Each extraction field chooses its source
The Add/Edit field sheet SHALL always show an "Extract from" chip picker with Title, Content and Title and content (default Content; preselected from the field when editing). The sample text, live preview and highlighting SHALL use the same text the runtime extracts from (`extractionText(title, content, source)`); the Extract-data sheet's per-field previews SHALL use each field's own source against the sample notification (entry sample or history override), and never fall back to the raw content.

#### Scenario: Changing the source updates the preview
- **WHEN** the user switches a field's source in the Add/Edit field sheet
- **THEN** the sample text and preview are recomputed from the chosen part of the sample notification

### Requirement: Extraction methods are grouped as Automatic and Manual
The Add/Edit field sheet's Method dropdown SHALL show two headed groups: "Automatic" (Smart amount, Smart date, Smart time, Smart number, Smart code, Contains text) first, then "Manual" (Text between anchors, Text after keyword, Text before keyword, Line extraction, Split by delimiter, Regex). Group headers SHALL NOT be selectable and SHALL be exposed to accessibility as headings. A new field keeps its previous default method until the user taps a value in the sample.

### Requirement: The user picks a value by tapping it in the sample
When the sample text is not empty, the Add/Edit field sheet SHALL show it above the Method dropdown with the hint "Tap the value you want to extract". The sample SHALL be split into non-overlapping tokens (`ExtractionProposer.tokens`): every smart-detector candidate (currency amount with its marker, date including relative words, time, number with unit, code) as one token, plus the remaining words; detector spans win over the words inside them. Tapping a token SHALL apply the best proposal for it (`ExtractionProposer.propose`) to the method and its configuration, and set the field type to the proposal's suggested type unless the user picked a type in this session; it SHALL NOT otherwise change the name or unit. Every proposal SHALL, run through `FieldExtractor.extract` on the sample, return exactly the tapped text at exactly that position (proposals that do not are discarded). Proposals are ordered: the smart detector whose candidate equals the span (Auto when Auto already returns it, otherwise the explicit Nth occurrence); Text between anchors using the nearest stable context (1-3 previous words as start, the next punctuation mark or word as end, ignoring case); Text after keyword capped at the span length (only when the span ends its line or is followed by punctuation); Regex with the escaped left context and a capture group; Text before keyword (only when the span starts the text); Line extraction (only when the span is a whole line). When there are two or more proposals, the sheet SHALL list them as "Other ways" chips and switching one SHALL load that method. Opening an existing field SHALL NOT change anything until a tap; changing the source or picking a method by hand clears the tapped selection. Detected tokens SHALL be underlined and also offered as "Detected" chips with spoken descriptions, and every token SHALL be reachable as a TalkBack custom action on the sample, so no precise touch is needed.

#### Scenario: Tapping the transaction amount
- **WHEN** the sample is "You spent €612.40 at MediaMarkt. Balance: €1,234.56" and the user taps "€612.40"
- **THEN** the method becomes Smart amount (Auto), the type Currency, and the preview shows "€612.40"

#### Scenario: Tapping the balance
- **WHEN** the user taps "€1,234.56" in the same sample
- **THEN** the method is Smart amount with occurrence 2

#### Scenario: Tapping a plain word
- **WHEN** the user taps "MediaMarkt"
- **THEN** the method is Text between anchors "at " and ".", with Text after keyword and Regex listed under "Other ways"

### Requirement: Regex extraction fields use RE2 syntax
The Add Field editor SHALL validate the Regex method's pattern on save through `UserRegex.validate`: an invalid pattern shows "This regular expression is not valid", and one using lookarounds or backreferences shows "Lookarounds and backreferences aren't supported. Try a capture group instead."; neither saves. Patterns run on RE2/J (ADR 016).

#### Scenario: Lookahead in a regex field
- **WHEN** the user saves a Regex field whose pattern is `foo(?=bar)`
- **THEN** the pattern input shows the unsupported-syntax message and the field is not saved

### Requirement: Contains-text method yields a Boolean
The Add/Edit field sheet SHALL offer a "Contains text" method with one text input of comma-separated terms (each trimmed, blanks ignored) and a "Match case" switch (off by default, meaning case is ignored). The preview and the runtime SHALL yield "true" when any term occurs in the extraction text and "false" otherwise; saving with no terms SHALL be rejected. While the field type has not been picked by the user, choosing this method SHALL suggest the Boolean type.

#### Scenario: Declined payment
- **WHEN** a field uses Contains text with terms "declined, rejected" on "Your payment of $12.00 at Uber was declined"
- **THEN** the extracted value is "true"

#### Scenario: No term present
- **WHEN** none of the terms occurs in the text
- **THEN** the extracted value is "false"

### Requirement: Smart number method returns a number with its unit
The Add/Edit field sheet SHALL offer a "Smart number" method with no configuration. The preview and the runtime SHALL return the first number followed (optionally after a space) by a known unit (data, %, distance, weight, temperature, energy, time, volume, steps/kcal/bpm/points), keeping the text as written (e.g. "4.5 GB", "-4 °C", "1,250 steps"); a short unit SHALL NOT match inside or at the start of a longer word. When no number carries a unit it SHALL return the first bare number that is not part of a date, time, masked number or currency amount. The unit stored with a Number value SHALL be the canonical unit detected in the value, falling back to the field's default unit. A standalone "B" is not a byte unit ("Gate 5 B"), and a number right after a card mask ("**** 1234", "•••• 1234", "xxxx 1234") SHALL NOT be picked as a bare number. When the stored numeric value is read, a lone `.` SHALL be a decimal point next to a measurement unit ("12.345 km" is 12.345) but a thousands separator next to a counter unit steps/points/pts/kcal/cal/bpm ("1.250 steps" is 1250). While the field type has not been picked by the user, choosing this method SHALL suggest the Number type.

#### Scenario: Data usage
- **WHEN** a Smart number field runs on "You've used 4.5 GB of 10 GB"
- **THEN** the extracted value is "4.5 GB" and the stored unit is "GB"

#### Scenario: A word is not a unit
- **WHEN** a Smart number field runs on "3 new messages"
- **THEN** the extracted value is "3" and no unit is detected

### Requirement: Smart date recognizes relative days
Smart date SHALL also recognize relative day words as written ("today", "tonight", "tomorrow", "yesterday", "hoy", "mañana", "ayer", "pasado mañana") and full weekday names in English and Spanish, case-insensitively. In Auto mode an absolute date anywhere in the text SHALL win over a relative word; in explicit occurrence mode relative words are candidates in text order. A weekday or day word followed by a possessive ("Friday's menu", "Today's offers") SHALL NOT be a date. "mañana" right after "la"/"esta" (the noun "morning") SHALL NOT match. When saved to a Date field, a relative word SHALL be resolved from the notification's capture time: today/tonight/hoy = that day, tomorrow/mañana = +1, yesterday/ayer = -1, pasado mañana = +2, a weekday = its next occurrence on or after that day; the displayed text stays as written.

### Requirement: Smart time detection
The Add/Edit field sheet SHALL offer a "Smart time" method with no configuration beyond the occurrence selector. It SHALL detect `3:30 PM`, `3:30pm`, `3:30 p.m.`, `9pm`, `15:30`, `21h`, `21:30 h`, `21h30` and `9.30 am` (12-hour 1-12, 24-hour 0-23, minutes 00-59) and return the text as written. It SHALL NOT match decimals without am/pm ("3.30"), numbers inside dates, a single-digit hour with a bare `h` ("5h"), a bare hour-only `Nh` unless a time cue precedes it ("at 21h", "a las 21h", "à 21h", "um 18h"; "Took 12h" is a duration, "21h30" is always a time), a H:MM right after a score word within two words ("Score 10:30", "result", "marcador", "resultado"; a known limitation: other score phrasings are not recognized), or ratios with invalid minutes. The suggested field type stays String; the wire type is `smart_time`.

#### Scenario: Time next to a date and a gate
- **WHEN** a Smart time field runs on "Dentist on Mar 14 at 3:30 PM" or "Boarding 21:15, gate B12"
- **THEN** the extracted values are "3:30 PM" and "21:15"

#### Scenario: Decimal amount is not a time
- **WHEN** a Smart time field runs on "Total 3.30 EUR"
- **THEN** extraction fails

### Requirement: Smart detectors can return a chosen occurrence
The Smart amount, Smart date, Smart number and Smart time methods SHALL offer a "Which one" selector (Auto, 1st, 2nd, 3rd, Last). Auto SHALL keep the default heuristic; an explicit choice SHALL return the Nth candidate in text order (Last = the final one) in both the preview and the runtime, ignoring the balance-skip of Smart amount. Candidates are: for amounts, the currency amounts if any exist, otherwise bare numbers that are not dates, times or masks; for dates, all valid dates with overlapping matches counted once (longest kept); for numbers, the unit-bearing numbers if any exist, otherwise bare numbers; for times, all valid times in text order. An occurrence beyond the candidates SHALL fail with "Occurrence N not found (text has K)". When the sample is known, the selector SHALL caption how many candidates it contains ("2 amounts found" / "No dates found", localized plurals) and disable the choices beyond that count (Auto and Last need one candidate; the current choice stays enabled); `FieldExtractor.candidateCount` provides the count. The choice is stored and shared as an optional `occurrence`; fields saved without it behave as Auto.

#### Scenario: Cashback is the second amount
- **WHEN** a Smart amount field with occurrence 2 runs on "Paid $45.00, cashback $2.25"
- **THEN** the extracted value is "$2.25"

#### Scenario: Explicit choice beats the balance skip
- **WHEN** a Smart amount field with occurrence 1 runs on "Balance $2,000.00 after debit of $45.00"
- **THEN** the extracted value is "$2,000.00", whereas Auto returns "$45.00"

### Requirement: Anchor and keyword methods ignore case unless told otherwise
The Text between anchors, Text after keyword and Text before keyword methods SHALL ignore case by default and expose the same "Match case" switch as Contains text; with the switch on they SHALL match exactly. Both the preview and the runtime SHALL honour it, and highlighted positions SHALL refer to the original text. Split by delimiter is not affected.

#### Scenario: Uppercase notification
- **WHEN** a Text after keyword field with keyword "Balance:" runs on "BALANCE: €1,234.56"
- **THEN** it extracts "€1,234.56"; with "Match case" on it fails to match

### Requirement: Extract-data action is committed on confirm
The "Extract data" action SHALL be written to the rule only when the user confirms the sheet with its Add/Update button (commit-on-confirm). Opening the sheet, or editing its draft fields, SHALL NOT by itself create or modify the `SAVE_DATA` action on the rule. Cancelling or dismissing the sheet SHALL discard the draft and leave the rule unchanged.

When adding a new Extract-data action, confirming SHALL add the `SAVE_DATA` action together with its draft fields. When editing an existing Extract-data action, the draft SHALL be seeded from the action's current fields and confirming SHALL replace the rule's fields with the draft.

#### Scenario: New action created only on confirm
- **WHEN** the user selects "Extract data" from the type picker, adds one or more fields, and taps the sheet's Add button
- **THEN** the `SAVE_DATA` action and those fields are committed to the rule

#### Scenario: Cancelling a new action commits nothing
- **WHEN** the user selects "Extract data", adds one or more fields, and then cancels or dismisses the sheet
- **THEN** no `SAVE_DATA` action is added to the rule
- **AND** the rule's fields are unchanged

#### Scenario: Editing seeds the draft and commits on update
- **WHEN** the user taps an existing "Extract data" action card
- **THEN** the sheet opens with the action's current fields as the draft
- **WHEN** the user changes the fields and taps the sheet's Update button
- **THEN** the rule's fields are replaced with the edited draft

#### Scenario: Cancelling an edit reverts to committed fields
- **WHEN** the user edits an existing "Extract data" action's fields and then cancels or dismisses the sheet
- **THEN** the rule's committed fields are unchanged

### Requirement: Extract-data confirm requires at least one field
The Extract-data sheet's Add/Update button SHALL be disabled while the draft contains zero fields, so a `SAVE_DATA` action is never committed without at least one extraction field.

#### Scenario: Confirm disabled with no fields
- **WHEN** the Extract-data sheet is open and the draft has no fields
- **THEN** the sheet's Add/Update button is disabled

#### Scenario: Confirm enabled once a field exists
- **WHEN** the draft has at least one field
- **THEN** the sheet's Add/Update button is enabled

### Requirement: Removing Extract-data action clears fields
Removing the "Extract data" action SHALL clear the rule's extraction fields, since fields have no effect without the action. When the rule has non-empty fields, the system SHALL confirm before removing the action and clearing the fields.

#### Scenario: Confirm before clearing fields
- **WHEN** the user removes an "Extract data" action that has fields
- **THEN** the system asks for confirmation
- **AND** on confirmation the action is removed and the rule's fields are cleared

#### Scenario: Removing empty Extract-data action needs no confirmation
- **WHEN** the user removes an "Extract data" action that has no fields
- **THEN** the action is removed without a confirmation prompt

### Requirement: Send-webhook configuration sheet
The Rule Editor SHALL present `SEND_WEBHOOK` as a configurable action type in the type-picker bottom sheet. Selecting it SHALL open a dedicated bottom sheet where the user picks an existing webhook or creates one inline, chooses a payload mode (raw field checklist or custom JSON template), and can preview the resulting payload. The sheet SHALL follow the same commit-on-confirm pattern as the other configurable action sheets (snooze, alarm, flash) — the action is written to the rule only when the sheet's Add/Update button is tapped.

A pending template webhook SHALL appear selected in the picker and be created when the rule is saved unless the user selects or creates a different webhook.

#### Scenario: Selecting Send Webhook opens its sheet
- WHEN the user taps "Send Webhook" in the action type picker
- THEN the type-picker bottom sheet closes
- AND the Send Webhook configuration sheet opens

#### Scenario: Webhook picker lists existing webhooks
- GIVEN two saved webhooks
- WHEN the Send Webhook sheet is open
- THEN both webhooks are listed as selectable in the picker

#### Scenario: Inline-create a webhook from the sheet
- WHEN the user chooses to create a new webhook from within the Send Webhook sheet
- THEN a webhook creation flow is presented without leaving the Rule Editor
- AND on save the new webhook becomes the selected webhook for this action

#### Scenario: Config committed only on confirm
- WHEN the user selects a webhook and a payload mode in the sheet, then cancels or dismisses it
- THEN no `SEND_WEBHOOK` action is added to the rule
- WHEN the user instead taps the sheet's Add/Update button
- THEN the `SEND_WEBHOOK` action is committed to the rule with the selected webhook and payload config

### Requirement: Payload mode toggle
The Send Webhook sheet SHALL let the user toggle between two payload modes: a checklist of available extraction fields to include raw, or a custom JSON text template supporting `{{field.<id>}}` tokens that are substituted with extracted field values at send time.

#### Scenario: Field-checklist mode selects fields to include
- GIVEN the Send Webhook sheet in field-checklist mode
- WHEN the user checks two of the rule's available extraction fields
- THEN only those two fields are included in the action's payload config

#### Scenario: Custom template mode accepts field tokens
- GIVEN the Send Webhook sheet in custom-template mode
- WHEN the user enters a JSON template containing `{{amount}}`
- THEN the template text is saved as the action's payload template
- AND `{{amount}}` is recognized as a token referencing the rule's `amount` extraction field

### Requirement: Payload preview
The Send Webhook sheet SHALL provide a "Preview payload" action that renders the JSON payload the action would send, using sample or currently available extracted values, for both payload modes.

#### Scenario: Preview renders for field-checklist mode
- GIVEN the Send Webhook sheet in field-checklist mode with fields checked
- WHEN the user taps "Preview payload"
- THEN a JSON preview is shown containing only the checked fields with sample or current values

#### Scenario: Preview renders for custom template mode
- GIVEN the Send Webhook sheet in custom-template mode with a template containing `{{merchant}}`
- WHEN the user taps "Preview payload"
- THEN a JSON preview is shown with `{{merchant}}` substituted by a sample or current value

#### Scenario: Editing an existing webhook action reopens with its config
- WHEN the user taps an existing `SEND_WEBHOOK` action card
- THEN the sheet opens pre-populated with the previously selected webhook, payload mode, and field/template config
- AND no option to change the action type is presented

### Requirement: Read-aloud configuration sheet
The Read aloud sheet SHALL let the user author a spoken-text template with a chip row for inserting `{{token}}` placeholders (built-in notification values and the rule's extraction fields, inserted as `{{field.<id>}}`). The confirm button SHALL be disabled while the template is blank. The template SHALL be committed as `read_aloud_template` only on confirm, and editing an existing action SHALL reopen the sheet with its saved template.

#### Scenario: Confirm disabled for a blank template
- **GIVEN** the Read aloud sheet with an empty text field
- **THEN** the confirm button is disabled

#### Scenario: Inserting a field token
- **WHEN** the user taps an extraction field chip
- **THEN** that field's `{{field.<id>}}` token is inserted into the template

#### Scenario: Editing reopens with the saved template
- **WHEN** the user taps an existing `READ_ALOUD` action card
- **THEN** the sheet opens pre-populated with its template

### Requirement: Copy-to-clipboard configuration sheet
The Copy to clipboard sheet SHALL let the user choose the "Text to copy" source from a radio list: one option per extraction field of the rule (labelled with the field name), one per built-in token (title, content, app_name, package_name, timestamp, raw_content) and a final "Custom text" option. Choosing a field or built-in SHALL store exactly one `{{field.<id>}}` / `{{<builtin>}}` token as `copy_to_clipboard_template` and hide the text box; choosing "Custom text" SHALL show the placeholder chip row and free-text field. A new action SHALL default to the first field, or to "Custom text" when the rule has no fields. When reopening an action, a template that is exactly one token matching a known field or built-in SHALL open as that source; any other template, including a lone token whose field no longer exists, SHALL open as "Custom text" with the raw template. The confirm button SHALL be disabled while the resulting template is blank. Everything SHALL be committed only on confirm.

Switching from a field or built-in to Custom text SHALL show an empty draft unless the user already has a custom draft in the sheet, in which case it SHALL be retained, including when it was cleared.

#### Scenario: Confirm disabled for a blank template
- **GIVEN** the Copy to clipboard sheet with "Custom text" selected and an empty text field
- **THEN** the confirm button is disabled

#### Scenario: Picking a field
- **WHEN** the user selects the extraction field "Code"
- **THEN** the text box is hidden and confirming stores `{{field.<id>}}` as the template

#### Scenario: Picking a built-in
- **WHEN** the user selects the built-in "title"
- **THEN** confirming stores `{{title}}` as the template

#### Scenario: Custom text
- **WHEN** the user selects "Custom text"
- **THEN** the chip row and text field are shown and tapping a field chip inserts its `{{field.<id>}}` token

#### Scenario: Lone token round trip
- **WHEN** the user taps an existing action whose template is exactly `{{field.<id>}}` for an existing field
- **THEN** the sheet opens with that field selected and no text box

#### Scenario: Lone token of a deleted field
- **WHEN** the user taps an existing action whose template is a single `{{field.<id>}}` for a field that no longer exists
- **THEN** the sheet opens with "Custom text" selected showing the raw template

#### Scenario: Editing reopens with the saved template
- **WHEN** the user taps an existing `COPY_TO_CLIPBOARD` action card with a free-text template
- **THEN** the sheet opens on "Custom text" pre-populated with its template

### Requirement: Alarm repeat reminder option
The alarm sheet SHALL offer a "Repeat reminder" option with interval chips (30 s, 1 min, 5 min, 15 min, 30 min, 1 h) and an off state (default). The selection SHALL be committed as `alarm_repeat_interval_seconds` (`0` when off) only on confirm, and editing an existing alarm SHALL reopen the sheet with its saved interval.

#### Scenario: Default is off
- **WHEN** the user opens the alarm sheet for a new action
- **THEN** the repeat reminder is off and no interval chip is selected

#### Scenario: Selecting an interval
- **WHEN** the user turns on repeat reminder and taps the "5 min" chip, then confirms
- **THEN** the action is saved with `alarm_repeat_interval_seconds` = `300`

#### Scenario: Editing reopens with the saved interval
- **WHEN** the user taps an existing `CREATE_ALARM` card saved with interval `900`
- **THEN** the sheet opens with repeat reminder on and the "15 min" chip selected

### Requirement: How this works section
The Tap a notification button, Send reply, Flash alert, Copy to clipboard and Quick actions sheets SHALL end their content with a "How this works" section that starts collapsed. It SHALL explain when the action is skipped or its result goes away. Anything the user must fix before the action can work SHALL stay visible outside the section. The Copy to clipboard text about Android's hidden preview SHALL only show on API 33 or later.

#### Scenario: Limits are one tap away
- **WHEN** the user opens the Flash alert sheet and expands "How this works"
- **THEN** it says that the flash stays off in Battery Saver and on phones without a camera flash

### Requirement: Send-reply configuration sheet
The Send reply sheet SHALL present a Beta badge, a description saying that it only works with apps that support direct reply, a collapsed "How this works" section, and a reply-text template editor with the same placeholder chip row as Read aloud. The confirm button SHALL be disabled while the template is blank, and the template SHALL be committed as `send_reply_template` only on confirm.

#### Scenario: Beta notice shown
- **WHEN** the user adds a Send reply action
- **THEN** the sheet shows the Beta badge and says that it only works with apps that support direct reply

#### Scenario: Confirm disabled for a blank template
- **GIVEN** the Send reply sheet with an empty text field
- **THEN** the confirm button is disabled

### Requirement: Tap a notification button configuration sheet

The sheet SHALL show a Beta badge, explain its limitations in a collapsed "How this works" section, and offer By label, By type, and By position. By label SHALL support multiple label values, the condition text operators with negated operators omitted, and an Ignore case switch. By type SHALL offer Android semantic types and an optional label fallback. A fallback entered in the sheet SHALL use case-insensitive Contains matching. By position SHALL offer 1, 2, and 3, counting only eligible buttons. Add or Update SHALL require a valid target for the selected mode. Label mode requires at least one added non-blank value, and a blank fallback is omitted in type mode.

#### Scenario: Confirm a label target
- **GIVEN** By label is selected with no added values
- **THEN** confirmation is disabled
- **WHEN** the user adds a non-blank label that is valid for the selected operator
- **THEN** confirmation is enabled and saves the values, operator and case setting

#### Scenario: Validate label regexes
- **GIVEN** By label uses the Regex operator
- **WHEN** the user tries to add an invalid or unsupported pattern from the field, a preset, or a seen label
- **THEN** the sheet shows a validation error, preserves the field text, and keeps the existing values
- **WHEN** the user switches to Regex with an invalid or unsupported pattern already added
- **THEN** the sheet shows a validation error and disables confirmation until all added values are valid for the operator

#### Scenario: Pick from buttons seen
- **GIVEN** the rule includes the selected apps and their recent notifications include eligible buttons
- **WHEN** the user opens By label
- **THEN** Buttons seen shows distinct stored labels from those apps
- **AND** choosing a valid label adds it as a value and selects Equals for the first value unless Regex is selected

#### Scenario: No buttons seen
- **WHEN** the rule includes selected apps with no recent button labels
- **THEN** the section shows an empty state and manual entry is available
- **AND** the section is hidden when no apps are selected or the rule excludes the selected apps

#### Scenario: Resume or reopen the sheet
- **WHEN** the device rotates with the sheet open
- **THEN** the sheet preserves in-progress edits
- **WHEN** the user closes the sheet by saving or dismissing it and opens it to add a new action
- **THEN** the sheet starts with default settings

### Requirement: Open the notification configuration sheet

The BETA sheet SHALL show “Opens automatically” when direct access is available, “One tap to open it” with a one-minute alert explanation when only alerts are available, or “Can't open notifications yet” when both are blocked. Only the blocked card SHALL offer “Turn on notifications”, which requests notification permission or opens app notification settings.

On Android 10 and later, every state SHALL show the full-width “Open without tapping” switch below the card. The switch SHALL be on when automatic opening is available. Its supporting text SHALL explain that Android needs the Display over other apps permission when off and that the permission is allowed when on. Tapping the row in either state SHALL open the system permission screen. The sheet SHALL refresh the permission state on opening and on resume, preserving the draft across refresh and rotation. Below Android 10, the switch SHALL be hidden.

The “If the phone is locked” radio group SHALL offer “Ask me to unlock” (default) and “Do nothing”. The first option SHALL explain the unlock request when opening automatically and the one-minute lock-screen alert when using an alert. Add and Update SHALL be available in every permission state. See [ADR 018](../../adr/018-open-notification-mechanism.md).

The sheet SHALL show “How this works” below the lock options and above the action buttons. The section SHALL start collapsed and preserve its expansion state on rotation. When expanded, it SHALL explain why history shows “Requested” in every state. In the alert and blocked states, it SHALL also explain Android’s background-opening restriction and how the Display over other apps permission lets Notificapp open the notification automatically. The availability card and permission controls SHALL stay outside the collapsible section.

#### Scenario: Change the automatic opening permission
- **GIVEN** Android 10 or later with the sheet open
- **WHEN** the user taps “Open without tapping” in either position
- **THEN** the system permission screen opens
- **AND** the switch and card reflect the current permission when the user returns with their draft intact

### Requirement: Open an app configuration sheet

The BETA sheet SHALL start with the app chooser, which opens the single-app picker without an “Any app” choice. Below it SHALL come the same availability card, “Open without tapping” switch, “If the phone is locked” options and collapsed “How this works” section as Open the notification, worded for an app. Add and Update SHALL be disabled until an app is chosen, and available in every permission state after that. When the chosen app is not installed or has no screen to open, the sheet SHALL say so under the chooser and let the user choose another; the saved choice SHALL be kept until then. An action without a package SHALL NOT be saved, and SHALL be skipped and reported on import.

#### Scenario: An imported rule names an app that is not installed

- **WHEN** the user opens its Open an app action
- **THEN** the sheet shows the app's saved name and says it is not installed

### Requirement: Quick actions configuration sheet

The Quick actions sheet SHALL start with no buttons and require one to three to confirm. Users can add, remove and reorder buttons and choose Calendar, Share, Copy, Maps, Call, Open link or Details for each. A new button starts as Share. Each kind has a default label that the user can override. Changing kind keeps the label and any parameters that apply to both kinds.

The body tap SHALL default to opening the original app, with an option to open Notificapp's notification details instead. The optional body text and each template field SHALL offer the same built-in and extracted-field tokens as the other action sheets. A blank body template uses the original text.

The sheet SHALL show field errors and disable confirmation when a required value is missing. Calendar requires a date field, supports an optional time field, and accepts an integer duration of 1–1440 minutes (default 60). Calendar field selectors refer to the rule's current extraction fields. Share and Copy require text, Maps requires a query, Call requires a number template, and Open link requires an HTTP(S) URL template with a literal authority. Details requires no parameters. A Details button SHALL appear only when configured, in its chosen position, and SHALL count toward the three-button limit.

The rule summary and action descriptions in the editor and Rule details SHALL present configured buttons in order, using each custom label when supplied and the localized kind label otherwise.

#### Scenario: Reopen a configured action
- **GIVEN** a Quick actions action with ordered buttons and a body configuration
- **WHEN** the user opens it in the editor
- **THEN** the sheet shows the saved choices in their saved order

#### Scenario: Summarise configured buttons
- **GIVEN** a Quick actions action with Add to calendar followed by Copy with a custom label
- **WHEN** the rule summary is shown
- **THEN** it lists Add to calendar followed by the custom label

#### Scenario: Reject a token in the URL host
- **WHEN** the user enters `https://{{field.host}}/track` as an Open link template
- **THEN** the URL field shows an error and confirmation is disabled
- **WHEN** the user changes it to `https://example.com/track?n={{field.code}}`
- **THEN** the URL error clears

#### Scenario: Dismiss the original notification as well
- **GIVEN** a Quick actions sheet for a rule without an enabled Dismiss action
- **WHEN** the user taps "Also dismiss it"
- **THEN** the draft gains an enabled Dismiss action or re-enables its existing one
- **AND** the notice disappears while the Quick actions sheet stays open
- **AND** the Dismiss change is part of the rule draft even if the user cancels the Quick actions sheet

### Requirement: Action sheets share one layout and single-choice settings are chip selectors
Every action configuration sheet (snooze, alarm, flash, extract data, webhook, read aloud, copy to clipboard, send reply, tap a notification button, Open the notification, Open an app, quick actions) SHALL use the same layout: a heading, an optional one-line description, a scrolling body and a pinned Cancel / Add (Update when editing) button row that stays reachable above the keyboard. Single-choice duration settings SHALL be a labelled chip row announced as one radio group: the snooze duration (5 min, 10 min, 15 min, 30 min, 1 h), the throttle window (5 min, 10 min, 30 min, 1 h) and the alarm cooldown ("Cooldown window"), each with a trailing "Custom" chip that reveals a slider when the current value is not a preset. Selecting a chip SHALL change the committed value exactly as before; this is a presentation requirement and does not alter what is stored.

#### Scenario: Snooze duration presets
- **WHEN** the user opens the snooze sheet in Duration mode
- **THEN** the durations 5 min, 10 min, 15 min, 30 min and 1 h are offered as chips plus a "Custom" chip, with the saved duration's chip selected

#### Scenario: Pinned buttons
- **WHEN** an action sheet's body is taller than the screen or the keyboard is open
- **THEN** the body scrolls and the Cancel / Add buttons remain visible

### Requirement: Alarm silence duration
The alarm sheet SHALL offer a Silence after selection of 15 seconds, 30 seconds, 1 minute, 2 minutes, 5 minutes, 10 minutes, or Never. New alarms default to 1 minute. Editing preserves the saved duration, including legacy alarms with no duration, which select Never. A saved non-preset duration remains visible and selected until changed. The selection is committed only on confirm and does not change manual snooze or repeat reminder settings.

### Requirement: Send to another app

The editor SHALL offer Send to another app alongside Send webhook in Capture & share. Its sheet SHALL offer Automation app, Home Assistant, ntfy, and Custom. New actions start with the Automation app payload and expanded receiver setup instructions. Existing actions, including imported and restored actions, open with their saved preset and values and collapsed setup. When expanded, receiver setup for Automation app and Home Assistant includes a copyable action identifier. Custom places Where it goes (the Action field and Only deliver to row) between Send to and Set up the other app, followed by What to send. Custom setup has one step directing the receiver to listen for the action set above.

#### Scenario: Changing presets
- **GIVEN** a new or existing Send to another app draft
- **WHEN** the user chooses another preset
- **THEN** the new preset's defaults replace a clean draft immediately
- **AND** an edited draft changes only after the user confirms Replace

#### Scenario: Configuring payload and destination
- **WHEN** the user configures Automation app, Home Assistant, or Custom
- **THEN** the editor groups up to ten compact key/template rows in a single card, and new Custom configurations start with the same four values as Automation app
- **AND** each row shows its key and a one-line template summary with localized notification labels and extraction field names, preserving literals and unrecognized tokens
- **AND** Custom lets the user edit the action identifier and select a single installed app or Any app
- **AND** a compact privacy notice stays pinned above the buttons, with warning tone for any listener and info tone for a specific app

#### Scenario: Adding or editing a value
- **WHEN** the user taps a value row or Add value
- **THEN** a dialog opens with the key field and a template editor with insert-field chips
- **AND** Add value starts empty and is unavailable once ten values are present
- **AND** blank and duplicate keys show inline errors and disable the dialog's Save button
- **AND** Save updates the sheet draft, Cancel discards the dialog changes, and removable rows have a keyed remove action

#### Scenario: Configuring ntfy
- **WHEN** the user selects ntfy
- **THEN** the sheet starts with a randomly generated 12-character lowercase alphanumeric topic, including when opening a fresh ntfy action
- **AND** the topic field offers Generate new topic and Copy topic, and setup step 2 names the current topic without repeating the action identifier
- **AND** the title and message use the compact value rows with fixed keys. The title can be removed and re-added, and the message is required and cannot be removed
- **AND** clearing the topic shows “Enter or generate a topic.” An existing incomplete configuration shows the topic error only after the user edits the field or attempts to confirm it
- **AND** a topic without tokens that ntfy would reject (other than 1–64 ASCII letters, digits, hyphens or underscores) shows an error and disables confirmation

#### Scenario: Preset app is missing
- **WHEN** Home Assistant or ntfy is missing
- **THEN** its Not installed badge appears below its subtitle
- **AND** selecting that preset shows a compact install advisory with a Get app button and still allows a valid configuration to be saved

#### Scenario: Required values prevent confirmation
- **WHEN** the action identifier, destination or payload fails broadcast validation
- **THEN** the sheet displays the problem inline and disables confirmation until it is resolved, except for a missing ntfy topic before the first edit or confirmation attempt

#### Scenario: Rotating or leaving the sheet
- **WHEN** the activity is recreated for the same editor entry
- **THEN** the draft, open value dialog and pending replacement confirmation survive
- **AND** only Add or Save commits the configuration to the rule
