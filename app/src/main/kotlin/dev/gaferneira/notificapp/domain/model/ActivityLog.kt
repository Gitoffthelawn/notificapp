package dev.gaferneira.notificapp.domain.model

/**
 * One rule execution as the activity log lists it. Everything is the execution-time snapshot, so a row
 * keeps its meaning after the rule is edited or deleted and after retention removed the notification.
 * It deliberately carries no notification title or text.
 *
 * @property ruleId `null` once the rule was deleted
 * @property notificationId `null` once the notification was removed
 * @property actions Empty when nothing readable was recorded
 */
data class ActivityLogEntry(
    val executionId: String,
    val ruleId: String?,
    val ruleName: String,
    val notificationId: String?,
    val packageName: String,
    val appName: String,
    val createdAt: Long,
    val wasDryRun: Boolean,
    val actions: List<ActionResult>,
)

/**
 * What the activity log shows. The defaults show every live run.
 *
 * @property packageNames Source apps to include; empty means every app
 * @property outcome Only runs where at least one action ended this way
 */
data class ActivityLogFilter(
    val ruleId: String? = null,
    val packageNames: Set<String> = emptySet(),
    val outcome: ActionOutcome? = null,
    val includeDryRun: Boolean = false,
)
