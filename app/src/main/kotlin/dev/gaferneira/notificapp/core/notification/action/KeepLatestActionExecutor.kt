package dev.gaferneira.notificapp.core.notification.action

import dev.gaferneira.notificapp.domain.model.ActionOutcome
import dev.gaferneira.notificapp.domain.model.ActionResultReason
import dev.gaferneira.notificapp.domain.model.KeepLatestScope
import dev.gaferneira.notificapp.domain.model.Notification
import dev.gaferneira.notificapp.domain.model.Rule
import dev.gaferneira.notificapp.domain.model.RuleAction
import dev.gaferneira.notificapp.domain.model.getKeepLatestScope
import dev.gaferneira.notificapp.domain.repository.RuleExecutionRepository
import timber.log.Timber
import javax.inject.Inject

/**
 * Executes [dev.gaferneira.notificapp.domain.model.ActionType.KEEP_LATEST]: dismisses the older notifications
 * in the shade that are in the action's [KeepLatestScope] and that this same rule already matched in a live
 * run. The new notification is never touched.
 *
 * The new notification's execution is only saved after its actions ran, so the lookup sees earlier matches
 * only, and an older post never dismisses a newer one.
 */
class KeepLatestActionExecutor @Inject constructor(
    private val controllerHolder: SystemNotificationControllerHolder,
    private val executionRepository: RuleExecutionRepository,
) : ExplainingActionExecutor {

    override suspend fun explain(notification: Notification, action: RuleAction, rule: Rule?): ExplainedOutcome {
        val controller = controllerHolder.get()
        val sbnKey = notification.sbnKey
        return when {
            controller == null -> skipped(notification, "listener not connected")
            sbnKey == null -> skipped(notification, "no SBN key")
            rule == null -> skipped(notification, "no rule")
            else -> {
                val live = controller.liveNotifications(notification.packageName)
                if (live == null) {
                    skipped(notification, "the active notifications are unknown")
                } else {
                    val older = olderInScope(live, notification, sbnKey, action.getKeepLatestScope())
                    dismiss(controller, older, rule.id, notification.packageName)
                }
            }
        }
    }

    private fun olderInScope(
        live: List<LiveNotification>,
        notification: Notification,
        sbnKey: String,
        scope: KeepLatestScope,
    ): List<String> {
        val conversation = notification.conversationKey()
        return live
            .filter { it.sbnKey != sbnKey && it.isOlderThan(notification.timestamp, sbnKey) }
            .filter { it.isClearable && !it.isGroupSummary }
            .filter { scope == KeepLatestScope.APP || (conversation.isKnown && it.conversation == conversation) }
            .map { it.sbnKey }
    }

    /** At the same instant the keys decide, so two notifications can never dismiss each other. */
    private fun LiveNotification.isOlderThan(timestamp: Long, otherKey: String): Boolean = postTime < timestamp || (postTime == timestamp && sbnKey < otherKey)

    private suspend fun dismiss(controller: SystemNotificationController, older: List<String>, ruleId: String, packageName: String): ExplainedOutcome {
        // Nothing older in the shade, so the history is not asked.
        val matched = if (older.isEmpty()) {
            Result.success(emptySet())
        } else {
            executionRepository.keysMatchedByRule(ruleId, packageName, older)
        }
        return matched.fold(
            onSuccess = { keys ->
                keys.forEach(controller::cancel)
                val reason = if (keys.isEmpty()) ActionResultReason.NOTHING_OLDER else ActionResultReason.OLDER_DISMISSED
                ExplainedOutcome(ActionOutcome.SUCCESS, reason)
            },
            onFailure = { ExplainedOutcome(ActionOutcome.FAILED) },
        )
    }

    private fun skipped(notification: Notification, why: String): ExplainedOutcome {
        Timber.w("Cannot keep only the latest for notification ${notification.id}: $why")
        return ExplainedOutcome(ActionOutcome.SKIPPED)
    }
}
