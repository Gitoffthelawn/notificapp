package dev.gaferneira.notificapp.features.ruletrace.domain

import dev.gaferneira.notificapp.core.common.Failure
import dev.gaferneira.notificapp.core.di.Dispatcher
import dev.gaferneira.notificapp.core.di.DispatcherType
import dev.gaferneira.notificapp.core.extraction.ConditionTrace
import dev.gaferneira.notificapp.core.extraction.ConditionsTrace
import dev.gaferneira.notificapp.core.extraction.ExtractionResult
import dev.gaferneira.notificapp.core.extraction.Observed
import dev.gaferneira.notificapp.core.extraction.RuleEngine
import dev.gaferneira.notificapp.core.extraction.RuleTrace
import dev.gaferneira.notificapp.core.extraction.TraceOutcome
import dev.gaferneira.notificapp.domain.model.ActionOutcome
import dev.gaferneira.notificapp.domain.model.ActionType
import dev.gaferneira.notificapp.domain.model.MatchingCondition
import dev.gaferneira.notificapp.domain.model.Notification
import dev.gaferneira.notificapp.domain.model.Rule
import dev.gaferneira.notificapp.domain.model.RuleAction
import dev.gaferneira.notificapp.domain.model.RuleExecution
import dev.gaferneira.notificapp.domain.model.RuleSummary
import dev.gaferneira.notificapp.domain.model.appScope
import dev.gaferneira.notificapp.domain.model.getOpenAppName
import dev.gaferneira.notificapp.domain.model.getQuickActionButtons
import dev.gaferneira.notificapp.domain.model.getTapActionTarget
import dev.gaferneira.notificapp.domain.model.muteRepeatsWindowMinutesOrNull
import dev.gaferneira.notificapp.domain.model.summaryLockedBehavior
import dev.gaferneira.notificapp.domain.repository.NotificationRepository
import dev.gaferneira.notificapp.domain.repository.RuleExecutionRepository
import dev.gaferneira.notificapp.domain.repository.RuleRepository
import dev.gaferneira.notificapp.domain.repository.SelectedAppRepository
import dev.gaferneira.notificapp.domain.repository.UserPreferencesRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException

/** A rule with the trace of why it did (or didn't) run on one notification. */
data class TracedRule(val rule: Rule, val report: RuleTraceReport) {
    /**
     * The rule is scoped to OTHER apps (an "only these apps" list without this one) yet its conditions match this
     * notification: the likeliest reason the user expected it to run. An "except" list that names the app is a
     * deliberate exclusion, not this.
     */
    val isWrongApp: Boolean
        get() {
            val scope = report.steps.filterIsInstance<TraceStep.AppScope>().firstOrNull() ?: return false
            return !scope.included && scope.scope !is RuleSummary.AppScope.Except
        }
}

/**
 * Replays [ruleId] against the stored [notificationId] and assembles a [RuleTraceReport]: captured,
 * rule state, app scope, extraction, conditions and actions, in that order.
 *
 * Design decisions:
 * - Replay, don't record: the CURRENT rule is evaluated by [RuleEngine.trace]; if it was edited since the
 *   notification arrived, [RuleTraceReport.ruleChangedSinceNotification] says so.
 * - Time conditions use the notification's arrival wall clock (timestamp + its stored UTC offset), exactly
 *   like `ProcessNotificationUseCase`, never "now".
 * - Gates (rule off, app scope excluded) do not stop the replay: later steps are still computed and carry
 *   [TraceStep.blockedBy] naming the first failing gate.
 * - A recorded execution wins for the ACTIONS step: it shows what actually happened.
 * - Redacted notifications: text-reading leaves are reported as unavailable, not failed.
 * - Auxiliary lookups (monitoring flags, recorded executions) degrade quietly; the rule and the notification
 *   must load or the result is a [RuleTraceFailure] / mapped [Failure].
 */
