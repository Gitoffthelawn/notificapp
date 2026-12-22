package dev.gaferneira.notificapp.core.designsystem.component

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.style.Style
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.designsystem.theme.NotificappTheme
import dev.gaferneira.notificapp.core.designsystem.theme.tokens

private val advisoryInfoStyle = Style { background(tokens.colorScheme.primaryContainer) }
private val advisoryWarningStyle = Style { background(tokens.colors.warningContainer) }

@Composable
fun AdvisoryCard(
    modifier: Modifier = Modifier,
    icon: ImageVector,
    title: String? = null,
    message: String,
    actionLabel: String? = null,
    tone: AdvisoryTone = AdvisoryTone.Neutral,
    onAction: (() -> Unit)? = null,
    actionModifier: Modifier = Modifier,
) {
    val tokens = NotificappTheme.tokens
    val style = when (tone) {
        AdvisoryTone.Neutral -> Style
        AdvisoryTone.Info -> advisoryInfoStyle
        AdvisoryTone.Warning -> advisoryWarningStyle
    }
    val contentColor = when (tone) {
        AdvisoryTone.Neutral -> tokens.colors.textSecondary
        AdvisoryTone.Info -> tokens.colorScheme.onPrimaryContainer
        AdvisoryTone.Warning -> tokens.colors.onWarningContainer
    }
    NotificappCard(modifier = modifier, style = style) {
        Row(
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(tokens.spacing.md),
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = if (tone == AdvisoryTone.Neutral) tokens.colors.accent else contentColor)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(tokens.spacing.xxs)) {
                if (title != null) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        color = if (tone == AdvisoryTone.Neutral) tokens.colors.textPrimary else contentColor,
                    )
                }
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = contentColor,
                )
            }
        }
        if (actionLabel != null && onAction != null) {
            TextButton(
                onClick = onAction,
                modifier = actionModifier.align(Alignment.End).heightIn(min = tokens.sizes.minTouchTarget),
            ) {
                Text(actionLabel, color = if (tone == AdvisoryTone.Neutral) Color.Unspecified else contentColor)
            }
        }
    }
}

@Preview
@Preview(uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun AdvisoryCardPreview() {
    NotificappTheme {
        AdvisoryCard(
            icon = Icons.Outlined.Warning,
            title = stringResource(R.string.outbound_review_card_title, "Order updates"),
            message = stringResource(R.string.outbound_review_card_message, "example.com"),
            actionLabel = stringResource(R.string.outbound_review_card_action),
            onAction = {},
        )
    }
}
