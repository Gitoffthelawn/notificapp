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

Nothing in progress beyond the next release.

## Next

Make existing rules dependable and understandable before expanding the action catalog.

### Rule trust & first-run success

- **First rule working in under a minute** — start from a captured notification or a template, show which conditions matched, make `ANY` vs. `ALL` clear, confirm a real match in dry-run before going live
- **Prove the two core workflows** end to end — "quiet a noisy app after hours" and "turn a bank alert into a spending record"; device coverage in [manual QA](release/manual-qa.md), repeatable flows in the [Android QA plan](release/qa-automation.md)
- **After-hours noise-control demo clip** — a short walkthrough next to the README bank-alert demo, showing a noisy app quieted outside working hours

### Accessibility & polish

- **Accessibility & light/dark parity pass** — a manual TalkBack walk through every screen and screen titles marked as headings; contrast, touch targets and row actions have been checked in code
- **RTL readiness** — once an RTL locale is planned

### Community Rules Gallery

The long-term moat; the shipped starter templates bridge the gap until users contribute rules.

- `rules/` directory with community-contributed, tested rules for popular apps, organized by app/category
- Contribution guide + PR template for submitting rules
- CI validation: a JVM test decodes every `rules/*.json` through `RuleJsonCodec` so a malformed contribution can't merge
- In-app "Browse community rules" entry that explains how to import them (no in-app network)

## Ideas

Not committed; open an issue to discuss before building. Roughly ordered by value for effort, best first.

- **Activity log** — a chronological, filterable log of every rule firing (`rule_executions`), including action-only firings that extract nothing
- **Vibration pattern** per rule — subtle alternative to flash/sound
- **Privacy & shade tools**:
  - **Keep latest** — when a new match arrives, dismiss the older ones from the same app or conversation; needs only the access the app already has
  - **Always silence this type** — from a captured notification, open Android's settings for that exact notification channel so the user can pick Silent (the Mute action's sheet already opens the app's notification settings). Fully silent, but for the whole channel, not only what a rule matches. Needs the channel id stored with each captured notification (schema migration)
  - **Undo** — bring back a notification swiped away by accident, for a short time; a copy, so its tap works only while the original intent is alive
  - **Reject calls** — first check whether "Tap a notification button" can already press Decline on a call notification; a dedicated action would need a phone permission
  - **Secret, Sticky** — text hidden on the lock screen, comes back after a swipe. Listeners are not known to be able to change another app's notification, so each would dismiss the original and post a copy: build on "Post a summary notification" and inherit its limits. Secret may also show the original briefly before it is replaced
- **More triggers**, by permission cost:
  - **No new permission** — the category the source app declares (message, call, alarm, promo…), multi-week schedules (every other week), pocket check (proximity sensor)
  - **New permission, asked only when a rule uses it** — contact (contacts; matching the sender name in the title covers the simple case today), Bluetooth device (nearby devices), Wi-Fi network and place (location, in the background). Location is the most sensitive permission the app would hold: needs a clear reason and a `PRIVACY.md` update
  - **"Is urgent" and topic detection** — on-device only; belongs to [On-Device AI](#on-device-ai-extraction-future-optional-flavor)
- **Bulk re-extraction** — after fixing a rule's extraction, re-run only extraction over stored history (preview old → new, transactional apply, never re-running actions); the single-notification version already exists
- **Daily/weekly digest notification** — "This week: 23 transactions, €412 total", computed locally
- **Post a summary notification** — replace a noisy notification with a clean one built from extracted fields (the "re-writer" use case). Opt-in: a copy loses the source app's updates, conversation styles and channel settings, even if its tap intent is reused
- **Backup follow-ups** — scheduled backup to a persisted folder, merge restore
- **Webhook delivery history** — a delivery log table to enable success-rate stats
- **Wear OS support** — the Wearable Data Layer depends on Google Play services, so it can't go in the F-Droid build
- **Native Send SMS** ([#5](https://github.com/gaferneira/notificapp/issues/5)) — only if Send to another app doesn't cover demand: `SEND_SMS` blocks a Play listing, carries carrier cost, and silent forwarding is the pattern OTP-stealing malware uses; would need a strong warning and never run from an imported rule unreviewed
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
- **Advanced analytics** — no ML-based insights, trend predictions, or anomaly detection beyond basic statistics

---

## Technical Notes

Only the decisions that **constrain not-yet-built work** live here. For how shipped internals are wired, see `docs/ARCHITECTURE.md`, the ADRs, and `capabilities.md`.

| Area                     | Constraint on future work                                                                                                                                                                                       |
|--------------------------|-----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| Rule / condition storage | Conditions live in a JSON polymorphic `rule_conditions.payload` column, so new condition families need no migration. Nested groups are a recursive node inside that payload; a group editor must keep that shape. |
| Action config            | Keep `RuleAction.config` schemaless (`Map<String, String>`) so new action types add no migration; wrap access in small typed readers per action type.                                                            |
| On-device AI             | Must go through an `AiExtractor` abstraction (don't couple the engine to Gemini Nano); the Gemini Nano impl ships in a **separate build flavor** to keep the main flavor F-Droid-safe.                          |
