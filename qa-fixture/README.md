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
- **Quick alerts**: **Post bank alert** (`post_bank_alert`), **Send five chat alerts** (`send_chat_alerts`),
  **Post grouped message** (`post_grouped_message`), **Post reply-able message** (`post_reply_message`), and
  **Post message with buttons** (`post_buttons_message`).
- **Rule template samples**: one button per template (tag `template_<key>`), coloured by what the template mainly does
  (green tracks data, blue quiets, orange alerts, purple acts).
- **Clear test alerts** (`clear_test_alerts`, red) and the status line (`status_text`, also shown as a short toast).

Every post button shows a second line with exactly what it will post.

## Intent extras

All String extras on the launcher activity (handled in `onCreate` and `onNewIntent`):

| Extra | Meaning |
| --- | --- |
| `marker` | Overrides the run marker |
| `action` | `post_bank`, `post_chat`, `post_grouped`, `post_reply`, `post_buttons`, `post_template`, `post_custom`, `post_vibrate`, `post_message`, `post_open`, or `clear` |
| `title`, `text` | With `post_custom` and `post_vibrate`: the notification title and text (at least one non-blank). With `post_grouped`: optional overrides for both children and summary to isolate a test rule. With `post_open`: the title and body of the notification with a body-tap target. |
| `shortcut_id`, `same_id` | With `post_message` (`title` is the sender): the conversation id, and `true` to update one notification per sender. |
| `delay_ms` | With `post_open`: non-negative delay in milliseconds, default `0`. |
| `template` | With `post_template`: a bundled template asset name without `.json` (`bank-payment-tracker`, `package-delivery-tracker`, ...; all 24 listed in `QaTemplates.kt`) |
| `amount`, `currency`, `merchant` | Bank alert fields (defaults `42.50`, `USD`, `Corner Cafe`) |
| `variant` | With `post_bank`: `control` posts a non-bank notification instead |

Run from the repository root with the serial shown by `adb devices`. The script sends each value as one Android intent extra, including values with spaces or apostrophes.

```bash
scripts/qa-fixture.sh emulator-5554 post_bank marker QA-TEST1 amount 42.50 currency USD merchant "Corner Cafe"
scripts/qa-fixture.sh emulator-5554 post_custom marker QA-TEST2 title "QA bank" text "Today's two words"
scripts/qa-fixture.sh emulator-5554 post_vibrate title "QA Vibrate" text "Long alert"
scripts/qa-fixture.sh emulator-5554 post_message title "QA Talk Ana" text "First" same_id true
scripts/qa-fixture.sh emulator-5554 post_message title "QA Talk Ana" text "Second" same_id true shortcut_id qa-ana
scripts/qa-fixture.sh emulator-5554 post_open marker QA-TEST3 title "QA Open" text "Synthetic message" delay_ms 5000
```

Template posts log the template key, marker, and whether a button or intent triggered them under the `QaFixture` logcat tag. Use the same device serial when reading the log.

## Notification formats

Every text ends with a post-time stamp, ` · posted HH:mm:ss` (device local time, written `<stamp>` below). It shows
when each notification was generated and makes repeated posts unique: Notificapp drops a notification whose title and
content it already saw in the last 5 minutes. Every post also gets a fresh notification id, so tapping a button again
adds a separate notification (its own key, snoozed and released on its own) instead of replacing the previous one.
Two taps within the same second still produce identical text.

