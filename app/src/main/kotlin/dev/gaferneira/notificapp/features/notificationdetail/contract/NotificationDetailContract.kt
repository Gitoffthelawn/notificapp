package dev.gaferneira.notificapp.features.notificationdetail.contract

import dev.gaferneira.notificapp.domain.model.ActionOutcome
import dev.gaferneira.notificapp.domain.model.ActionType
import dev.gaferneira.notificapp.domain.model.ExtractionPreview
import dev.gaferneira.notificapp.domain.model.Notification
import dev.gaferneira.notificapp.domain.model.RuleCondition
import dev.gaferneira.notificapp.domain.model.RuleExecution
import dev.gaferneira.notificapp.domain.model.RuleField

/**
 * Contract for the Notification Detail screen.
 *
 * Shows a notification, the rules that matched it, and a read-only "test current rules" preview
 * that can optionally refresh the stored extracted data.
 */
object NotificationDetailContract {

    /** Where the screen is in loading the notification. Retry only makes sense for [ERROR]. */
    enum class LoadStatus {
        /** First load in progress. */
        LOADING,

        /** Notification loaded and being observed. */
        LOADED,

        /** There is no notification with the requested id. */
        NOT_FOUND,

        /** The notification existed but was deleted while the screen was open (retention, clear data). */
        DELETED,

        /** Reading from storage failed; offer Retry. */
        ERROR,
    }

    /** Why the rule test could not produce a preview. */
    enum class PreviewFailure {
        /** The raw content was removed by a rule, so there is nothing left to test against. */
        CONTENT_REDACTED,

        /** Loading or evaluating the rules failed. */
        EVALUATION_FAILED,
    }

    /** Transient feedback the UI shows as a snackbar/toast. */
    enum class Message {
        EXTRACTED_DATA_UPDATED,
        UPDATE_FAILED,
        DELETE_FAILED,
        MONITORING_CHANGE_FAILED,
    }

    /** One line explaining why a rule that covers this notification's app did not run on it. */
    sealed interface NotRunReason {
        /** The rule is switched off. */
        data object Off : NotRunReason

        /** The rule's app scope excludes this notification's app. */
        data object ExcludedApp : NotRunReason

        /**
         * A condition did not match. [condition] is the first leaf that failed (null when unknown); [noneMatched] is
         * true when the rule needs ANY condition and none matched. [fieldNames] resolves extracted-value conditions.
         */
        data class ConditionFailed(
            val condition: RuleCondition?,
            val noneMatched: Boolean,
            val fieldNames: Map<String, String>,
            /** How many other top-level conditions the rule has besides [condition]. */
            val otherConditions: Int = 0,
        ) : NotRunReason

        /** The rule would match today: [ruleChanged] says it was edited after the notification arrived. */
        data class WouldMatchNow(val ruleChanged: Boolean) : NotRunReason

        /** Cannot be judged: the notification's text was removed by a rule. */
        data object Inconclusive : NotRunReason

        /**
         * The rule's conditions match this notification, but its app scope lists other apps only: the usual reason
         * a rule "should have" run and didn't.
         */
        data object WrongApp : NotRunReason

        /** None of the above. */
        data object Other : NotRunReason
    }

    /** A rule that covers this notification's app but has no execution for it, with the reason. */
    data class NotRunRuleUi(val ruleId: String, val ruleName: String, val reason: NotRunReason)

    /** Progress of the automatic "rules that didn't run" analysis; never blocks the rest of the screen. */
    enum class NotRunStatus { LOADING, LOADED, FAILED }

    /** The merged result of every execution: what was done by real runs (dry runs run nothing), what was saved. */
    data class OutcomeSummary(
        /** Every execution, one per row of "Rules that ran", dry runs and deleted rules included. */
        val handledCount: Int = 0,
        /** How many of [handledCount] were dry runs. */
        val dryRunCount: Int = 0,
        /** One entry per action type that really ran, merged across executions. */
        val actions: List<ActionResultChip> = emptyList(),
        val savedData: List<SavedField> = emptyList(),
        val openNotificationRequested: Boolean = false,
    )

