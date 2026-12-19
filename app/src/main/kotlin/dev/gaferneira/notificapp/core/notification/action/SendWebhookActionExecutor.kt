package dev.gaferneira.notificapp.core.notification.action

import dev.gaferneira.notificapp.domain.action.ActionExecutor
import dev.gaferneira.notificapp.domain.model.ActionOutcome
import dev.gaferneira.notificapp.domain.model.ExtractedFields
import dev.gaferneira.notificapp.domain.model.Notification
import dev.gaferneira.notificapp.domain.model.RuleAction
import dev.gaferneira.notificapp.domain.model.WebhookDelivery
import dev.gaferneira.notificapp.domain.model.getWebhookId
import dev.gaferneira.notificapp.domain.repository.WebhookRepository
import timber.log.Timber
import javax.inject.Inject

/**
 * Executes [dev.gaferneira.notificapp.domain.model.ActionType.SEND_WEBHOOK] by building the
 * configured payload and handing it off to [WebhookDeliveryEnqueuer] for reliable, async
 * delivery.
 *
 * A returned [ActionOutcome.SUCCESS] means "accepted for delivery", not "delivered" - the actual
 * send happens later on a WorkManager worker; the webhook's tri-state delivery indicator (Rule
 * Editor UI) reports the real outcome.
 */
class SendWebhookActionExecutor @Inject constructor(
    private val payloadBuilder: WebhookPayloadBuilder,
    private val deliveryEnqueuer: WebhookDeliveryEnqueuer,
    private val webhookRepository: WebhookRepository,
) : ActionExecutor {

    override suspend fun execute(
        notification: Notification,
        action: RuleAction,
        extractedFields: ExtractedFields,
    ): ActionOutcome {
        val webhookId = action.getWebhookId() ?: return ActionOutcome.SKIPPED

        // An imported webhook has no credentials until the user finishes its setup: never send to it.
        return if (webhookRepository.getWebhook(webhookId).getOrNull()?.needsSetup == true) {
            Timber.w("Skipping send_webhook action ${action.id}: webhook $webhookId still needs setup")
            ActionOutcome.SKIPPED
        } else {
            val payload = payloadBuilder.build(notification, action, extractedFields)
            if (deliveryEnqueuer.enqueue(WebhookDelivery(webhookId = webhookId, payload = payload)).isSuccess) {
                ActionOutcome.SUCCESS
            } else {
                ActionOutcome.FAILED
            }
        }
    }
}
