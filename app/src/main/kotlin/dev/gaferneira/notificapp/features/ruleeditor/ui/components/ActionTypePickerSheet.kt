package dev.gaferneira.notificapp.features.ruleeditor.ui.components

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.style.Style
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.designsystem.component.BetaBadge
import dev.gaferneira.notificapp.core.designsystem.component.ExpandableHeader
import dev.gaferneira.notificapp.core.designsystem.component.IconBadge
import dev.gaferneira.notificapp.core.designsystem.theme.NotificappStyles
import dev.gaferneira.notificapp.core.designsystem.theme.NotificappTheme
import dev.gaferneira.notificapp.core.ui.mapping.ActionTypeGroup
import dev.gaferneira.notificapp.core.ui.mapping.ActionTypeUi
import dev.gaferneira.notificapp.core.ui.mapping.actionTypeSections
import dev.gaferneira.notificapp.core.ui.mapping.ui
import dev.gaferneira.notificapp.domain.model.ActionType
import dev.gaferneira.notificapp.domain.model.isBeta
import dev.gaferneira.notificapp.features.ruleeditor.contract.ActionTypePickerContract.UiEvent
import dev.gaferneira.notificapp.features.ruleeditor.viewmodel.ActionTypePickerViewModel
import kotlinx.collections.immutable.ImmutableSet
import kotlinx.collections.immutable.persistentSetOf

/**
 * Bottom sheet that lets the user pick which action type to add. The [configuredTypes] are shown
 * as disabled, enforcing one action per type. Selecting an available type reports it via
 * [onTypeSelected] so the caller can open its configuration sheet or add the action directly.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActionTypePickerSheet(
    configuredTypes: List<ActionType>,
    onTypeSelected: (ActionType) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ActionTypePickerViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    ModalBottomSheet(
        modifier = modifier.statusBarsPadding(),
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        ActionTypePickerContent(
            configuredTypes = configuredTypes,
            collapsedGroups = state.collapsedGroups,
            onTypeSelected = onTypeSelected,
            onToggleGroup = { viewModel.onEvent(UiEvent.ToggleGroup(it)) },
            // Always full height, so the sheet does not resize while a group expands or collapses.
            modifier = Modifier.fillMaxHeight(),
        )
    }
}

@Composable
internal fun ActionTypePickerContent(
    configuredTypes: List<ActionType>,
    collapsedGroups: ImmutableSet<ActionTypeGroup>,
    onTypeSelected: (ActionType) -> Unit,
    onToggleGroup: (ActionTypeGroup) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = NotificappTheme.tokens
    val sections = remember { actionTypeSections() }
    Column(modifier = modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = tokens.spacing.xl)) {
        Text(
            text = stringResource(R.string.rule_editor_add_action),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = tokens.colors.textPrimary,
            modifier = Modifier.semantics { heading() },
        )
        LazyColumn(modifier = Modifier.fillMaxWidth().weight(1f, fill = false)) {
            sections.forEach { (group, types) ->
                val expanded = group !in collapsedGroups
                stickyHeader(key = group) {
                    ActionGroupHeader(group = group, actionCount = types.size, expanded = expanded, onClick = { onToggleGroup(group) })
                }
                if (expanded) {
                    items(types, key = { it }) { type ->
                        ActionTypeRow(
                            meta = type.ui(),
                            isConfigured = type in configuredTypes,
                            onClick = { onTypeSelected(type) },
                            modifier = Modifier.animateItem(),
                        )
                    }
                }
            }
        }
    }
}

/** Opaque, because the rows scroll underneath it. A collapsed group shows how many actions it hides. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ActionGroupHeader(
    group: ActionTypeGroup,
    actionCount: Int,
    expanded: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val title = stringResource(group.titleRes)
    ExpandableHeader(
        title = if (expanded) title else stringResource(R.string.rule_editor_action_group_collapsed, title, actionCount),
        expanded = expanded,
        actionLabel = stringResource(if (expanded) R.string.quick_actions_collapse else R.string.quick_actions_expand),
        onClick = onClick,
        modifier = modifier
            .background(BottomSheetDefaults.ContainerColor)
            .padding(vertical = NotificappTheme.tokens.spacing.xs)
            .semantics { heading() },
        titleStyle = MaterialTheme.typography.titleMedium,
    )
}

@Composable
private fun ActionTypeRow(
    meta: ActionTypeUi,
    isConfigured: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = NotificappTheme.tokens
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(tokens.radius.tile))
            .clickable(enabled = !isConfigured, role = Role.Button, onClick = onClick)
            .heightIn(min = tokens.sizes.minTouchTarget)
            .padding(vertical = tokens.spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(tokens.spacing.md),
    ) {
        IconBadge(
            icon = meta.icon,
            style = if (isConfigured) NotificappStyles.iconBadgeSubtleStyle else Style,
            iconTint = if (isConfigured) tokens.colors.textSecondary else tokens.colorScheme.primary,
            iconSize = tokens.sizes.icon,
        )
        ActionTypeText(meta = meta, isConfigured = isConfigured, modifier = Modifier.weight(1f))
        if (isConfigured) {
            AddedIndicator()
        }
    }
}

@Composable
private fun ActionTypeText(meta: ActionTypeUi, isConfigured: Boolean, modifier: Modifier = Modifier) {
    val tokens = NotificappTheme.tokens
    Column(modifier = modifier) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(tokens.spacing.sm),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(meta.labelRes),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = if (isConfigured) tokens.colors.textSecondary else tokens.colors.textPrimary,
            )
            if (meta.type.isBeta) {
                BetaBadge()
            }
        }
        Text(
            text = stringResource(meta.descriptionRes),
            style = MaterialTheme.typography.bodySmall,
            color = tokens.colors.textSecondary,
        )
    }
}

@Composable
private fun AddedIndicator(modifier: Modifier = Modifier) {
    val tokens = NotificappTheme.tokens
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(
            imageVector = Icons.Default.Check,
            contentDescription = null,
            modifier = Modifier.size(tokens.sizes.icon),
            tint = tokens.colors.textSecondary,
        )
        Text(
            text = stringResource(R.string.rule_editor_action_added),
            style = MaterialTheme.typography.labelSmall,
            color = tokens.colors.textSecondary,
        )
    }
}

@Preview(showBackground = true, name = "Action picker light")
@Preview(showBackground = true, name = "Action picker dark", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Preview(showBackground = true, name = "Action picker font 2x", fontScale = 2f, heightDp = 480)
@Composable
private fun ActionTypePickerPreview() {
    NotificappTheme {
        val tokens = NotificappTheme.tokens
        ActionTypePickerContent(
            configuredTypes = listOf(ActionType.DISMISS_NOTIFICATION, ActionType.SEND_REPLY, ActionType.SAVE_DATA),
            collapsedGroups = persistentSetOf(ActionTypeGroup.GET_ATTENTION),
            onTypeSelected = {},
            onToggleGroup = {},
            modifier = Modifier.background(tokens.colorScheme.surfaceContainerLow).padding(top = tokens.spacing.lg),
        )
    }
}