    /** An action type with its merged outcome (failure wins over success over suppressed over skipped). */
    data class ActionResultChip(val type: ActionType, val outcome: ActionOutcome, val appName: String? = null)

    /** A saved field shown once; several [values] only when rules saved different values under the same name. */
    data class SavedField(val name: String, val values: List<SavedValue>)

    /**
     * [ruleName] is set only when the field has several values, to tell them apart. [ruleId] is the rule that saved it
     * (the first one when several saved the same text), or `null` when that rule was deleted: nothing to open.
     */
    data class SavedValue(val text: String, val ruleName: String?, val ruleId: String? = null)

    /** A rule referenced by id with its (possibly unknown) name. */
    data class RuleRef(val id: String, val name: String)

    /**
     * UI State for the notification detail screen.
     */
    data class UiState(
        val loadStatus: LoadStatus = LoadStatus.LOADING,
        /** The notification being viewed; `null` unless [loadStatus] is [LoadStatus.LOADED]. */
        val notification: Notification? = null,
        /** Stored rule executions for this notification, most recent first. */
        val executions: List<ExecutionWithDetails> = emptyList(),
        /** The rule that scrubbed this notification's content, when known. Only set if redacted. */
        val redactedByRule: RuleRef? = null,
        /** Inline progress of "Test current rules"; never replaces the screen. */
        val isPreviewLoading: Boolean = false,
        /** Result of the last "Test current rules", or `null` when none is showing. */
        val preview: ExtractionPreview? = null,
        val previewFailure: PreviewFailure? = null,
        /** Inline progress of "Update extracted data". */
        val isApplyingUpdate: Boolean = false,
        /** What the rules that ran did, merged; see [OutcomeSummary]. */
        val outcome: OutcomeSummary = OutcomeSummary(),
        /** Rules covering this app that did not run on this notification, by name; meaningful once [notRunStatus] is LOADED. */
        val rulesNotRun: List<NotRunRuleUi> = emptyList(),
        /** All-apps rules that simply did not match: collapsed into one "N other rules" line, expandable. */
        val otherRulesNotRun: List<NotRunRuleUi> = emptyList(),
        val notRunStatus: NotRunStatus = NotRunStatus.LOADING,
        /** Whether this notification's app is currently monitored (enabled); `null` until known. */
        val isAppMonitored: Boolean? = null,
    ) {
        val isLoading: Boolean get() = loadStatus == LoadStatus.LOADING

        /** Raw content was removed by a rule: text is gone, and testing/updating is unavailable. */
        val isContentRedacted: Boolean get() = notification?.isContentRedacted == true

        /** Absolute capture time (epoch millis) for the UI to format. */
        val postedAt: Long? get() = notification?.timestamp

        /** Package of the source app, for the "open app" action. */
        val sourcePackageName: String? get() = notification?.packageName

        /** Test current rules is available whenever content exists and nothing else is running. */
        val canTestRules: Boolean
            get() = loadStatus == LoadStatus.LOADED && !isContentRedacted && !isPreviewLoading && !isApplyingUpdate

        /** Update extracted data is enabled only for a preview that changes stored data. */
        val canApplyPreview: Boolean
            get() = loadStatus == LoadStatus.LOADED &&
                !isContentRedacted &&
                !isPreviewLoading &&
                !isApplyingUpdate &&
                preview?.hasUpdatableChanges == true
    }

    /**
     * A stored rule execution with names resolved from the rule as it is now.
     *
     * @property ruleId `null` when the rule was deleted: the execution is kept as history, so there
     *   is nothing to open.
     * @property ruleName The rule's current name, or the execution-time snapshot when it was deleted.
     * @property wasRedactionSource Whether this execution's rule is the one that scrubbed the content.
     */
    data class ExecutionWithDetails(
        val execution: RuleExecution,
        val ruleId: String?,
        val ruleName: String,
        val extractedFields: List<ExtractedFieldDisplay>,
        val triggeredActions: List<TriggeredActionDisplay>,
        val wasRedactionSource: Boolean = false,
    ) {
        val isRuleDeleted: Boolean get() = ruleId == null
    }

