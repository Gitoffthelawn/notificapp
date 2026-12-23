## Purpose

Defines how snooze modes work and how the Android OS-native snoozing mechanism is configured for different use cases: fixed-duration snoops (the shipped behavior) and scheduled checkpoints (single daily or recurring digest windows).

## Requirements

### Requirement: Duration-mode snoozing uses the native OS snooze
The system SHALL snooze notifications using `NotificationListenerService.snoozeNotification(sbnKey, durationMs)`. In `DURATION` mode this is the only scheduling mechanism involved — the OS owns hiding and re-posting the notification after the given duration; the app does not schedule anything itself, but it does track the expected re-post so it is not snoozed again (see "Snooze release is not immediately re-batched").

#### Scenario: Notification hidden and reappears after the OS-managed duration
- **WHEN** a notification is snoozed for a duration in `DURATION` mode
- **THEN** the notification disappears from the shade
- **AND** it reappears automatically once the OS's snooze duration elapses, with no app-side scheduling involved

### Requirement: Scheduled mode — single daily checkpoint
The system SHALL support configuring a `SCHEDULED` snooze with a start time (hour and minute) and no interval, meaning exactly one checkpoint per day. A match before that time on a given day SHALL be snoozed until that time; a match at or after that time SHALL be snoozed until the same time on the next day.

#### Scenario: Match before today's start time
- **WHEN** a notification matches a `SCHEDULED`-mode snooze configured with start time 09:00 and no interval
- **AND** the current time is before 09:00
- **THEN** the notification is snoozed until 09:00 today

#### Scenario: Match after today's start time rolls to tomorrow
- **WHEN** a notification matches a `SCHEDULED`-mode snooze configured with start time 09:00 and no interval
- **AND** the current time is at or after 09:00
- **THEN** the notification is snoozed until 09:00 tomorrow

### Requirement: Scheduled mode — recurring checkpoints within a window
The system SHALL support configuring a `SCHEDULED` snooze with a start time, a repeat interval (in minutes), and a window end time. A match at or after the start time and before the window end SHALL be snoozed until the next `start + k × interval` checkpoint. A match at or after the window end SHALL NOT be snoozed — it passes through immediately, unmodified.

#### Scenario: Match inside the recurrence window
- **WHEN** a notification matches a `SCHEDULED`-mode snooze configured with start 09:00, interval 60 minutes, window end 18:00
- **AND** the current time is 09:30
- **THEN** the notification is snoozed until 10:00

#### Scenario: Match at or after the window end
- **WHEN** a notification matches a `SCHEDULED`-mode snooze configured with start 09:00, interval 60 minutes, window end 18:00
- **AND** the current time is 18:15
- **THEN** the notification is not snoozed and passes through immediately

### Requirement: Recurring window may cross midnight
When the window end time is at or before the start time (e.g. 22:00 to 06:00), the window SHALL end on the day after it started. A window belongs to the day it STARTED on: the weekday filter is evaluated against the start day, so a 22:00-06:00 window with a Friday filter covers Friday 22:00 through Saturday 06:00 (including the Saturday early-morning tail) but not Saturday 22:00 onward. Outside any window, a match is snoozed until the next window opens (or passes through if it falls after the last checkpoint of a closed window, as in the same-day case).

#### Scenario: Evening part of an overnight window
- **WHEN** a recurring snooze is configured with start 22:00, interval 60 minutes, window end 06:00
- **AND** the current time is 23:30
- **THEN** the notification is snoozed until 00:00 the next day

#### Scenario: Early-morning tail of an overnight window
- **WHEN** the same schedule is evaluated at 03:10
- **THEN** the match belongs to the window that started yesterday at 22:00 and is snoozed until 04:00

