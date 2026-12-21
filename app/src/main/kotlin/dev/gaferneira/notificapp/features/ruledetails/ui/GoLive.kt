package dev.gaferneira.notificapp.features.ruledetails.ui

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.designsystem.theme.NotificappTheme
import dev.gaferneira.notificapp.core.ui.mapping.ui
import dev.gaferneira.notificapp.core.ui.text.summaryText
import dev.gaferneira.notificapp.domain.model.Rule
import dev.gaferneira.notificapp.domain.model.RuleAction
import dev.gaferneira.notificapp.domain.model.getTapActionTarget
import kotlinx.collections.immutable.persistentListOf

/** Confirmation dialog for going live; lists what will start running. */
@Composable
internal fun GoLiveDialog(
    rule: Rule,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.rule_details_go_live_dialog_title)) },
        text = { GoLiveDialogContent(rule = rule) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(stringResource(R.string.rule_details_go_live))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.rule_details_cancel))
            }
        },
    )
}

@Composable
internal fun GoLiveDialogContent(
    rule: Rule,
    modifier: Modifier = Modifier,
) {
    val enabledActions = rule.actions.filter { it.isEnabled }
    val tokens = NotificappTheme.tokens
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(tokens.spacing.sm)) {
        if (enabledActions.isEmpty()) {
            Text(stringResource(R.string.rule_details_go_live_dialog_no_actions))
        } else {
            Text(
                pluralStringResource(
                    R.plurals.rule_details_go_live_dialog_actions,
                    enabledActions.size,
                    enabledActions.size,
                ),
            )
            enabledActions.forEach { action ->
                val ui = action.type.ui()
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(tokens.spacing.md),
                ) {
                    Icon(
                        imageVector = ui.icon,
                        contentDescription = null,
                        tint = tokens.colorScheme.primary,
                        modifier = Modifier.size(tokens.sizes.icon),
                    )
                    Text(
                        text = action.getTapActionTarget()?.summaryText() ?: stringResource(ui.labelRes),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
            }
        }
        if (rule.deleteRawContentAfterExtraction) {
            Text(
                text = stringResource(R.string.rule_details_go_live_dialog_redaction),
                style = MaterialTheme.typography.bodySmall,
                color = tokens.colors.textSecondary,
            )
        }
    }
}

// region Previews

private fun previewDialogRule(): Rule = previewRule().copy(
    deleteRawContentAfterExtraction = true,
    actions = persistentListOf(
        RuleAction.createFlashAlert(id = "a1"),
        RuleAction.createAlarm(id = "a2"),
    ),
)

@Preview(showBackground = true)
@Composable
private fun GoLiveDialogContentPreview() {
    NotificappTheme {
        GoLiveDialogContent(rule = previewDialogRule(), modifier = Modifier.padding(NotificappTheme.tokens.spacing.lg))
    }
}

@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun GoLiveDialogContentPreviewDark() {
    NotificappTheme {
        GoLiveDialogContent(rule = previewDialogRule(), modifier = Modifier.padding(NotificappTheme.tokens.spacing.lg))
    }
}

// endregion
