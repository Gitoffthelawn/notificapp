package dev.gaferneira.notificapp.features.activitylog.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.designsystem.component.QuickFilterChip
import dev.gaferneira.notificapp.core.designsystem.theme.NotificappTheme
import dev.gaferneira.notificapp.domain.model.ActionOutcome
import dev.gaferneira.notificapp.features.activitylog.contract.ActivityLogContract.UiEvent
import dev.gaferneira.notificapp.features.activitylog.contract.ActivityLogContract.UiState

private val resultOptions: List<ActionOutcome?> = listOf(null) + ActionOutcome.entries

@StringRes
private fun ActionOutcome?.filterLabelRes(): Int = when (this) {
    null -> R.string.status_all
    ActionOutcome.SUCCESS -> R.string.rule_trace_action_success
    ActionOutcome.FAILED -> R.string.rule_trace_action_failed
    ActionOutcome.SKIPPED -> R.string.rule_trace_action_skipped
    ActionOutcome.SUPPRESSED -> R.string.rule_trace_action_suppressed
}

/** The result chips (single choice) followed by one removable chip per other active filter. */
@Composable
internal fun ActivityLogChips(uiState: UiState, onEvent: (UiEvent) -> Unit, modifier: Modifier = Modifier) {
    val tokens = NotificappTheme.tokens
    val filter = uiState.filter
    LazyRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(tokens.spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items(items = resultOptions, key = { "result_${it?.name}" }) { outcome ->
            QuickFilterChip(
                label = stringResource(outcome.filterLabelRes()),
                selected = filter.outcome == outcome,
                onClick = { onEvent(UiEvent.OnResultChange(outcome)) },
                role = Role.RadioButton,
            )
        }
        filter.ruleId?.let { ruleId ->
            item(key = "rule") {
                val name = uiState.rules.firstOrNull { it.id == ruleId }?.name
                RemovableChip(
                    label = name?.let { stringResource(R.string.activity_log_chip_rule, it) } ?: stringResource(R.string.activity_log_filter_rule),
                    onRemove = { onEvent(UiEvent.OnRuleChange(null)) },
                )
            }
        }
        items(items = filter.packageNames.sorted(), key = { "app_$it" }) { packageName ->
            RemovableChip(
                label = uiState.apps.firstOrNull { it.packageName == packageName }?.name ?: packageName,
                onRemove = { onEvent(UiEvent.OnAppToggle(packageName)) },
            )
        }
        if (filter.includeDryRun) {
            item(key = "dry_run") {
                RemovableChip(
                    label = stringResource(R.string.activity_log_chip_dry_run),
                    onRemove = { onEvent(UiEvent.OnDryRunChange(false)) },
                )
            }
        }
    }
}

@Composable
private fun RemovableChip(label: String, onRemove: () -> Unit) {
    val removeDescription = stringResource(R.string.rules_filter_chip_remove_cd, label)
    QuickFilterChip(
        label = label,
        selected = true,
        onClick = onRemove,
        modifier = Modifier.semantics { contentDescription = removeDescription },
        showDismissIcon = true,
        role = Role.Button,
    )
}
