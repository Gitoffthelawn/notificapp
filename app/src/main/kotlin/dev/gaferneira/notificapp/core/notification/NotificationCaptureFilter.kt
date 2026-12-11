package dev.gaferneira.notificapp.core.notification

/**
 * Decides, before normalization, whether a posted notification is captured at all. Pure (reads only
 * [RawNotificationData]) so the decision is unit-tested on the JVM; the listener applies it.
 *
 * **Group summaries are never captured.** Messaging apps (WhatsApp, ...) post each message as a grouped child plus a
 * group summary repeating its text, so the summary adds nothing to capture. Acting on it also breaks snoozing: when a
 * rule snoozes the group's only child, Android snoozes the summary with it, untracked by `SnoozeReleaseTracker`. At
 * the release Android re-posts the summary first; processed as a new match it would be snoozed again, taking the
 * whole group (the child included) with it at every checkpoint. Left alone, the summary simply shows again.
 * See `docs/specs/action-execution/spec.md`.
 */
object NotificationCaptureFilter {
    fun shouldCapture(raw: RawNotificationData): Boolean = !raw.isGroupSummary
}
