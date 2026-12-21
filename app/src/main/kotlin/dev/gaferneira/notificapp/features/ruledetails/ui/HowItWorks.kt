package dev.gaferneira.notificapp.features.ruledetails.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.style.Style
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.designsystem.component.FlowStepRow
import dev.gaferneira.notificapp.core.designsystem.component.HairlineDivider
import dev.gaferneira.notificapp.core.designsystem.component.IconBadge
import dev.gaferneira.notificapp.core.designsystem.component.NotificappCard
import dev.gaferneira.notificapp.core.designsystem.component.SectionHeader
import dev.gaferneira.notificapp.core.designsystem.component.rememberFlowChipWidth
import dev.gaferneira.notificapp.core.designsystem.theme.NotificappTheme
import dev.gaferneira.notificapp.core.designsystem.theme.tokens
import dev.gaferneira.notificapp.core.ui.mapping.ui
import dev.gaferneira.notificapp.core.ui.text.displayText
import dev.gaferneira.notificapp.core.ui.text.summaryText
import dev.gaferneira.notificapp.domain.model.ActionType
import dev.gaferneira.notificapp.domain.model.ConditionCombinator
import dev.gaferneira.notificapp.domain.model.Rule
import dev.gaferneira.notificapp.domain.model.RuleAction
import dev.gaferneira.notificapp.domain.model.RuleField
import dev.gaferneira.notificapp.domain.model.RuleSummary
import dev.gaferneira.notificapp.domain.model.getTapActionTarget
import dev.gaferneira.notificapp.domain.model.toSummary

private const val MAX_CONDITION_LINES = 2

private val compactBadgeStyle = Style { size(tokens.sizes.iconBadgeSmall) }

private enum class HowSheet { Conditions, Actions }

/**
 * "How it works" section: the same When -> Do anatomy as the rules explainer. The WHEN step shows
 * the app scope and the first conditions, the DO step one chip per action; each step opens a bottom
 * sheet with the full list. Which sheet is open is UI-local state.
 */
@Composable
internal fun HowItWorksSection(rule: Rule, modifier: Modifier = Modifier) {
    val tokens = NotificappTheme.tokens
    var sheet by rememberSaveable { mutableStateOf<HowSheet?>(null) }
    val summary = remember(rule) { rule.toSummary(includeDisabledActions = true) }
    val chipWidth = rememberFlowChipWidth()
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(tokens.spacing.headerGap)) {
        SectionHeader(title = stringResource(R.string.rule_details_section_how))
        NotificappCard {
            Column(verticalArrangement = Arrangement.spacedBy(tokens.spacing.xs)) {
                FlowStepRow(
                    label = stringResource(R.string.rules_explainer_when_label),
                    container = tokens.colorScheme.primaryContainer,
                    content = tokens.colorScheme.onPrimaryContainer,
                    chipMinWidth = chipWidth.width,
                    onChipMeasured = chipWidth::onMeasured,
                    showConnector = true,
                    modifier = Modifier.testTag(RuleDetailsTestTags.CONDITIONS_ROW),
                    onClick = { sheet = HowSheet.Conditions },
                    onClickLabel = stringResource(R.string.rule_details_open_conditions),
                ) { WhenBody(rule = rule, scope = summary.scope, fieldNames = summary.fieldNames) }
                FlowStepRow(
                    label = stringResource(R.string.rules_explainer_do_label),
                    container = tokens.colors.accentContainer,
                    content = tokens.colors.onAccentContainer,
                    chipMinWidth = chipWidth.width,
                    onChipMeasured = chipWidth::onMeasured,
                    showConnector = false,
                    modifier = Modifier.testTag(RuleDetailsTestTags.ACTIONS_ROW),
                    onClick = { sheet = HowSheet.Actions },
                    onClickLabel = stringResource(R.string.rule_details_open_actions),
                ) { DoBody(actions = rule.actions) }
            }
        }
    }
    when (sheet) {
        HowSheet.Conditions -> ConditionsSheet(rule = rule, fieldNames = summary.fieldNames, onDismiss = { sheet = null })
        HowSheet.Actions -> ActionsSheet(actions = rule.actions, onDismiss = { sheet = null })
        null -> Unit
    }
}

