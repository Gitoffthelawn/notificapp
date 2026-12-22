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
- **Compatibility is mandatory** — v1 is public; installed data, exported rules and backups must keep working ([ADR 015](adr/015-database-evolution-policy.md))

---

## How this roadmap works

This file holds **direction and ideas**, not history or task detail.

- **What's shipped** lives in [`capabilities.md`](capabilities.md) (present-tense behavior, kept in sync with the code) and the [GitHub releases](https://github.com/gaferneira/notificapp/releases). Finished items are removed from here, not checked off.
- **Concrete work** lives in [GitHub issues](https://github.com/gaferneira/notificapp/issues). When an idea here becomes actionable, or a user asks for it, open or link an issue and keep the line here to one sentence plus the link; the discussion happens in the issue.
- **User requests** that fit an idea here are linked back to it, so the community can see where a request stands. Requests that hit [Out of scope](#out-of-scope-architectural-non-goals) are closed with a link to that section.

Sections: **Now** (being built), **Next** (committed direction, rough priority order), **Ideas** (worth doing, not committed), **Later / Not planned**.

---

## Now

- **Outbound safeguards** — screen-lock prompt before a rule can send data off the phone, a silent "Forwarding active" indicator while one is live, and a review alert for new forwarding rules; groundwork for the broadcast intent and any future SMS action
- **Forward to another device** — a starter template that sends matching notifications to ntfy.sh on a random per-rule topic, covering device-to-device forwarding without SMS ([#5](https://github.com/gaferneira/notificapp/issues/5))
- **Tap a notification button** — a rule taps the button whose label matches (e.g. "Mark as read") on the live notification ([#6](https://github.com/gaferneira/notificapp/issues/6))
- **Open the notification** — a rule opens the notification’s own destination automatically when Android allows it, or posts an alert the user can tap ([#6](https://github.com/gaferneira/notificapp/issues/6))
- **Open an app** — a rule opens the main screen of a chosen app, with the same permission handling and lock options as Open the notification

## Next

Make existing rules dependable and understandable before expanding the action catalog.

### Rule trust & first-run success

- **First rule working in under a minute** — start from a captured notification or a template, show which conditions matched, make `ANY` vs. `ALL` clear, confirm a real match in dry-run before going live
- **Prove the two core workflows** end to end — "quiet a noisy app after hours" and "turn a bank alert into a spending record"; device coverage in [manual QA](release/manual-qa.md), repeatable flows in the [Android QA plan](release/qa-automation.md)
- **After-hours noise-control demo clip** — a short walkthrough next to the README bank-alert demo, showing a noisy app quieted outside working hours
- **Per-rule health in the Rules list** — quiet rules ("0 matches in 30 days") are flagged in Insights and Rule Details but not yet in the list itself

### Accessibility & polish

- **Accessibility & light/dark parity pass** — touch targets (≥ 48dp), TalkBack labels and headings, contrast, and whole-screen light vs dark checks; only the rule editor has had a dedicated pass
- **Shared `AppIcon` off the main thread** — `core/ui/app/AppIcon.kt` decodes icons synchronously in `remember`; move it to the Coil `AppIconData` fetcher
- **Inbox search** — the always-visible field costs ~72dp; collapse it into the app bar
- **RTL readiness** — once an RTL locale is planned

### More actions

- **Broadcast intent for automation apps** — fire a local broadcast with extracted data as extras so Tasker/MacroDroid/Automate can chain workflows (forward by SMS, email, chat…); zero network, no extra permissions. Also the recommended answer to SMS forwarding ([#5](https://github.com/gaferneira/notificapp/issues/5))

### Community Rules Gallery

The long-term moat; the shipped starter templates bridge the gap until users contribute rules.

- `rules/` directory with community-contributed, tested rules for popular apps, organized by app/category
- Contribution guide + PR template for submitting rules
- CI validation: a JVM test decodes every `rules/*.json` through `RuleJsonCodec` so a malformed contribution can't merge
- In-app "Browse community rules" entry that explains how to import them (no in-app network)

## Ideas

Not committed; open an issue to discuss before building.

- **Post a summary notification** — replace a noisy notification with a clean one built from extracted fields (the "re-writer" use case). Opt-in: a copy loses the source app's updates, conversation styles and channel settings, even if its tap intent is reused
- **Native Send SMS** ([#5](https://github.com/gaferneira/notificapp/issues/5)) — only if the broadcast intent doesn't cover demand: `SEND_SMS` blocks a Play listing, carries carrier cost, and silent forwarding is the pattern OTP-stealing malware uses; would need a strong warning and never run from an imported rule unreviewed
- **Vibration pattern** per rule — subtle alternative to flash/sound
- **Activity log** — a chronological, filterable log of every rule firing (`rule_executions`), including action-only firings that extract nothing
- **Webhook delivery history** — a delivery log table to enable success-rate stats
- **Daily/weekly digest notification** — "This week: 23 transactions, €412 total", computed locally
- **Bulk re-extraction** — after fixing a rule's extraction, re-run only extraction over stored history (preview old → new, transactional apply, never re-running actions); the single-notification version already exists
- **Backup follow-ups** — scheduled backup to a persisted folder, merge restore
- **Optional `value_currency` column** — only if cross-currency grouping is built; additive nullable column, back-fillable from `value_text`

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
- Rule Editor: a **Manual | AI Extract** toggle in the Data Extraction step; AI mode is a single natural-language prompt, a "Test" button that previews against a sample, fields mapped to existing types (inferred, user-overridable), prompt stored in the rule

### Out of scope (architectural non-goals)

Not planned; may be revisited:

- **Cloud sync / multi-device** — app is local-first only
- **User accounts / login** — no authentication system
- **Cloud-based AI** — no cloud model or cloud fallback for unsupported devices
- **Public Play Store release** — F-Droid first; a gated internal-track lane (`deploy_play_internal`) exists for testing, but public Play distribution is deferred
- **Advanced analytics** — no ML-based insights, trend predictions, or anomaly detection beyond basic statistics

---

## Technical Notes

Only the decisions that **constrain not-yet-built work** live here. For how shipped internals are wired, see `docs/ARCHITECTURE.md`, the ADRs, and `capabilities.md`.

| Area                     | Constraint on future work                                                                                                                                                                                       |
|--------------------------|-----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| Rule / condition storage | Conditions live in a JSON polymorphic `rule_conditions.payload` column, so new condition families need no migration. Nested groups are a recursive node inside that payload; a group editor must keep that shape. |
| Action config            | Keep `RuleAction.config` schemaless (`Map<String, String>`) so new action types add no migration; wrap access in small typed readers per action type.                                                            |
| On-device AI             | Must go through an `AiExtractor` abstraction (don't couple the engine to Gemini Nano); the Gemini Nano impl ships in a **separate build flavor** to keep the main flavor F-Droid-safe.                          |
