package dev.gaferneira.notificapp.core.notification.action

import dev.gaferneira.notificapp.core.notification.outbound.OnOutboundSentUseCase
import dev.gaferneira.notificapp.domain.model.ActionOutcome
import dev.gaferneira.notificapp.domain.model.ExtractedFields
import dev.gaferneira.notificapp.domain.model.Notification
import dev.gaferneira.notificapp.domain.model.Rule
import dev.gaferneira.notificapp.domain.model.RuleAction
import dev.gaferneira.notificapp.domain.model.Webhook
import dev.gaferneira.notificapp.domain.model.WebhookDelivery
import dev.gaferneira.notificapp.domain.model.getWebhookId
import dev.gaferneira.notificapp.domain.repository.WebhookRepository
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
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
    private val onOutboundSent: OnOutboundSentUseCase,
) : RuleAwareActionExecutor {

    override suspend fun execute(
        notification: Notification,
        action: RuleAction,
        extractedFields: ExtractedFields,
        rule: Rule?,
    ): ActionOutcome {
        val webhookId = action.getWebhookId() ?: return ActionOutcome.SKIPPED

        val webhook = webhookRepository.getWebhook(webhookId).getOrNull()
        // An imported webhook has no credentials until the user finishes its setup: never send to it.
        return if (webhook?.needsSetup == true) {
            Timber.w("Skipping send_webhook action ${action.id}: webhook $webhookId still needs setup")
            ActionOutcome.SKIPPED
        } else {
            val payload = payloadBuilder.build(notification, action, extractedFields)
            if (deliveryEnqueuer.enqueue(WebhookDelivery(webhookId = webhookId, payload = payload)).isSuccess) {
                onOutboundSent(rule, webhook?.destinationLabel())
                ActionOutcome.SUCCESS
            } else {
                ActionOutcome.FAILED
            }
        }
    }

    private fun Webhook.destinationLabel(): String? = name.takeIf { it.isNotBlank() } ?: url.toHttpUrlOrNull()?.host
}
