package dev.gaferneira.notificapp.core.notification

import dev.gaferneira.notificapp.core.common.isBlockedPackage
import dev.gaferneira.notificapp.core.di.Dispatcher
import dev.gaferneira.notificapp.core.di.DispatcherType
import dev.gaferneira.notificapp.core.extraction.RuleEngine
import dev.gaferneira.notificapp.core.notification.action.ActionDispatcher
import dev.gaferneira.notificapp.core.notification.action.ActionPlan
import dev.gaferneira.notificapp.core.notification.action.MuteRepeatTracker
import dev.gaferneira.notificapp.core.notification.action.MuteScope
import dev.gaferneira.notificapp.core.notification.action.MuteWindowSpec
import dev.gaferneira.notificapp.core.notification.action.SnoozeReleaseTracker
import dev.gaferneira.notificapp.core.notification.action.conversationKey
import dev.gaferneira.notificapp.domain.model.ActionOutcome
import dev.gaferneira.notificapp.domain.model.ActionResult
import dev.gaferneira.notificapp.domain.model.ActionResultReason
import dev.gaferneira.notificapp.domain.model.ActionType
import dev.gaferneira.notificapp.domain.model.ExtractedField
import dev.gaferneira.notificapp.domain.model.ExtractedFields
import dev.gaferneira.notificapp.domain.model.Notification
import dev.gaferneira.notificapp.domain.model.RuleAction
import dev.gaferneira.notificapp.domain.model.RuleExecution
import dev.gaferneira.notificapp.domain.model.RuleMatch
import dev.gaferneira.notificapp.domain.model.getMuteAlertAfterRead
import dev.gaferneira.notificapp.domain.model.getMuteWindowMinutes
import dev.gaferneira.notificapp.domain.model.saveDataFields
import dev.gaferneira.notificapp.domain.repository.NotificationRepository
import dev.gaferneira.notificapp.domain.repository.RuleExecutionRepository
import dev.gaferneira.notificapp.domain.repository.RuleRepository
import dev.gaferneira.notificapp.domain.repository.UserPreferencesRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.UUID
import javax.inject.Inject

/**
 * Orchestrates the notification processing pipeline: deduplication, persistence,
 * rule evaluation, and recording of rule executions.
 *
 * This is the non-Android core of notification handling.
 * [NotificappListenerService] owns Android-specific concerns (SBN normalization, pre-filters,
 * action execution); everything else lives here so it can run on a plain JVM.
 *
 * @property deduplicator Detects duplicate notifications
 * @property notificationRepository Repository for persisting notifications
 * @property ruleRepository Repository for loading rules
 * @property ruleEngine Pure rule evaluation engine
 * @property ruleExecutionRepository Repository for recording rule executions
 * @property actionDispatcher Dispatches enabled rule actions to their registered executors
 * @property releaseTracker Recognises a notification the OS re-posted when a snooze ended, so it is
 * not captured or processed a second time
 * @property muteRepeatTracker Remembers which conversations already alerted, for "only repeats" mutes
 * @property userPreferencesRepository Source of the global monitoring-paused kill switch, checked
 * at the top of [invoke] so a paused user's notifications are never captured or processed
 * @property ioDispatcher Coroutine dispatcher for IO operations
 */
