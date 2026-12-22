package dev.gaferneira.notificapp.features.ruleeditor.ui

import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.tooling.preview.Preview
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.designsystem.component.SheetAction
import dev.gaferneira.notificapp.core.designsystem.component.SheetScaffold
import dev.gaferneira.notificapp.core.designsystem.theme.NotificappTheme
import dev.gaferneira.notificapp.domain.model.BroadcastExtra
import dev.gaferneira.notificapp.domain.model.BroadcastPreset
import dev.gaferneira.notificapp.domain.model.defaults
import dev.gaferneira.notificapp.features.ruleeditor.contract.SendBroadcastContract.TOPIC
import dev.gaferneira.notificapp.features.ruleeditor.contract.SendBroadcastContract.UiState
import dev.gaferneira.notificapp.features.ruleeditor.contract.SendBroadcastContract.ValueEditor
import dev.gaferneira.notificapp.features.ruleeditor.ui.components.confirmLabelFor
import kotlinx.collections.immutable.persistentListOf

@Preview(widthDp = 390, heightDp = 850, showBackground = true)
@Preview(widthDp = 390, heightDp = 850, showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Preview(widthDp = 390, heightDp = 850, showBackground = true, fontScale = 2f)
@Composable
private fun AutomationBroadcastPreview() = BroadcastPreviewContent(
    state = UiState().withConfig(BroadcastPreset.AUTOMATION.defaults()),
)

@Preview(widthDp = 390, heightDp = 850, showBackground = true)
@Preview(widthDp = 390, heightDp = 850, showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Preview(widthDp = 390, heightDp = 850, showBackground = true, fontScale = 2f)
@Composable
private fun NtfyMissingBroadcastPreview() = BroadcastPreviewContent(
    state = UiState(ntfyInstalled = false).withConfig(
        BroadcastPreset.NTFY.defaults().let { config ->
            config.copy(extras = config.extras.map { if (it.key == TOPIC) it.copy(valueTemplate = "h7q2f9w6t3zn") else it })
        },
    ),
)

@Preview(widthDp = 390, heightDp = 850, showBackground = true)
@Preview(widthDp = 390, heightDp = 850, showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Preview(widthDp = 390, heightDp = 850, showBackground = true, fontScale = 2f)
@Composable
private fun CustomBroadcastPreview() = BroadcastPreviewContent(
    state = UiState().withConfig(
        BroadcastPreset.CUSTOM.defaults().copy(
            action = "com.example.RECEIVE_ORDER",
            targetPackage = "com.example.orders",
            extras = BroadcastPreset.CUSTOM.defaults().extras + BroadcastExtra("order", "Order: {{field.order_id}}"),
        ),
    ).copy(targetLabel = "Orders"),
    isEdit = true,
)

@Composable
private fun BroadcastPreviewContent(
    modifier: Modifier = Modifier,
    state: UiState,
    isEdit: Boolean = false,
) {
    NotificappTheme {
        SheetScaffold(
            modifier = modifier,
            title = stringResource(R.string.action_type_broadcast_label),
            primaryAction = SheetAction(label = confirmLabelFor(isEdit, addLabel = R.string.broadcast_add, editLabel = R.string.broadcast_save), onClick = {}, enabled = state.canAttemptSave),
            secondaryAction = SheetAction(label = stringResource(R.string.rule_editor_action_cancel), onClick = {}),
            footer = { BroadcastPrivacy(state = state) },
        ) {
            BroadcastContent(state = state, ruleFields = persistentListOf(), onEvent = {})
        }
    }
}

@Preview(widthDp = 390, heightDp = 850, showBackground = true)
@Preview(widthDp = 390, heightDp = 850, showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Preview(widthDp = 390, heightDp = 850, showBackground = true, fontScale = 2f)
@Composable
private fun BroadcastValueDialogPreview() {
    val state = UiState().withConfig(BroadcastPreset.CUSTOM.defaults())
    val row = state.extras.first().copy(value = TextFieldValue("Order: {{title}}"))
    NotificappTheme {
        BroadcastValueDialog(
            state = state.copy(valueEditor = ValueEditor(row, fixedKey = false)),
            ruleFields = persistentListOf(),
            onEvent = {},
        )
    }
}
