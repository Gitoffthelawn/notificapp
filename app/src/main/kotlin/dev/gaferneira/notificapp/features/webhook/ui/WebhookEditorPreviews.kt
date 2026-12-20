package dev.gaferneira.notificapp.features.webhook.ui

import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.designsystem.theme.NotificappTheme
import dev.gaferneira.notificapp.core.ui.UiText
import dev.gaferneira.notificapp.domain.model.WebhookTestResult
import dev.gaferneira.notificapp.features.webhook.contract.WebhookEditorContract.AuthTypeUi
import dev.gaferneira.notificapp.features.webhook.contract.WebhookEditorContract.UiState
import kotlinx.collections.immutable.persistentListOf

@Composable
private fun EditorPreviewContent(uiState: UiState, testResult: WebhookTestResult? = null) {
    NotificappTheme {
        WebhookEditorScreenContent(uiState = uiState, onEvent = {}, onBackClick = {}, testResult = testResult)
    }
}

private val filledState = UiState(
    id = "preview",
    name = "Home Assistant",
    url = "http://homeassistant.local:8123/api/webhook/abc",
    headerRows = persistentListOf("X-Custom" to "value"),
    queryParamRows = persistentListOf("source" to "notificapp"),
    authType = AuthTypeUi.API_KEY_HEADER,
    authValue = "secret",
)

@Preview(name = "Light", showBackground = true)
@Preview(name = "Dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Preview(name = "Large font", showBackground = true, fontScale = 1.6f)
@Composable
private fun WebhookEditorFilledPreview() = EditorPreviewContent(filledState, WebhookTestResult.Success(200))

@Preview(name = "Light", showBackground = true)
@Preview(name = "Dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun WebhookEditorNewPreview() = EditorPreviewContent(UiState())

@Preview(name = "Light", showBackground = true)
@Preview(name = "Dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Preview(name = "Large font", showBackground = true, fontScale = 1.6f)
@Composable
private fun WebhookEditorErrorsPreview() = EditorPreviewContent(
    filledState.copy(
        errors = persistentListOf(
            UiText.StringResource(R.string.webhook_validation_duplicate_headers, arrayOf("X-Custom")),
            UiText.StringResource(R.string.webhook_validation_header_collides_auth, arrayOf("X-API-Key")),
        ),
    ),
    WebhookTestResult.NetworkError,
)

@Preview(name = "Light", showBackground = true)
@Preview(name = "Dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun WebhookEditorLoadingPreview() = EditorPreviewContent(UiState(id = "preview", isLoading = true))
