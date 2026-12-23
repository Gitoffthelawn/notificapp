package dev.gaferneira.notificapp.core.ui.text

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.domain.model.ActionOutcome
import dev.gaferneira.notificapp.domain.model.ActionResultReason
import dev.gaferneira.notificapp.domain.model.ActionType
import dev.gaferneira.notificapp.domain.model.opensScreen

/** The wording of a recorded outcome. An action that opens a screen can only report that it was requested. */
@StringRes
internal fun actionOutcomeLabelRes(outcome: ActionOutcome, type: ActionType): Int = when (outcome) {
    ActionOutcome.SUCCESS -> if (type.opensScreen) R.string.open_notification_outcome_requested else R.string.rule_trace_action_success
    ActionOutcome.FAILED -> R.string.rule_trace_action_failed
    ActionOutcome.SKIPPED -> R.string.rule_trace_action_skipped
    ActionOutcome.SUPPRESSED -> R.string.rule_trace_action_suppressed
}

/** A recorded [ActionResultReason] code in words; a code this version does not know is shown as stored. */
@Composable
internal fun reasonText(reason: String): String = when (reason) {
    ActionResultReason.SUPERSEDED_BY_DISMISS -> stringResource(R.string.rule_trace_reason_superseded_by_dismiss)
    ActionResultReason.SUPERSEDED_BY_SNOOZE -> stringResource(R.string.rule_trace_reason_superseded_by_snooze)
    ActionResultReason.FIRST_ALERTED -> stringResource(R.string.rule_trace_reason_first_alerted)
    ActionResultReason.REPEAT_MUTED -> stringResource(R.string.rule_trace_reason_repeat_muted)
    ActionResultReason.OLDER_DISMISSED -> stringResource(R.string.rule_trace_reason_older_dismissed)
    ActionResultReason.NOTHING_OLDER -> stringResource(R.string.rule_trace_reason_nothing_older)
    else -> reason
}
