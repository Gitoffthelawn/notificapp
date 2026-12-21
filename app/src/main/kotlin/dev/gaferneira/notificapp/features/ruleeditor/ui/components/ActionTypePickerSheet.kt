package dev.gaferneira.notificapp.features.ruleeditor.ui.components

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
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
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.designsystem.component.BetaBadge
import dev.gaferneira.notificapp.core.designsystem.component.IconBadge
import dev.gaferneira.notificapp.core.designsystem.theme.NotificappStyles
import dev.gaferneira.notificapp.core.designsystem.theme.NotificappTheme
import dev.gaferneira.notificapp.core.ui.mapping.ActionTypeUi
import dev.gaferneira.notificapp.core.ui.mapping.actionTypeSections
import dev.gaferneira.notificapp.core.ui.mapping.ui
import dev.gaferneira.notificapp.domain.model.ActionType
import dev.gaferneira.notificapp.domain.model.isBeta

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
) {
    ModalBottomSheet(
        modifier = modifier.statusBarsPadding(),
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        ActionTypePickerContent(configuredTypes = configuredTypes, onTypeSelected = onTypeSelected)
    }
}

@Composable
private fun ActionTypePickerContent(
    configuredTypes: List<ActionType>,
    onTypeSelected: (ActionType) -> Unit,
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
                item(key = group) {
                    Text(
                        text = stringResource(group.titleRes),
                        style = MaterialTheme.typography.titleMedium,
                        color = tokens.colors.textPrimary,
                        modifier = Modifier.padding(top = tokens.spacing.lg, bottom = tokens.spacing.xs).semantics { heading() },
                    )
                }
                items(types, key = { it }) { type ->
                    ActionTypeRow(
                        meta = type.ui(),
                        isConfigured = type in configuredTypes,
                        onClick = { onTypeSelected(type) },
                    )
                }
            }
        }
    }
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
            onTypeSelected = {},
            modifier = Modifier.background(tokens.colorScheme.surfaceContainerLow).padding(top = tokens.spacing.lg),
        )
    }
}
