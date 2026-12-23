package dev.gaferneira.notificapp.features.activitylog.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.designsystem.component.CheckboxRow
import dev.gaferneira.notificapp.core.designsystem.component.FilterSectionTitle
import dev.gaferneira.notificapp.core.designsystem.component.FilterSheetFooter
import dev.gaferneira.notificapp.core.designsystem.component.SheetOptionRow
import dev.gaferneira.notificapp.core.designsystem.theme.NotificappTheme
import dev.gaferneira.notificapp.core.ui.app.AppFilterSection
import dev.gaferneira.notificapp.core.ui.app.AppPickerGroup
import dev.gaferneira.notificapp.core.ui.app.AppPickerOption
import dev.gaferneira.notificapp.core.ui.app.AppPickerSheet
import dev.gaferneira.notificapp.features.activitylog.contract.ActivityLogContract.UiEvent
import dev.gaferneira.notificapp.features.activitylog.contract.ActivityLogContract.UiState

/** Test-mode, rule and app filters. Choices apply immediately; "Done" only closes the sheet. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ActivityLogFilterSheet(
    uiState: UiState,
    onEvent: (UiEvent) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        modifier = modifier,
    ) {
        ActivityLogFilterContent(uiState = uiState, onEvent = onEvent, onDone = onDismiss)
    }
}

@Composable
internal fun ActivityLogFilterContent(
    uiState: UiState,
    onEvent: (UiEvent) -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = NotificappTheme.tokens
    Column(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = tokens.spacing.xl, vertical = tokens.spacing.sm),
            verticalArrangement = Arrangement.spacedBy(tokens.spacing.xl),
        ) {
            Text(
                text = stringResource(R.string.activity_log_filter_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = tokens.colors.textPrimary,
                modifier = Modifier.semantics { heading() },
            )
            CheckboxRow(
                label = stringResource(R.string.activity_log_filter_dry_run),
                checked = uiState.filter.includeDryRun,
                onCheckedChange = { onEvent(UiEvent.OnDryRunChange(it)) },
            )
            AppsSection(uiState = uiState, onEvent = onEvent)
            RuleSection(uiState = uiState, onEvent = onEvent)
        }
        FilterSheetFooter(
            clearEnabled = uiState.isFiltered,
            onClearAll = { onEvent(UiEvent.OnClearFilters) },
            applyLabel = stringResource(R.string.activity_log_filter_done),
            onApply = onDone,
        )
    }
}

@Composable
private fun RuleSection(uiState: UiState, onEvent: (UiEvent) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(NotificappTheme.tokens.spacing.xs)) {
        FilterSectionTitle(stringResource(R.string.activity_log_filter_rule))
        Column(modifier = Modifier.selectableGroup()) {
            val options = listOf(null to stringResource(R.string.activity_log_filter_any_rule)) + uiState.rules.map { it.id to it.name }
            options.forEach { (id, name) ->
                SheetOptionRow(
                    icon = Icons.Outlined.Bolt,
                    title = name,
                    supportingText = null,
                    onClick = { onEvent(UiEvent.OnRuleChange(id)) },
                    selected = uiState.filter.ruleId == id,
                )
            }
        }
    }
}

@Composable
private fun AppsSection(uiState: UiState, onEvent: (UiEvent) -> Unit) {
    var showPicker by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    val selected = uiState.filter.packageNames
    Column(verticalArrangement = Arrangement.spacedBy(NotificappTheme.tokens.spacing.md)) {
        FilterSectionTitle(stringResource(R.string.inbox_filter_section_apps))
        AppFilterSection(
            selectedApps = selected.sorted().map { packageName ->
                AppPickerOption(packageName, uiState.apps.firstOrNull { it.packageName == packageName }?.name ?: packageName)
            },
            emptyText = stringResource(R.string.inbox_filter_apps_any),
            onRemoveApp = { onEvent(UiEvent.OnAppToggle(it)) },
            onChooseApps = { showPicker = true },
        )
    }

    if (showPicker) {
        val matching = uiState.apps.filter { it.name.contains(query.trim(), ignoreCase = true) }
        AppPickerSheet(
            groups = listOf(AppPickerGroup(stringResource(R.string.inbox_filter_section_apps), matching.map { AppPickerOption(it.packageName, it.name) })),
            selectedPackages = selected,
            searchQuery = query,
            onSearchQueryChange = { query = it },
            onToggleApp = { onEvent(UiEvent.OnAppToggle(it)) },
            onDismiss = {
                showPicker = false
                query = ""
            },
        )
    }
}