    /**
     * Display data for a stored extracted value.
     *
     * @property fieldId The field definition's id, or `null` when the field was removed from the rule.
     * @property fieldName The field's current name, or the name snapshotted at extraction time when
     *   the field was removed. [fieldType] follows the same rule.
     */
    data class ExtractedFieldDisplay(
        val fieldId: String?,
        val fieldName: String,
        val fieldType: RuleField.FieldType,
        val value: String,
    ) {
        val isFieldDeleted: Boolean get() = fieldId == null
    }

    /**
     * Display data for a triggered action and how it turned out.
     *
     * @property type The action's type at execution time (snapshot), mapped by the UI with `ActionType.ui()`;
     *   still known after the action or its rule was edited or deleted.
     * @property outcome `null` when no outcome was recorded (dry run, or an outcome this build does not
     *   know) - "no data", distinct from [ActionOutcome.SKIPPED] (the dispatcher decided not to run it).
     */
    data class TriggeredActionDisplay(
        val actionId: String,
        val type: ActionType,
        val outcome: ActionOutcome?,
        /** The app an Open an app action is set to open, from the rule as it is now. */
        val appName: String? = null,
    )

    /**
     * UI Events from user interactions.
     */
    sealed class UiEvent {
        data object OnBackClicked : UiEvent()

        /** Create a rule pre-populated from this notification. */
        data object OnCreateRuleClicked : UiEvent()

        /** Reload after a [LoadStatus.ERROR]; ignored in any other state. */
        data object OnRetryClicked : UiEvent()

        /** Evaluate the current active rules read-only; fills [UiState.preview]. Persists nothing. */
        data object OnTestRulesClicked : UiEvent()

        /** Hide the preview / preview failure. */
        data object OnDismissPreview : UiEvent()

        /** Write the previewed extractions into the existing executions (see [UiState.canApplyPreview]). */
        data object OnUpdateExtractedDataClicked : UiEvent()

        /** Delete this notification (the UI confirms first); navigates back on success. */
        data object OnDeleteNotificationClicked : UiEvent()

        /** Open the app that posted the notification. */
        data object OnOpenSourceAppClicked : UiEvent()

        /** Retry the "rules that didn't run" analysis after it failed. */
        data object OnRetryNotRunClicked : UiEvent()

        /** Stop monitoring this notification's app (the UI confirms first). */
        data object OnStopMonitoringConfirmed : UiEvent()

        /** Start monitoring this notification's app again. */
        data object OnStartMonitoringClicked : UiEvent()

        /** Revert the last start/stop of monitoring (offered by the snackbar). */
        data object OnUndoMonitoringClicked : UiEvent()

        /** Open the rule check of a rule that matched (why it ran). */
        data class OnOpenRuleTraceClicked(val ruleId: String) : UiEvent()

        /** Open the Data browser filtered to [ruleId], to see everything that rule saved. */
        data class OnOpenSavedDataClicked(val ruleId: String) : UiEvent()
    }

    /**
     * One-time effects (navigation, actions).
     */
    sealed class UiEffect {
        /** Leave the screen (after the notification was deleted). */
        data object NavigateBack : UiEffect()

        /** Launch [packageName]; the UI resolves the launch intent and handles "not launchable". */
        data class OpenApp(val packageName: String) : UiEffect()

        /** Monitoring of [appName] was just stopped ([started] false) or started; the UI offers Undo. */
        data class MonitoringChanged(val started: Boolean, val appName: String) : UiEffect()

        /** Show transient feedback. */
        data class ShowMessage(val message: Message) : UiEffect()
    }
}
