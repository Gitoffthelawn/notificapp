package dev.gaferneira.notificapp.core.ui.rule

import android.content.res.Configuration
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.designsystem.theme.NotificappTheme
import dev.gaferneira.notificapp.core.rulesharing.ExportedWebhook

/**
 * Confirmation shown before exporting rules whose file includes [webhooks]: URLs travel as-is (they can
 * embed tokens), auth and header values never do. [ntfyTopics] are listed too, since a topic is all it takes to
 * read its messages. [onConfirm] continues the export, [onDismiss] aborts it.
 */
@Composable
fun ExportWebhooksDialog(
    webhooks: List<ExportedWebhook>,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    ntfyTopics: List<String> = emptyList(),
) {
    val tokens = NotificappTheme.tokens
    AlertDialog(
        modifier = modifier,
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (webhooks.isEmpty()) R.string.export_ntfy_topics_title else R.string.export_webhooks_title)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                if (webhooks.isNotEmpty()) WebhooksSection(webhooks)
                if (webhooks.isNotEmpty() && ntfyTopics.isNotEmpty()) Spacer(modifier = Modifier.height(tokens.spacing.md))
                if (ntfyTopics.isNotEmpty()) NtfyTopicsSection(ntfyTopics)
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text(stringResource(R.string.export_webhooks_confirm)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.export_webhooks_cancel)) }
        },
    )
}

@Composable
private fun WebhooksSection(webhooks: List<ExportedWebhook>) {
    val tokens = NotificappTheme.tokens
    Text(stringResource(R.string.export_webhooks_intro), style = MaterialTheme.typography.bodyMedium)
    Spacer(modifier = Modifier.height(tokens.spacing.md))
    webhooks.forEach { webhook ->
        Text(webhook.name, style = MaterialTheme.typography.titleSmall)
        Text(
            text = webhook.url,
            style = MaterialTheme.typography.bodySmall,
            color = tokens.colors.textSecondary,
        )
        Spacer(modifier = Modifier.height(tokens.spacing.sm))
    }
    Text(
        text = stringResource(R.string.export_webhooks_url_warning),
        style = MaterialTheme.typography.bodySmall,
        color = tokens.colorScheme.error,
    )
    Spacer(modifier = Modifier.height(tokens.spacing.xs))
    Text(
        text = stringResource(R.string.export_webhooks_secrets_note),
        style = MaterialTheme.typography.bodySmall,
        color = tokens.colors.textSecondary,
    )
}

@Composable
private fun NtfyTopicsSection(topics: List<String>) {
    val tokens = NotificappTheme.tokens
    Text(stringResource(R.string.export_ntfy_topics_intro), style = MaterialTheme.typography.bodyMedium)
    Spacer(modifier = Modifier.height(tokens.spacing.md))
    topics.forEach { topic ->
        Text(topic, style = MaterialTheme.typography.titleSmall)
        Spacer(modifier = Modifier.height(tokens.spacing.sm))
    }
    Text(
        text = stringResource(R.string.export_ntfy_topics_warning),
        style = MaterialTheme.typography.bodySmall,
        color = tokens.colorScheme.error,
    )
}

private val previewWebhooks = listOf(
    ExportedWebhook("Discord alerts", "https://discord.com/api/webhooks/123/abc"),
    ExportedWebhook("Home server", "http://192.168.1.10:8080/hook"),
)

@Preview(showBackground = true)
@Composable
private fun ExportWebhooksDialogPreview() {
    NotificappTheme(darkTheme = false) {
        ExportWebhooksDialog(webhooks = previewWebhooks, ntfyTopics = listOf("k3v9x2m7q1ab"), onConfirm = {}, onDismiss = {})
    }
}

@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun ExportWebhooksDialogPreviewDark() {
    NotificappTheme(darkTheme = true) {
        ExportWebhooksDialog(webhooks = previewWebhooks, ntfyTopics = listOf("k3v9x2m7q1ab"), onConfirm = {}, onDismiss = {})
    }
}