/** App scope pills, the combinator (several conditions only), then up to [MAX_CONDITION_LINES] condition lines and "+N more". */
@Composable
private fun WhenBody(rule: Rule, scope: RuleSummary.AppScope, fieldNames: Map<String, String>) {
    val tokens = NotificappTheme.tokens
    Column(verticalArrangement = Arrangement.spacedBy(tokens.spacing.xs)) {
        RuleScopeChips(scope = scope)
        if (rule.conditions.isEmpty()) {
            Text(
                text = stringResource(R.string.rule_details_no_conditions),
                style = MaterialTheme.typography.bodyMedium,
                color = tokens.colors.textSecondary,
            )
            return@Column
        }
        if (rule.conditions.size > 1) {
            Text(
                text = stringResource(logicTextRes(rule.conditionLogic)),
                style = MaterialTheme.typography.labelSmall,
                color = tokens.colors.textMuted,
            )
        }
        rule.conditions.take(MAX_CONDITION_LINES).forEach { condition ->
            Text(
                text = condition.displayText(fieldNames),
                style = MaterialTheme.typography.bodyMedium,
                color = tokens.colors.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        val more = rule.conditions.size - MAX_CONDITION_LINES
        if (more > 0) {
            Text(
                text = stringResource(R.string.rule_details_conditions_more, more),
                style = MaterialTheme.typography.bodySmall,
                color = tokens.colors.textMuted,
            )
        }
    }
}

private fun logicTextRes(logic: ConditionCombinator) = if (logic == ConditionCombinator.ALL) {
    R.string.rule_details_logic_all
} else {
    R.string.rule_details_logic_any
}

/** One chip per action (icon + label); disabled actions are muted and say so. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DoBody(actions: List<RuleAction>) {
    val tokens = NotificappTheme.tokens
    if (actions.isEmpty()) {
        Text(
            text = stringResource(R.string.rule_details_no_actions),
            style = MaterialTheme.typography.bodyMedium,
            color = tokens.colors.textSecondary,
        )
        return
    }
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(tokens.spacing.sm),
        verticalArrangement = Arrangement.spacedBy(tokens.spacing.sm),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        actions.forEach { action ->
            val ui = action.type.ui()
            val label = action.getTapActionTarget()?.summaryText() ?: stringResource(ui.labelRes)
            val color = if (action.isEnabled) tokens.colorScheme.onSurfaceVariant else tokens.colors.textMuted
            ScopeChip(
                text = if (action.isEnabled) {
                    label
                } else {
                    stringResource(R.string.rule_details_action_chip_disabled, label, stringResource(R.string.rule_details_action_disabled))
                },
                contentColor = color,
            ) {
                Icon(
                    imageVector = ui.icon,
                    contentDescription = null,
                    tint = color,
                    modifier = Modifier.size(tokens.sizes.iconSmall),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DetailsSheet(
    title: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val tokens = NotificappTheme.tokens
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        modifier = modifier,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = tokens.colors.card,
    ) {
        Column(
            modifier = Modifier
                .padding(horizontal = tokens.spacing.lg)
                .padding(bottom = tokens.spacing.lg)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(tokens.spacing.xs),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = tokens.colors.textPrimary,
                modifier = Modifier
                    .padding(vertical = tokens.spacing.sm)
                    .semantics { heading() },
            )
            content()
        }
    }
}

@Composable
private fun ConditionsSheet(rule: Rule, fieldNames: Map<String, String>, onDismiss: () -> Unit) {
    val tokens = NotificappTheme.tokens
    DetailsSheet(
        title = stringResource(R.string.rule_details_conditions_title),
        onDismiss = onDismiss,
        modifier = Modifier.testTag(RuleDetailsTestTags.CONDITIONS_SHEET),
    ) {
        if (rule.conditions.isEmpty()) {
            Text(
                text = stringResource(R.string.rule_details_no_conditions),
                style = MaterialTheme.typography.bodyMedium,
                color = tokens.colors.textSecondary,
            )
            return@DetailsSheet
        }
        if (rule.conditions.size > 1) {
            Text(
                text = stringResource(logicTextRes(rule.conditionLogic)),
                style = MaterialTheme.typography.bodySmall,
                color = tokens.colors.textSecondary,
                modifier = Modifier.padding(bottom = tokens.spacing.sm),
            )
        }
        rule.conditions.forEachIndexed { index, condition ->
            if (index > 0) HairlineDivider()
            Text(
                text = condition.displayText(fieldNames),
                style = MaterialTheme.typography.bodyMedium,
                color = tokens.colors.textPrimary,
                modifier = Modifier.padding(vertical = tokens.spacing.md),
            )
        }
    }
}

@Composable
private fun ActionsSheet(actions: List<RuleAction>, onDismiss: () -> Unit) {
    val tokens = NotificappTheme.tokens
    DetailsSheet(
        title = stringResource(R.string.rule_details_actions_title),
        onDismiss = onDismiss,
        modifier = Modifier.testTag(RuleDetailsTestTags.ACTIONS_SHEET),
    ) {
        if (actions.isEmpty()) {
            Text(
                text = stringResource(R.string.rule_details_no_actions),
                style = MaterialTheme.typography.bodyMedium,
                color = tokens.colors.textSecondary,
            )
        }
        actions.forEachIndexed { index, action ->
            if (index > 0) HairlineDivider()
            ActionDetailRow(action = action)
        }
    }
}

@Composable
private fun ActionDetailRow(action: RuleAction) {
    val tokens = NotificappTheme.tokens
    val ui = action.type.ui()
    Column(modifier = Modifier.padding(vertical = tokens.spacing.md)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(tokens.spacing.md),
        ) {
            IconBadge(icon = ui.icon, style = compactBadgeStyle)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(ui.labelRes),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Medium,
                    color = tokens.colors.textPrimary,
                )
                Text(
                    text = action.getTapActionTarget()?.summaryText() ?: stringResource(ui.descriptionRes),
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.colors.textSecondary,
                )
            }
            if (!action.isEnabled) {
                Text(
                    text = stringResource(R.string.rule_details_action_disabled),
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.colors.textMuted,
                )
            }
        }
        if (action.type == ActionType.SAVE_DATA && action.fields.isNotEmpty()) {
            ExtractedFields(fields = action.fields)
        }
    }
}

@Composable
private fun ExtractedFields(fields: List<RuleField>) {
    val tokens = NotificappTheme.tokens
    Column(
        modifier = Modifier.padding(start = tokens.sizes.iconBadgeSmall + tokens.spacing.md, top = tokens.spacing.xs),
    ) {
        Text(
            text = stringResource(R.string.rule_details_extracted_fields),
            style = MaterialTheme.typography.labelMedium,
            color = tokens.colors.textSecondary,
        )
        val required = stringResource(R.string.rule_details_field_required)
        fields.forEach { field ->
            Text(
                text = if (field.isRequired) "${field.name} ($required)" else field.name,
                style = MaterialTheme.typography.bodyMedium,
                color = tokens.colors.textPrimary,
                modifier = Modifier.padding(top = tokens.spacing.xxs),
            )
        }
    }
}
