# rule-templates Specification

## Purpose

Defines the rule template gallery: browsing, searching and filtering curated starter rules, and opening one in the editor.

## Requirements

### Requirement: Template gallery
The gallery SHALL show a title and, fixed above the list, a search field and two chip rows. The goal row is single-select: "All" first, then Quiet, Attention, Track and Share. The topic row is in alphabetical order of the translated labels and lists only the topics present in the selected goal, has no "All" chip, allows one selection, and tapping the selected topic clears it. Choosing a goal that lacks the selected topic clears the topic. The list starts with a one-line subtitle explaining that nothing is saved until Save (it scrolls away), followed by one card per template showing its topic, name and description. A pinned "Create rule from scratch" action SHALL stay at the bottom. Every template has exactly one goal and one topic.

#### Scenario: Goal and topic filters
- GIVEN the gallery with "All" selected
- WHEN the user selects the "Track" goal and then the "Finance" topic
- THEN only templates with that goal and topic are listed and both chips are shown selected

### Requirement: Search
Search SHALL be case-insensitive: every whitespace-separated word of the query must appear in the template's name, description, topic label or search keywords, all in the app language. It combines with both chip rows and keeps the ranked order, and the query survives a late ranking result. With no results the gallery SHALL show the "nothing matches" state, whose action clears the query and both filters.

#### Scenario: Search with no results
- GIVEN a query no template matches
- WHEN the user taps the clear action
- THEN the query and filters are reset and every template is listed

### Requirement: Relevance and status
Templates SHALL be ordered by local relevance (see "Rule Templates" in `docs/capabilities.md`): a card whose template would have matched recent notifications shows "Matches N of your recent notifications"; a template the user already added shows "Added" and sinks to the end. A template that never looks at the notification (no conditions, or only day/time ones) shows no match count.

### Requirement: Opening a template
Tapping a card SHALL open the rule editor pre-populated and unsaved; "Create rule from scratch" SHALL open a blank editor. The gallery stays on the back stack: backing out of (or saving from) the editor returns to the gallery, and its back arrow returns to the previous screen.

#### Scenario: Template selected
- WHEN the user taps a template card
- THEN the editor opens with that template's content and nothing is persisted until Save

#### Scenario: Delivery updates starter template
- **WHEN** the user opens Delivery updates from the Deliveries topic
- **THEN** the editor opens with tracking-number extraction and a Quick actions action with Share followed by Copy
- **AND** both buttons reference the extracted tracking number

#### Scenario: Hold until 5 PM starter template
- **WHEN** a notification from the rule's apps arrives before 17:00
- **THEN** it is snoozed until 17:00 the same day
- **AND** a notification that arrives at 17:00 or later is delivered normally instead of being held until the next day

#### Scenario: Send to another app starter templates
- **WHEN** the user opens Send to Tasker or MacroDroid, Push to my other devices with ntfy, or Send to Home Assistant from the Automation topic
- **THEN** the rule starts in dry run with the corresponding broadcast preset and no source apps chosen
- **AND** the ntfy template has a fresh topic each time it opens

### Requirement: Templates that need apps chosen
"Alert once per chat" and "Quiet work chat after hours" ship without source apps and SHALL NOT be saved until the user includes at least one app, even though the last one has time conditions. All apps and "all apps except" do not count. The editor shows the issue in the When section. The requirement applies to the draft opened from the template, not to later edits of the saved rule.

#### Scenario: Saving a chat template without apps
- **WHEN** the user opens Quiet work chat after hours and saves without choosing an app
- **THEN** nothing is saved and the editor asks to choose the apps

### Requirement: Only the latest update template
"Only the latest update" (Deliveries, Quiet goal) SHALL have no conditions, one `KEEP_LATEST` action with the `app` scope, start live, and require the user to choose apps.

#### Scenario: Saving without apps
- **WHEN** the user opens the template and tries to save without choosing apps
- **THEN** nothing is saved and the editor asks to choose them

### Requirement: Mute starter templates
The Mute templates SHALL use the Mute notification action, start live (not dry run) and belong to the Quiet goal. Alert once per chat (Messages) mutes only repeats within 10 minutes. Silence chats at night (Messages, 22:00 to 07:00) applies to every monitored app and matches only notifications whose app declares them as messages, so it needs no app choice. It and Quiet work chat after hours (Work, 18:00 to 09:00 and all weekend) mute every match, with both ends of the range included. Silence likes and follows (Social) mutes every notification whose title or content reports a like or reaction on the user's post, photo, video, reel, story or comment, a new follower or follow suggestions, in English or Spanish; private messages and ordinary wording such as "I like it" SHALL NOT match.

#### Scenario: Night template across midnight
- **WHEN** messages arrive at 23:59, 00:00 and 07:00
- **THEN** all three are muted, and one at 07:01 is not

#### Scenario: Private message is not a social reaction
- **WHEN** a message reads "Would you like to come over?"
- **THEN** Silence likes and follows does not match it

### Requirement: Per-use template values
A template MAY contain the template-only marker `{{template.random_id}}` in an action's config. Opening the template SHALL replace every occurrence with one fresh value (`notificapp-` followed by 32 hex characters from a secure random source), so two rules created from the same template never share it. Any other `{{template.…}}` marker SHALL make the template fail to open. Delivery tokens (`{{title}}`, `{{field.<id>}}`…) are left for delivery.

#### Scenario: Two rules from the forward template
- GIVEN the "Forward to another device" template
- WHEN the user opens it twice and saves both rules
- THEN each rule's Send webhook payload carries a different ntfy topic

### Requirement: Template webhooks
A template MAY list webhooks its Send webhook actions use. They SHALL be created only on Save, for actions still pointing at the template's webhook (the user did not pick another one): a local webhook with the same URL and method is reused (a "needs setup" one is not reused for a template webhook that is ready to deliver, since it would never send), otherwise the template's webhook is created. A template webhook with no credentials, headers or query parameters SHALL be created ready to deliver; one with any of those SHALL be created as "needs setup". If this fails, nothing is saved and the save error is shown.

#### Scenario: Saving the forward template twice
- GIVEN no webhook for `https://ntfy.sh` exists
- WHEN the user saves a rule from the "Forward to another device" template, then a second one
- THEN one `ntfy.sh` webhook exists, ready to deliver, and both rules use it
