package dev.gaferneira.notificapp.features.webhook.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.designsystem.theme.NotificappTheme
import dev.gaferneira.notificapp.core.ui.UiText
import dev.gaferneira.notificapp.domain.model.Webhook
import dev.gaferneira.notificapp.domain.model.WebhookDeliveryStatus
import dev.gaferneira.notificapp.features.webhook.contract.WebhookListContract.UiState
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf

private const val MINUTE_MS = 60_000L

@Composable
private fun ListPreviewContent(uiState: UiState) {
    NotificappTheme {
        WebhookListScreenContent(uiState = uiState, onEvent = {}, onBackClick = {})
    }
}

private val queuedWebhook = Webhook(
    id = "queued",
    name = "Home Assistant",
    url = "http://homeassistant.local:8123/api/webhook/abc",
    lastDeliveryStatus = WebhookDeliveryStatus.UNREACHABLE,
    lastDeliveryAt = System.currentTimeMillis() - 5 * MINUTE_MS,
)

private val populatedState = UiState(
    webhooks = persistentListOf(
        Webhook(
            name = "Slack",
            url = "https://hooks.slack.com/services/xxx",
            lastDeliveryStatus = WebhookDeliveryStatus.DELIVERED,
            lastDeliveryAt = System.currentTimeMillis() - 5 * MINUTE_MS,
        ),
        queuedWebhook,
        Webhook(
            name = "Broken endpoint",
            url = "https://example.com/hook",
            lastDeliveryStatus = WebhookDeliveryStatus.CONFIG_ERROR,
            lastDeliveryAt = System.currentTimeMillis() - 24 * 60 * MINUTE_MS,
        ),
        Webhook(name = "Imported", url = "https://example.com/imported", needsSetup = true),
        Webhook(name = "Never used", url = "https://example.com/unused"),
    ),
    isLoading = false,
    queuedCounts = persistentMapOf(queuedWebhook.id to 3),
)

@Preview(name = "Light", showBackground = true)
@Preview(name = "Dark", showBackground = true, uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Preview(name = "Large font", showBackground = true, fontScale = 1.6f)
@Composable
private fun WebhookListPopulatedPreview() = ListPreviewContent(populatedState)

@Preview(name = "Light", showBackground = true)
@Preview(name = "Dark", showBackground = true, uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Preview(name = "Large font", showBackground = true, fontScale = 1.6f)
@Composable
private fun WebhookListEmptyPreview() = ListPreviewContent(UiState(isLoading = false))

@Preview(name = "Light", showBackground = true)
@Preview(name = "Dark", showBackground = true, uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun WebhookListErrorPreview() = ListPreviewContent(UiState(isLoading = false, error = UiText.StringResource(R.string.webhook_list_error_title)))

@Preview(name = "Light", showBackground = true)
@Preview(name = "Dark", showBackground = true, uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun WebhookListDeleteDialogPreview() = ListPreviewContent(populatedState.copy(pendingDeleteId = queuedWebhook.id))
