package dev.gaferneira.notificapp.core.ui.security

import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.ui.UiText
import dev.gaferneira.notificapp.domain.model.Rule
import dev.gaferneira.notificapp.domain.model.WEBHOOK_REF_KEY
import dev.gaferneira.notificapp.domain.model.getWebhookId
import dev.gaferneira.notificapp.domain.model.isOutbound
import dev.gaferneira.notificapp.domain.repository.WebhookRepository
import java.net.URI
import javax.inject.Inject

class OutboundDestinationLabel @Inject constructor(private val webhooks: WebhookRepository) {
    suspend operator fun invoke(rule: Rule): UiText {
        val destinations = rule.actions.filter { it.isEnabled && it.type.isOutbound }
            .distinctBy { it.getWebhookId() ?: it.config[WEBHOOK_REF_KEY] }
        if (destinations.size > 1) {
            return UiText.StringResource(R.string.outbound_destination_count, arrayOf(destinations.size))
        }
        val webhook = destinations.singleOrNull()?.getWebhookId()?.let { webhooks.getWebhook(it).getOrNull() }
        val label = webhook?.name?.takeIf { it.isNotBlank() }
            ?: webhook?.url?.let { runCatching { URI(it).host }.getOrNull() }
        return label?.let(UiText::DynamicString) ?: UiText.StringResource(R.string.outbound_destination_unknown)
    }
}
