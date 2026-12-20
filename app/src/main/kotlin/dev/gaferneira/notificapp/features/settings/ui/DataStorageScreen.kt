package dev.gaferneira.notificapp.features.settings.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.designsystem.component.GroupedListCard
import dev.gaferneira.notificapp.core.designsystem.component.SectionHeader
import dev.gaferneira.notificapp.core.designsystem.component.StatTile
import dev.gaferneira.notificapp.core.designsystem.theme.NotificappTheme
import dev.gaferneira.notificapp.core.ui.mvi.CollectOneOffEffects
import dev.gaferneira.notificapp.core.ui.navigation.NavOptions
import dev.gaferneira.notificapp.core.ui.navigation.Routes
import dev.gaferneira.notificapp.core.ui.navigation.Screen
import dev.gaferneira.notificapp.core.ui.text.currentLocale
import dev.gaferneira.notificapp.domain.model.StorageStats
import dev.gaferneira.notificapp.domain.model.preferences.RetentionPeriod
import dev.gaferneira.notificapp.features.settings.contract.SettingsContract.UiEffect
import dev.gaferneira.notificapp.features.settings.contract.SettingsContract.UiEvent
import dev.gaferneira.notificapp.features.settings.contract.SettingsContract.UiState
import dev.gaferneira.notificapp.features.settings.ui.components.SettingsRow
import dev.gaferneira.notificapp.features.settings.viewmodel.SettingsViewModel

/**
 * Data & storage sub-screen of Settings: storage overview, notification retention, backup &
 * restore and the destructive "clear all data" action. Uses its own [SettingsViewModel] instance.
 */
@Composable
fun DataStorageScreen(
    onBackClick: () -> Unit,
    navigateTo: (Screen, NavOptions?) -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val resources = LocalResources.current
    val snackbarHostState = remember { SnackbarHostState() }

    CollectOneOffEffects(viewModel.effect) { effect ->
        when (effect) {
            is UiEffect.NavigateToBackup -> navigateTo(Routes.backup(), null)
            is UiEffect.DataCleared -> snackbarHostState.showSnackbar(resources.getString(R.string.settings_clear_data_success))
            is UiEffect.ClearDataFailed -> snackbarHostState.showSnackbar(resources.getString(R.string.settings_clear_data_error))
            is UiEffect.ShowError -> snackbarHostState.showSnackbar(effect.message)
            // Raised by the hub and About, which have their own ViewModel instances.
            is UiEffect.NavigateToAppSelection,
            is UiEffect.NavigateToWebhookList,
            is UiEffect.NavigateToDataStorage,
            is UiEffect.NavigateToAbout,
            is UiEffect.NavigateToLicenses,
            is UiEffect.OpenBatteryOptimizationSettings,
            is UiEffect.ShareCrashReport,
            -> Unit
        }
    }

    DataStorageContent(
        uiState = uiState,
        onEvent = viewModel::onEvent,
        onBackClick = onBackClick,
        snackbarHostState = snackbarHostState,
    )
}

@Composable
internal fun DataStorageContent(
    uiState: UiState,
    onEvent: (UiEvent) -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    val spacing = NotificappTheme.tokens.spacing
    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            SettingsSubScreenTopBar(
                title = stringResource(R.string.settings_data_storage_title),
                onBackClick = onBackClick,
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = spacing.gutter, vertical = spacing.sm)
                .testTag(SettingsTestTags.DATA_STORAGE),
            verticalArrangement = Arrangement.spacedBy(spacing.sectionGap),
        ) {
            StorageOverview(storageStats = uiState.storageStats)
            DataActionsCard(uiState = uiState, onEvent = onEvent)
        }
    }
}

