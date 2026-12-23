package dev.gaferneira.notificapp.features.ruletrace.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.designsystem.theme.NotificappTheme
import dev.gaferneira.notificapp.core.ui.mapping.ui
import dev.gaferneira.notificapp.core.ui.text.displayText
import dev.gaferneira.notificapp.core.ui.text.reasonText
import dev.gaferneira.notificapp.domain.model.ActionOutcome
import dev.gaferneira.notificapp.domain.model.ConditionCombinator
import dev.gaferneira.notificapp.features.ruletrace.contract.RuleTraceContract.ActionLineUi
import dev.gaferneira.notificapp.features.ruletrace.contract.RuleTraceContract.ConditionNodeUi
import dev.gaferneira.notificapp.features.ruletrace.contract.RuleTraceContract.ExtractedFieldUi
import dev.gaferneira.notificapp.features.ruletrace.contract.RuleTraceContract.TraceStepUi
import dev.gaferneira.notificapp.features.ruletrace.domain.ActionsBasis
import dev.gaferneira.notificapp.features.ruletrace.domain.StepOutcome

/** The body of an open step: what was checked and what was found. */
@Composable
internal fun StepDetails(step: TraceStepUi, fieldNames: Map<String, String>, modifier: Modifier = Modifier) {
    val tokens = NotificappTheme.tokens
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(tokens.spacing.sm)) {
        when (step) {
            is TraceStepUi.Captured -> CapturedDetails(step)
            is TraceStepUi.RuleState -> DetailText(
                stringResource(
                    when {
                        !step.isActive -> R.string.rule_trace_detail_rule_off
                        step.dryRun -> R.string.rule_trace_detail_rule_dry_run
                        else -> R.string.rule_trace_detail_rule_on
                    },
                ),
            )
            is TraceStepUi.AppScope -> DetailText(step.scope.detailText())
            is TraceStepUi.Extraction -> ExtractionDetails(step)
            is TraceStepUi.Conditions -> ConditionTree(step, fieldNames)
            is TraceStepUi.Actions -> ActionDetails(step)
        }
    }
}

@Composable
private fun DetailText(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = NotificappTheme.tokens.colors.textSecondary,
        modifier = modifier,
    )
}

@Composable
private fun CapturedDetails(step: TraceStepUi.Captured) {
    DetailText(stringResource(R.string.rule_trace_detail_captured))
    if (step.appMonitored == false) DetailText(stringResource(R.string.rule_trace_detail_app_not_monitored, step.appName))
    if (step.monitoringPaused) DetailText(stringResource(R.string.rule_trace_detail_paused))
}

@Composable
private fun ExtractionDetails(step: TraceStepUi.Extraction) {
    val fields = step.fields
    when {
        fields == null -> DetailText(stringResource(R.string.rule_trace_extraction_not_run))
        fields.isEmpty() -> DetailText(stringResource(R.string.rule_trace_extraction_none))
        else -> {
            if (step.contentRedacted) DetailText(stringResource(R.string.rule_trace_extraction_redacted))
            fields.forEach { ExtractedFieldRow(it) }
        }
    }
}

@Composable
private fun ExtractedFieldRow(field: ExtractedFieldUi) {
    val tokens = NotificappTheme.tokens
    val failed = field.failure != null
    Row(horizontalArrangement = Arrangement.spacedBy(tokens.spacing.sm), verticalAlignment = Alignment.Top) {
        OutcomeGlyph(if (failed) StepOutcome.WARNING else StepOutcome.PASSED, Modifier.padding(top = tokens.spacing.xxs))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = field.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, color = tokens.colors.textPrimary)
            Text(
                text = field.failure?.asString() ?: field.value.orEmpty(),
                style = MaterialTheme.typography.bodySmall,
                color = if (failed) tokens.colors.onWarningContainer else tokens.colors.textSecondary,
            )
        }
    }
}