@Suppress("LongParameterList")
class ProcessNotificationUseCase @Inject constructor(
    private val deduplicator: NotificationDeduplicator,
    private val notificationRepository: NotificationRepository,
    private val ruleRepository: RuleRepository,
    private val ruleEngine: RuleEngine,
    private val ruleExecutionRepository: RuleExecutionRepository,
    private val actionDispatcher: ActionDispatcher,
    private val releaseTracker: SnoozeReleaseTracker,
    private val muteRepeatTracker: MuteRepeatTracker,
    private val userPreferencesRepository: UserPreferencesRepository,
    @Dispatcher(DispatcherType.IO) private val ioDispatcher: CoroutineDispatcher,
) {

    /**
     * Full pipeline: dedup, save, evaluate, persist.
     *
     * Used by [NotificappListenerService] for freshly captured notifications.
     *
     * @param notification The normalized notification to process
     * @return Result containing the list of rule executions (empty if duplicate or no rule matched)
     */
    suspend operator fun invoke(notification: Notification): Result<List<RuleExecution>> = withContext(ioDispatcher) {
        try {
            if (isBlockedPackage(notification.packageName)) {
                Timber.d("Blocked package ${notification.packageName}; notification ignored")
                return@withContext Result.success(emptyList())
            }

            if (userPreferencesRepository.observeMonitoringPaused().first()) {
                Timber.d("Monitoring paused; skipping notification from ${notification.packageName}")
                return@withContext Result.success(emptyList())
            }

            // Before any early return: even a duplicate shows that an app removal was only a refresh.
            muteRepeatTracker.onPosted(notification.conversationKey(), notification.sbnKey)

            // The OS re-posts a snoozed notification when its snooze ends (a Snooze action, or a Mute's
            // momentary one). It was already captured and processed when first posted, so re-processing it would store a duplicate and re-run every
            // other action (webhooks, alarms...). Skipping it also means it can't be re-snoozed.
            if (notification.sbnKey?.let { releaseTracker.consumeIfPending(it) } == true) {
                Timber.d("Notification ${notification.id} is a snooze release; already processed, leaving it visible")
                return@withContext Result.success(emptyList())
            }

            if (deduplicator.isDuplicate(notification)) {
                Timber.d("Duplicate notification skipped from ${notification.packageName}")
                return@withContext Result.success(emptyList())
            }

            val saveResult = notificationRepository.saveNotification(notification)
            if (saveResult.isFailure) {
                return@withContext Result.failure(saveResult.exceptionOrNull()!!)
            }

            Timber.d("Saved notification from ${notification.packageName}: ${notification.id}")

            evaluateAndPersist(notification)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Timber.e(e, "Error processing notification ${notification.id}")
            Result.failure(e)
        }
    }

    /**
     * Evaluate rules against an already-stored notification, dispatch their actions and persist
     * the matches. Does not re-check dedup or re-save the notification.
     *
     * @param notification The notification to evaluate
     * @return Result containing the list of rule executions
     */
    suspend fun evaluateAndPersist(notification: Notification): Result<List<RuleExecution>> = withContext(ioDispatcher) {
        try {
            if (isBlockedPackage(notification.packageName)) {
                return@withContext Result.success(emptyList())
            }

            val rulesResult = ruleRepository.getRulesForApp(notification.packageName)
            if (rulesResult.isFailure) {
                return@withContext Result.failure(rulesResult.exceptionOrNull()!!)
            }

            // getRulesForApp returns rules regardless of their enabled state; disabled rules must never run.
            val rules = rulesResult.getOrNull().orEmpty().filter { it.isActive }
            if (rules.isEmpty()) {
                Timber.d("No active rules for ${notification.packageName}")
                return@withContext Result.success(emptyList())
            }

            // Evaluate against the notification's arrival wall clock (timestamp + the offset stored at
            // capture), not "now" and not the current device zone, so re-evaluating a stored
            // notification is deterministic even after the user travelled.
            val zone = ZoneOffset.ofTotalSeconds(notification.utcOffsetMinutes * SECONDS_PER_MINUTE)
            val arrival = LocalDateTime.ofInstant(Instant.ofEpochMilli(notification.timestamp), zone)
            val matches = ruleEngine.evaluate(notification, rules, arrival, zone)
            val runsPerMatch = executeActions(notification, matches)
            val executions = matches.mapIndexedNotNull { index, match ->
                val execution = match.toExecution(notification, runsPerMatch[index])
                // Extraction persistence is gated by the Extract-data (SAVE_DATA) action: without an
                // enabled one, field values are not saved, even though the execution record (and any
                // other action outcomes) still are. saveDataFields() is naturally empty in that case.
                val fieldsToPersist = match.rule.saveDataFields()
                ruleExecutionRepository.saveExecution(execution, match.extractedData, fieldsToPersist)
                    .fold(
                        onSuccess = { execution },
                        onFailure = { e ->
                            Timber.e(e, "Failed to save rule execution ${execution.id}")
                            null
                        },
                    )
            }

            if (matches.qualifiesForRedaction()) {
                redactNotificationContent(notification.id)
            }

            Timber.d("Processed ${executions.size} rule matches for notification ${notification.id}")
            Result.success(executions)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Timber.e(e, "Error processing rules for notification ${notification.id}")
            Result.failure(e)
        }
    }

    /**
     * Runs the actions of every matched rule (ADR 010), in the order [ActionPlan] describes: the actions
     * that need the live notification, at most one mute, the other non-terminal actions, then at most one terminal
     * action (dismiss over snooze) for the whole notification; the other terminal actions are recorded as
     * [ActionOutcome.SUPPRESSED] without executing, with the [ActionResultReason] naming the terminal action
     * that won. A terminal action holds the mute back: see [removedByTerminal]. Dry-run rules never reach the
     * dispatcher and record no outcomes. Returns the runs keyed by action id, one map per match, in match order.
     */
    private suspend fun executeActions(notification: Notification, matches: List<RuleMatch>): List<Map<String, ActionRun>> {
        val plan = ActionPlan.of(matches.map { if (it.rule.isDryRun) emptyList() else it.rule.actions })
        val fields = matches.map { it.toExtractedFields() }
        val runs = matches.map { mutableMapOf<String, ActionRun>() }

        suspend fun execute(index: Int, actions: List<RuleAction>): Map<String, ActionOutcome> {
            if (actions.isEmpty()) return emptyMap()
            val reasons = mutableMapOf<String, String>()
            val outcomes = actionDispatcher.executeAll(notification, actions, fields[index], matches[index].rule, reasons::set)
            outcomes.forEach { (id, outcome) -> runs[index][id] = ActionRun(outcome, reasons[id]) }
            return outcomes
        }

        fun recordMutes(outcome: ActionOutcome, reasonOf: (MuteScope) -> String?) {
            plan.mutes.forEachIndexed { index, actions ->
                actions.forEach { runs[index][it.id] = ActionRun(outcome, reasonOf(MuteScope(matches[index].rule.id, it.id))) }
            }
        }

        suspend fun mute() {
            runMute(notification, matches, plan) { execute(it.ruleIndex, listOf(it.action))[it.action.id] }
                ?.let { run -> recordMutes(run.outcome) { run.reasons[it] } }
        }

        plan.beforeMute.forEachIndexed { index, actions -> execute(index, actions) }
        if (plan.terminal == null) mute()
        plan.phaseOne.forEachIndexed { index, actions -> execute(index, actions) }

        val terminal = plan.terminal ?: return runs
        val terminalOutcome = execute(terminal.ruleIndex, listOf(terminal.action))[terminal.action.id]
        val supersededReason = supersededReasonFor(terminal.action.type)
        plan.suppressed.forEachIndexed { index, actions ->
            actions.forEach { runs[index][it.id] = ActionRun(ActionOutcome.SUPPRESSED, supersededReason) }
        }
        if (removedByTerminal(notification, terminal.action.type, terminalOutcome)) {
            recordMutes(ActionOutcome.SUPPRESSED) { supersededReason }
        } else {
            mute()
        }
        return runs
    }

    /**
     * Decides and runs the one mute of a notification, and keeps the "only repeats" windows: a notification
     * that was heard opens one for every such mute that has none, a muted one opens none. Returns what the
     * mutes record, or null when the plan has none. A notification that is nobody's repeat is left alone and
     * records [ActionOutcome.SUCCESS].
     */
    private suspend fun runMute(
        notification: Notification,
        matches: List<RuleMatch>,
        plan: ActionPlan,
        execute: suspend (ActionPlan.Pick) -> ActionOutcome?,
    ): MuteRun? {
        val repeats = plan.repeatMutes.associateBy { MuteScope(matches[it.ruleIndex].rule.id, it.action.id) }
        if (plan.mute == null && repeats.isEmpty()) return null
        val conversation = notification.conversationKey()
        val windows = repeats.mapValues {
            MuteWindowSpec(it.value.action.getMuteWindowMinutes() * MILLIS_PER_MINUTE, it.value.action.getMuteAlertAfterRead())
        }
        // An "every match" mute runs whatever the windows say, so they are only claimed if it fails.
        val opened = if (plan.mute == null) muteRepeatTracker.claim(conversation, windows, notification.sbnKey) else emptySet()
        val pick = plan.mute ?: repeats.entries.firstOrNull { it.key !in opened }?.value
        val outcome = if (pick == null) ActionOutcome.SUCCESS else execute(pick)
        when {
            pick == null -> Unit
            outcome == ActionOutcome.SUCCESS -> muteRepeatTracker.release(conversation, opened)
            plan.mute != null -> muteRepeatTracker.claim(conversation, windows, notification.sbnKey)
        }
        val reasons = when {
            pick == null -> repeats.keys.associateWith { ActionResultReason.FIRST_ALERTED }
            // With an "every match" mute the windows were not asked, so nobody knows which ones were repeats.
            outcome == ActionOutcome.SUCCESS && plan.mute == null -> (repeats.keys - opened).associateWith { ActionResultReason.REPEAT_MUTED }
            else -> emptyMap()
        }
        return outcome?.let { MuteRun(it, reasons) }
    }

    private fun supersededReasonFor(terminal: ActionType): String = if (terminal == ActionType.DISMISS_NOTIFICATION) {
        ActionResultReason.SUPERSEDED_BY_DISMISS
    } else {
        ActionResultReason.SUPERSEDED_BY_SNOOZE
    }

    /**
     * Whether the terminal action that just ran took the notification out of the shade. A snooze reports
     * SUCCESS both when it snoozed and when it let the notification through, so [releaseTracker] is asked
     * whether a release is expected; a SUPPRESSED snooze is a throttle drop.
     */
    private suspend fun removedByTerminal(notification: Notification, type: ActionType, outcome: ActionOutcome?): Boolean = when {
        outcome == ActionOutcome.SUPPRESSED -> true
        outcome != ActionOutcome.SUCCESS -> false
        type == ActionType.DISMISS_NOTIFICATION -> true
        else -> notification.sbnKey?.let { releaseTracker.isPending(it) } == true
    }

    /** What running (or not running) one action produced: its outcome and an optional stable reason code. */
    private data class ActionRun(val outcome: ActionOutcome, val reason: String? = null)

    /** The outcome every mute of a notification records, and the reason code of those that have one. */
    private data class MuteRun(val outcome: ActionOutcome, val reasons: Map<MuteScope, String>)

    /**
     * Whether any of these matches earns a raw-content scrub: the rule must not be dry-run, must
     * have `deleteRawContentAfterExtraction` enabled, and must have actually extracted data - a
     * rule with the flag on but nothing extracted never qualifies, since there'd be nothing to
     * replace the raw text with.
     */
    private fun List<RuleMatch>.qualifiesForRedaction(): Boolean = any { match ->
        !match.rule.isDryRun && match.rule.deleteRawContentAfterExtraction && match.extractedData.isNotEmpty()
    }

    /**
     * Scrubs the notification's raw text and action buttons via [NotificationRepository.redactContent]. Best-effort:
     * the rule executions and extracted fields are already saved, so a failure here is logged but
     * must not fail the whole pipeline.
     */
    private suspend fun redactNotificationContent(notificationId: String) {
        notificationRepository.redactContent(notificationId)
            .onSuccess { Timber.d("Redacted raw content for notification $notificationId") }
            .onFailure { e -> Timber.e(e, "Failed to redact content for notification $notificationId") }
    }

    /**
     * Resolves this match's id-keyed [RuleMatch.extractedData] to a **name**-keyed map, per
     * [ActionDispatcher.executeAll]'s `extractedFields` contract - `RuleEngine` keys extraction
     * results by [dev.gaferneira.notificapp.domain.model.RuleField.id]; executors need the id (template
     * tokens) and the user-facing field **name** (webhook payload keys) as well. A field id with
     * no matching definition in `rule.saveDataFields()` (deleted since extraction ran) is dropped.
     */
    private fun RuleMatch.toExtractedFields(): ExtractedFields {
        val fieldsById = rule.saveDataFields().associateBy { it.id }
        return ExtractedFields(
            extractedData.mapNotNull { (fieldId, value) ->
                fieldsById[fieldId]?.let { ExtractedField(id = it.id, name = it.name, value = value) }
            },
        )
    }

    /**
     * Build a [RuleExecution] from a matched rule: a snapshot of the rule's enabled actions (id and type
     * as they are now) with the [runs] already recorded for them. The source app and capture time are
     * copied from [notification] so the execution stays displayable after retention removes it.
     */
    private fun RuleMatch.toExecution(notification: Notification, runs: Map<String, ActionRun>): RuleExecution = RuleExecution(
        id = UUID.randomUUID().toString(),
        notificationId = notification.id,
        ruleId = rule.id,
        ruleName = rule.name,
        packageName = notification.packageName,
        appName = notification.appName,
        notificationTimestamp = notification.timestamp,
        notificationUtcOffsetMinutes = notification.utcOffsetMinutes,
        actionResults = rule.actions.filter { it.isEnabled }.map { action ->
            ActionResult(action.id, action.type, runs[action.id]?.outcome, runs[action.id]?.reason)
        },
        wasDryRun = rule.isDryRun,
    )
}

private const val SECONDS_PER_MINUTE = 60
private const val MILLIS_PER_MINUTE = 60_000L