@Suppress("TooGenericExceptionCaught", "LongParameterList") // use case boundary: never throws (Result); Hilt constructor lists its collaborators
class TraceRuleUseCase @Inject constructor(
    private val ruleRepository: RuleRepository,
    private val notificationRepository: NotificationRepository,
    private val ruleExecutionRepository: RuleExecutionRepository,
    private val selectedAppRepository: SelectedAppRepository,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val ruleEngine: RuleEngine,
    @Dispatcher(DispatcherType.Default) private val defaultDispatcher: CoroutineDispatcher,
) {

    suspend operator fun invoke(ruleId: String, notificationId: String): Result<RuleTraceReport> = try {
        val notification = loadNotification(notificationId).getOrElse { return Result.failure(it) }
        val rule = ruleRepository.getRule(ruleId)
            .getOrElse { return Result.failure(Failure.analyzeCause(it)) }
            ?: return Result.failure(RuleTraceFailure.RuleNotFound(ruleId))

        val inputs = loadInputs(notification)
        val recorded = inputs.executions.filter { it.ruleId == ruleId }.maxByOrNull { it.createdAt }

        Result.success(withContext(defaultDispatcher) { build(rule, notification, inputs.monitored, inputs.paused, recorded) })
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Timber.e(e, "Failed to trace rule $ruleId for notification $notificationId")
        Result.failure(Failure.analyzeCause(e))
    }

    /**
     * Traces, in one pass, every rule that covers [notificationId]'s app but has no recorded execution for it:
     * the rules the user would expect to have run. A rule covers the app when its scope includes it OR explicitly
     * excludes it (so "excluded this app" can be explained). Rules scoped to other apps are candidates only when
     * their conditions match this notification when replayed (scope ignored): those are "wrong app" findings, listed
     * first as the most actionable; the others stay hidden.
     *
     * The notification, the monitoring flags and the recorded executions are loaded ONCE, and each rule is traced by
     * the same code as [invoke]. Results are wrong-app rules first, then the rest, each ordered by rule name.
     */
    suspend fun traceNotRun(notificationId: String): Result<List<TracedRule>> = try {
        val notification = loadNotification(notificationId).getOrElse { return Result.failure(it) }
        val rules = ruleRepository.getAllRules().getOrElse { return Result.failure(Failure.analyzeCause(it)) }
        val inputs = loadInputs(notification)
        val ranRuleIds = inputs.executions.mapNotNull { it.ruleId }.toSet()
        val pending = rules.filter { it.id !in ranRuleIds }.sortedBy { it.name.lowercase() }

        Result.success(
            withContext(defaultDispatcher) {
                // build() ignores scope for the conditions replay, so the same report tells whether a rule scoped
                // elsewhere would have matched.
                val traced = pending.map { TracedRule(it, build(it, notification, inputs.monitored, inputs.paused, recorded = null)) }
                val (offApp, covering) = traced.partition { !it.rule.coversApp(notification.packageName) }
                offApp.filter { it.report.matched } + covering
            },
        )
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Timber.e(e, "Failed to trace the rules that did not run for notification $notificationId")
        Result.failure(Failure.analyzeCause(e))
    }

    private suspend fun loadNotification(notificationId: String): Result<Notification> = notificationRepository.getNotification(notificationId).fold(
        onSuccess = { it?.let(Result.Companion::success) ?: Result.failure(RuleTraceFailure.NotificationNotFound(notificationId)) },
        onFailure = { Result.failure(Failure.analyzeCause(it)) },
    )

    /** Monitoring flags and recorded executions; both degrade quietly (see the class doc). */
    private suspend fun loadInputs(notification: Notification): TraceInputs {
        val monitored = selectedAppRepository.getApp(notification.packageName).map { it?.isEnabled == true }.getOrNull()
        val paused = userPreferencesRepository.getUserPreferences().getOrNull()?.monitoringPaused ?: false
        return TraceInputs(monitored, paused, recordedExecutions(notification.id))
    }

    private suspend fun recordedExecutions(notificationId: String): List<RuleExecution> = try {
        ruleExecutionRepository.observeExecutionsForNotification(notificationId).first()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Timber.w(e, "Recorded executions unavailable for notification $notificationId")
        emptyList()
    }

    private class TraceInputs(val monitored: Boolean?, val paused: Boolean, val executions: List<RuleExecution>)

    private fun build(
        rule: Rule,
        notification: Notification,
        appMonitored: Boolean?,
        monitoringPaused: Boolean,
        recorded: RuleExecution?,
    ): RuleTraceReport {
        val zone = ZoneOffset.ofTotalSeconds(notification.utcOffsetMinutes * SECONDS_PER_MINUTE)
        val arrival = LocalDateTime.ofInstant(Instant.ofEpochMilli(notification.timestamp), zone)
        val trace = ruleEngine.trace(notification, rule, arrival, zone)
        val redacted = notification.isContentRedacted

        val captured = TraceStep.Captured(appMonitored, monitoringPaused)
        val state = TraceStep.RuleState(isActive = rule.isActive, dryRun = rule.isDryRun)
        val scope = rule.appScope()
        val appScope = TraceStep.AppScope(scope, notification.packageName, scope.includes(notification.packageName))
        val blockedBy = listOf(state, appScope).firstOrNull { it.outcome == StepOutcome.FAILED }?.kind

        val steps = listOf(
            captured,
            state,
            appScope,
            extractionStep(trace, redacted, blockedBy),
            conditionsStep(trace.conditions, redacted, blockedBy),
            actionsStep(rule, trace, recorded, blockedBy),
        )
        return RuleTraceReport(
            ruleId = rule.id,
            notificationId = notification.id,
            steps = steps,
            matched = trace.matched,
            contentRedacted = redacted,
            ruleChangedSinceNotification = rule.updatedAt > notification.timestamp,
        )
    }

    private fun extractionStep(trace: RuleTrace, redacted: Boolean, blockedBy: TraceStepKind?): TraceStep.Extraction {
        val fields = trace.extraction
        val outcome = when {
            fields == null -> StepOutcome.NOT_EVALUATED
            fields.isEmpty() -> StepOutcome.INFO
            redacted -> StepOutcome.INFO
            fields.any { it.result is ExtractionResult.Failure } -> StepOutcome.WARNING
            else -> StepOutcome.PASSED
        }
        return TraceStep.Extraction(fields, redacted, outcome, blockedBy)
    }

    private fun conditionsStep(trace: ConditionsTrace, redacted: Boolean, blockedBy: TraceStepKind?): TraceStep.Conditions {
        val leaves = trace.children.flatMap { it.leaves() }
        val unavailable = if (redacted) leaves.filter { it.readsContent() }.map { it.condition.id }.toSet() else emptySet()
        val decidedByUnavailable = leaves.any { leaf ->
            leaf.condition.id in unavailable &&
                leaf.outcome != TraceOutcome.NOT_EVALUATED &&
                (leaf.outcome == TraceOutcome.FAILED || trace.outcome == TraceOutcome.PASSED)
        }
        val outcome = when {
            decidedByUnavailable -> StepOutcome.INFO
            trace.outcome == TraceOutcome.PASSED -> StepOutcome.PASSED
            trace.outcome == TraceOutcome.FAILED -> StepOutcome.FAILED
            else -> StepOutcome.NOT_EVALUATED
        }
        return TraceStep.Conditions(trace, unavailable, outcome, blockedBy)
    }

    private fun actionsStep(rule: Rule, trace: RuleTrace, recorded: RuleExecution?, blockedBy: TraceStepKind?): TraceStep.Actions = when {
        recorded != null -> recordedActions(recorded, rule)
        !trace.matched -> TraceStep.Actions(ActionsBasis.NOT_MATCHED, emptyList(), StepOutcome.NOT_EVALUATED, blockedBy)
        rule.isDryRun -> TraceStep.Actions(
            ActionsBasis.RECORD_ONLY,
            emptyList(),
            if (blockedBy != null) StepOutcome.NOT_EVALUATED else StepOutcome.PASSED,
            blockedBy,
        )
        else -> {
            val planned = rule.actions.filter { it.isEnabled }.map {
                ActionLine(
                    it.id,
                    it.type,
                    outcome = null,
                    tapTarget = it.getTapActionTarget(),
                    quickActionButtons = if (it.type == ActionType.QUICK_ACTIONS) it.getQuickActionButtons() else emptyList(),
                    lockedBehavior = it.summaryLockedBehavior(),
                    openAppName = it.openAppNameOrNull(),
                    muteRepeatsWindowMinutes = it.muteRepeatsWindowMinutesOrNull(),
                )
            }
            val outcome = when {
                blockedBy != null -> StepOutcome.NOT_EVALUATED
                planned.isEmpty() -> StepOutcome.INFO
                else -> StepOutcome.PASSED
            }
            TraceStep.Actions(ActionsBasis.PLANNED, planned, outcome, blockedBy)
        }
    }

    /** What really happened: never blocked, whatever the rule's state is now. */
    private fun recordedActions(recorded: RuleExecution, rule: Rule): TraceStep.Actions {
        // History keeps no app name or mute window: they come from the action as the rule has it now.
        val appNames = rule.actions.associate { it.id to it.openAppNameOrNull() }
        val muteWindows = rule.actions.associate { it.id to it.muteRepeatsWindowMinutesOrNull() }
        val lines = recorded.actionResults.map {
            ActionLine(it.actionId, it.type, it.outcome, it.reason, openAppName = appNames[it.actionId], muteRepeatsWindowMinutes = muteWindows[it.actionId])
        }
        val failed = lines.any { it.outcome == ActionOutcome.FAILED }
        return TraceStep.Actions(
            basis = if (recorded.wasDryRun) ActionsBasis.RECORD_ONLY else ActionsBasis.RECORDED,
            actions = lines,
            outcome = if (failed && !recorded.wasDryRun) StepOutcome.FAILED else StepOutcome.PASSED,
            blockedBy = null,
        )
    }

    private fun RuleAction.openAppNameOrNull(): String? = if (type == ActionType.OPEN_APP) getOpenAppName() else null

    private fun ConditionTrace.leaves(): List<ConditionTrace.Leaf> = when (this) {
        is ConditionTrace.Leaf -> listOf(this)
        is ConditionTrace.Group -> children.flatMap { it.leaves() }
    }

    /** Leaves that depend on the notification's text (title, content, detected or extracted values). */
    private fun ConditionTrace.Leaf.readsContent(): Boolean = when (val seen = observed) {
        is Observed.Text -> seen.field == MatchingCondition.TITLE || seen.field == MatchingCondition.TEXT_CONTENT
        is Observed.TitleOrContent, is Observed.Detected, is Observed.Extracted -> true
        // A leaf a short-circuit skipped (null) reads whatever its condition reads; day/time, kind and invalid patterns do not.
        null, is Observed.DayOfWeek, is Observed.Time, is Observed.Kind, is Observed.InvalidPattern -> false
    }

    private companion object {
        const val SECONDS_PER_MINUTE = 60
    }
}

/**
 * Whether this rule has something to say about [packageName]: its app scope includes the app OR explicitly
 * excludes it. Rules scoped to other apps only do not cover it.
 */
internal fun Rule.coversApp(packageName: String): Boolean {
    val scope = appScope()
    return scope is RuleSummary.AppScope.Except || scope.includes(packageName)
}
