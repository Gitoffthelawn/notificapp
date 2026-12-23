package dev.gaferneira.notificapp.features.ruleeditor.ui

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.designsystem.component.SheetAction
import dev.gaferneira.notificapp.core.designsystem.component.SheetOptionRow
import dev.gaferneira.notificapp.core.designsystem.component.SheetScaffold
import dev.gaferneira.notificapp.core.designsystem.theme.NotificappTheme
import dev.gaferneira.notificapp.core.ui.mvi.CollectOneOffEffects
import dev.gaferneira.notificapp.domain.model.KeepLatestScope
import dev.gaferneira.notificapp.domain.model.RuleAction
import dev.gaferneira.notificapp.features.ruleeditor.contract.KeepLatestContract.UiEffect
import dev.gaferneira.notificapp.features.ruleeditor.contract.KeepLatestContract.UiEvent
import dev.gaferneira.notificapp.features.ruleeditor.contract.KeepLatestContract.UiState
import dev.gaferneira.notificapp.features.ruleeditor.ui.components.ActionConfigSheet
import dev.gaferneira.notificapp.features.ruleeditor.ui.components.confirmLabelFor
import dev.gaferneira.notificapp.features.ruleeditor.viewmodel.KeepLatestViewModel

/** Adds the Keep only the latest action (rule-action-authoring spec). */
@Composable
internal fun KeepLatestBottomSheet(
    modifier: Modifier = Modifier,
    initial: RuleAction?,
    onSave: (RuleAction) -> Unit,
    onDismiss: () -> Unit,
    viewModel: KeepLatestViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(initial) { viewModel.onEvent(UiEvent.Initialize(initial)) }
    CollectOneOffEffects(viewModel.effect) { effect ->
        when (effect) {
            is UiEffect.Save -> onSave(effect.action)
        }
    }

    ActionConfigSheet(
        modifier = modifier,
        title = stringResource(R.string.action_type_keep_latest_label),
        confirmLabel = confirmLabelFor(isEdit = initial != null),
        confirmModifier = Modifier.testTag(RuleEditorTestTags.KEEP_LATEST_CONFIRM),
        onConfirm = { viewModel.onEvent(UiEvent.Confirm) },
        onDismiss = {
            viewModel.onEvent(UiEvent.Dismiss)
            onDismiss()
        },
    ) {
        KeepLatestContent(state = state, onEvent = viewModel::onEvent)
    }
}

@Composable
internal fun KeepLatestContent(
    modifier: Modifier = Modifier,
    state: UiState,
    onEvent: (UiEvent) -> Unit,
) {
    val tokens = NotificappTheme.tokens
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(tokens.spacing.md)) {
        Text(
            text = stringResource(R.string.keep_latest_rule_message),
            style = MaterialTheme.typography.bodyMedium,
            color = tokens.colors.textPrimary,
        )
        Column(modifier = Modifier.selectableGroup()) {
            SheetOptionRow(
                icon = Icons.AutoMirrored.Filled.Chat,
                title = stringResource(R.string.keep_latest_scope_conversation),
                supportingText = stringResource(R.string.keep_latest_scope_conversation_supporting),
                selected = state.scope == KeepLatestScope.CONVERSATION,
                onClick = { onEvent(UiEvent.SelectScope(KeepLatestScope.CONVERSATION)) },
                modifier = Modifier.testTag(RuleEditorTestTags.KEEP_LATEST_CONVERSATION),
            )
            SheetOptionRow(
                icon = Icons.Default.Apps,
                title = stringResource(R.string.keep_latest_scope_app),
                supportingText = stringResource(R.string.keep_latest_scope_app_supporting),
                selected = state.scope == KeepLatestScope.APP,
                onClick = { onEvent(UiEvent.SelectScope(KeepLatestScope.APP)) },
                modifier = Modifier.testTag(RuleEditorTestTags.KEEP_LATEST_APP),
            )
        }
    }
}

@Composable
private fun KeepLatestPreviewContent(state: UiState) {
    NotificappTheme {
        SheetScaffold(
            title = stringResource(R.string.action_type_keep_latest_label),
            primaryAction = SheetAction(label = confirmLabelFor(isEdit = false), onClick = {}),
            secondaryAction = SheetAction(label = stringResource(R.string.rule_editor_action_cancel), onClick = {}),
        ) {
            KeepLatestContent(state = state, onEvent = {})
        }
    }
}

@Preview(widthDp = 320, heightDp = 600, showBackground = true)
@Preview(widthDp = 320, heightDp = 600, showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES, locale = "es")
@Composable
private fun KeepLatestConversationPreview() = KeepLatestPreviewContent(UiState())

@Preview(widthDp = 320, heightDp = 600, fontScale = 1.3f, showBackground = true)
@Preview(widthDp = 320, heightDp = 600, fontScale = 1.3f, showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES, locale = "es")
@Composable
private fun KeepLatestAppPreview() = KeepLatestPreviewContent(UiState(scope = KeepLatestScope.APP))
