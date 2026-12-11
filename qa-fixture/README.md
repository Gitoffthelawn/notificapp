# qa-fixture

A tiny, separately installable QA app (`dev.gaferneira.notificapp.qafixture`, "Notificapp QA Fixture")
that posts **synthetic** notifications so Notificapp's real listener path can be exercised end to end.
It is not a dependency of `:app`.

**Never ship it** with Notificapp, and never connect it to real accounts. It has no INTERNET permission.

## Install

```bash
./gradlew :qa-fixture:installDebug
adb shell pm grant dev.gaferneira.notificapp.qafixture android.permission.POST_NOTIFICATIONS
```

## UI

- **Run marker** (random `QA-XXXX` per launch, res id `marker_input`) and a **search box** (`search_input`) that filters
  every post button by its name and preview text.
- **+ Custom** (amber, top right, `open_custom`): opens a dialog with title and text fields (`custom_title_input`,
  `custom_text_input`) and **Post** / **Cancel**. Post stays open while both fields are blank; the fields keep the
  last values typed.
- **Quick alerts**: **Post bank alert** (`post_bank_alert`), **Send five chat alerts** (`send_chat_alerts`) and
  **Post grouped message** (`post_grouped_message`).
- **Rule template samples**: one button per template (tag `template_<key>`), coloured by what the template mainly does
  (green tracks data, blue quiets, orange alerts, purple acts).
- **Clear test alerts** (`clear_test_alerts`, red) and the status line (`status_text`, also shown as a short toast).

Every post button shows a second line with exactly what it will post.

## Intent extras

All String extras on the launcher activity (handled in `onCreate` and `onNewIntent`):

| Extra | Meaning |
| --- | --- |
| `marker` | Overrides the run marker |
| `action` | `post_bank`, `post_chat`, `post_grouped`, `post_template`, `post_custom`, or `clear` |
| `title`, `text` | With `post_custom`: the notification title and text (at least one non-blank) |
| `template` | With `post_template`: a bundled template asset name without `.json` (`bank-payment-tracker`, `package-delivery-tracker`, ...; all 15 listed in `QaTemplates.kt`) |
| `amount`, `currency`, `merchant` | Bank alert fields (defaults `42.50`, `USD`, `Corner Cafe`) |
| `variant` | With `post_bank`: `control` posts a non-bank notification instead |

```bash
adb shell am start -n dev.gaferneira.notificapp.qafixture/.MainActivity \
  --es action post_bank --es marker QA-TEST1 --es amount 42.50 --es currency USD --es merchant "Corner Cafe"
```

## Notification formats

Every text ends with a post-time stamp, ` · posted HH:mm:ss` (device local time, written `<stamp>` below). It shows
when each notification was generated and makes repeated posts unique: Notificapp drops a notification whose title and
content it already saw in the last 5 minutes. Every post also gets a fresh notification id, so tapping a button again
adds a separate notification (its own key, snoozed and released on its own) instead of replacing the previous one.
Two taps within the same second still produce identical text.

- Bank: title `QA Bank`, text `Card purchase of <currency> <amount> at <merchant>. Ref <marker><stamp>`
- Control (`variant=control`): title `QA Weather`, text `Sunny tomorrow <marker><stamp>`
- Template (`post_template`): title and text from `QaTemplates` (same as the golden samples in `RuleTemplateGoldenSamplesTest`) followed by `<stamp>`, run marker in the sub text. Verification-code samples also get a fresh random 6-digit code on every post. The screen shows one button per template. Smart time extraction (the appointment template's Time field) can also see the stamp.
- Chat: five notifications, title `QA Chat`, text `Message <n> of 5 <marker><stamp>`; status `Posted 5 chat alerts (<marker>)<stamp>`
- Grouped (`post_grouped`): one message posted the way WhatsApp does: a grouped child, then a group summary (group
  `qa_group_<marker>`), both titled `QA Group` with text `Grouped message <marker><stamp>`. Use it to test how rules
  treat group summaries (Android snoozes a summary together with its only child).
- Custom (`post_custom`): title and text as given, text followed by `<stamp>`, run marker in the sub text.
- `clear` cancels all of the fixture's notifications and reports `Cleared all test alerts (<marker>)` (pass a fresh `marker` nonce to wait on).
- If POST_NOTIFICATIONS is not granted, post actions report `Not posted: POST_NOTIFICATIONS not granted` (no marker in the status).
