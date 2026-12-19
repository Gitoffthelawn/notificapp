package dev.gaferneira.notificapp.features.notificationdetail.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Science
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.designsystem.component.GroupedListCard
import dev.gaferneira.notificapp.core.designsystem.component.SectionHeader
import dev.gaferneira.notificapp.core.designsystem.component.StatusPill
import dev.gaferneira.notificapp.core.designsystem.component.StatusPillTone
import dev.gaferneira.notificapp.core.designsystem.theme.NotificappTheme
import dev.gaferneira.notificapp.core.ui.mapping.ui
import dev.gaferneira.notificapp.domain.model.ActionOutcome
import dev.gaferneira.notificapp.features.notificationdetail.contract.NotificationDetailContract.ExecutionWithDetails
import dev.gaferneira.notificapp.features.notificationdetail.contract.NotificationDetailContract.TriggeredActionDisplay
import dev.gaferneira.notificapp.features.notificationdetail.ui.NotificationDetailTestTags

/** The rules that ran on this notification: name, status and what their actions did. Tap one to see why it ran. */
@Composable
internal fun RulesRanSection(
    executions: List<ExecutionWithDetails>,
    onOpenTrace: (ruleId: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = NotificappTheme.tokens
    Column(
        modifier = modifier.testTag(NotificationDetailTestTags.RULES_RAN),
        verticalArrangement = Arrangement.spacedBy(tokens.spacing.headerGap),
    ) {
        SectionHeader(title = stringResource(R.string.notification_detail_ran_title))
        GroupedListCard(items = executions) { details ->
            RanRow(details = details, onOpenTrace = { details.ruleId?.let(onOpenTrace) })
        }
    }
}

private enum class RanStatus { RAN, DRY_RUN, FAILED, DELETED }

private fun ExecutionWithDetails.status(): RanStatus = when {
    isRuleDeleted -> RanStatus.DELETED
    !execution.wasDryRun && triggeredActions.any { it.outcome == ActionOutcome.FAILED } -> RanStatus.FAILED
    execution.wasDryRun -> RanStatus.DRY_RUN
    else -> RanStatus.RAN
}

@Composable
private fun RanRow(details: ExecutionWithDetails, onOpenTrace: () -> Unit) {
    val tokens = NotificappTheme.tokens
    val clickLabel = stringResource(R.string.notification_detail_ran_row_label, details.ruleName)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (details.isRuleDeleted) Modifier else Modifier.clickable(onClickLabel = clickLabel, role = Role.Button, onClick = onOpenTrace))
            .heightIn(min = tokens.sizes.minTouchTarget)
            .padding(tokens.spacing.cardPadding)
            .testTag(NotificationDetailTestTags.RULE_RAN_ROW),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(tokens.spacing.md),
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(tokens.spacing.xs)) {
            Text(
                text = details.ruleName,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                fontStyle = if (details.isRuleDeleted) FontStyle.Italic else null,
                color = if (details.isRuleDeleted) tokens.colors.textSecondary else tokens.colors.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (details.isRuleDeleted) {
                Text(
                    text = stringResource(R.string.notification_detail_deleted_rule_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.colors.textSecondary,
                )
            }
            ActionIcons(details.triggeredActions)
        }
        RanStatusPill(details.status())
        if (!details.isRuleDeleted) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = tokens.colors.textSecondary,
                modifier = Modifier.size(tokens.sizes.iconSmall),
            )
        }
    }
}

@Composable
private fun RanStatusPill(status: RanStatus) {
    val (icon: ImageVector, textRes: Int, tone: StatusPillTone) = when (status) {
        RanStatus.RAN -> Triple(Icons.Filled.Check, R.string.notification_detail_status_ran, StatusPillTone.Positive)
        RanStatus.DRY_RUN -> Triple(Icons.Filled.Science, R.string.notification_detail_status_dry_run, StatusPillTone.Warning)
        RanStatus.FAILED -> Triple(Icons.Filled.Error, R.string.notification_detail_status_failed, StatusPillTone.Error)
        RanStatus.DELETED -> Triple(Icons.Filled.Delete, R.string.notification_detail_status_deleted, StatusPillTone.Neutral)
    }
    StatusPill(icon = icon, text = stringResource(textRes), tone = tone)
}

/** One small icon per action, tinted by how it went; the words are in the content description. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ActionIcons(actions: List<TriggeredActionDisplay>) {
    val tokens = NotificappTheme.tokens
    FlowRow(horizontalArrangement = Arrangement.spacedBy(tokens.spacing.sm), verticalArrangement = Arrangement.spacedBy(tokens.spacing.xs)) {
        actions.forEach { action ->
            val ui = action.type.ui()
            val label = stringResource(ui.labelRes)
            val description = action.outcome
                ?.let { stringResource(R.string.notification_detail_action_with_outcome, label, stringResource(if (action.type == dev.gaferneira.notificapp.domain.model.ActionType.SEND_WEBHOOK && it == ActionOutcome.SUCCESS) R.string.notification_detail_outcome_accepted else it.labelRes())) }
                ?: label
            Icon(
                imageVector = ui.icon,
                contentDescription = null,
                tint = action.outcome.tint(),
                modifier = Modifier
                    .size(tokens.sizes.iconSmall)
                    .semantics { contentDescription = description },
            )
        }
    }
}
