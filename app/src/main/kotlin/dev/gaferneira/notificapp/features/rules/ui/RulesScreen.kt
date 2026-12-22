package dev.gaferneira.notificapp.features.rules.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ToggleOff
import androidx.compose.material.icons.filled.ToggleOn
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.designsystem.theme.NotificappTheme
import dev.gaferneira.notificapp.core.notification.outbound.AndroidForwardingNotifier
import dev.gaferneira.notificapp.core.rulesharing.RuleFile
import dev.gaferneira.notificapp.core.ui.Resource
import dev.gaferneira.notificapp.core.ui.mvi.CollectOneOffEffects
import dev.gaferneira.notificapp.core.ui.navigation.AppDestinations
import dev.gaferneira.notificapp.core.ui.navigation.MainBottomNav
import dev.gaferneira.notificapp.core.ui.navigation.NavOptions
import dev.gaferneira.notificapp.core.ui.navigation.Routes
import dev.gaferneira.notificapp.core.ui.navigation.Screen
import dev.gaferneira.notificapp.core.ui.rule.ExportWebhooksDialog
import dev.gaferneira.notificapp.core.ui.security.rememberDeviceCredentialPrompt
import dev.gaferneira.notificapp.core.ui.utils.OnResumeEffect
import dev.gaferneira.notificapp.core.ui.utils.shareRuleFile
import dev.gaferneira.notificapp.features.rules.contract.RuleFilter
import dev.gaferneira.notificapp.features.rules.contract.RulesEffect
import dev.gaferneira.notificapp.features.rules.contract.RulesEvent
import dev.gaferneira.notificapp.features.rules.contract.RulesUiState
import dev.gaferneira.notificapp.features.rules.viewmodel.RulesViewModel

@Composable
fun RulesScreen(
    navigateTo: (Screen, NavOptions?) -> Unit,
    viewModel: RulesViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var showFilterSheet by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val resources = LocalResources.current
    val chooserTitle = stringResource(R.string.rules_share_chooser_title)
    val saveLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(RuleFile.MIME_TYPE),
    ) { uri -> viewModel.onEvent(RulesEvent.OnSaveLocationChosen(uri?.toString())) }

    // Files opened from outside the app join the same flow as the picker, only while this screen is shown.
    LaunchedEffect(viewModel) {
        viewModel.externalRuleFileUris.collect { viewModel.onEvent(RulesEvent.OnRuleFileChosen(it)) }
    }

    // Handle effects
    OnResumeEffect { viewModel.onEvent(RulesEvent.OnResume) }

    val requestCredential = rememberDeviceCredentialPrompt { viewModel.onEvent(RulesEvent.DeviceCredentialResult(it)) }
    CollectOneOffEffects(viewModel.effect) { effect ->
        when (effect) {
            is RulesEffect.RequestBulkDeviceCredential -> requestCredential(
                resources.getString(R.string.outbound_credential_title),
                resources.getQuantityString(R.plurals.outbound_bulk_credential, effect.count, effect.count),
            )
            is RulesEffect.OpenForwardingSettings -> openForwardingSettings(context, effect.appNotificationsBlocked)
            is RulesEffect.RequestDeviceCredential -> requestCredential(
                resources.getString(R.string.outbound_credential_title),
                resources.getString(R.string.outbound_credential_subtitle, effect.ruleName, effect.destinationLabel.asString(context)),
            )
            is RulesEffect.NavigateToRuleDetails ->
                navigateTo(Routes.ruleDetails(ruleId = effect.ruleId), null)

            is RulesEffect.NavigateToRuleEditor ->
                navigateTo(Routes.ruleEditor(ruleId = effect.ruleId), null)

            is RulesEffect.ShowError -> snackbarHostState.showSnackbar(effect.message.asString(context))

            is RulesEffect.ShowSuccess -> snackbarHostState.showSnackbar(effect.message.asString(context))

            is RulesEffect.LaunchSaveFile -> saveLauncher.launch(effect.fileName)

            is RulesEffect.ShareFile -> shareRuleFile(context = context, uri = effect.uri, chooserTitle = chooserTitle)
        }
    }

    // Show filter bottom sheet
    if (showFilterSheet && uiState.allRules.isNotEmpty()) {
        RulesFilterBottomSheet(
            allRules = uiState.allRules,
            currentFilter = uiState.filter,
            searchQuery = uiState.searchQuery,
            onFilterApplied = { filter ->
                viewModel.onEvent(RulesEvent.OnFilterChange(filter))
                showFilterSheet = false
            },
            onDismiss = { showFilterSheet = false },
        )
    }

    RulesScreenContent(
        uiState = uiState,
        onEvent = viewModel::onEvent,
        navigateTo = navigateTo,
        onShowFilterSheet = { showFilterSheet = true },
        snackbarHostState = snackbarHostState,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RulesSelectionTopBar(
    selectedCount: Int,
    onEvent: (RulesEvent) -> Unit,
) {
    TopAppBar(
        navigationIcon = {
            IconButton(onClick = { onEvent(RulesEvent.OnSelectionCleared) }) {
                Icon(Icons.Default.Close, contentDescription = stringResource(R.string.rules_selection_exit_cd))
            }
        },
        title = {
            Text(
                text = pluralStringResource(R.plurals.rules_selection_count, selectedCount, selectedCount),
                style = MaterialTheme.typography.titleLarge,
            )
        },
        actions = {
            IconButton(onClick = { onEvent(RulesEvent.OnSelectAllClicked) }) {
                Icon(Icons.Default.SelectAll, contentDescription = stringResource(R.string.rules_selection_select_all_cd))
            }
            IconButton(onClick = { onEvent(RulesEvent.OnDeleteSelectedClicked) }) {
                Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.rules_selection_delete_cd))
            }
            var showMenu by remember { mutableStateOf(false) }
            IconButton(onClick = { showMenu = true }) {
                Icon(Icons.Default.MoreVert, contentDescription = stringResource(R.string.rules_more_options))
            }
            DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                SelectionMenuItem(R.string.rules_selection_enable_cd, Icons.Default.ToggleOn, onEvent, RulesEvent.OnEnableSelectedClicked) { showMenu = false }
                SelectionMenuItem(R.string.rules_selection_disable_cd, Icons.Default.ToggleOff, onEvent, RulesEvent.OnDisableSelectedClicked) { showMenu = false }
                SelectionMenuItem(R.string.rules_selection_save_cd, Icons.Default.Save, onEvent, RulesEvent.OnSaveSelectedClicked) { showMenu = false }
                SelectionMenuItem(R.string.rules_selection_share_cd, Icons.Default.Share, onEvent, RulesEvent.OnShareSelectedClicked) { showMenu = false }
            }
        },
    )
}

