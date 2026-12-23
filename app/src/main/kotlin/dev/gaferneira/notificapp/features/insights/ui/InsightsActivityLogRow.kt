package dev.gaferneira.notificapp.features.insights.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.designsystem.component.IconBadge
import dev.gaferneira.notificapp.core.designsystem.theme.NotificappTheme

/** The entry to the activity log: the run-by-run detail behind the dashboard's totals. */
@Composable
internal fun InsightsActivityLogRow(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val tokens = NotificappTheme.tokens
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(tokens.radius.card),
        color = tokens.colors.card,
        border = BorderStroke(tokens.border.hairline, tokens.colors.hairline),
    ) {
        Row(
            modifier = Modifier
                .heightIn(min = tokens.sizes.minTouchTarget)
                .padding(tokens.spacing.md),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(tokens.spacing.md),
        ) {
            IconBadge(icon = Icons.Outlined.History)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.activity_log_title),
                    style = MaterialTheme.typography.titleSmall,
                    color = tokens.colors.textPrimary,
                )
                Text(
                    text = stringResource(R.string.insights_activity_log_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.colors.textSecondary,
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = tokens.colors.textSecondary,
            )
        }
    }
}
