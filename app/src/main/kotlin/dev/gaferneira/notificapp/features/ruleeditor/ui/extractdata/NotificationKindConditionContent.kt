package dev.gaferneira.notificapp.features.ruleeditor.ui.extractdata

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.designsystem.component.QuickFilterChip
import dev.gaferneira.notificapp.core.designsystem.theme.NotificappTheme
import dev.gaferneira.notificapp.core.ui.text.displayName
import dev.gaferneira.notificapp.domain.model.Notification
import dev.gaferneira.notificapp.domain.model.NotificationKind

/**
 * Body of the "Kind of notification" condition family: one toggle chip per kind, a line saying the
 * app decides it, and the kind the [sample] notification declared, when there is a sample.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun NotificationKindModeContent(
    selectedKinds: Set<NotificationKind>,
    sample: Notification?,
    onKindToggled: (NotificationKind) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = NotificappTheme.tokens
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(tokens.spacing.sm)) {
        Text(
            text = stringResource(R.string.matching_logic_kind_title),
            style = MaterialTheme.typography.titleSmall,
            color = tokens.colors.textPrimary,
        )
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(tokens.spacing.sm),
        ) {
            NotificationKind.entries.forEach { kind ->
                QuickFilterChip(
                    label = kind.displayName(),
                    selected = kind in selectedKinds,
                    onClick = { onKindToggled(kind) },
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(tokens.spacing.sm)) {
            Icon(
                imageVector = Icons.Default.Warning,
                contentDescription = null,
                tint = tokens.colors.textSecondary,
                modifier = Modifier.size(tokens.sizes.iconSmall),
            )
            Text(
                text = stringResource(R.string.matching_logic_kind_helper),
                style = MaterialTheme.typography.bodySmall,
                color = tokens.colors.textSecondary,
            )
        }
        if (sample != null) {
            val kind = sample.kind
            Text(
                text = if (kind == null) {
                    stringResource(R.string.matching_logic_kind_sample_unknown)
                } else {
                    stringResource(R.string.matching_logic_kind_sample, kind.displayName())
                },
                style = MaterialTheme.typography.bodyMedium,
                color = tokens.colors.textSecondary,
            )
        }
    }
}

@Composable
private fun NotificationKindModePreviewContent() {
    NotificappTheme {
        NotificationKindModeContent(
            selectedKinds = setOf(NotificationKind.MESSAGE, NotificationKind.CALL),
            sample = Notification(
                id = "preview",
                packageName = "com.example.chat",
                appName = "Chat",
                title = "Alex",
                content = "See you soon",
                rawContent = "Alex: See you soon",
                timestamp = 0,
                utcOffsetMinutes = 0,
                category = "msg",
            ),
            onKindToggled = {},
            modifier = Modifier.padding(NotificappTheme.tokens.spacing.lg),
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun NotificationKindModePreview() = NotificationKindModePreviewContent()

@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun NotificationKindModeDarkPreview() = NotificationKindModePreviewContent()
