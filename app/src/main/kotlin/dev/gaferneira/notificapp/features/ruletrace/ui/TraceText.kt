package dev.gaferneira.notificapp.features.ruletrace.ui

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.ui.mapping.ui
import dev.gaferneira.notificapp.core.ui.text.displayText
import dev.gaferneira.notificapp.core.ui.text.muteRepeatsActionText
import dev.gaferneira.notificapp.core.ui.text.openAppActionText
import dev.gaferneira.notificapp.core.ui.text.openNotificationActionText
import dev.gaferneira.notificapp.core.ui.text.quickActionsSummaryText
import dev.gaferneira.notificapp.core.ui.text.summaryText
import dev.gaferneira.notificapp.domain.model.ActionOutcome
import dev.gaferneira.notificapp.domain.model.ActionResultReason
import dev.gaferneira.notificapp.domain.model.ActionType
import dev.gaferneira.notificapp.domain.model.RuleSummary
import dev.gaferneira.notificapp.domain.model.opensScreen
import dev.gaferneira.notificapp.features.ruletrace.contract.RuleTraceContract.ActionLineUi
import dev.gaferneira.notificapp.features.ruletrace.contract.RuleTraceContract.ConditionNodeUi
import dev.gaferneira.notificapp.features.ruletrace.contract.RuleTraceContract.SeenValue
import dev.gaferneira.notificapp.features.ruletrace.contract.RuleTraceContract.TraceStepUi
import dev.gaferneira.notificapp.features.ruletrace.contract.RuleTraceContract.UiState
import dev.gaferneira.notificapp.features.ruletrace.contract.RuleTraceContract.Verdict
import dev.gaferneira.notificapp.features.ruletrace.domain.ActionsBasis
import dev.gaferneira.notificapp.features.ruletrace.domain.StepOutcome
import dev.gaferneira.notificapp.features.ruletrace.domain.TraceStepKind
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle

/** Wording of the trace, resolved from resources (the models carry plain data only). */

@Composable
internal fun Verdict.headline(fieldNames: Map<String, String>): String = when (this) {
    Verdict.Ran -> stringResource(R.string.rule_trace_verdict_ran)
    Verdict.DryRun -> stringResource(R.string.rule_trace_verdict_dry_run)
    Verdict.RuleOff -> stringResource(R.string.rule_trace_verdict_rule_off)
    Verdict.AppExcluded -> stringResource(R.string.rule_trace_verdict_app_excluded)
    is Verdict.ConditionsFailed -> when {
        noneMatched -> stringResource(R.string.rule_trace_verdict_none_matched)
        condition != null -> stringResource(R.string.rule_trace_verdict_condition_failed, condition.displayText(fieldNames))
        else -> stringResource(R.string.rule_trace_verdict_condition_unknown)
    }
    Verdict.ActionFailed -> stringResource(R.string.rule_trace_verdict_action_failed)
    Verdict.Inconclusive -> stringResource(R.string.rule_trace_verdict_inconclusive)
}

/** The condition wording of every leaf by condition id, for the share text (resolved here because it needs resources). */
@Composable
internal fun UiState.conditionTexts(): Map<String, String> = steps
    .filterIsInstance<TraceStepUi.Conditions>()
    .flatMap { it.nodes }
    .filterIsInstance<ConditionNodeUi.Leaf>()
    .associate { it.condition.id to it.condition.displayText(fieldNames) }

@Composable
internal fun UiState.actionTexts(): Map<ActionLineUi, String> = steps
    .filterIsInstance<TraceStepUi.Actions>()
    .flatMap { it.actions }
    .filter {
        it.type == ActionType.TAP_NOTIFICATION_ACTION || it.type == ActionType.QUICK_ACTIONS || it.type.opensScreen || it.muteRepeatsWindowMinutes != null
    }
    .associateWith { it.actionText() }

@Composable
internal fun ActionLineUi.actionText(): String = tapTarget?.summaryText() ?: quickActionButtons.quickActionsSummaryText() ?: openAppActionText(openAppName, lockedBehavior) ?: lockedBehavior?.openNotificationActionText() ?: muteRepeatsActionText(muteRepeatsWindowMinutes) ?: stringResource(type.ui().labelRes)

@StringRes
internal fun TraceStepKind.titleRes(): Int = when (this) {
    TraceStepKind.CAPTURED -> R.string.rule_trace_step_captured
    TraceStepKind.RULE_STATE -> R.string.rule_trace_step_rule_state
    TraceStepKind.APP_SCOPE -> R.string.rule_trace_step_app_scope
    TraceStepKind.EXTRACTION -> R.string.rule_trace_step_extraction
    TraceStepKind.CONDITIONS -> R.string.rule_trace_step_conditions
    TraceStepKind.ACTIONS -> R.string.rule_trace_step_actions
}

/** "the rule is off" / "the app is excluded": the gate that stops a later step. */
@Composable
internal fun TraceStepKind.gateText(): String = when (this) {
    TraceStepKind.RULE_STATE -> stringResource(R.string.rule_trace_gate_rule_state)
    TraceStepKind.APP_SCOPE -> stringResource(R.string.rule_trace_gate_app_scope)
    else -> stringResource(titleRes())
}

