@file:Suppress("MatchingDeclarationName") // the row composable shares its file with the small position enum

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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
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
import dev.gaferneira.notificapp.features.inbox.contract.InboxOutcome
import dev.gaferneira.notificapp.features.inbox.contract.NotificationItem

/**
 * @param selected null in normal mode; otherwise multi-select is on and the row shows a checkbox (replacing
 * the outcome indicator) and, when true, a tint.
 *
 * One notification, compact (about 72dp): app icon | title and time / "App · preview" | outcome
 * indicator. Rows of the same day are drawn as one grouped card: [position] picks the corners, and
 * the shared edges become an inset hairline divider. Every text line is single-line so long titles
 * or large font scales never grow the row without bound.
 */
@Composable
internal fun InboxRow(
    notification: NotificationItem,
    position: GroupedRowPosition,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    selected: Boolean? = null,
) {
    val tokens = NotificappTheme.tokens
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
        AppIcon(packageName = notification.appPackageName, appName = notification.appName, size = tokens.sizes.iconBadge)
        InboxRowText(notification = notification, modifier = Modifier.weight(1f))
        if (selected != null) Checkbox(checked = selected, onCheckedChange = null) else OutcomeIndicator(outcome = notification.outcome)
    }
}

@Composable
private fun InboxRowText(notification: NotificationItem, modifier: Modifier = Modifier) {
    val tokens = NotificappTheme.tokens
    val secondary = notification.content?.takeIf { it.isNotBlank() }
        ?.let { stringResource(R.string.inbox_row_app_and_preview, notification.appName, it) }
        ?: notification.appName
    Column(modifier = modifier) {
        Row(horizontalArrangement = Arrangement.spacedBy(tokens.spacing.sm), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = notification.title.orEmpty().ifBlank { notification.appName },
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = tokens.colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = rememberRowTime(notification.timestamp),
                style = MaterialTheme.typography.labelMedium,
                color = tokens.colors.textMuted,
                maxLines = 1,
            )
        }
        Text(
            text = secondary,
            style = MaterialTheme.typography.bodySmall,
            color = tokens.colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Trailing status of a row: handled (green check, "N rules"), dry run only (amber flask), failed
 * (red alert). A notification no rule touched shows nothing: that is the normal, quiet state.
 * Icon and label always travel together so the state never relies on color alone.
 */
@Composable
private fun OutcomeIndicator(outcome: InboxOutcome, modifier: Modifier = Modifier) {
    val tokens = NotificappTheme.tokens
    val (icon, color, label) = when (outcome) {
        InboxOutcome.NotHandled -> return
        is InboxOutcome.Handled -> Triple(
            Icons.Filled.CheckCircle,
            tokens.colors.success,
            if (outcome.ruleCount > 0) {
                pluralStringResource(R.plurals.inbox_outcome_rules, outcome.ruleCount, outcome.ruleCount)
            } else {
                stringResource(R.string.inbox_outcome_handled)
            },
        )
        InboxOutcome.DryRunOnly -> Triple(Icons.Outlined.Science, tokens.colors.warning, stringResource(R.string.inbox_outcome_dry_run))
        InboxOutcome.Failed -> Triple(Icons.Outlined.ErrorOutline, tokens.colorScheme.error, stringResource(R.string.inbox_outcome_failed))
    }
    OutcomeLabel(icon = icon, label = label, color = color, modifier = modifier)
}

@Composable
private fun OutcomeLabel(icon: ImageVector, label: String, color: Color, modifier: Modifier = Modifier) {
    val tokens = NotificappTheme.tokens
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(tokens.spacing.xs),
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = color, modifier = Modifier.size(tokens.sizes.iconSmall))
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = color, maxLines = 1)
    }
}
