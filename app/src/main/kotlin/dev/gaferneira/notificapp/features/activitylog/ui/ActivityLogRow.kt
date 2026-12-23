package dev.gaferneira.notificapp.features.activitylog.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.designsystem.component.GroupedRowPosition
import dev.gaferneira.notificapp.core.designsystem.component.StatusPill
import dev.gaferneira.notificapp.core.designsystem.component.StatusPillTone
import dev.gaferneira.notificapp.core.designsystem.component.groupedRowBackground
import dev.gaferneira.notificapp.core.designsystem.component.groupedRowBorder
import dev.gaferneira.notificapp.core.designsystem.theme.NotificappTheme
import dev.gaferneira.notificapp.core.ui.app.AppIcon
import dev.gaferneira.notificapp.core.ui.mapping.ui
import dev.gaferneira.notificapp.core.ui.text.actionOutcomeLabelRes
import dev.gaferneira.notificapp.core.ui.text.muteRepeatsActionText
import dev.gaferneira.notificapp.core.ui.text.reasonText
import dev.gaferneira.notificapp.core.ui.text.rememberRowTime
import dev.gaferneira.notificapp.domain.model.ActionOutcome
import dev.gaferneira.notificapp.domain.model.ActionResult
import dev.gaferneira.notificapp.domain.model.ActivityLogEntry

/**
 * One rule run: when, which app and rule, and what happened to each action. Tapping opens its rule
 * check; once the rule or notification is gone the row is plain text that says so.
 */
@Composable
internal fun ActivityLogRow(
    entry: ActivityLogEntry,
    muteWindow: (actionId: String) -> Int?,
    position: GroupedRowPosition,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = NotificappTheme.tokens
    val canOpen = entry.ruleId != null && entry.notificationId != null
    val interaction = if (canOpen) {
        Modifier.clickable(onClickLabel = stringResource(R.string.activity_log_open), role = Role.Button, onClick = onClick)
    } else {
        Modifier.semantics(mergeDescendants = true) {}
    }
    val appName = entry.appName.ifBlank { entry.packageName }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .groupedRowBackground(position)
            .then(interaction)
            .groupedRowBorder(position)
            .heightIn(min = tokens.sizes.minTouchTarget)
            .padding(tokens.spacing.cardPadding),
        horizontalArrangement = Arrangement.spacedBy(tokens.spacing.md),
    ) {
        AppIcon(packageName = entry.packageName, appName = appName, size = tokens.sizes.iconBadgeSmall)
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(tokens.spacing.xs)) {
            Row(horizontalArrangement = Arrangement.spacedBy(tokens.spacing.sm)) {
                Text(
                    text = entry.ruleName,
                    style = MaterialTheme.typography.titleSmall,
                    color = tokens.colors.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = rememberRowTime(entry.createdAt),
                    style = MaterialTheme.typography.labelMedium,
                    color = tokens.colors.textMuted,
                )
            }
            Text(text = appName, style = MaterialTheme.typography.bodySmall, color = tokens.colors.textSecondary)
            if (entry.wasDryRun) {
                StatusPill(icon = Icons.Outlined.Science, text = stringResource(R.string.activity_log_test_mode), tone = StatusPillTone.Warning)
            }
            entry.actions.forEach { ActionLine(result = it, wasDryRun = entry.wasDryRun, muteWindowMinutes = muteWindow(it.actionId)) }
            if (entry.actions.isEmpty()) {
                Text(
                    text = stringResource(R.string.activity_log_run_no_details),
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.colors.textSecondary,
                )
            }
            if (!canOpen) {
                Text(
                    text = stringResource(if (entry.ruleId == null) R.string.activity_log_rule_deleted else R.string.activity_log_notification_deleted),
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.colors.textMuted,
                )
            }
        }
    }
}

/**
 * "Action · reason", or "Action · outcome" without a reason. A reason on a finished or dropped action
 * explains it on its own, so the outcome is then only the glyph and its spoken description.
 */
@Composable
private fun ActionLine(result: ActionResult, wasDryRun: Boolean, muteWindowMinutes: Int?) {
    val tokens = NotificappTheme.tokens
    val outcome = result.outcome
    val label = stringResource(
        outcome?.let { actionOutcomeLabelRes(it, result.type) }
            ?: if (wasDryRun) R.string.rule_trace_action_would_run else R.string.activity_log_action_no_details,
    )
    val reason = result.reason?.let { reasonText(it) }
    val reasonExplains = reason != null && (outcome == ActionOutcome.SUCCESS || outcome == ActionOutcome.SUPPRESSED)
    val detail = if (reasonExplains) reason.orEmpty() else listOfNotNull(label, reason).joinToString(" · ")
    val name = muteRepeatsActionText(muteWindowMinutes) ?: stringResource(result.type.ui().labelRes)
    val glyph = outcomeGlyph(outcome)
    Row(horizontalArrangement = Arrangement.spacedBy(tokens.spacing.xs), verticalAlignment = Alignment.Top) {
        Icon(
            imageVector = glyph.icon,
            contentDescription = label.takeIf { reasonExplains },
            tint = glyph.tint,
            modifier = Modifier.size(tokens.sizes.iconSmall),
        )
        Text(
            text = stringResource(R.string.activity_log_action_line, name, detail),
            style = MaterialTheme.typography.bodySmall,
            color = tokens.colors.textPrimary,
            modifier = Modifier.weight(1f),
        )
    }
}

private data class OutcomeGlyph(val icon: ImageVector, val tint: Color)

/** A different shape per outcome, so it never rests on colour alone. */
@Composable
private fun outcomeGlyph(outcome: ActionOutcome?): OutcomeGlyph {
    val tokens = NotificappTheme.tokens
    return when (outcome) {
        ActionOutcome.SUCCESS -> OutcomeGlyph(Icons.Filled.Check, tokens.colors.success)
        ActionOutcome.FAILED -> OutcomeGlyph(Icons.Filled.Close, tokens.colorScheme.error)
        ActionOutcome.SKIPPED -> OutcomeGlyph(Icons.Filled.Remove, tokens.colors.warning)
        ActionOutcome.SUPPRESSED -> OutcomeGlyph(Icons.Filled.Block, tokens.colors.textMuted)
        null -> OutcomeGlyph(Icons.AutoMirrored.Outlined.HelpOutline, tokens.colors.textMuted)
    }
}
