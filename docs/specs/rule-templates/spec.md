# rule-templates Specification

## Purpose

Defines the rule template gallery: browsing curated starter rules, filtering by category, and opening one in the editor.

## Requirements

### Requirement: Template gallery
The gallery SHALL show a title, a one-line subtitle explaining that nothing is saved until Save, a single-select category chip row ("All" first, then each category in catalog order) that stays fixed above the list, and one card per template showing its category, name and description. A pinned "Create rule from scratch" action SHALL stay at the bottom. Selecting a chip filters the list to that category; "All" clears the filter.

#### Scenario: Category filter
- GIVEN the gallery with "All" selected
- WHEN the user selects the "Finance" chip
- THEN only Finance templates are listed and the chip is shown selected

### Requirement: Relevance and status
Templates SHALL be ordered by local relevance (see "Rule Templates" in `docs/capabilities.md`): a card whose template would have matched recent notifications shows "Matches N of your recent notifications"; a template the user already added shows "Added" and sinks to the end.

### Requirement: Opening a template
Tapping a card SHALL open the rule editor pre-populated and unsaved; "Create rule from scratch" SHALL open a blank editor. The gallery stays on the back stack: backing out of (or saving from) the editor returns to the gallery, and its back arrow returns to the previous screen.

#### Scenario: Template selected
- WHEN the user taps a template card
- THEN the editor opens with that template's content and nothing is persisted until Save

#### Scenario: Delivery updates starter template
- **WHEN** the user opens Delivery updates from the Deliveries category
- **THEN** the editor opens with tracking-number extraction and a Quick actions action with Share followed by Copy
- **AND** both buttons reference the extracted tracking number

#### Scenario: Hold until 5 PM starter template
- **WHEN** a notification from the rule's apps arrives before 17:00
- **THEN** it is snoozed until 17:00 the same day
- **AND** a notification that arrives at 17:00 or later is delivered normally instead of being held until the next day

#### Scenario: Send to another app starter templates
- **WHEN** the user opens Send to Tasker or MacroDroid, Push to my other devices with ntfy, or Send to Home Assistant from Alerts
- **THEN** the rule starts in dry run with the corresponding broadcast preset and no source apps chosen
- **AND** the ntfy template has a fresh topic each time it opens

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
