# Notificapp Roadmap

## Vision

Notificapp helps people take control of Android notifications with rules they can test before those rules act. Quiet the noise, get alerted for what matters, and turn useful notifications into structured records you can keep, summarize, or export. Rules and extraction run on-device; user-configured webhooks are optional.

## Positioning

**Category: open-source, local-first notification automation.** Notification control is the on-ramp; typed, reusable data is the flagship capability.

- **BuzzKill** is the benchmark for polished notification rules and custom alerts.
- **FilterBox** is the benchmark for notification history and recall. History export alone isn't the distinction.
- **Tasker/MacroDroid** are general-purpose automation tools. Notificapp focuses on one job: making notification rules easy to create, verify, and share.

The differentiator is the full workflow: define typed fields, match on their values, then browse, summarize, or export the resulting records without having to keep the original notification text. Community-contributed rules make those workflows easier to reuse. See the [competitive review notes](research/notification-manager-reviews.md) for the evidence behind these priorities.

**Hero use cases** (optimize onboarding, README, and rule templates around these):

1. **Notification noise control** — auto-dismiss/snooze the junk, get alerted for what matters
2. **Expense tracking** — bank/payment notifications become a spending dataset
3. **Package tracking** — carrier notifications become delivery status + tracking numbers
4. **Home automation bridging** — extracted data delivered to Home Assistant & co. via webhooks

**Target audience**: any Android user who wants their notifications under control — automation is the broad on-ramp. The OSS crowd (self-hosters, Home Assistant users, data-ownership people) is the community core that contributes rules and drives F-Droid distribution.

## Guiding Principles

- **Rule-creation friction is the make-or-break UX** — a normal person must go from "annoying notification" to "working rule" in under a minute (templates → create-from-notification → raw editor, in that order of prominence)
- **Never fail silently** — distinguish capture status, rule matching, and action outcomes. Report what the app observed; don’t guess why Android didn’t deliver an event the app never saw.
- **Community-first** — shared rules are the growth engine; the repo is part of the product

---

## Shipped

Areas already built and in the app, one line each. **For the full functional detail of what each does, see [`capabilities.md`](capabilities.md)** — that is the present-tense record of the app's behavior and the doc kept in sync with the code. This roadmap stays forward-looking; it does not duplicate feature detail here (that duplication had already drifted out of sync).

- **Foundation** — MVI + feature-first architecture, Hilt DI, Room (14 entities, incl. FTS4 search tables; SQLCipher-encrypted), Navigation3; onboarding, app selection, notification capture (dedupe + normalization), inbox, notification detail, rules list, multi-step rule editor, settings
- **Rule engine** — condition matching (6 operators, invertible, plus conditions on extracted values) + field extraction (12 methods), pure-Kotlin `RuleMatcher`/`FieldExtractor`
- **Action system** — dismiss, snooze (duration / scheduled / throttle), alarm (with full-screen UI + built-in snooze + optional repeat reminder), flash alert, read aloud, copy to clipboard, per-action cooldowns, extract-data; per-action outcomes (`SUCCESS`/`FAILED`/`SKIPPED`/`SUPPRESSED`) surfaced in detail
- **Rule trust & sharing** — backtest against history, dry-run mode, versioned JSON import/export (`RuleJsonCodec`, golden-file-pinned), improved conditionals (day-of-week, time-range, include/exclude app scope)
- **Starter templates & data browser** — curated starter rules; Data tab is a compact Insights dashboard (stats card, attention row for failing webhooks / quiet rules / failed actions, activity chart, tabbed breakdown of rules / apps / actions / values) that drills down to the Extracted data browser (browse/filter/search, swipe delete with undo), CSV/JSON export, single + bulk delete, retention sweep + settings, storage usage view
- **Webhooks** — webhook library (methods, headers, auth, query params, test payload), `SEND_WEBHOOK` action (fields + template payload modes), WorkManager delivery with retry/backoff + local queue + per-webhook status
- **Repo, trust & privacy** — README + `CONTRIBUTING`/issue+PR templates/`CODE_OF_CONDUCT`/`SECURITY`, CI (Spotless + Detekt + tests + debug build), GPL-3.0 license, `PRIVACY.md`
- **Release hardening** — R8 code and resource shrinking on release builds, a local crash report the user can share from Settings > About (never sent automatically), and the v1 freeze of the database schema, rule export format and backup format (fixtures pinned in tests)
- **Tech-debt hardening** — see the Detekt/architecture baseline policies in `.claude/rules/architecture-check.md`

