package dev.gaferneira.notificapp.features.rules.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.designsystem.component.CheckboxRow
import dev.gaferneira.notificapp.core.designsystem.theme.NotificappTheme
import dev.gaferneira.notificapp.domain.model.Rule
import dev.gaferneira.notificapp.domain.model.saveDataFields
import dev.gaferneira.notificapp.features.rules.contract.PendingRuleImport
import dev.gaferneira.notificapp.features.rules.contract.RulesEvent
import dev.gaferneira.notificapp.features.rules.contract.RulesUiState

@Composable
internal fun RulesImportDialogs(
    uiState: RulesUiState,
    onEvent: (RulesEvent) -> Unit,
) {
    val pendingImport = uiState.pendingImport
    if (pendingImport != null && pendingImport.needsSelection) {
        ImportSelectionDialog(
            pending = pendingImport,
            skippedActionCount = uiState.importSkippedActions.size,
            skippedFieldCount = uiState.importSkippedFields.size,
            needsSetupActionCount = uiState.importNeedsSetupActions.size,
            onEvent = onEvent,
        )
    } else {
        uiState.importPreview?.let { preview ->
            ImportPreviewDialog(
                rule = preview,
                skippedActionCount = uiState.importSkippedActions.size,
                skippedFieldCount = uiState.importSkippedFields.size,
                needsSetupActionCount = uiState.importNeedsSetupActions.size,
                webhookCount = uiState.pendingImport?.webhooks?.size ?: 0,
                onConfirm = { onEvent(RulesEvent.OnImportConfirmed) },
                onDismiss = { onEvent(RulesEvent.OnImportCancelled) },
            )
        }
    }

    uiState.importError?.let { error ->
        AlertDialog(
            onDismissRequest = { onEvent(RulesEvent.OnDismissImportError) },
            title = { Text(stringResource(R.string.rules_import_error_title)) },
            text = { Text(error.asString()) },
            confirmButton = {
                TextButton(onClick = { onEvent(RulesEvent.OnDismissImportError) }) {
                    Text(stringResource(R.string.rules_ok))
                }
            },
        )
    }
}

/**
 * Selection step for a file with several rules: every rule starts checked, only the checked ones are imported
 * (with just the webhooks they use).
 */
@Composable
private fun ImportSelectionDialog(
    pending: PendingRuleImport,
    skippedActionCount: Int,
    needsSetupActionCount: Int,
    skippedFieldCount: Int,
    onEvent: (RulesEvent) -> Unit,
) {
    val allSelected = pending.selectedRuleIds.size == pending.rules.size
    AlertDialog(
        onDismissRequest = { onEvent(RulesEvent.OnImportCancelled) },
        title = { Text(stringResource(R.string.rules_import_select_title, pending.rules.size)) },
        text = {
            Column {
                CheckboxRow(
                    label = stringResource(R.string.rules_import_select_all),
                    checked = allSelected,
                    onCheckedChange = { onEvent(RulesEvent.OnImportSelectAllChanged(it)) },
                )
                LazyColumn(modifier = Modifier.weight(1f, fill = false)) {
                    items(items = pending.rules, key = { it.id }) { rule ->
                        CheckboxRow(
                            label = rule.name,
                            checked = rule.id in pending.selectedRuleIds,
                            onCheckedChange = { onEvent(RulesEvent.OnImportRuleToggled(rule.id)) },
                        )
                    }
                }
                Spacer(modifier = Modifier.height(NotificappTheme.tokens.spacing.sm))
                val webhookCount = pending.selectedWebhooks.size
                if (webhookCount > 0) {
                    Text(
                        text = pluralStringResource(R.plurals.rules_import_webhooks_note, webhookCount, webhookCount),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                ImportSkippedNotes(skippedActionCount = skippedActionCount, skippedFieldCount = skippedFieldCount, needsSetupActionCount = needsSetupActionCount)
                Text(
                    text = stringResource(R.string.rules_import_dry_run_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onEvent(RulesEvent.OnImportConfirmed) },
                enabled = pending.selectedRuleIds.isNotEmpty(),
            ) {
                Text(pluralStringResource(R.plurals.rules_import_selected_confirm, pending.selectedRuleIds.size, pending.selectedRuleIds.size))
            }
        },
        dismissButton = {
            TextButton(onClick = { onEvent(RulesEvent.OnImportCancelled) }) {
                Text(stringResource(R.string.rules_cancel))
            }
        },
    )
}

/**
 * Confirmation dialog shown after a rule file/clipboard text decodes successfully, before it's
 * saved. Always mentions dry-run since imported rules start there regardless of the source file.
 */
@Composable
private fun ImportPreviewDialog(
    rule: Rule,
    skippedActionCount: Int,
    needsSetupActionCount: Int,
    skippedFieldCount: Int,
    webhookCount: Int,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.rules_import_title, rule.name)) },
        text = { ImportRuleSummary(rule = rule, skippedActionCount = skippedActionCount, skippedFieldCount = skippedFieldCount, needsSetupActionCount = needsSetupActionCount, webhookCount = webhookCount) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(stringResource(R.string.rules_import_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.rules_cancel))
            }
        },
    )
}

