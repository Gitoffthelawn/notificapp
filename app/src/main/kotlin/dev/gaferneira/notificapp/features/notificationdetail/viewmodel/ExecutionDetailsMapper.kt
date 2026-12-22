package dev.gaferneira.notificapp.features.notificationdetail.viewmodel

import dev.gaferneira.notificapp.domain.model.ActionType
import dev.gaferneira.notificapp.domain.model.Rule
import dev.gaferneira.notificapp.domain.model.RuleExecution
import dev.gaferneira.notificapp.domain.model.RuleField
import dev.gaferneira.notificapp.domain.model.getOpenAppName
import dev.gaferneira.notificapp.features.notificationdetail.contract.NotificationDetailContract.ExecutionWithDetails
import dev.gaferneira.notificapp.features.notificationdetail.contract.NotificationDetailContract.ExtractedFieldDisplay
import dev.gaferneira.notificapp.features.notificationdetail.contract.NotificationDetailContract.TriggeredActionDisplay

/**
 * Resolves names and types for a stored execution.
 *
 * Action types come from the execution's own per-action snapshot, never from the current rule, so an
 * edited or deleted action keeps its meaning in history. Extracted values likewise carry a snapshot of
 * their field's name and type, so a removed field still shows its original name; only the *current*
 * names of fields and of the rule are looked up in [rule].
 *
 * @param rule The rule that produced [execution], or `null` if it was deleted (the name then comes
 *   from the execution's own snapshot).
 * @param isRedactionSource Whether this execution's rule scrubbed the notification content.
 */
internal fun buildExecutionDetails(
    execution: RuleExecution,
    rule: Rule?,
    isRedactionSource: Boolean,
): ExecutionWithDetails {
    // Every field of every Extract-data action, enabled or not: a stored value stays labelled even
    // if the action was later disabled.
    val fieldsById: Map<String, RuleField> = rule?.actions.orEmpty().flatMap { it.fields }.associateBy { it.id }

    return ExecutionWithDetails(
        execution = execution,
        // Only an existing rule can be opened; null also covers a deleted (SET NULL) rule.
        ruleId = execution.ruleId.takeIf { rule != null },
        ruleName = rule?.name ?: execution.ruleName,
        extractedFields = execution.extractedValues.map { stored ->
            val field = stored.ruleFieldId?.let { fieldsById[it] }
            ExtractedFieldDisplay(
                fieldId = stored.ruleFieldId,
                fieldName = field?.name ?: stored.fieldName,
                fieldType = field?.fieldType ?: stored.fieldType,
                value = stored.valueText.orEmpty(),
            )
        },
        triggeredActions = execution.actionResults.map { result ->
            val action = rule?.actions?.firstOrNull { it.id == result.actionId }
            TriggeredActionDisplay(
                actionId = result.actionId,
                type = result.type,
                outcome = result.outcome,
                appName = action?.takeIf { result.type == ActionType.OPEN_APP }?.getOpenAppName(),
            )
        },
        wasRedactionSource = isRedactionSource,
    )
}
