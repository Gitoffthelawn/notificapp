package dev.gaferneira.notificapp.features.webhook.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.designsystem.component.NotificappCard
import dev.gaferneira.notificapp.core.designsystem.component.SectionHeader
import dev.gaferneira.notificapp.core.designsystem.component.StatusPill
import dev.gaferneira.notificapp.core.designsystem.component.StatusPillTone
import dev.gaferneira.notificapp.core.designsystem.theme.NotificappTheme
import dev.gaferneira.notificapp.core.designsystem.theme.tokens
import dev.gaferneira.notificapp.core.ui.UiText
import dev.gaferneira.notificapp.domain.model.WebhookTestResult
import dev.gaferneira.notificapp.features.webhook.contract.WebhookEditorContract.HttpMethodUi
import dev.gaferneira.notificapp.features.webhook.contract.WebhookEditorContract.UiEvent
import dev.gaferneira.notificapp.features.webhook.contract.WebhookEditorContract.UiState
import kotlinx.collections.immutable.ImmutableList

/** "Endpoint": name, URL and HTTP method. */
@Composable
internal fun EndpointSection(uiState: UiState, onEvent: (UiEvent) -> Unit, modifier: Modifier = Modifier) {
    val spacing = NotificappTheme.tokens.spacing
    var isMethodSheetVisible by remember { mutableStateOf(false) }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(spacing.headerGap)) {
        SectionHeader(
            title = stringResource(R.string.webhook_editor_endpoint_title),
            subtitle = stringResource(R.string.webhook_editor_endpoint_subtitle),
        )
        NotificappCard {
            Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                WebhookField(
                    value = uiState.name,
                    onValueChange = { onEvent(UiEvent.OnNameChanged(it)) },
                    label = stringResource(R.string.webhook_editor_name),
                )
                WebhookField(
                    value = uiState.url,
                    onValueChange = { onEvent(UiEvent.OnUrlChanged(it)) },
                    label = stringResource(R.string.webhook_editor_url),
                    keyboardType = KeyboardType.Uri,
                )
                WebhookSelectorRow(
                    label = stringResource(R.string.webhook_editor_method),
                    value = uiState.method.name,
                    onClick = { isMethodSheetVisible = true },
                )
            }
        }
    }

    if (isMethodSheetVisible) {
        WebhookChoiceSheet(
            title = stringResource(R.string.webhook_editor_method),
            options = HttpMethodUi.entries,
            selected = uiState.method,
            optionLabel = { it.name },
            optionIcon = { it.icon() },
            onSelect = {
                onEvent(UiEvent.OnMethodChanged(it))
                isMethodSheetVisible = false
            },
            onDismiss = { isMethodSheetVisible = false },
        )
    }
}

/** "Test": sends one sample payload and keeps the latest outcome visible as a status pill. */
@Composable
internal fun TestSection(
    isSending: Boolean,
    testResult: WebhookTestResult?,
    onSendTest: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = NotificappTheme.tokens.spacing
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(spacing.headerGap)) {
        SectionHeader(
            title = stringResource(R.string.webhook_editor_test_title),
            subtitle = stringResource(R.string.webhook_editor_test_subtitle),
        )
        NotificappCard {
            Column(verticalArrangement = Arrangement.spacedBy(spacing.md)) {
                OutlinedButton(
                    onClick = onSendTest,
                    enabled = !isSending,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = NotificappTheme.tokens.sizes.minTouchTarget)
                        .testTag(WebhookTestTags.SEND_TEST),
                ) {
                    Text(
                        stringResource(
                            if (isSending) R.string.webhook_editor_test_sending else R.string.webhook_editor_test_action,
                        ),
                    )
                }
                if (testResult != null) TestResultPill(result = testResult)
            }
        }
    }
}

@Composable
private fun TestResultPill(result: WebhookTestResult, modifier: Modifier = Modifier) {
    val isSuccess = result is WebhookTestResult.Success
    StatusPill(
        icon = if (isSuccess) Icons.Outlined.CheckCircle else Icons.Outlined.ErrorOutline,
        text = result.message(LocalContext.current),
        tone = if (isSuccess) StatusPillTone.Positive else StatusPillTone.Error,
        modifier = modifier.testTag(WebhookTestTags.TEST_RESULT),
    )
}

/** Validation problems, listed in one card above the save action. */
@Composable
internal fun ValidationErrorsCard(errors: ImmutableList<UiText>, modifier: Modifier = Modifier) {
    val tokens = NotificappTheme.tokens
    NotificappCard(modifier = modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(tokens.spacing.sm)) {
            errors.forEach { error ->
                Row(horizontalArrangement = Arrangement.spacedBy(tokens.spacing.sm)) {
                    Icon(
                        imageVector = Icons.Outlined.ErrorOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(top = tokens.spacing.xxs),
                    )
                    Text(
                        text = error.asString(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

/** Primary action: saves (or updates) the webhook. */
@Composable
internal fun SaveButton(isSaving: Boolean, onSave: () -> Unit, modifier: Modifier = Modifier) {
    Button(
        onClick = onSave,
        enabled = !isSaving,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = NotificappTheme.tokens.sizes.minTouchTarget)
            .testTag(WebhookTestTags.SAVE),
    ) {
        Text(stringResource(if (isSaving) R.string.webhook_editor_saving else R.string.webhook_editor_save))
    }
}

private fun HttpMethodUi.icon(): ImageVector = when (this) {
    HttpMethodUi.GET -> Icons.Outlined.Download
    HttpMethodUi.POST -> Icons.Outlined.Upload
    HttpMethodUi.PUT -> Icons.Outlined.Edit
    HttpMethodUi.PATCH -> Icons.Outlined.Build
    HttpMethodUi.DELETE -> Icons.Outlined.DeleteOutline
}