- Bank: title `QA Bank`, text `Card purchase of <currency> <amount> at <merchant>. Ref <marker><stamp>`
- Control (`variant=control`): title `QA Weather`, text `Sunny tomorrow <marker><stamp>`
- Template (`post_template`): title and text from `QaTemplates` (same as the golden samples in `RuleTemplateGoldenSamplesTest`) followed by `<stamp>`, run marker in the sub text. Verification-code samples also get a fresh random 6-digit code on every post. The screen shows one button per template. The night and after-hours chat templates only match inside their time ranges (22:00 to 07:00, 18:00 to 09:00 and weekends). Smart time extraction (the appointment template's Time field) can also see the stamp.
- Chat: five notifications, title `QA Chat`, text `Message <n> of 5 <marker><stamp>`; status `Posted 5 chat alerts (<marker>)<stamp>`
- Grouped (`post_grouped`): one message posted the way WhatsApp does: a grouped child, then a group summary (group
  `qa_group_<marker>`), both titled `QA Group` with text `Grouped message <marker><stamp>`. Use it to test how rules
  treat group summaries (Android snoozes a summary together with its only child). The fixture logs the child and summary IDs with the run marker under `QaFixture`.
- Reply (`post_reply`): title `QA Messenger`, text `Can you reply? <marker><stamp>`, with a `Reply` action (RemoteInput,
  mutable PendingIntent to a non-exported receiver), so Notificapp's Send reply action can answer it. The receiver logs
  `Reply received for <marker>: <text>` (tag `QaFixture`), updates the same notification to `Replied: <text>` and shows
  `Last reply: <marker>: <text>` in the status line when the screen next resumes. Verify with
  `adb logcat -s QaFixture` or `adb shell dumpsys notification --noredact | grep Replied`.
- Buttons (`post_buttons`): title `QA Inbox`, text `New message <marker><stamp>`, with `Reply` (RemoteInput),
  `Mark as read` and `Archive` in that order. The latter two have matching Android semantic types and immutable
  PendingIntents to a non-exported receiver. The receiver logs `Button tapped for <marker>: <label>` (tag `QaFixture`),
  updates the same notification to `Tapped: <label>` and shows `Last button tap: <marker>: <label>` when the screen next resumes.
- Custom (`post_custom`): title and text as given, text followed by `<stamp>`, run marker in the sub text.
- Vibrate (`post_vibrate`): as Custom, on the `qa_fixture_vibrate` channel, which vibrates for 3 s. Use it to check that
  Mute cuts an alert short. No button on the screen; the fixture logs `Vibrate <marker> id=<id>`.
- Message (`post_message`): as Vibrate (same channel), one message of a conversation (declares `CATEGORY_MESSAGE`): the title
  is the sender, with an optional `shortcut_id`. With `same_id=true` every message of that sender updates the same notification, as WhatsApp
  does. The fixture logs `Message <marker> id=<id>`.
- Open (`post_open`): reports command success as soon as the post is scheduled. After the delay, the fixture posts
  from its application context even if the launcher activity is in the background. The body adds the marker and
  `<stamp>`. Its immutable content intent targets the non-exported `OpenedActivity`, which has an empty task
  affinity and displays `Opened <marker>`. The intent has no background activity launch opt-in. The `QaFixture`
  log records `Open notification (<marker>) posted=true` when posted and `Opened <marker>` when the target launches.
  `PostOpenReceiver` posts the same notification at once from a broadcast, without showing a fixture screen. The E2E
  check uses it after going Home or locking the phone.
- `clear` cancels pending open posts and all of the fixture's notifications and reports `Cleared all test alerts (<marker>)` (pass a fresh `marker` nonce to wait on).
- If POST_NOTIFICATIONS is not granted, post actions report `Not posted: POST_NOTIFICATIONS not granted` (no marker in the status).

## Broadcast probe

The exported `BroadcastProbeReceiver` listens for `dev.gaferneira.notificapp.qafixture.BROADCAST_PROBE`.
In Notificapp, choose **Send to another app**, select **Custom**, enter that action, and set **Only deliver to**
to **Notificapp QA Fixture**. The explicit package lets Android 8+ deliver the broadcast to the manifest receiver.

The receiver logs `Broadcast received: <action> extras=<sorted key=value list>` under the `QaFixture` logcat tag
and stores the last payload for the status line when the fixture next resumes. With the default fields the status
starts with `Broadcast: title=…, text=…` and also shows the source app and package.
