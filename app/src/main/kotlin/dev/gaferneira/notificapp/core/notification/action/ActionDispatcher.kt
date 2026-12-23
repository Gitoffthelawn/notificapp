package dev.gaferneira.notificapp.core.notification.action

import dev.gaferneira.notificapp.domain.action.ActionExecutor
import dev.gaferneira.notificapp.domain.model.ActionOutcome
import dev.gaferneira.notificapp.domain.model.ActionType
import dev.gaferneira.notificapp.domain.model.ExtractedFields
import dev.gaferneira.notificapp.domain.model.Notification
import dev.gaferneira.notificapp.domain.model.Rule
import dev.gaferneira.notificapp.domain.model.RuleAction
import kotlinx.coroutines.CancellationException
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Provider

/**
 * Looks up the [ActionExecutor] registered for each enabled [RuleAction]'s [ActionType] via Hilt
 * multibindings (`core/di/ActionModule.kt`) and runs it.
 *
 * Per ADR 010, a missing executor for a given [ActionType] yields an explicit
 * [ActionOutcome.SKIPPED] rather than a silent no-op, and an executor that throws yields
 * [ActionOutcome.FAILED] instead of crashing the pipeline.
 */
class ActionDispatcher @Inject constructor(
    private val executors: Map<ActionType, @JvmSuppressWildcards Provider<ActionExecutor>>,
) {

    /**
     * Execute all enabled [actions] against [notification], returning the outcome per action id.
     *
     * @param extractedFields The matched rule's extracted values (id, name, value), threaded to every executor.
     * @param rule The matched rule, for executors that need its identity.
     * @param onReason Called with the action id and reason code of an [ExplainingActionExecutor] that gave one.
     */
    suspend fun executeAll(
        notification: Notification,
        actions: List<RuleAction>,
        extractedFields: ExtractedFields = ExtractedFields.EMPTY,
        rule: Rule? = null,
        onReason: (String, String) -> Unit = { _, _ -> },
    ): Map<String, ActionOutcome> = actions.filter { it.isEnabled }.associate { action ->
        val outcome = executors[action.type]?.get()?.let { executor ->
            runCatching {
                when (executor) {
                    is ExplainingActionExecutor -> executor.explain(notification, action, rule)
                        .also { explained -> explained.reason?.let { onReason(action.id, it) } }
                        .outcome
                    is RuleAwareActionExecutor -> executor.execute(notification, action, extractedFields, rule)
                    else -> executor.execute(notification, action, extractedFields)
                }
            }
                .getOrElse { e ->
                    if (e is CancellationException) throw e
                    Timber.e(e, "Action ${action.type} failed")
                    ActionOutcome.FAILED
                }
        } ?: ActionOutcome.SKIPPED
        action.id to outcome
    }
}