@Composable
private fun SelectionMenuItem(
    @StringRes label: Int,
    icon: ImageVector,
    onEvent: (RulesEvent) -> Unit,
    event: RulesEvent,
    onDone: () -> Unit,
) {
    DropdownMenuItem(
        text = { Text(stringResource(label)) },
        leadingIcon = { Icon(icon, contentDescription = null) },
        onClick = {
            onDone()
            onEvent(event)
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RulesTopBar(
    filter: RuleFilter,
    onShowFilterSheet: () -> Unit,
    onImportFromFile: () -> Unit,
    onImportFromClipboard: () -> Unit,
    onImportFromTemplates: () -> Unit,
) {
    var showImportMenu by remember { mutableStateOf(false) }

    TopAppBar(
        title = {
            Text(
                text = stringResource(R.string.rules_title),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
            )
        },
        actions = {
            BadgedBox(
                badge = {
                    if (filter.isActive()) {
                        Badge {
                            Text(
                                filter.activeFilterCount().toString(),
                                style = MaterialTheme.typography.labelSmall,
                            )
                        }
                    }
                },
            ) {
                val activeCount = filter.activeFilterCount()
                val activeDescription = if (activeCount > 0) {
                    pluralStringResource(R.plurals.rules_filter_active_state, activeCount, activeCount)
                } else {
                    null
                }
                IconButton(
                    onClick = onShowFilterSheet,
                    modifier = Modifier.semantics {
                        activeDescription?.let { stateDescription = it }
                    },
                ) {
                    Icon(
                        imageVector = Icons.Default.Tune,
                        contentDescription = stringResource(R.string.rules_filter_cd),
                    )
                }
            }

            Box {
                IconButton(onClick = { showImportMenu = true }) {
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = stringResource(R.string.rules_more_options),
                    )
                }
                RulesImportMenu(
                    expanded = showImportMenu,
                    onDismiss = { showImportMenu = false },
                    onImportFromFile = onImportFromFile,
                    onImportFromClipboard = onImportFromClipboard,
                    onImportFromTemplates = onImportFromTemplates,
                )
            }
        },
    )
}

@Composable
private fun RulesImportMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    onImportFromFile: () -> Unit,
    onImportFromClipboard: () -> Unit,
    onImportFromTemplates: () -> Unit,
) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        DropdownMenuItem(
            text = { Text(stringResource(R.string.rules_import_from_file)) },
            onClick = {
                onDismiss()
                onImportFromFile()
            },
        )
        DropdownMenuItem(
            text = { Text(stringResource(R.string.rules_import_from_clipboard)) },
            onClick = {
                onDismiss()
                onImportFromClipboard()
            },
        )
        DropdownMenuItem(
            text = { Text(stringResource(R.string.rules_import_from_templates)) },
            onClick = {
                onDismiss()
                onImportFromTemplates()
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RulesScreenContent(
    uiState: RulesUiState,
    onEvent: (RulesEvent) -> Unit,
    navigateTo: (Screen, NavOptions?) -> Unit,
    onShowFilterSheet: () -> Unit,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    val clipboardManager = LocalClipboardManager.current
    val filePickerLauncher = rememberRuleFilePickerLauncher(onEvent)
    // "*/*" + content sniffing (the `format` field): providers that strip the extension
    // or report a generic MIME type must still work.
    val importFromFile = { filePickerLauncher.launch(arrayOf("*/*")) }
    val importFromClipboard = { onEvent(RulesEvent.OnRuleTextReceived(clipboardManager.getText()?.text.orEmpty())) }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            if (uiState.isSelecting) {
                RulesSelectionTopBar(selectedCount = uiState.selectedRuleIds.size, onEvent = onEvent)
            } else {
                RulesTopBar(
                    filter = uiState.filter,
                    onShowFilterSheet = onShowFilterSheet,
                    onImportFromFile = importFromFile,
                    onImportFromClipboard = importFromClipboard,
                    onImportFromTemplates = { navigateTo(Routes.ruleTemplates(), null) },
                )
            }
        },
        bottomBar = {
            MainBottomNav(
                selectedDestination = AppDestinations.RULES,
                navigateTo = navigateTo,
            )
        },
    ) { innerPadding ->
        RulesBody(
            uiState = uiState,
            onEvent = onEvent,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = NotificappTheme.tokens.spacing.gutter),
        )
    }

    RulesSelectionDialogs(uiState = uiState, onEvent = onEvent)
    RulesImportDialogs(uiState = uiState, onEvent = onEvent)
}

