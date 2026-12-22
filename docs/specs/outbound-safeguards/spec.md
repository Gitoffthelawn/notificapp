# Outbound Safeguards Specification

## Purpose

Make it hard to set up silent forwarding of notification content on someone else's phone, and make it visible to the owner when it happens. Threat model: someone has the phone unlocked for a few minutes, enables notification access and adds a rule that forwards one-time codes. Android shows no persistent indicator for notification listeners, and an alert at creation time is useless because the attacker still holds the phone. So each safeguard either **blocks without the screen lock** (credential gate) or **reaches the owner later** (ongoing indicator, review alert, home banner).

Out of scope: making the indicator unswipeable (no foreground service), and actions that only act on the source notification (`SEND_REPLY` replies into the conversation the notification came from, so it is not outbound).

## Definitions

- **Outbound action**: an action whose type sends notification data off the device or to another app. Includes `SEND_WEBHOOK` and `SEND_BROADCAST`. One domain predicate (`ActionType.isOutbound`) is the single source of truth.
- **Armed outbound rule**: a rule that is active, not in dry run, and has at least one enabled outbound action. Only armed rules can send data.

## Requirements

### Requirement: Credential gate when a rule becomes armed
The system SHALL ask for the device credential (screen lock PIN, pattern, password or a strong biometric) before any change that arms an outbound rule or adds an outbound destination to an armed rule: saving a rule in the editor, enabling a rule (single or bulk), taking a rule out of dry run, or duplicating an armed rule. IF the device has no secure screen lock, THEN the change is applied without a prompt. IF the user cancels or fails the prompt, THEN the change is not applied and the editor keeps the unsaved edits.

A webhook using a template payload treats the template body as part of its destination, since services can use values in the body to route messages. Webhooks using the fields payload identify the destination by webhook ID.

The prompt allows a strong biometric or screen lock on Android 11 and later, and a weak biometric or screen lock on Android 8–10. A broadcast destination is identified by its explicit package or, for an implicit broadcast, by its action. A broadcast to ntfy is also identified by its topic and `base_url`, since those decide who can read the messages. The credential prompt and Home review card show an app label when available, the package name as a fallback, or “any app listening for this action” for implicit broadcasts. Bulk activation shows one prompt for the rules that need authorization. On cancellation, ordinary rules in the selection are still activated.

#### Scenario: Enabling an outbound rule asks for the screen lock
- GIVEN a device with a screen lock and an inactive rule with a `SEND_WEBHOOK` action
- WHEN the user enables the rule
- THEN the device credential prompt is shown
- AND the rule becomes active only after the prompt succeeds

#### Scenario: Editing a switched-off outbound rule does not arm it
- GIVEN an inactive rule with a `SEND_WEBHOOK` action
- WHEN the user edits it and saves
- THEN the rule stays inactive and no prompt is shown
- AND enabling it later shows the prompt

#### Scenario: Cancelled prompt keeps the rule off
- GIVEN the credential prompt for enabling an outbound rule
- WHEN the user cancels it
- THEN the rule stays inactive

#### Scenario: No screen lock, no prompt
- GIVEN a device with no secure screen lock
- WHEN the user enables an outbound rule
- THEN the rule becomes active without a prompt

#### Scenario: Rules without outbound actions never prompt
- GIVEN a rule whose actions are dismiss and alarm only
- WHEN the user saves or enables it
- THEN no credential prompt is shown

#### Scenario: Editing an armed rule without new destinations does not prompt
- GIVEN an armed rule that sends to webhook A
- WHEN the user changes its conditions and saves
- THEN no credential prompt is shown

#### Scenario: Adding a destination to an armed rule prompts
- GIVEN an armed rule that sends to webhook A
- WHEN the user adds an action sending to webhook B and saves
- THEN the credential prompt is shown before the rule is saved

#### Scenario: Changing a live rule’s webhook template prompts
- GIVEN an armed rule whose webhook template includes a destination topic or chat ID
- WHEN the user changes the template and saves the rule
- THEN the change follows the credential gate and the rule is marked for review when saved

#### Scenario: Changing a live rule’s ntfy topic prompts
- GIVEN an armed rule that sends to ntfy
- WHEN the user changes its topic or `base_url`, from any preset, and saves
- THEN the change follows the credential gate and the rule is marked for review when saved

#### Scenario: Importing rules does not prompt, going live does
- GIVEN a rule file with a `SEND_WEBHOOK` rule
- WHEN the user imports it
- THEN the rule is saved in dry run without a prompt
- AND taking it out of dry run asks for the device credential

### Requirement: Credential gate on webhook edits
When an existing webhook’s URL, headers, query parameters or authentication change, the system SHALL require the screen lock if any armed rule uses that webhook in an enabled action and the device has a secure screen lock. The system SHALL read the stored webhook and rules before saving the edit. A failed read blocks the save. Creating a webhook, changing only its name or method, or editing a webhook with no qualifying rule requires no credential prompt.

An approved edit, or one made on a device with no secure screen lock, SHALL mark every affected rule pending review before saving. Any local-network permission request follows credential approval and retains the approved edit and affected rules. A denied credential leaves the saved webhook and review state as they were and keeps the editor’s unsaved changes.

#### Scenario: Editing a live webhook prompts before asking for local-network permission
- GIVEN an existing webhook used by two armed rules on a device with a screen lock
- WHEN the user changes its URL to a local address and saves
- THEN the screen lock prompt appears first
- AND after credential approval, the local-network permission flow resumes and the save marks both rules pending review

