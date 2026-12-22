package dev.gaferneira.notificapp.features.ruledetails.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.designsystem.component.AttentionRow
import dev.gaferneira.notificapp.core.designsystem.component.SheetOptionRow
import dev.gaferneira.notificapp.core.designsystem.theme.NotificappTheme
import dev.gaferneira.notificapp.features.ruledetails.domain.RuleHealthAction
import dev.gaferneira.notificapp.features.ruledetails.domain.RuleHealthIssue

private const val MAX_VISIBLE_ISSUES = 2

/**
 * Health findings as compact attention rows in the hero card: the first two, and a "+N more" button
 * that opens a sheet listing all of them when there are more.
 */
@Composable
internal fun RuleHealthRows(
    issues: List<RuleHealthIssue>,
    onIssueClick: (RuleHealthIssue) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (issues.isEmpty()) return
    val tokens = NotificappTheme.tokens
    var showAll by rememberSaveable { mutableStateOf(false) }
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(tokens.spacing.sm)) {
        issues.take(MAX_VISIBLE_ISSUES).forEach { issue ->
            AttentionRow(
                text = issue.text(),
                onClick = { onIssueClick(issue) },
                modifier = Modifier.testTag(RuleDetailsTestTags.HEALTH_ROW),
            )
        }
        val hidden = issues.size - MAX_VISIBLE_ISSUES
        if (hidden > 0) {
            TextButton(onClick = { showAll = true }, modifier = Modifier.testTag(RuleDetailsTestTags.HEALTH_MORE)) {
                Text(stringResource(R.string.rule_details_conditions_more, hidden))
            }
        }
    }
    if (showAll) {
        RuleHealthSheet(
            issues = issues,
            onIssueClick = {
                showAll = false
                onIssueClick(it)
            },
            onDismiss = { showAll = false },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RuleHealthSheet(issues: List<RuleHealthIssue>, onIssueClick: (RuleHealthIssue) -> Unit, onDismiss: () -> Unit) {
    val tokens = NotificappTheme.tokens
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = tokens.colors.card,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .testTag(RuleDetailsTestTags.HEALTH_SHEET),
            contentPadding = PaddingValues(horizontal = tokens.spacing.sm),
            verticalArrangement = Arrangement.spacedBy(tokens.spacing.xs),
        ) {
            item(key = "title") {
                Text(
                    text = stringResource(R.string.rule_details_health_sheet_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = tokens.colors.textPrimary,
                    modifier = Modifier
                        .padding(horizontal = tokens.spacing.md, vertical = tokens.spacing.sm)
                        .semantics { heading() },
                )
            }
            items(items = issues, key = { it::class.java.name }) { issue ->
                SheetOptionRow(
                    icon = Icons.Outlined.Warning,
                    title = issue.text(),
                    supportingText = issue.action.label(),
                    onClick = { onIssueClick(issue) },
                )
            }
        }
    }
}

@Composable
internal fun RuleHealthIssue.text(): String = when (this) {
    RuleHealthIssue.MonitoringPaused -> stringResource(R.string.rule_details_health_monitoring_paused)
    is RuleHealthIssue.UnmonitoredApps -> pluralStringResource(
        R.plurals.rule_details_health_unmonitored,
        appNames.size,
        appNames.size,
        appNames.first(),
    )
    RuleHealthIssue.InvalidPattern -> stringResource(R.string.rule_details_health_invalid_pattern)
    RuleHealthIssue.EmptyAnchors -> stringResource(R.string.rule_details_health_empty_anchors)
    RuleHealthIssue.CannotOpenNotifications -> stringResource(R.string.rule_details_health_cannot_open_notifications)
    is RuleHealthIssue.OpenAppMissing -> stringResource(R.string.rule_details_health_open_app_missing, appName)
    RuleHealthIssue.Idle -> stringResource(R.string.rule_details_health_idle)
}

@Composable
private fun RuleHealthAction.label(): String = stringResource(
    when (this) {
        RuleHealthAction.OPEN_APP_SELECTION -> R.string.rule_details_health_action_apps
        RuleHealthAction.OPEN_SETTINGS -> R.string.rule_details_health_action_settings
        RuleHealthAction.EDIT_RULE -> R.string.rule_details_health_action_edit
        RuleHealthAction.TEST_AGAINST_NOTIFICATION -> R.string.rule_details_test_against_notification
    },
)