/** Back leaves multi-select mode; an export that includes webhooks needs the user's confirmation first. */
@Composable
private fun RulesSelectionDialogs(
    uiState: RulesUiState,
    onEvent: (RulesEvent) -> Unit,
) {
    BackHandler(enabled = uiState.isSelecting) { onEvent(RulesEvent.OnSelectionCleared) }

    if (uiState.showDeleteConfirmation) {
        val count = uiState.selectedRuleIds.size
        AlertDialog(
            onDismissRequest = { onEvent(RulesEvent.OnDeleteSelectedCancelled) },
            title = { Text(pluralStringResource(R.plurals.rules_bulk_delete_title, count, count)) },
            text = { Text(stringResource(R.string.rules_bulk_delete_message)) },
            confirmButton = {
                TextButton(onClick = { onEvent(RulesEvent.OnDeleteSelectedConfirmed) }) {
                    Text(stringResource(R.string.rules_bulk_delete_confirm), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { onEvent(RulesEvent.OnDeleteSelectedCancelled) }) {
                    Text(stringResource(R.string.rules_bulk_delete_cancel))
                }
            },
        )
    }

    uiState.pendingExport?.let { pending ->
        ExportWebhooksDialog(
            webhooks = pending.export.webhooks,
            ntfyTopics = pending.export.ntfyTopics,
            onConfirm = { onEvent(RulesEvent.OnExportConfirmed) },
            onDismiss = { onEvent(RulesEvent.OnExportCancelled) },
        )
    }
}

/**
 * Registers the "import from file" [ActivityResultContracts.OpenDocument] launcher and wires its
 * result into [RulesEvent.OnRuleFileChosen] (the ViewModel reads it off the main thread).
 */
@Composable
private fun rememberRuleFilePickerLauncher(onEvent: (RulesEvent) -> Unit) = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument(),
) { uri ->
    // A null uri means the user cancelled the picker - not an import attempt, so don't
    // surface an error dialog for it.
    if (uri != null) onEvent(RulesEvent.OnRuleFileChosen(uri.toString()))
}

@Composable
private fun RulesBody(
    uiState: RulesUiState,
    onEvent: (RulesEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        when (val rulesResource = uiState.rules) {
            is Resource.Loading -> {
                RulesLoadingState()
            }

            is Resource.Error -> {
                RulesErrorState(onRetry = { onEvent(RulesEvent.LoadRules) })
            }

            is Resource.Success -> {
                SuccessState(
                    rules = rulesResource.data ?: emptyList(),
                    uiState = uiState,
                    onEvent = onEvent,
                )
            }
        }
    }
}

private fun openForwardingSettings(context: Context, appNotificationsBlocked: Boolean) {
    val appSettings = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
    val channelSettings = Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        .putExtra(Settings.EXTRA_CHANNEL_ID, AndroidForwardingNotifier.FORWARDING_CHANNEL_ID)
    try {
        context.startActivity(if (appNotificationsBlocked) appSettings else channelSettings)
    } catch (e: ActivityNotFoundException) {
        if (!appNotificationsBlocked) {
            runCatching { context.startActivity(appSettings) }
                .onFailure { timber.log.Timber.w(it, "Could not open notification settings") }
        } else {
            timber.log.Timber.w(e, "Could not open notification settings")
        }
    }
}
