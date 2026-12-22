package dev.gaferneira.notificapp.core.ui.security

import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.notification.action.BroadcastTargetLookup
import dev.gaferneira.notificapp.core.ui.UiText
import dev.gaferneira.notificapp.domain.model.ActionType
import dev.gaferneira.notificapp.domain.model.Rule
import dev.gaferneira.notificapp.domain.model.WEBHOOK_REF_KEY
import dev.gaferneira.notificapp.domain.model.broadcastDestination
import dev.gaferneira.notificapp.domain.model.getBroadcastPackage
import dev.gaferneira.notificapp.domain.model.getWebhookId
import dev.gaferneira.notificapp.domain.model.isOutbound
import dev.gaferneira.notificapp.domain.repository.WebhookRepository
import java.net.URI
import javax.inject.Inject

class OutboundDestinationLabel @Inject constructor(
    private val webhooks: WebhookRepository,
    private val broadcastTargets: BroadcastTargetLookup,
) {
    suspend operator fun invoke(rule: Rule): UiText {
        val destinations = rule.actions.filter { it.isEnabled && it.type.isOutbound }
            .distinctBy {
                if (it.type == ActionType.SEND_BROADCAST) it.broadcastDestination() else "webhook:${it.getWebhookId() ?: it.config[WEBHOOK_REF_KEY]}"
            }
        val action = destinations.singleOrNull()
        return when {
            destinations.size > 1 -> UiText.StringResource(R.string.outbound_destination_count, arrayOf(destinations.size))
            action?.type == ActionType.SEND_BROADCAST -> broadcastLabel(action.getBroadcastPackage())
            else -> webhookLabel(action?.getWebhookId())
        }
    }

    private fun broadcastLabel(packageName: String?): UiText {
        if (packageName == null) return UiText.StringResource(R.string.outbound_destination_broadcast_implicit)
        val label = runCatching { broadcastTargets.appLabel(packageName) }.getOrNull()
        return UiText.DynamicString(label ?: packageName)
    }

    private suspend fun webhookLabel(webhookId: String?): UiText {
        val webhook = webhookId?.let { webhooks.getWebhook(it).getOrNull() }
        val label = webhook?.name?.takeIf { it.isNotBlank() }
            ?: webhook?.url?.let { runCatching { URI(it).host }.getOrNull() }
        return label?.let(UiText::DynamicString) ?: UiText.StringResource(R.string.outbound_destination_unknown)
    }
}
