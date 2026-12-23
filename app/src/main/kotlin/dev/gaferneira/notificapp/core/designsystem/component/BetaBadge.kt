package dev.gaferneira.notificapp.core.designsystem.component

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import dev.gaferneira.notificapp.core.designsystem.theme.NotificappTheme

/**
 * Small badge marking an action type as BETA: inherently fragile / best-effort, and exempt from
 * the starter-template coverage guarantee (see `domain.model.BETA_ACTION_TYPES`). Shown in the
 * action-type picker and on the type-scoped config sheet's header for any beta action.
 */
@Composable
fun BetaBadge(modifier: Modifier = Modifier) {
    val tokens = NotificappTheme.tokens
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(tokens.spacing.xs))
            .background(tokens.colorScheme.secondaryContainer)
            .padding(horizontal = tokens.spacing.sm - tokens.spacing.xxs, vertical = tokens.spacing.xxs),
    ) {
        Text(
            text = "BETA", // i18n-ignore: non-translatable badge token
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false,
            color = tokens.colorScheme.onSecondaryContainer,
        )
    }
}

@Composable
private fun BetaBadgePreviewContent() {
    NotificappTheme {
        BetaBadge(modifier = Modifier.padding(NotificappTheme.tokens.spacing.lg))
    }
}

@Preview(showBackground = true)
@Composable
private fun BetaBadgePreview() = BetaBadgePreviewContent()

@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun BetaBadgePreviewDark() = BetaBadgePreviewContent()