@Composable
private fun ActionDetails(step: TraceStepUi.Actions) {
    when (step.basis) {
        ActionsBasis.NOT_MATCHED -> DetailText(stringResource(R.string.rule_trace_actions_not_matched_detail))
        ActionsBasis.RECORD_ONLY -> DetailText(stringResource(R.string.rule_trace_actions_record_only_detail))
        ActionsBasis.RECORDED, ActionsBasis.PLANNED -> if (step.actions.isEmpty()) {
            DetailText(stringResource(R.string.rule_trace_actions_none))
        } else {
            step.actions.forEach { ActionLineRow(it) }
        }
    }
}

@Composable
private fun ActionLineRow(line: ActionLineUi) {
    val tokens = NotificappTheme.tokens
    val ui = line.type.ui()
    Row(horizontalArrangement = Arrangement.spacedBy(tokens.spacing.sm), verticalAlignment = Alignment.CenterVertically) {
        Icon(imageVector = ui.icon, contentDescription = null, tint = tokens.colors.textSecondary, modifier = Modifier.size(tokens.sizes.iconSmall))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = line.actionText(),
                style = MaterialTheme.typography.bodyMedium,
                color = tokens.colors.textPrimary,
            )
            line.reason?.let { DetailText(reasonText(it)) }
        }
        Text(text = line.outcomeLabel(), style = MaterialTheme.typography.labelMedium, color = line.outcome.color())
    }
}

@Composable
private fun ActionOutcome?.color() = when (this) {
    ActionOutcome.FAILED -> NotificappTheme.tokens.colorScheme.error
    ActionOutcome.SUCCESS -> NotificappTheme.tokens.colors.success
    else -> NotificappTheme.tokens.colors.textSecondary
}

/** The evaluated conditions: ALL/ANY headers indented by depth, each leaf with its wording and what was seen. */
@Composable
private fun ConditionTree(step: TraceStepUi.Conditions, fieldNames: Map<String, String>) {
    if (!step.hasConditions) {
        DetailText(stringResource(R.string.rule_trace_conditions_none))
        return
    }
    step.nodes.forEach { node ->
        val indent = NotificappTheme.tokens.spacing.lg * node.depth
        when (node) {
            is ConditionNodeUi.Group -> GroupRow(node, Modifier.padding(start = indent))
            is ConditionNodeUi.Leaf -> LeafRow(node, fieldNames, Modifier.padding(start = indent))
        }
    }
}

@Composable
private fun GroupRow(node: ConditionNodeUi.Group, modifier: Modifier = Modifier) {
    val tokens = NotificappTheme.tokens
    Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(tokens.spacing.sm), verticalAlignment = Alignment.CenterVertically) {
        OutcomeGlyph(node.outcome)
        Text(
            text = stringResource(if (node.combinator == ConditionCombinator.ALL) R.string.rule_trace_group_all else R.string.rule_trace_group_any),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = if (node.outcome == StepOutcome.NOT_EVALUATED) tokens.colors.textMuted else tokens.colors.textPrimary,
        )
    }
}

@Composable
private fun LeafRow(node: ConditionNodeUi.Leaf, fieldNames: Map<String, String>, modifier: Modifier = Modifier) {
    val tokens = NotificappTheme.tokens
    val muted = node.outcome == StepOutcome.NOT_EVALUATED
    Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(tokens.spacing.sm), verticalAlignment = Alignment.Top) {
        OutcomeGlyph(node.outcome, Modifier.padding(top = tokens.spacing.xxs))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = node.condition.displayText(fieldNames),
                style = MaterialTheme.typography.bodyMedium,
                color = if (muted) tokens.colors.textMuted else tokens.colors.textPrimary,
            )
            Text(
                text = node.seen.text(),
                style = MaterialTheme.typography.bodySmall,
                color = when (node.outcome) {
                    StepOutcome.FAILED -> tokens.colorScheme.error
                    StepOutcome.NOT_EVALUATED -> tokens.colors.textMuted
                    else -> tokens.colors.textSecondary
                },
            )
        }
    }
}
