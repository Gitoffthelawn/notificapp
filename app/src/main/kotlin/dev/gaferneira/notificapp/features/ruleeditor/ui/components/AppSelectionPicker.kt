package dev.gaferneira.notificapp.features.ruleeditor.ui.components

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.tooling.preview.Preview
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.designsystem.component.SheetOptionRow
import dev.gaferneira.notificapp.core.designsystem.theme.NotificappTheme
import dev.gaferneira.notificapp.core.ui.app.AppIcon
import dev.gaferneira.notificapp.domain.model.AppInfo
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

/**
 * Bottom sheet for selecting target apps for a rule.
 *
 * @param selectedApps Currently selected apps
 * @param availableApps Apps to offer (resolved by the ViewModel from the shared installed-apps source)
 * @param isLoading Whether [availableApps] is still being resolved
 * @param onConfirm Called when apps are confirmed
 * @param onDismiss Called when the sheet should be dismissed
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppSelectionPicker(
    selectedApps: ImmutableList<AppInfo>,
    availableApps: ImmutableList<AppInfo>,
    isLoading: Boolean,
    onConfirm: (List<AppInfo>) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
    )

    var searchQuery by remember { mutableStateOf("") }
    var tempSelectedPackages by remember { mutableStateOf(selectedApps.map { it.packageName }.toSet()) }

    val apps = remember(availableApps, selectedApps) { availableApps.includingSelected(selectedApps) }
    val filteredApps = remember(searchQuery, apps) { apps.matchingSearch(searchQuery) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        modifier = Modifier.statusBarsPadding().fillMaxSize(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .sheetInsetsPadding(),
        ) {
            PickerHeader(onDismiss = onDismiss)
            PickerSearchField(value = searchQuery, onValueChange = { searchQuery = it })
            PickerAppList(
                apps = filteredApps,
                isLoading = isLoading,
                selectedPackages = tempSelectedPackages,
                onToggle = { packageName ->
                    tempSelectedPackages = if (packageName in tempSelectedPackages) {
                        tempSelectedPackages - packageName
                    } else {
                        tempSelectedPackages + packageName
                    }
                },
                modifier = Modifier.weight(1f),
            )
            HorizontalDivider(color = NotificappTheme.tokens.colors.hairline)
            PickerBottomBar(
                selectedCount = tempSelectedPackages.size,
                onClearAll = { tempSelectedPackages = emptySet() },
                onConfirm = { onConfirm(apps.filter { it.packageName in tempSelectedPackages }) },
            )
        }
    }
}

/** Keeps the rule's apps that are not monitored in the list, so confirming the picker does not drop them silently. */
internal fun List<AppInfo>.includingSelected(selected: List<AppInfo>): List<AppInfo> = (this + selected).distinctBy { it.packageName }

private fun List<AppInfo>.matchingSearch(query: String): List<AppInfo> = sortedBy { it.name.lowercase() }.filter { app ->
    app.name.contains(query, ignoreCase = true) || app.packageName.contains(query, ignoreCase = true)
}

