package dev.gaferneira.notificapp.core.notification.action

import dev.gaferneira.notificapp.domain.model.ActionOutcome
import dev.gaferneira.notificapp.domain.model.ExtractedFields
import dev.gaferneira.notificapp.domain.model.Notification
import dev.gaferneira.notificapp.domain.model.Rule
import dev.gaferneira.notificapp.domain.model.RuleAction

/** An outcome with the [dev.gaferneira.notificapp.domain.model.ActionResultReason] code to record with it. */
data class ExplainedOutcome(val outcome: ActionOutcome, val reason: String? = null)

/** An executor whose outcome alone does not say what happened. */
interface ExplainingActionExecutor : RuleAwareActionExecutor {
    override suspend fun execute(notification: Notification, action: RuleAction, extractedFields: ExtractedFields, rule: Rule?): ActionOutcome = explain(notification, action, rule).outcome

    suspend fun explain(notification: Notification, action: RuleAction, rule: Rule?): ExplainedOutcome
}
