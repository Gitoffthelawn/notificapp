package dev.gaferneira.notificapp.features.notificationdetail.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.designsystem.component.NotificappCard
import dev.gaferneira.notificapp.core.designsystem.component.StatusPill
import dev.gaferneira.notificapp.core.designsystem.component.StatusPillTone
import dev.gaferneira.notificapp.core.designsystem.theme.NotificappTheme
import dev.gaferneira.notificapp.core.ui.mapping.ui
import dev.gaferneira.notificapp.domain.model.ActionOutcome
import dev.gaferneira.notificapp.domain.model.ActionType
import dev.gaferneira.notificapp.features.notificationdetail.contract.NotificationDetailContract.ActionResultChip
import dev.gaferneira.notificapp.features.notificationdetail.contract.NotificationDetailContract.OutcomeSummary
import dev.gaferneira.notificapp.features.notificationdetail.ui.NotificationDetailTestTags

/**
 * The answer first: one sentence about what the rules did, and one chip per action type that really ran. When no rule
 * ran, [onCreateRule] (non-null) adds the primary "Create rule from this notification" button.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun OutcomeSummaryCard(outcome: OutcomeSummary, modifier: Modifier = Modifier, onCreateRule: (() -> Unit)? = null) {
    val tokens = NotificappTheme.tokens
    NotificappCard(modifier = modifier.testTag(NotificationDetailTestTags.OUTCOME_SUMMARY)) {
        Text(
            text = outcome.summaryText(),
            style = MaterialTheme.typography.titleMedium,
            color = tokens.colors.textPrimary,
            modifier = Modifier.semantics { heading() },
        )
        if (outcome.actions.isNotEmpty()) {
            FlowRow(
                modifier = Modifier
                    .padding(top = tokens.spacing.md)
                    .testTag(NotificationDetailTestTags.ACTION_CHIPS),
                horizontalArrangement = Arrangement.spacedBy(tokens.spacing.sm),
                verticalArrangement = Arrangement.spacedBy(tokens.spacing.sm),
            ) {
                outcome.actions.forEach { ActionChip(it) }
            }
        }
        if (outcome.openNotificationRequested) {
            Text(
                text = stringResource(R.string.open_notification_history_note),
                modifier = Modifier.padding(top = tokens.spacing.sm),
                style = MaterialTheme.typography.bodySmall,
                color = tokens.colors.textSecondary,
            )
        }
        if (onCreateRule != null) {
            Button(
                onClick = onCreateRule,
                modifier = Modifier
                    .padding(top = tokens.spacing.md)
                    .heightIn(min = tokens.sizes.minTouchTarget)
                    .testTag(NotificationDetailTestTags.CREATE_RULE_BUTTON),
            ) {
                Text(stringResource(R.string.notification_detail_create_rule_from_notification))
            }
        }
    }
}

@Composable
private fun OutcomeSummary.summaryText(): String = when {
    dryRunCount in 1 until handledCount ->
        pluralStringResource(R.plurals.notification_detail_summary_handled_dry_run, handledCount, handledCount, dryRunCount)
    dryRunCount > 0 -> pluralStringResource(R.plurals.notification_detail_summary_dry_run_only, dryRunCount, dryRunCount)
    handledCount > 0 -> pluralStringResource(R.plurals.notification_detail_summary_handled, handledCount, handledCount)
    else -> stringResource(R.string.notification_detail_summary_none)
}

/** "Dismiss" with a check when it worked; "Dismiss, Failed" in red when it did not. Icon and words, never color alone. */
@Composable
private fun ActionChip(chip: ActionResultChip, modifier: Modifier = Modifier) {
    val label = actionName(chip.type, chip.appName)
    val outcomeRes = chip.outcome.labelRes(chip.type)
    val full = stringResource(R.string.notification_detail_action_with_outcome, label, stringResource(outcomeRes))
    StatusPill(
        icon = chip.outcome.icon(),
        text = if (outcomeRes == R.string.notification_detail_outcome_success) label else full,
        tone = when (chip.outcome) {
            ActionOutcome.SUCCESS -> StatusPillTone.Positive
            ActionOutcome.FAILED -> StatusPillTone.Error
            ActionOutcome.SKIPPED, ActionOutcome.SUPPRESSED -> StatusPillTone.Neutral
        },
        modifier = modifier.clearAndSetSemantics { contentDescription = full },
    )
}

/** The action's name, naming the chosen app for Open an app. */
@Composable
internal fun actionName(type: ActionType, appName: String?): String = appName?.let { stringResource(R.string.open_app_action_name, it) } ?: stringResource(type.ui().labelRes)