/** Warnings for what the import drops because this app version can't run it: unknown actions and unsupported-method fields. */
@Composable
private fun ImportSkippedNotes(
    skippedActionCount: Int,
    skippedFieldCount: Int,
    needsSetupActionCount: Int,
) {
    if (skippedActionCount > 0) {
        Text(
            text = pluralStringResource(R.plurals.rules_import_skipped_actions, skippedActionCount, skippedActionCount),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
        )
    }
    if (skippedFieldCount > 0) {
        Text(
            text = pluralStringResource(R.plurals.rules_import_skipped_fields, skippedFieldCount, skippedFieldCount),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
        )
    }
    if (needsSetupActionCount > 0) {
        Text(
            text = pluralStringResource(R.plurals.rules_import_needs_setup_actions, needsSetupActionCount, needsSetupActionCount),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
        )
    }
}

@Composable
private fun ImportRuleSummary(
    rule: Rule,
    skippedActionCount: Int,
    skippedFieldCount: Int,
    needsSetupActionCount: Int,
    webhookCount: Int,
) {
    val appNames = rule.targetApps?.takeIf { it.isNotEmpty() }?.joinToString(", ") { it.name }
    val appsSummary = when {
        appNames == null -> stringResource(R.string.rules_import_apps_all)
        rule.isIncludeMode -> stringResource(R.string.rules_import_apps_include, appNames)
        else -> stringResource(R.string.rules_import_apps_exclude, appNames)
    }

    Column {
        rule.description?.let { description ->
            Text(description, style = MaterialTheme.typography.bodyMedium)
            Spacer(modifier = Modifier.height(NotificappTheme.tokens.spacing.sm))
        }
        Text(
            text = stringResource(
                R.string.rules_import_summary,
                rule.conditions.size,
                rule.saveDataFields().size,
                rule.actions.size,
            ),
            style = MaterialTheme.typography.bodyMedium,
        )
        Text(
            text = appsSummary,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (skippedActionCount > 0 || skippedFieldCount > 0 || needsSetupActionCount > 0) Spacer(modifier = Modifier.height(NotificappTheme.tokens.spacing.sm))
        ImportSkippedNotes(skippedActionCount = skippedActionCount, skippedFieldCount = skippedFieldCount, needsSetupActionCount = needsSetupActionCount)
        ImportFileNotes(webhookCount = webhookCount)
        Spacer(modifier = Modifier.height(NotificappTheme.tokens.spacing.sm))
        Text(
            text = stringResource(R.string.rules_import_dry_run_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ImportFileNotes(webhookCount: Int) {
    if (webhookCount > 0) {
        Spacer(modifier = Modifier.height(NotificappTheme.tokens.spacing.sm))
        Text(
            text = pluralStringResource(R.plurals.rules_import_webhooks_note, webhookCount, webhookCount),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
