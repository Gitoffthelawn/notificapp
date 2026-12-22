package dev.gaferneira.notificapp.core.notification.action

import dev.gaferneira.notificapp.domain.action.ActionExecutor
import dev.gaferneira.notificapp.domain.model.ActionOutcome
import dev.gaferneira.notificapp.domain.model.ExtractedFields
import dev.gaferneira.notificapp.domain.model.Notification
import dev.gaferneira.notificapp.domain.model.Rule
import dev.gaferneira.notificapp.domain.model.RuleAction

/** An executor that also needs the rule responsible for the action, when known. */
interface RuleAwareActionExecutor : ActionExecutor {
    override suspend fun execute(notification: Notification, action: RuleAction, extractedFields: ExtractedFields): ActionOutcome = execute(notification, action, extractedFields, rule = null)

    suspend fun execute(notification: Notification, action: RuleAction, extractedFields: ExtractedFields, rule: Rule?): ActionOutcome
}