/** Database size on its own line, then the row counts as a 2-column tile grid. */
@Composable
private fun StorageOverview(
    storageStats: StorageStats?,
    modifier: Modifier = Modifier,
) {
    val spacing = NotificappTheme.tokens.spacing
    val unavailable = stringResource(R.string.settings_storage_unavailable)
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(spacing.headerGap)) {
        SectionHeader(
            title = stringResource(R.string.settings_storage_overview_title),
            subtitle = stringResource(R.string.settings_storage_subtitle),
        )
        Column(
            modifier = Modifier.testTag(SettingsTestTags.STORAGE_GRID),
            verticalArrangement = Arrangement.spacedBy(spacing.cardGap),
        ) {
            StatTile(
                value = storageStats?.databaseSizeBytes?.toHumanReadableSize(currentLocale()) ?: unavailable,
                label = stringResource(R.string.settings_storage_database_size),
                modifier = Modifier.fillMaxWidth(),
            )
            TileRow(
                first = (storageStats?.notificationCount?.toString() ?: unavailable) to stringResource(R.string.settings_storage_notifications),
                second = (storageStats?.ruleCount?.toString() ?: unavailable) to stringResource(R.string.settings_storage_rules),
            )
            TileRow(
                first = (storageStats?.ruleExecutionCount?.toString() ?: unavailable) to stringResource(R.string.settings_storage_rule_executions),
                second = (storageStats?.extractedFieldValueCount?.toString() ?: unavailable) to stringResource(R.string.settings_storage_extracted_values),
            )
        }
    }
}

/** Two equal-height tiles side by side; each pair is (value, label). */
@Composable
private fun TileRow(
    first: Pair<String, String>,
    second: Pair<String, String>,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(NotificappTheme.tokens.spacing.cardGap),
    ) {
        StatTile(value = first.first, label = first.second, modifier = Modifier.weight(1f).fillMaxHeight())
        StatTile(value = second.first, label = second.second, modifier = Modifier.weight(1f).fillMaxHeight())
    }
}

private enum class DataRow { Retention, Backup, Clear }

@Composable
private fun DataActionsCard(
    uiState: UiState,
    onEvent: (UiEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    var showRetentionSheet by rememberSaveable { mutableStateOf(false) }
    var showClearDialog by rememberSaveable { mutableStateOf(false) }
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(NotificappTheme.tokens.spacing.headerGap)) {
        SectionHeader(title = stringResource(R.string.settings_section_data))
        GroupedListCard(items = DataRow.entries) { row ->
            when (row) {
                DataRow.Retention -> SettingsRow(
                    icon = Icons.Default.Schedule,
                    title = stringResource(R.string.settings_retention_title),
                    subtitle = stringResource(R.string.settings_retention_subtitle),
                    value = uiState.retentionPeriod.label(),
                    onClick = { showRetentionSheet = true },
                    modifier = Modifier.testTag(SettingsTestTags.ROW_RETENTION),
                )
                DataRow.Backup -> SettingsRow(
                    icon = Icons.Default.Backup,
                    title = stringResource(R.string.settings_backup_title),
                    subtitle = stringResource(R.string.settings_backup_subtitle),
                    onClick = { onEvent(UiEvent.OnBackupClicked) },
                    modifier = Modifier.testTag(SettingsTestTags.ROW_BACKUP),
                )
                DataRow.Clear -> SettingsRow(
                    icon = Icons.Default.DeleteForever,
                    title = stringResource(R.string.settings_clear_data_title),
                    subtitle = stringResource(R.string.settings_clear_data_subtitle),
                    onClick = { showClearDialog = true },
                    destructive = true,
                    modifier = Modifier.testTag(SettingsTestTags.ROW_CLEAR_DATA),
                )
            }
        }
    }

    if (showRetentionSheet) {
        SettingsChoiceSheet(
            title = stringResource(R.string.settings_retention_sheet_title),
            options = RetentionPeriod.entries,
            selected = uiState.retentionPeriod,
            optionKey = { it.name },
            optionLabel = { it.label() },
            optionIcon = { it.icon() },
            onSelect = {
                onEvent(UiEvent.RetentionPeriodChanged(it))
                showRetentionSheet = false
            },
            onDismiss = { showRetentionSheet = false },
        )
    }
    if (showClearDialog) {
        ClearDataDialog(
            onConfirm = {
                onEvent(UiEvent.OnClearAllData)
                showClearDialog = false
            },
            onDismiss = { showClearDialog = false },
        )
    }
}

@Composable
private fun ClearDataDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AlertDialog(
        modifier = modifier,
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_clear_data_dialog_title)) },
        text = { Text(stringResource(R.string.settings_clear_data_dialog_body)) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(
                    text = stringResource(R.string.settings_clear_data_confirm),
                    color = NotificappTheme.tokens.colorScheme.error,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.settings_clear_data_cancel))
            }
        },
    )
}
