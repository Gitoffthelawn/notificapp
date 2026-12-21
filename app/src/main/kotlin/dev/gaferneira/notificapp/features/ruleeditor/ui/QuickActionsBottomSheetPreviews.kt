package dev.gaferneira.notificapp.features.ruleeditor.ui

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.designsystem.component.SheetAction
import dev.gaferneira.notificapp.core.designsystem.component.SheetScaffold
import dev.gaferneira.notificapp.core.designsystem.theme.NotificappTheme
import dev.gaferneira.notificapp.domain.model.QUICK_ACTION_TEXT_KEY
import dev.gaferneira.notificapp.domain.model.QUICK_ACTION_URL_KEY
import dev.gaferneira.notificapp.domain.model.QuickActionButton
import dev.gaferneira.notificapp.domain.model.QuickActionKind
import dev.gaferneira.notificapp.domain.model.QuickActionsBodyTap
import dev.gaferneira.notificapp.features.ruleeditor.contract.QuickActionsContract.ButtonDraft
import dev.gaferneira.notificapp.features.ruleeditor.contract.QuickActionsContract.UiState
import dev.gaferneira.notificapp.features.ruleeditor.ui.components.confirmLabelFor
import kotlinx.collections.immutable.persistentListOf

@Preview(showBackground = true, name = "Quick actions - Empty")
@Preview(showBackground = true, name = "Quick actions - Empty dark", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun QuickActionsEmptyPreview() = QuickActionsPreviewContent(UiState())

@Preview(showBackground = true, name = "Quick actions - Three buttons", heightDp = 1400)
@Preview(showBackground = true, name = "Quick actions - Three buttons dark", heightDp = 1400, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun QuickActionsWithButtonsPreview() = QuickActionsPreviewContent(
    UiState(
        buttons =
        persistentListOf(
            ButtonDraft(
                "link",
                QuickActionButton(
                    QuickActionKind.OPEN_LINK,
                    params =
                    mapOf(
                        QUICK_ACTION_URL_KEY to "https://{{field.host}}/track",
                    ),
                ),
            ),
            ButtonDraft("copy", QuickActionButton(QuickActionKind.COPY, params = mapOf(QUICK_ACTION_TEXT_KEY to "{{content}}"))),
            ButtonDraft("details", QuickActionButton(QuickActionKind.DETAILS)),
        ),
    ),
)

@Preview(showBackground = true, name = "Quick actions - Expanded button", heightDp = 1500)
@Preview(showBackground = true, name = "Quick actions - Expanded button dark", heightDp = 1500, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun QuickActionsExpandedPreview() = QuickActionsPreviewContent(
    UiState(
        text = "Package {{field.carrier}} is on its way",
        bodyTap = QuickActionsBodyTap.DETAILS,
        buttons =
        persistentListOf(
            ButtonDraft("share", QuickActionButton(QuickActionKind.SHARE, "Share code", mapOf(QUICK_ACTION_TEXT_KEY to "{{content}}"))),
            ButtonDraft("details", QuickActionButton(QuickActionKind.DETAILS)),
        ),
        expandedButtonId = "share",
    ),
    hasEnabledDismiss = true,
)

@Preview(showBackground = true, name = "Quick actions - Error", heightDp = 1500)
@Preview(showBackground = true, name = "Quick actions - Error dark", heightDp = 1500, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun QuickActionsErrorPreview() = QuickActionsPreviewContent(
    UiState(
        buttons = persistentListOf(ButtonDraft("calendar", QuickActionButton(QuickActionKind.CALENDAR))),
        expandedButtonId = "calendar",
    ),
)

@Composable
private fun QuickActionsPreviewContent(
    state: UiState,
    hasEnabledDismiss: Boolean = false,
) {
    NotificappTheme {
        SheetScaffold(
            modifier = Modifier.background(NotificappTheme.tokens.colorScheme.surfaceContainerLow),
            title = stringResource(R.string.action_type_quick_actions_label),
            subtitle = stringResource(R.string.action_type_quick_actions_description),
            primaryAction = SheetAction(label = confirmLabelFor(isEdit = false), enabled = state.canSave, onClick = {}),
            secondaryAction = SheetAction(label = stringResource(R.string.rule_editor_action_cancel), onClick = {}),
        ) {
            QuickActionsContent(state = state, ruleFields = persistentListOf(), hasEnabledDismiss = hasEnabledDismiss, onAlsoDismiss = {}, onEvent = {})
        }
    }
}