---

## v1 release history

The [v1.0.0 GitHub release](https://github.com/gaferneira/notificapp/releases/tag/v1.0.0) established the database, rule export, and backup formats that future releases must continue to support. Completed work from the original v1 checklist:

- [x] **Nested condition groups** — commit the recursive condition shape in the domain model + wire format, modeled as a group node inside the existing `payload` JSON so **no Room migration** is needed. UI may expose only a single level of grouping — or stay hidden — at first; the point is to freeze the *shape* so v1 shared rules never need a format migration later. *(Was tracked as the "condition groups" idea; resolves the "reevaluate before Phase 2" Technical Note.)*
- [x] **Per-rule raw-content retention flag** — boolean on `Rule` ("keep only extracted fields, delete the raw notification after extraction"). Rule-model + wire field and a privacy win.
- [x] **"Start from a template" as the first option in the create-rule flow** (FAB/RuleEditor) — Guiding Principle #1's "templates first"; seed templates already exist, this only wires the entry point. Highest activation ROI on the board.
- [x] **Read-aloud (TTS) action** — speak extracted fields on match ("Received 45 euros from Maria"); fully local, accessibility/hands-free differentiator. Additive (schemaless action config), committed to v1 by product choice rather than structural necessity — first candidate to cut if the timeline slips.
- [x] **Copy field to clipboard** — e.g. tracking numbers or OTPs ready to paste. *(Shipped as `COPY_TO_CLIPBOARD` with a `{{token}}` template, clip marked sensitive on Android 13+; additive, schemaless config.)*
- [x] **Notification reply/interaction** — send replies or trigger a notification's own actions. RemoteInput + per-app fragility; not core. *(Shipped marked **beta**; `SEND_REPLY` via RemoteInput, exempt from starter-template coverage.)*
- [x] **`extractCurrencyValue` drops thousands-separated amounts** — `ExtractedFieldValueMapper.extractCurrencyValue` replaces every comma with a dot and then parses the first `[\d.]+` run, so `"$1,234.56"` becomes `"1.234.56"` → `toDoubleOrNull()` returns null and the CURRENCY field silently degrades to text-only (no queryable `value_number`). Same failure for European `"1.234,56 EUR"`. Needs locale-aware separator handling. Pure parser fix — no schema change, no migration — but it silently breaks the **expense-tracking hero use case** on the most common bank-notification format, and does so precisely in the `1.234,56` locale we ship at launch (Spanish). Not post-v1 polish.
- [x] **Link the privacy statement from onboarding and Settings** — cheap trust win for a listener app that sees OTPs and private messages.
- [x] **Quick Settings tile to pause/resume all monitoring** — cheap to build, gives privacy-conscious users a visible kill switch.
- [x] **fastlane + CI for release** — automate build/sign/publish. *(Release signing + `v*` tag workflow: GitHub Release with signed APK, gated Play internal-track `supply` lane. F-Droid still source-built.)*

---

## Post-v1

Prioritize making existing rules dependable and understandable before expanding the action catalog. New action types use schemaless config and new condition families use the `payload` JSON column; preserve compatibility with installed data and shared rules.

### Next: Rule trust & first-run success

- **Get the first rule working in under a minute.** Start from a captured notification or a template. Show which conditions matched, make `ANY` vs. `ALL` clear, and let users confirm a real match in dry-run before going live.
- **Explain why a rule didn't fire.** Reuse existing rule previews and recorded action outcomes. Surface current monitoring and app-selection status separately from what happened to a captured notification: didn't match, or matched but the action was skipped, suppressed, or failed. Label a preview using today’s rule as a preview, not a historical record.
- **Prove the two core workflows.** Validate “quiet a noisy app after hours” and “turn a bank alert into a spending record” end to end. Track device coverage in [manual QA](release/manual-qa.md), automate the repeatable flows using the [Android QA plan](release/qa-automation.md), and use the README demo below to show the bank-alert workflow.

### UI, design system & i18n

- [ ] **Design System & UI consistency pass** — centralize spacing/typography/color-role tokens in the theme, extract repeated composables (cards, badges, list rows, bottom sheets) into one component set, standardize empty/loading/error states across all four tabs, finish edge-to-edge + an icon-derived brand theme with no dynamic color (ADR 017; in progress: `core/designsystem`, Home first), one accessibility/touch-target + light-dark parity pass. Touches no schema.
- [ ] **Full internationalization** — infra, `AppLanguage` preference + in-app switch (`AppCompatDelegate.setApplicationLocales`, ADR 014), and the first translated locale (**Spanish**, `values-es/`) are done, with `OnboardingScreen` fully migrated as the reference implementation. **Rule Editor is fully localized (EN/ES)**: all editor UI, validation messages (`UiText`), extraction method names, and the starter-template catalog (name/description/category follow the app language; rule contents in the JSON assets stay English), and `architectureCheck` rule 9 (`hardcoded-string`) guards `features/ruleeditor/ui` against regressions. Settings is now fully localized (EN/ES) and `hardcoded-string` also guards `features/settings/ui`, `appselection/ui`, `onboarding/ui` and now `features/notificationdetail/ui` (Notification Detail is fully localized EN/ES, and the shared `timeAgo`/`formatNotificationTime` helpers are locale-aware). Remaining: extract-and-translate the other screens (Inbox error/empty states, Data Browser, Webhook editor) one at a time per `docs/guides/common-patterns.md`'s checklist, and a locale-safe layout pass (RTL readiness, no fixed-width truncation) once more screens carry real translated strings to test against.

### Distribution & demos

- [ ] **F-Droid main-repository listing** — store descriptions and screenshots are already in `fastlane/metadata/`. Track build metadata, inclusion, and listing verification in the [F-Droid checklist](release/f-droid.md); the GitHub release does not establish F-Droid availability.
- [ ] **30-second README demo GIF** — turn a synthetic bank alert into a row with amount, currency, and merchant; show the total and CSV/JSON export, with raw text retention optional. Pair it with a short after-hours noise-control walkthrough.

### More actions

- **Add to calendar** — extracted date/time → calendar event via the insert `Intent` (no permission needed)
- **Broadcast intent for automation apps** — fire a local broadcast/intent with extracted data as extras so Tasker/MacroDroid/Automate users can chain workflows; cheap, big for the power-user audience, zero network
- **Post a summary notification** — replace a noisy notification with a clean, renamed one built from extracted fields (the "re-writer" use case)
- **Vibration pattern** per rule — subtle alternative to flash/sound

### Data & insights

- **Activity log screen (`rule_executions` history)** — a chronological, filterable log of every rule firing, including action-only firings (dismiss, snooze) that extract nothing. v1 instead has Home's "Handled by rules" tile count processed notifications in the last 7 days and open the Inbox with the Processed filter and that same date window
- [x] **Trend chart rendering** — done: the Insights activity bar chart (7/30 days)
- [ ] **Webhook delivery history** — a delivery log table to enable success-rate stats (the Insights attention row only flags webhooks by last status and pending retries today)
- [ ] **Inline error on Insights period switch** — show the error inline (keeping the previous data) instead of a full-screen error
- **Daily/weekly digest notification** — "This week: 23 transactions, €412 total", computed locally from extracted values
- **Per-rule health stats** — the Rule Details screen shows a Statistics card (7/30-day, total, last triggered, test vs live); the "matched 0 times in 30 days" indicator is partially done (shown as quiet rules in the Insights attention sheet, not yet in the Rules list); a dead rule silently not firing violates "never fail silently", and the `RuleExecution` data already exists
- **Bulk re-extraction** — "Re-extract past notifications" from Rule Details: after fixing a rule's extraction, re-run only its extraction over stored history (backtest-style preview of old → new values, then a transactional apply), replacing extracted values while preserving execution history/outcomes and never re-running actions; redacted notifications are skipped and reported. v1 ships the single-notification version in Notification Detail

### Backup & data model

- **Local backup/restore** — shipped as a password-encrypted `.notificapp-backup` file (rules, webhooks, settings, apps, optional history; see `docs/specs/backup/spec.md`). Stays local-first; keep the container and archive format stable from the first release. Follow-ups: scheduled backup to a persisted folder, merge restore.
- **Optional `value_currency` column** — only if cross-currency grouping is ever built; additive nullable column, back-fillable from `value_text`.

### UX follow-ups

Open items from the retired screen-by-screen UX audit, each re-verified against the code.

- [ ] **App icons (shared `AppIcon`, Inbox)** — `core/ui/app/AppIcon.kt` and the Inbox card decode `PackageManager.getApplicationIcon` synchronously inside `remember` (jank on fast scroll); move them to the Coil `AppIconData` fetcher that App Selection and Notification Detail already use
- [ ] **Inbox** — the search field is always visible (~72dp of viewport); collapse it into the app bar
- [ ] **Rules** — the `RulesScreen` loading/error previews use `MaterialTheme` instead of `NotificappTheme`
- [ ] **Notification Detail** — no instrumented UI tests yet (only `HomeScreenContentTest` exists under `androidTest/features`)

### Community Rules Gallery

The long-term moat, but it compounds *after* v1 has users making rules; the shipped starter templates bridge the gap until then.

- `rules/` directory in the GitHub repo with community-contributed, tested rules for popular apps (e.g. "Revolut transaction", "DHL tracking", "Amazon delivery"), organized by app/category
- Contribution guide + PR template for submitting rules
- In-app "Browse community rules" entry point that explains how to import gallery rules (no in-app network — user downloads/pastes JSON, keeping the local-first promise)
- CI validation of `rules/*.json`: a JVM test decodes every gallery file through `RuleJsonCodec` so a malformed contribution can't merge (wire format and pipeline are both done, so this is unblocked)

---

## Later / Not planned

### Deferred features

- **Home screen widget** — latest extracted values or per-rule counters. Real surface-area cost (RemoteViews, widget lifecycle) for low leverage vs. templates and sharing.
- **Auto-export to a folder (SAF)** — append extracted data to a CSV/JSON file in a user-chosen directory; niche, and the manual share-sheet export already covers the need.

### On-Device AI Extraction (future optional flavor)

Deliberately last: it runs on a narrow device set (recent Pixels/flagships), adds a proprietary dependency, and doesn't help the median user — community rules and backtesting improve rule creation for *everyone* first.

- `AiExtractor` interface in the core so any on-device model can plug in later — don't couple the engine to Gemini Nano
- Gemini Nano (Google AI Edge / ML Kit) as the first implementation, in a **separate build flavor** — AICore is proprietary and F-Droid won't accept it in the main flavor
- Runtime availability detection; hide AI extraction UI on unsupported devices/flavors; manual extraction stays the universal path
- Rule Editor: a **Manual | AI Extract** toggle in the Data Extraction step; AI mode is a single natural-language prompt `TextField`, a "Test" button that previews against a sample, fields mapped to existing types (inferred, user-overridable), prompt stored in the rule
- Execution: run the stored prompt through `AiExtractor` on match, parse output into typed field values persisted via `RuleExecutionRepository`; unit tests for parsing and field mapping

### Out of scope (architectural non-goals)

Explicitly **not** part of the MVP; may be revisited post-launch:

- **Cloud sync / multi-device** — app is local-first only
- **User accounts / login** — no authentication system
- **Cloud-based AI** — no Gemini Pro API or cloud fallback for unsupported devices
- **Play Store release** — F-Droid first; Play Store distribution deferred
- **Advanced analytics** — no ML-based insights, trend predictions, or anomaly detection beyond basic statistics

---

## Technical Notes

Only the decisions that **constrain not-yet-built work** live here. For how already-shipped internals are wired (pipeline, action execution, webhook delivery, data browser, export, nav), see `docs/ARCHITECTURE.md`, the ADRs, and `capabilities.md`.

| Area                     | Constraint on future work                                                                                                                                                                                                                                                            |
|--------------------------|--------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| Rule / condition storage | Conditions live in a JSON polymorphic `rule_conditions.payload` column, so new condition families never need a migration. **Nested condition groups (v1 structural lock)** must be modeled as a recursive group node inside that same payload, freezing the shape before launch so shared rules stay forward-compatible. |
| Action config            | Keep `RuleAction.config` schemaless (`Map<String, String>`) so **post-v1 action types add no migration**; wrap access in small typed readers per action type. This is what makes the "drip new actions after launch" plan safe.                                                        |
| On-device AI             | Future optional flavor must go through an `AiExtractor` abstraction (don't couple the engine to Gemini Nano); the Gemini Nano impl ships in a **separate build flavor** to keep the main flavor F-Droid-safe.                                                                          |
