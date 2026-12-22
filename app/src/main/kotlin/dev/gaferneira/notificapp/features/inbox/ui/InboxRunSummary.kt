package dev.gaferneira.notificapp.features.inbox.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.designsystem.component.GroupedRowPosition
import dev.gaferneira.notificapp.core.designsystem.component.groupedRowBackground
import dev.gaferneira.notificapp.core.designsystem.component.groupedRowBorder
import dev.gaferneira.notificapp.core.designsystem.component.selectableListRow
import dev.gaferneira.notificapp.core.designsystem.theme.NotificappTheme
import dev.gaferneira.notificapp.core.ui.app.AppIcon
import dev.gaferneira.notificapp.core.ui.text.rememberRowTime
import dev.gaferneira.notificapp.features.inbox.contract.NotificationItem

/**
 * One run of [count] consecutive notifications from the same app: app icon | app name and time span /
 * "N notifications · latest title" | expand or collapse chevron. Tapping toggles the run in place; a long press
 * starts multi-select with the whole run. While selecting ([selected] != null) the chevron becomes a checkbox
 * (checked when every row of the run is selected) and a tap toggles the run's selection instead.
 */
@Composable
internal fun RunSummaryRow(
    latest: NotificationItem,
    earliest: NotificationItem,
    count: Int,
    expanded: Boolean,
    position: GroupedRowPosition,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    selected: Boolean? = null,
) {
    val tokens = NotificappTheme.tokens
    val countLabel = pluralStringResource(R.plurals.inbox_run_count, count, count)
    val preview = latest.title.orEmpty().ifBlank { latest.content.orEmpty() }
    val secondary = if (preview.isBlank()) countLabel else stringResource(R.string.inbox_run_count_and_preview, countLabel, preview)
    val latestTime = rememberRowTime(latest.timestamp)
    val earliestTime = rememberRowTime(earliest.timestamp)
    val time = if (earliestTime == latestTime) latestTime else stringResource(R.string.inbox_run_time_span, earliestTime, latestTime)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .groupedRowBackground(position)
            .background(if (selected == true) tokens.iconBadgeContainerSubtle else Color.Transparent)
            .selectableListRow(selected = selected, onClick = onClick, onLongClick = onLongClick)
            .groupedRowBorder(position)
            .heightIn(min = tokens.sizes.minTouchTarget + tokens.spacing.xl)
            .padding(horizontal = tokens.spacing.cardPadding, vertical = tokens.spacing.md),
        horizontalArrangement = Arrangement.spacedBy(tokens.spacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppIcon(packageName = latest.appPackageName, appName = latest.appName, size = tokens.sizes.iconBadge)
        Column(modifier = Modifier.weight(1f)) {
            Row(horizontalArrangement = Arrangement.spacedBy(tokens.spacing.sm), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = latest.appName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = tokens.colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(text = time, style = MaterialTheme.typography.labelMedium, color = tokens.colors.textMuted, maxLines = 1)
            }
            Text(
                text = if (expanded) stringResource(R.string.inbox_run_show_less, countLabel) else secondary,
                style = MaterialTheme.typography.bodySmall,
                color = tokens.colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (selected != null) {
            Checkbox(checked = selected, onCheckedChange = null)
        } else {
            Icon(
                imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                contentDescription = null,
                tint = tokens.colors.textMuted,
                modifier = Modifier.size(tokens.sizes.iconSmall),
            )
        }
    }
}