/** A single tap selects the app; with [allowAny], Any app clears the package restriction. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SingleAppSelectionPicker(
    modifier: Modifier = Modifier,
    selectedPackage: String?,
    availableApps: ImmutableList<AppInfo>,
    isLoading: Boolean,
    onPick: (AppInfo?) -> Unit,
    onDismiss: () -> Unit,
    title: String = stringResource(R.string.broadcast_only_deliver_to),
    allowAny: Boolean = true,
) {
    var search by rememberSaveable { mutableStateOf("") }
    val apps = remember(search, availableApps) { availableApps.matchingSearch(search) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        modifier = modifier.statusBarsPadding().fillMaxSize(),
    ) {
        Column(modifier = Modifier.fillMaxWidth().sheetInsetsPadding()) {
            PickerHeader(onDismiss = onDismiss, title = title)
            PickerSearchField(value = search, onValueChange = { search = it })
            LazyColumn(modifier = Modifier.weight(1f).selectableGroup()) {
                if (allowAny) {
                    item {
                        SheetOptionRow(
                            icon = Icons.Default.Apps,
                            title = stringResource(R.string.broadcast_any_app),
                            supportingText = null,
                            selected = selectedPackage == null,
                            onClick = { onPick(null) },
                        )
                    }
                }
                if (isLoading) item { CircularProgressIndicator() }
                items(apps, key = { it.packageName }) { app ->
                    AppListItem(
                        app = app,
                        isSelected = selectedPackage == app.packageName,
                        onToggle = { onPick(app) },
                        singleChoice = true,
                    )
                }
            }
        }
    }
}

@Composable
private fun PickerHeader(onDismiss: () -> Unit, title: String = stringResource(R.string.rule_editor_app_picker_title)) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = NotificappTheme.tokens.spacing.lg, vertical = NotificappTheme.tokens.spacing.md),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = NotificappTheme.tokens.colors.textPrimary,
            modifier = Modifier.semantics { heading() },
        )
        IconButton(onClick = onDismiss) {
            Icon(
                imageVector = Icons.Default.Clear,
                contentDescription = stringResource(R.string.rule_editor_action_close),
            )
        }
    }
}

@Composable
private fun PickerSearchField(value: String, onValueChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        placeholder = { Text(stringResource(R.string.rule_editor_app_picker_search)) },
        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = NotificappTheme.tokens.spacing.lg, vertical = NotificappTheme.tokens.spacing.sm),
        shape = RoundedCornerShape(NotificappTheme.tokens.radius.tile),
        colors = OutlinedTextFieldDefaults.colors(
            unfocusedContainerColor = NotificappTheme.tokens.colors.tile,
        ),
        singleLine = true,
        keyboardOptions = literalKeyboardOptions(ImeAction.Search),
        keyboardActions = rememberClearFocusKeyboardActions(),
    )
}

@Composable
private fun PickerAppList(
    apps: List<AppInfo>,
    isLoading: Boolean,
    selectedPackages: Set<String>,
    onToggle: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.fillMaxWidth()) {
        if (isLoading) {
            CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
        } else {
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                items(items = apps, key = { it.packageName }) { app ->
                    AppListItem(
                        app = app,
                        isSelected = app.packageName in selectedPackages,
                        onToggle = { onToggle(app.packageName) },
                    )
                }
            }
        }
    }
}

@Composable
private fun PickerBottomBar(
    selectedCount: Int,
    onClearAll: () -> Unit,
    onConfirm: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(NotificappTheme.tokens.spacing.lg),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = pluralStringResource(R.plurals.rule_editor_app_picker_selected, selectedCount, selectedCount),
                style = MaterialTheme.typography.bodyMedium,
                color = NotificappTheme.tokens.colors.textSecondary,
            )
            if (selectedCount > 0) {
                TextButton(onClick = onClearAll) {
                    Text(stringResource(R.string.rule_editor_app_picker_clear_all))
                }
            }
        }

        Spacer(modifier = Modifier.height(NotificappTheme.tokens.spacing.sm))

        Button(
            onClick = onConfirm,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(NotificappTheme.tokens.radius.tile),
        ) {
            Text(stringResource(R.string.rule_editor_app_picker_confirm))
        }
    }
}

@Composable
private fun AppListItem(
    app: AppInfo,
    isSelected: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    singleChoice: Boolean = false,
) {
    val tokens = NotificappTheme.tokens
    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (singleChoice) {
                    Modifier.selectable(selected = isSelected, role = Role.RadioButton, onClick = onToggle)
                } else {
                    Modifier.toggleable(value = isSelected, role = Role.Checkbox, onValueChange = { onToggle() })
                },
            )
            .background(if (isSelected) tokens.colorScheme.primaryContainer else tokens.colors.card)
            .padding(horizontal = tokens.spacing.lg, vertical = tokens.spacing.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(tokens.spacing.md),
    ) {
        AppIcon(packageName = app.packageName, appName = app.name, size = tokens.sizes.minTouchTarget)

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = app.name,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = if (isSelected) tokens.colorScheme.onPrimaryContainer else tokens.colors.textPrimary,
            )
            Text(
                text = app.packageName,
                style = MaterialTheme.typography.bodySmall,
                color = if (isSelected) tokens.colorScheme.onPrimaryContainer else tokens.colors.textSecondary,
            )
        }

        SelectionIndicator(isSelected = isSelected)
    }
}

@Composable
private fun SelectionIndicator(isSelected: Boolean) {
    val tokens = NotificappTheme.tokens
    Box(
        modifier = Modifier
            .size(tokens.sizes.icon)
            .clip(CircleShape)
            .background(if (isSelected) tokens.colorScheme.primary else tokens.colors.tile),
        contentAlignment = Alignment.Center,
    ) {
        if (isSelected) {
            Icon(
                imageVector = Icons.Default.Check,
                contentDescription = null,
                tint = tokens.colorScheme.onPrimary,
                modifier = Modifier.size(tokens.sizes.iconSmall),
            )
        }
    }
}

@Composable
private fun AppSelectionPickerPreviewContent() {
    NotificappTheme {
        AppSelectionPicker(
            selectedApps = persistentListOf(
                AppInfo("com.whatsapp", "WhatsApp"),
                AppInfo("com.telegram", "Telegram"),
            ),
            availableApps = persistentListOf(
                AppInfo("com.whatsapp", "WhatsApp"),
                AppInfo("com.telegram", "Telegram"),
                AppInfo("com.slack", "Slack"),
            ),
            isLoading = false,
            onDismiss = {},
            onConfirm = {},
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun AppSelectionPickerPreview() = AppSelectionPickerPreviewContent()

@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun AppSelectionPickerPreviewDark() = AppSelectionPickerPreviewContent()