#### Scenario: Cancelling the credential prompt keeps the existing destination
- GIVEN an edit to the authentication of a webhook used by an armed rule
- WHEN the user cancels the device credential prompt
- THEN the stored authentication stays as it was and the editor keeps the unsaved changes

#### Scenario: A dry-run rule does not require the credential
- GIVEN a webhook used only by dry-run or inactive rules, or by disabled actions
- WHEN the user changes its URL and saves
- THEN the system saves without a credential prompt or a new review mark

### Requirement: Credential gate on backup restore
The system SHALL ask for the device credential before restoring a backup, when the device has a secure screen lock. A restore replaces every rule, so it can arm outbound rules in one step.

#### Scenario: Restore asks for the screen lock
- GIVEN a device with a screen lock
- WHEN the user starts a backup restore
- THEN the credential prompt is shown before any data is replaced

### Requirement: Ongoing forwarding indicator
The system SHALL show an ongoing "Forwarding active" notification while at least one armed outbound rule exists, and SHALL post nothing on that channel when none exists. The notification uses its own channel at minimum importance (no sound, no status bar icon), states the number of armed outbound rules and the number of sends today, and opens the Rules tab when tapped. It SHALL be re-posted after each send, so a swiped-away indicator comes back, and removed when the last armed outbound rule is disabled, put in dry run, loses its outbound action, or is deleted.

The daily count uses the device’s local calendar date and counts each accepted webhook enqueue or successful broadcast send once. Delivery retries do not add to the count. While the process is running, the indicator refreshes when the device reports a date, clock or time-zone change.

#### Scenario: No outbound rule, no notification
- GIVEN no armed outbound rule
- WHEN the app runs and notifications are processed
- THEN no forwarding notification is posted

#### Scenario: Indicator appears when an outbound rule is armed
- GIVEN no armed outbound rule
- WHEN the user enables a rule with a `SEND_WEBHOOK` action
- THEN the forwarding notification shows "1 rule"

#### Scenario: Swiped indicator comes back on the next send
- GIVEN an armed outbound rule and the user swiped the indicator away
- WHEN the rule sends a notification
- THEN the indicator is posted again with the updated send count

#### Scenario: The indicator refreshes after midnight
- GIVEN a visible indicator showing sends recorded today
- WHEN the local date changes at midnight while the process is running
- THEN the indicator shows the count for the new date without waiting for another send

#### Scenario: Last outbound rule off removes the indicator
- GIVEN exactly one armed outbound rule and a visible indicator
- WHEN the user disables that rule
- THEN the indicator is removed

### Requirement: Review alert for new outbound rules
The system SHALL mark a rule as pending review when a change arms it as an outbound rule or adds an outbound destination to it, before saving the change, and SHALL keep that mark on the device only (never in rule exports or backups). On the first send of a pending-review rule the system SHALL post a one-off alert naming the rule, the number of sends and the destination ("'<rule>' forwarded data from 1 notification to <destination>. Review"), and the Home screen SHALL show review banners for up to two pending rules that still exist, with a link to Rules when there are more. Opening the rule (details or editor) clears the mark; deleting the rule removes it. Duplicating an armed outbound rule confirms the copy in a snackbar and stays on the original rule so the copy remains pending until explicitly opened.

Tapping the review alert clears the review and opens the rule’s details after setup is complete. If those details are already on screen, they stay on screen without adding a duplicate entry. A blocked alert stays eligible for a later send while the rule is pending.

#### Scenario: First send of a new outbound rule alerts the owner
- GIVEN an outbound rule armed today and never opened since
- WHEN it sends its first notification
- THEN a review alert names the rule and its destination
- AND the Home screen shows a review banner for the rule

#### Scenario: A new review is visible on return to Home
- GIVEN a Home screen the user left open on another tab
- WHEN a rule becomes pending review and the user returns to Home
- THEN the list shows the review banner at the top, without scrolling

#### Scenario: Opening the rule clears the review
- GIVEN a pending-review rule with a Home banner
- WHEN the user opens the rule
- THEN the banner disappears and no further review alerts are posted for it

#### Scenario: Tapping the review alert while already viewing the rule
- GIVEN a pending review alert for the rule whose details are already open
- WHEN the owner taps the alert
- THEN the pending review clears and the current details remain open

### Requirement: Blocked safeguard channel warning
The system SHALL show an in-app warning on the Rules screen while at least one armed outbound rule exists and the app's notifications or the forwarding channel are blocked, because the owner would not see the indicator or the review alert.

#### Scenario: Blocked channel shows a warning
- GIVEN an armed outbound rule
- AND the forwarding channel blocked in system settings
- WHEN the user opens the Rules screen
- THEN a warning explains that forwarding happens without a visible indicator and links to the channel settings

### Requirement: Existing users keep working
The system SHALL NOT prompt for the credential or mark rules as pending review for outbound rules that existed before this feature. When the forwarding indicator first appears for such a user, the app SHALL show a one-time in-app explainer on the Rules screen.

#### Scenario: Upgrading keeps webhook rules running
- GIVEN a user upgrading with an active webhook rule
- WHEN the app starts after the update
- THEN the rule keeps sending without a prompt
- AND the rule is not pending review
- AND the Rules screen shows the indicator explainer once