/** One collapsed line under a step's title. */
@Suppress("CyclomaticComplexMethod") // flat exhaustive when over the step/seen variants: one branch per case
@Composable
internal fun TraceStepUi.summary(): String = when (this) {
    is TraceStepUi.Captured -> stringResource(R.string.rule_trace_summary_captured, appName)
    is TraceStepUi.RuleState -> stringResource(
        when {
            !isActive -> R.string.rule_trace_summary_rule_off
            dryRun -> R.string.rule_trace_summary_rule_dry_run
            else -> R.string.rule_trace_summary_rule_on
        },
    )
    is TraceStepUi.AppScope -> stringResource(
        if (included) R.string.rule_trace_summary_app_included else R.string.rule_trace_summary_app_excluded,
        appName,
    )
    is TraceStepUi.Extraction -> when {
        fields == null -> stringResource(R.string.rule_trace_summary_not_checked)
        fields.isEmpty() -> stringResource(R.string.rule_trace_summary_extraction_none)
        else -> stringResource(R.string.rule_trace_summary_extraction_count, fields.count { it.failure == null }, fields.size)
    }
    is TraceStepUi.Conditions -> stringResource(
        when (outcome) {
            StepOutcome.PASSED -> if (hasConditions) R.string.rule_trace_summary_conditions_passed else R.string.rule_trace_summary_conditions_none
            StepOutcome.FAILED -> R.string.rule_trace_summary_conditions_failed
            StepOutcome.INFO -> R.string.rule_trace_summary_conditions_unavailable
            else -> R.string.rule_trace_summary_not_checked
        },
    )
    is TraceStepUi.Actions -> stringResource(
        when (basis) {
            ActionsBasis.RECORDED -> R.string.rule_trace_summary_actions_recorded
            ActionsBasis.PLANNED -> R.string.rule_trace_summary_actions_planned
            ActionsBasis.RECORD_ONLY -> R.string.rule_trace_summary_actions_record_only
            ActionsBasis.NOT_MATCHED -> R.string.rule_trace_summary_not_checked
        },
    )
}

@Composable
internal fun RuleSummary.AppScope.detailText(): String = when (this) {
    RuleSummary.AppScope.AllApps -> stringResource(R.string.rule_trace_detail_scope_all)
    is RuleSummary.AppScope.Only -> stringResource(R.string.rule_trace_detail_scope_only, apps.joinToString { it.name })
    is RuleSummary.AppScope.Except -> stringResource(R.string.rule_trace_detail_scope_except, apps.joinToString { it.name })
}

@Composable
internal fun ActionLineUi.outcomeLabel(): String = stringResource(
    when (outcome) {
        ActionOutcome.SUCCESS -> if (type.opensScreen) R.string.open_notification_outcome_requested else R.string.rule_trace_action_success
        ActionOutcome.FAILED -> R.string.rule_trace_action_failed
        ActionOutcome.SKIPPED -> R.string.rule_trace_action_skipped
        ActionOutcome.SUPPRESSED -> R.string.rule_trace_action_suppressed
        null -> R.string.rule_trace_action_would_run
    },
)

/** A recorded [ActionResultReason] code in words; a code this version does not know is shown as stored. */
@Composable
internal fun reasonText(reason: String): String = when (reason) {
    ActionResultReason.SUPERSEDED_BY_DISMISS -> stringResource(R.string.rule_trace_reason_superseded_by_dismiss)
    ActionResultReason.SUPERSEDED_BY_SNOOZE -> stringResource(R.string.rule_trace_reason_superseded_by_snooze)
    ActionResultReason.FIRST_ALERTED -> stringResource(R.string.rule_trace_reason_first_alerted)
    ActionResultReason.REPEAT_MUTED -> stringResource(R.string.rule_trace_reason_repeat_muted)
    else -> reason
}

/** What the notification had for a condition ("Saw: ..."), or the reason there is nothing to compare. */
@Suppress("CyclomaticComplexMethod") // flat exhaustive when over the step/seen variants: one branch per case
@Composable
internal fun SeenValue?.text(): String {
    val locale = LocalConfiguration.current.locales[0]
    return when (this) {
        null -> stringResource(R.string.rule_trace_seen_not_checked)
        is SeenValue.Text -> value?.let { stringResource(R.string.rule_trace_seen_text, it) } ?: stringResource(R.string.rule_trace_seen_empty)
        is SeenValue.TitleOrContent -> stringResource(
            R.string.rule_trace_seen_title_content,
            title ?: stringResource(R.string.rule_trace_seen_empty_value),
            content ?: stringResource(R.string.rule_trace_seen_empty_value),
        )
        is SeenValue.Day -> stringResource(R.string.rule_trace_seen_value, day.getDisplayName(TextStyle.FULL_STANDALONE, locale))
        is SeenValue.Time -> stringResource(R.string.rule_trace_seen_value, DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale).format(time))
        is SeenValue.Extracted -> text?.let { stringResource(R.string.rule_trace_seen_value, it) } ?: stringResource(R.string.rule_trace_seen_no_value)
        is SeenValue.Detected -> text?.let { stringResource(R.string.rule_trace_seen_value, it) } ?: stringResource(R.string.rule_trace_seen_nothing_detected)
        is SeenValue.InvalidPattern -> stringResource(R.string.rule_trace_seen_invalid_pattern, pattern)
        SeenValue.Unavailable -> stringResource(R.string.rule_trace_seen_unavailable)
    }
}