#### Scenario: Weekday filter applies to the start day
- **WHEN** the overnight schedule is filtered to Friday and the current time is Saturday 03:10
- **THEN** the match is in Friday's window and is snoozed until 04:00
- **AND** at Saturday 23:30 (Saturday's window is not enabled) it is snoozed until the next Friday 22:00

### Requirement: Invalid snooze configuration yields no snooze
A snooze action with an invalid configuration SHALL NOT throw and SHALL NOT snooze: the executor reports `SKIPPED` and logs a warning. Invalid means: a `DURATION` snooze whose minutes are zero or negative; a `SCHEDULED` snooze with an hour outside 0-23, a minute outside 0-59, or a repeat interval of zero or less. Out-of-range entries in the batch times list are ignored individually.

#### Scenario: Zero-minute duration
- **WHEN** a `DURATION`-mode snooze is configured with 0 minutes
- **THEN** the notification is left untouched and the outcome is `SKIPPED`

#### Scenario: Zero repeat interval
- **WHEN** a recurring `SCHEDULED` snooze has interval 0
- **THEN** the notification is left untouched and the outcome is `SKIPPED`

### Requirement: Scheduled snooze delay is real elapsed time (DST-safe)
Checkpoints are wall-clock times in the device time zone. The system SHALL compute the snooze delay as the checkpoint resolved in that zone minus the real current instant, with "now" for checkpoint selection derived from that same instant. A checkpoint inside a DST gap SHALL resolve forward by the gap length (e.g. 02:30 on a spring-forward night becomes 03:30). A non-positive resulting delay SHALL NOT be snoozed: the notification passes through unmodified. `DURATION` mode is unaffected (fixed minutes).

#### Scenario: Spring-forward night
- **WHEN** a `SCHEDULED` snooze with a 08:00 checkpoint matches at 01:30 on the night clocks jump forward
- **THEN** the snooze lasts 5h30 of real time, not the 6h30 local difference

#### Scenario: Fall-back night
- **WHEN** the same match occurs at 01:30 on the night clocks fall back
- **THEN** the snooze lasts 7h30 of real time

### Requirement: Snooze release is not immediately re-batched
This applies to both `DURATION` and `SCHEDULED` modes. The system SHALL track expected snooze releases by notification key (`sbnKey`) once a snooze is issued. The pipeline SHALL consume the expectation on the first post for that key before deduplication and leave the notification visible without storing it again, evaluating rules, or running actions.

The expectation SHALL expire after the snooze delay plus the greater of 60 minutes and the snooze delay itself. This allows for late OS releases under Doze or alarm batching and bounds how long a stale expectation can affect a new post. The system SHALL clear the expectation early if it observes a removal for that key with a reason other than snoozing.

#### Scenario: Checkpoint release shows the notification
- **WHEN** a `SCHEDULED`-mode snooze reaches its checkpoint and the OS reposts the notification
- **THEN** the reappearance is recognized as the expected release
- **AND** the notification is left visible, not re-snoozed to the next checkpoint
- **AND** it is not saved again and none of the rules' other actions run a second time

#### Scenario: Duration release shows the notification
- **WHEN** a `DURATION`-mode snooze ends and the OS reposts the notification
- **THEN** the reappearance is recognized as the expected release and left visible, not snoozed again

#### Scenario: A release the OS delivers late (Doze) is still recognised and not snoozed again
- **GIVEN** a notification snoozed for one minute
- **WHEN** the OS reposts the notification 16 minutes after the snooze because of Doze
- **THEN** the reappearance is recognised as the expected release and left visible
- **AND** no actions run again

#### Scenario: A genuinely new match after a release is batched normally
- **WHEN** a new notification for the same app arrives after a previous scheduled release was already consumed
- **THEN** it is treated as a fresh match and snoozed until the next applicable checkpoint per the configured schedule

#### Scenario: Release expectation expires
- **GIVEN** a notification snoozed for one minute
- **WHEN** a post under the same key arrives two hours later and the expectation has expired
- **THEN** the post is processed as a fresh match

#### Scenario: Pass-through does not leave a release expectation
- **WHEN** a `SCHEDULED`-mode match passes through unsnoozed (outside the window, or an invalid/non-future checkpoint)
- **THEN** no release expectation is recorded for its key

#### Scenario: Grouped message release shows the message
- **WHEN** a rule snoozes the only child of a group (e.g. a WhatsApp message) until a checkpoint, so Android also snoozes the group summary
- **AND** at the checkpoint Android re-posts the summary and the child
- **THEN** the summary is not captured (group summaries never are; see `docs/specs/action-execution/spec.md`) and cannot snooze the group again
- **AND** the child is recognized as the expected release and left visible

### Requirement: Throttle mode delivers the first match and opens a window
`THROTTLE` is a legacy mode: existing, imported and restored rules run and stay editable as described here, but the editor does not offer it to new actions (see `docs/specs/rule-action-authoring/spec.md`). Its successor for quieting a conversation is Mute "only repeats", which keeps the notifications in the shade.

The system SHALL support a `THROTTLE` snooze mode configured with a window duration (5 min / 10 min / 30 min / 1 h / custom). When a rule with an enabled `THROTTLE`-mode action matches and no prior delivery is recorded for that action+app scope within the window, the match SHALL deliver (post normally) and start a new window timed from that delivery.

#### Scenario: First-ever match always delivers
- **WHEN** a `THROTTLE`-mode action+app scope has no prior recorded delivery
- **THEN** the match delivers immediately
- **AND** a new window opens starting at that delivery time

#### Scenario: Match after the window has elapsed delivers and reopens
- **WHEN** a match arrives for an action+app scope whose last delivery was strictly before `now - window`
- **THEN** the match delivers
- **AND** a fresh window opens from this new delivery

### Requirement: Throttle mode drops matches within an open window
Every match for the same action+app scope arriving after the first delivery and before the window elapses SHALL be dropped (via `cancel()`) and SHALL NOT extend, reschedule, or queue the window; the original window's end time SHALL NOT change until the next delivered match reopens it.

#### Scenario: Match strictly inside the window is dropped
- **WHEN** a match arrives for an action+app scope whose last delivery was less than `window` ago
- **THEN** the match is dropped
- **AND** the window's end time is unchanged

#### Scenario: Match exactly at the window boundary delivers
- **WHEN** a match arrives at exactly `lastDelivery + window`
- **THEN** the window is treated as elapsed
- **AND** the match delivers and opens a fresh window

### Requirement: Throttle scope is per action and source app
Throttle state SHALL be scoped to the combination of the throttling action's ID (`RuleAction.id`) and the source app package (scope key `actionId|packageName`), so each app a rule targets keeps an independent window/timer. A burst of matches from one app SHALL NOT suppress matches from a different app under the same action.

#### Scenario: Independent windows per targeted app
- **WHEN** a `THROTTLE`-mode rule targets apps A and B
- **AND** app A delivers and opens its window
- **THEN** a concurrent match from app B still delivers, unaffected by app A's window

#### Scenario: Unresolvable source package falls back to a shared placeholder package
- **WHEN** a notification's source package is blank
- **THEN** the system SHALL use the scope key `actionId|unknown_package` for that match's throttle check, in memory and in the database lookback
- **AND** throttling still functions deterministically for that fallback scope, shared by all such matches of the action

### Requirement: Throttle check-and-set is atomic under concurrent matches
When two or more matches for the same action+app scope arrive near-simultaneously while no window is open, the system SHALL guarantee that exactly one match wins the check-and-set and delivers; all others SHALL observe the newly-opened window and be dropped.

#### Scenario: Concurrent near-simultaneous matches
- **WHEN** two matches for the same action+app scope with no open window are evaluated concurrently
- **THEN** exactly one of them delivers and opens the window
- **AND** the other is dropped as if it arrived inside that window

### Requirement: Throttle state persists across restart
Throttle state SHALL be durable across app/process restart using the hybrid in-memory-plus-database-lookback tracker: the in-memory map is the fast path, and a DB lookback (last delivered execution for the action+app scope) backs it after a restart clears memory. A window open before restart SHALL still suppress matches after restart, for its remaining duration.

In-memory entries SHALL expire individually: each entry records the window length it was opened with and is evicted once its opening delivery is older than 10x that same window, regardless of which window length a later call uses. Eviction only frees memory; the database lookback still enforces any window that is genuinely open.

#### Scenario: Restart mid-window still suppresses
- **WHEN** the process restarts while a throttle window is open for an action+app scope
- **AND** a match for that scope arrives before the window would have elapsed
- **THEN** the DB lookback recovers the last delivery time
- **AND** the match is dropped

### Requirement: Editing throttle config resets the timer
Editing the throttle window duration, or disabling and then re-enabling the `THROTTLE` action, SHALL reset that action+app scope's timer so the next match after the edit always delivers, regardless of any window that was in flight at the time of the edit.

#### Scenario: Changing the window duration resets the timer
- **WHEN** a user edits the window duration of an enabled `THROTTLE` action while a window is open
- **AND** a new match arrives for that action+app scope after the edit
- **THEN** the match delivers
- **AND** a fresh window opens under the new duration

#### Scenario: Disable then re-enable resets the timer
- **WHEN** a user disables a `THROTTLE` action and re-enables it while a window would otherwise still be open
- **AND** a new match arrives for that action+app scope after re-enabling
- **THEN** the match delivers
- **AND** a fresh window opens
