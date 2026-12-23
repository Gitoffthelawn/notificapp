package dev.gaferneira.notificapp.domain.model

/**
 * Domain model representing a captured notification.
 *
 * @property id Unique identifier (usually packageName + notificationId + timestamp)
 * @property packageName Package name of the app that posted the notification
 * @property appName Display name of the app
 * @property title Notification title
 * @property content Notification content/body text
 * @property rawContent Full raw text representation of the notification
 * @property timestamp When the notification was received
 * @property isProcessed Whether this notification has been processed by rules
 * @property appliedRulesCount Number of rules that have been applied to this notification
 * @property outcome What the rules did with it (handled / dry run only / failed); only filled by the paged
 *   inbox queries, [NotificationOutcome.None] elsewhere
 * @property utcOffsetMinutes Device zone offset from UTC, in minutes, at [timestamp] (capture time). Lets
 *   local-time logic (time-of-day/day-of-week conditions, insights) use the wall clock the user
 *   actually experienced, even after the device zone changes. Rows captured before it was stored restore as `0`.
 * @property actionButtons Captured button labels and semantic types in notification action order
 * @property conversationId The app's own id for the conversation, when it declares one. In memory only:
 *   null on anything read back from storage
 */
data class Notification(
    val id: String,
    val packageName: String,
    val appName: String,
    val title: String?,
    val content: String?,
    val rawContent: String,
    val timestamp: Long,
    val isProcessed: Boolean = false,
    val appliedRulesCount: Int = 0,
    val sbnKey: String? = null,
    val utcOffsetMinutes: Int,
    val outcome: NotificationOutcome = NotificationOutcome.None,
    val actionButtons: List<NotificationButton> = emptyList(),
    val conversationId: ConversationId? = null,
) {
    val app = AppInfo(packageName, appName)

    /**
     * Whether the free-text fields were scrubbed by a rule's delete-raw-content-after-extraction
     * option (see `NotificationDao.redactContent`): raw content and buttons empty, content and title null.
     */
    val isContentRedacted: Boolean
        get() = rawContent.isEmpty() && content == null && title == null && actionButtons.isEmpty()
}
