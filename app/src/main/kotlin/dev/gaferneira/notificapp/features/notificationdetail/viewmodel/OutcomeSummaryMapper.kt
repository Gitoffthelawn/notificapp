package dev.gaferneira.notificapp.features.notificationdetail.viewmodel

import dev.gaferneira.notificapp.domain.model.ActionOutcome
import dev.gaferneira.notificapp.domain.model.opensScreen
import dev.gaferneira.notificapp.features.notificationdetail.contract.NotificationDetailContract.ActionResultChip
import dev.gaferneira.notificapp.features.notificationdetail.contract.NotificationDetailContract.ExecutionWithDetails
import dev.gaferneira.notificapp.features.notificationdetail.contract.NotificationDetailContract.OutcomeSummary
import dev.gaferneira.notificapp.features.notificationdetail.contract.NotificationDetailContract.SavedField
import dev.gaferneira.notificapp.features.notificationdetail.contract.NotificationDetailContract.SavedValue

/** How "bad" an outcome is when several executions ran the same action type: the worst one is shown. */
private val outcomePriority = listOf(ActionOutcome.FAILED, ActionOutcome.SUCCESS, ActionOutcome.SUPPRESSED, ActionOutcome.SKIPPED)

/**
 * Merges every execution into one answer to "what happened to this notification": how many executions (one per rule row) there were and how many of them were dry runs,
 * one chip per action type (dry runs run nothing, so they contribute none) and each saved field once.
 */
internal fun summarizeOutcome(executions: List<ExecutionWithDetails>): OutcomeSummary {
    val real = executions.filterNot { it.execution.wasDryRun }
    val actions = real.flatMap { it.triggeredActions }
    val chips = actions
        .filter { it.outcome != null }
        .groupBy { it.type to it.appName }
        .map { (key, actions) ->
            val (type, appName) = key
            val outcomes = actions.mapNotNull { it.outcome }
            ActionResultChip(type, outcomePriority.first { it in outcomes }, appName)
        }
    return OutcomeSummary(
        handledCount = executions.size,
        dryRunCount = executions.size - real.size,
        actions = chips,
        savedData = mergeSavedData(executions),
        openNotificationRequested = actions.any { it.type.opensScreen && it.outcome == ActionOutcome.SUCCESS },
    )
}

/** Same field name, same value: once. Same name, different values: each value, labelled with its rule. */
private fun mergeSavedData(executions: List<ExecutionWithDetails>): List<SavedField> = executions
    .flatMap { details -> details.extractedFields.map { field -> field.fieldName to SavedValue(field.value, details.ruleName, details.ruleId) } }
    .groupBy({ it.first }, { it.second })
    .map { (name, values) ->
        val distinctTexts = values.map { it.text }.distinct()
        SavedField(
            name = name,
            values = if (distinctTexts.size == 1) {
                listOf(SavedValue(distinctTexts.single(), ruleName = null, ruleId = values.firstNotNullOfOrNull { it.ruleId }))
            } else {
                values.distinct()
            },
        )
    }
