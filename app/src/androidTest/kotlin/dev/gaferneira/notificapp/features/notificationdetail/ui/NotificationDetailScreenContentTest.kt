package dev.gaferneira.notificapp.features.notificationdetail.ui

import androidx.compose.material3.SnackbarHostState
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.platform.app.InstrumentationRegistry
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.designsystem.theme.NotificappTheme
import dev.gaferneira.notificapp.domain.model.ActionOutcome
import dev.gaferneira.notificapp.domain.model.ActionType
import dev.gaferneira.notificapp.domain.model.MatchingCondition
import dev.gaferneira.notificapp.domain.model.MatchingOperator
import dev.gaferneira.notificapp.domain.model.Notification
import dev.gaferneira.notificapp.domain.model.RuleCondition
import dev.gaferneira.notificapp.domain.model.RuleExecution
import dev.gaferneira.notificapp.domain.model.RuleField.FieldType
import dev.gaferneira.notificapp.features.notificationdetail.contract.NotificationDetailContract.ExecutionWithDetails
import dev.gaferneira.notificapp.features.notificationdetail.contract.NotificationDetailContract.ExtractedFieldDisplay
import dev.gaferneira.notificapp.features.notificationdetail.contract.NotificationDetailContract.LoadStatus
import dev.gaferneira.notificapp.features.notificationdetail.contract.NotificationDetailContract.NotRunReason
import dev.gaferneira.notificapp.features.notificationdetail.contract.NotificationDetailContract.NotRunRuleUi
import dev.gaferneira.notificapp.features.notificationdetail.contract.NotificationDetailContract.NotRunStatus
import dev.gaferneira.notificapp.features.notificationdetail.contract.NotificationDetailContract.RuleRef
import dev.gaferneira.notificapp.features.notificationdetail.contract.NotificationDetailContract.TriggeredActionDisplay
import dev.gaferneira.notificapp.features.notificationdetail.contract.NotificationDetailContract.UiEvent
import dev.gaferneira.notificapp.features.notificationdetail.contract.NotificationDetailContract.UiState
import dev.gaferneira.notificapp.features.notificationdetail.viewmodel.summarizeOutcome
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import org.junit.Rule
import org.junit.Test

/**
 * Stateless notification detail content driven by fake [UiState]. Strings come from resources so the tests are
 * locale-independent; `NotificationDetailViewModel` logic has its own unit tests.
 */
class NotificationDetailScreenContentTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val resources get() = InstrumentationRegistry.getInstrumentation().targetContext.resources

    private val events = mutableListOf<UiEvent>()

    private fun str(id: Int, vararg args: Any) = resources.getString(id, *args)

    private val notification = Notification(
        id = "n1",
        packageName = "com.bank.app",
        appName = "Bank App",
        title = "Payment received",
        content = "You received 10 EUR",
        rawContent = "Payment received\nYou received 10 EUR",
        timestamp = 1_700_000_000_000L,
        utcOffsetMinutes = 0,
    )

    private fun details(
        ruleId: String?,
        name: String = "Bank alerts",
        dryRun: Boolean = false,
        actions: List<Pair<ActionType, ActionOutcome?>> = emptyList(),
        fields: List<Pair<String, String>> = emptyList(),
    ) = ExecutionWithDetails(
        execution = RuleExecution(id = "e-$name-$ruleId", notificationId = "n1", ruleId = ruleId, ruleName = name, wasDryRun = dryRun),
        ruleId = ruleId,
        ruleName = name,
        extractedFields = fields.map { (n, v) -> ExtractedFieldDisplay("id-$n", n, FieldType.STRING, v) },
        triggeredActions = actions.mapIndexed { i, (type, outcome) -> TriggeredActionDisplay("a$i", type, outcome) },
    )

    @Suppress("LongParameterList") // test builder: one defaulted knob per scenario
    private fun loaded(
        executions: List<ExecutionWithDetails> = emptyList(),
        notRun: List<NotRunRuleUi> = emptyList(),
        notRunStatus: NotRunStatus = NotRunStatus.LOADED,
        notification: Notification = this.notification,
        redactedBy: RuleRef? = null,
        isPreviewLoading: Boolean = false,
    ) = UiState(
        loadStatus = LoadStatus.LOADED,
        notification = notification,
        executions = executions,
        outcome = summarizeOutcome(executions),
        rulesNotRun = notRun,
        notRunStatus = notRunStatus,
        redactedByRule = redactedBy,
        isPreviewLoading = isPreviewLoading,
    )

    private fun setContent(uiState: UiState, isAppLaunchable: Boolean = false) {
        composeRule.setContent {
            NotificappTheme {
                NotificationDetailScreenContent(
                    uiState = uiState,
                    snackbarHostState = SnackbarHostState(),
                    isAppLaunchable = isAppLaunchable,
                    onEvent = { events += it },
                )
            }
        }
    }

    private fun scrollTo(tag: String) {
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasTestTag(tag))
    }

    /** A row tagged [tag] whose text (merged when clickable, in a descendant otherwise) is [text]. */
    private fun row(tag: String, text: String): SemanticsMatcher = hasTestTag(tag) and (hasText(text) or hasAnyDescendant(hasText(text)))

    /** A chip of the outcome summary (rows have action icons with the same description, so scope to the chips). */
    private fun chipMatcher(description: String, substring: Boolean = false) = hasContentDescription(description, substring = substring) and hasAnyAncestor(hasTestTag(NotificationDetailTestTags.ACTION_CHIPS))

    private fun chip(description: String) = composeRule.onNode(chipMatcher(description))

    private fun openMenu() {
        composeRule.onNodeWithContentDescription(str(R.string.notification_detail_more_options_cd)).performClick()
    }

    // region header and redaction

    @Test
    fun headerShowsAppTitleAndText() {
        setContent(loaded())

        composeRule.onNodeWithTag(NotificationDetailTestTags.HEADER).assertIsDisplayed()
        composeRule.onNodeWithText("Bank App").assertIsDisplayed()
        composeRule.onNodeWithText("Payment received").assertIsDisplayed()
        composeRule.onNodeWithText("You received 10 EUR").assertIsDisplayed()
    }

    @Test
    fun redactedNotificationExplainsWhoRemovedTheContent() {
        val redacted = notification.copy(title = null, content = null, rawContent = "")
        setContent(loaded(notification = redacted, redactedBy = RuleRef("r1", "Bank alerts")))

        composeRule.onNodeWithText(str(R.string.notification_detail_redacted_by_rule, "Bank alerts")).assertIsDisplayed()
        composeRule.onAllNodesWithText("Payment received").assertCountEquals(0)
    }

    // endregion

    // region summary and chips

    @Test
    fun summaryCountsEveryRuleRowIncludingDeletedAndDryRun() {
        val executions = listOf(details("r1"), details("r2", "Trial", dryRun = true), details(null, "Gone"))
        setContent(loaded(executions))

        composeRule.onNodeWithText(resources.getQuantityString(R.plurals.notification_detail_summary_handled_dry_run, 3, 3, 1)).assertIsDisplayed()
        scrollTo(NotificationDetailTestTags.RULES_RAN)
        composeRule.onAllNodesWithTag(NotificationDetailTestTags.RULE_RAN_ROW).assertCountEquals(3)
    }

    @Test
    fun summaryWithNoRulesSaysNothingHandledIt() {
        setContent(loaded())

        composeRule.onNodeWithText(str(R.string.notification_detail_summary_none)).assertIsDisplayed()
        composeRule.onAllNodesWithTag(NotificationDetailTestTags.ACTION_CHIPS).assertCountEquals(0)
    }

    @Test
    fun summaryWithOnlyDryRunsSaysNothingWasExecuted() {
        setContent(loaded(listOf(details("r1", dryRun = true, actions = listOf(ActionType.DISMISS_NOTIFICATION to null)))))

        composeRule.onNodeWithText(resources.getQuantityString(R.plurals.notification_detail_summary_dry_run_only, 1, 1)).assertIsDisplayed()
    }

    @Test
    fun aFailedActionBeatsASuccessfulOneAndDryRunsAddNoChip() {
        val dismiss = str(R.string.action_type_dismiss_label)
        val alarm = str(R.string.action_type_create_alarm_label)
        setContent(
            loaded(
                listOf(
                    details("r1", "A", actions = listOf(ActionType.DISMISS_NOTIFICATION to ActionOutcome.SUCCESS)),
                    details("r2", "B", actions = listOf(ActionType.DISMISS_NOTIFICATION to ActionOutcome.FAILED)),
                    details("r3", "C", dryRun = true, actions = listOf(ActionType.CREATE_ALARM to null)),
                ),
            ),
        )

        chip(str(R.string.notification_detail_action_with_outcome, dismiss, str(R.string.notification_detail_outcome_failed))).assertIsDisplayed()
        composeRule.onAllNodes(chipMatcher(str(R.string.notification_detail_action_with_outcome, dismiss, str(R.string.notification_detail_outcome_success))))
            .assertCountEquals(0)
        composeRule.onAllNodes(chipMatcher(alarm, substring = true)).assertCountEquals(0)
    }

    @Test
    fun aSuccessfulActionShowsAsASingleChip() {
        val dismiss = str(R.string.action_type_dismiss_label)
        setContent(loaded(listOf(details("r1", actions = listOf(ActionType.DISMISS_NOTIFICATION to ActionOutcome.SUCCESS)))))

        chip(str(R.string.notification_detail_action_with_outcome, dismiss, str(R.string.notification_detail_outcome_success))).assertIsDisplayed()
    }

    @Test
    fun successfulOpenRequestsExplainTheOutcomeOnce() {
        val actions = listOf(ActionType.OPEN_NOTIFICATION to ActionOutcome.SUCCESS)
        setContent(loaded(listOf(details("r1", actions = actions), details("r2", actions = actions))))

        chip(
            str(
                R.string.notification_detail_action_with_outcome,
                str(R.string.action_type_open_notification_label),
                str(R.string.open_notification_outcome_requested),
            ),
        ).assertIsDisplayed()
        composeRule.onAllNodesWithText(str(R.string.open_notification_history_note)).assertCountEquals(1)
        composeRule.onNodeWithText(str(R.string.open_notification_history_note)).assertIsDisplayed()
    }

    @Test
    fun skippedOpenDoesNotShowTheRequestExplanation() {
        val actions = listOf(ActionType.OPEN_NOTIFICATION to ActionOutcome.SKIPPED)
        setContent(loaded(listOf(details("r1", actions = actions))))

        composeRule.onNodeWithText(str(R.string.open_notification_history_note)).assertDoesNotExist()
    }

    @Test
    fun anOpenedAppIsNamedInItsChip() {
        val execution = details("r1", actions = listOf(ActionType.OPEN_APP to ActionOutcome.SKIPPED))
        setContent(loaded(listOf(execution.copy(triggeredActions = execution.triggeredActions.map { it.copy(appName = "Authenticator") }))))

        chip(
            str(
                R.string.notification_detail_action_with_outcome,
                str(R.string.open_app_action_name, "Authenticator"),
                str(R.string.notification_detail_outcome_skipped),
            ),
        ).assertIsDisplayed()
    }

    // endregion

    // region data saved

    @Test
    fun savedDataShowsAFieldOnceAndNamesTheRulesWhenValuesConflict() {
        setContent(
            loaded(
                listOf(
                    details("r1", "Rule A", fields = listOf("Amount" to "42", "Shop" to "Cafe")),
                    details("r2", "Rule B", fields = listOf("Amount" to "43", "Shop" to "Cafe")),
                ),
            ),
        )

        scrollTo(NotificationDetailTestTags.SAVED_DATA)
        composeRule.onNodeWithText(str(R.string.notification_detail_saved_data_title).uppercase()).assertIsDisplayed()
        composeRule.onAllNodesWithText("Cafe").assertCountEquals(1)
        composeRule.onNodeWithText("42").assertIsDisplayed()
        composeRule.onNodeWithText("43").assertIsDisplayed()
        composeRule.onNodeWithText(str(R.string.notification_detail_saved_value_from, "Rule A")).assertIsDisplayed()
        composeRule.onNodeWithText(str(R.string.notification_detail_saved_value_from, "Rule B")).assertIsDisplayed()
    }

    @Test
    fun noSavedDataHidesTheSection() {
        setContent(loaded(listOf(details("r1"))))

        composeRule.onAllNodesWithTag(NotificationDetailTestTags.SAVED_DATA).assertCountEquals(0)
    }

    // endregion

    // region rules that ran

    @Test
    fun ranRowsShowTheirStatus() {
        setContent(
            loaded(
                listOf(
                    details("r1", "Plain"),
                    details("r2", "Trial", dryRun = true),
                    details("r3", "Broken", actions = listOf(ActionType.DISMISS_NOTIFICATION to ActionOutcome.FAILED)),
                    details(null, "Gone"),
                ),
            ),
        )

        scrollTo(NotificationDetailTestTags.RULES_RAN)
        composeRule.onNode(row(NotificationDetailTestTags.RULE_RAN_ROW, str(R.string.notification_detail_status_ran))).assertIsDisplayed()
        composeRule.onNode(row(NotificationDetailTestTags.RULE_RAN_ROW, str(R.string.notification_detail_status_dry_run))).assertIsDisplayed()
        composeRule.onNode(row(NotificationDetailTestTags.RULE_RAN_ROW, str(R.string.notification_detail_status_failed))).assertIsDisplayed()
        composeRule.onNode(row(NotificationDetailTestTags.RULE_RAN_ROW, str(R.string.notification_detail_status_deleted))).assertIsDisplayed()
        composeRule.onNodeWithText(str(R.string.notification_detail_deleted_rule_note)).assertIsDisplayed()
    }

    @Test
    fun tappingARanRowSendsTheTraceEvent() {
        setContent(loaded(listOf(details("r1"))))

        scrollTo(NotificationDetailTestTags.RULES_RAN)
        composeRule.onNode(row(NotificationDetailTestTags.RULE_RAN_ROW, "Bank alerts")).performClick()

        events shouldContainExactly listOf(UiEvent.OnOpenRuleTraceClicked("r1"))
    }

    @Test
    fun aDeletedRulesRowIsNotClickable() {
        setContent(loaded(listOf(details(null, "Gone"))))

        scrollTo(NotificationDetailTestTags.RULES_RAN)
        composeRule.onNode(row(NotificationDetailTestTags.RULE_RAN_ROW, "Gone")).performClick()

        events.shouldBeEmpty()
    }

    // endregion

    // region rules that didn't run

    private val promo = RuleCondition.ContentMatchCondition(
        id = "c1",
        condition = MatchingCondition.TITLE,
        operator = MatchingOperator.CONTAINS,
        values = listOf("promo"),
    )

    private fun notRun(id: String, reason: NotRunReason) = NotRunRuleUi(id, "Rule $id", reason)

    @Test
    fun everyReasonKindHasItsOwnLine() {
        setContent(
            loaded(
                notRun = listOf(
                    notRun("off", NotRunReason.Off),
                    notRun("excluded", NotRunReason.ExcludedApp),
                    notRun("cond", NotRunReason.ConditionFailed(promo, noneMatched = false, fieldNames = emptyMap())),
                    notRun("any", NotRunReason.ConditionFailed(promo, noneMatched = true, fieldNames = emptyMap(), otherConditions = 2)),
                ),
            ),
        )
        scrollTo(NotificationDetailTestTags.RULES_NOT_RUN)
        val tag = NotificationDetailTestTags.RULE_NOT_RUN_ROW

        composeRule.onNode(row(tag, str(R.string.notification_detail_reason_off))).assertIsDisplayed()
        composeRule.onNode(row(tag, str(R.string.notification_detail_reason_excluded, "Bank App"))).assertIsDisplayed()
        composeRule.onNode(hasTestTag(tag) and hasAnyDescendantText("Rule cond") and hasAnyDescendantText("promo", substring = true)).assertIsDisplayed()
        composeRule.onNode(hasTestTag(tag) and hasAnyDescendantText("Rule any") and hasAnyDescendantText("promo", substring = true) and hasAnyDescendantText("+2", substring = true))
            .assertIsDisplayed()
    }

    @Test
    fun theRemainingReasonKindsAreExplained() {
        setContent(
            loaded(
                notRun = listOf(
                    notRun("none", NotRunReason.ConditionFailed(null, noneMatched = true, fieldNames = emptyMap())),
                    notRun("unknown", NotRunReason.ConditionFailed(null, noneMatched = false, fieldNames = emptyMap())),
                    notRun("changed", NotRunReason.WouldMatchNow(ruleChanged = true)),
                    notRun("same", NotRunReason.WouldMatchNow(ruleChanged = false)),
                    notRun("redacted", NotRunReason.Inconclusive),
                ),
            ),
        )
        scrollTo(NotificationDetailTestTags.RULES_NOT_RUN)
        val tag = NotificationDetailTestTags.RULE_NOT_RUN_ROW

        composeRule.onNode(row(tag, str(R.string.notification_detail_reason_none_matched))).assertIsDisplayed()
        composeRule.onNode(row(tag, str(R.string.notification_detail_reason_conditions))).assertIsDisplayed()
        composeRule.onNode(row(tag, str(R.string.notification_detail_reason_would_match_changed))).assertIsDisplayed()
        composeRule.onNode(row(tag, str(R.string.notification_detail_reason_would_match))).assertIsDisplayed()
        composeRule.onNode(row(tag, str(R.string.notification_detail_reason_inconclusive))).assertIsDisplayed()
    }

    @Test
    fun wrongAppRowNamesTheAppAndComesFirst() {
        setContent(loaded(notRun = listOf(notRun("wrong", NotRunReason.WrongApp), notRun("off", NotRunReason.Off))))
        scrollTo(NotificationDetailTestTags.RULES_NOT_RUN)
        val tag = NotificationDetailTestTags.RULE_NOT_RUN_ROW

        composeRule.onNode(row(tag, str(R.string.notification_detail_reason_wrong_app, "Bank App"))).assertIsDisplayed()
        val rows = composeRule.onAllNodesWithTag(tag)
        rows[0].assert(hasAnyDescendantText("Rule wrong"))
        rows[1].assert(hasAnyDescendantText("Rule off"))
    }

    @Test
    fun otherReasonShowsTheGenericLine() {
        setContent(loaded(notRun = listOf(notRun("x", NotRunReason.Other))))

        scrollTo(NotificationDetailTestTags.RULES_NOT_RUN)
        composeRule.onNode(row(NotificationDetailTestTags.RULE_NOT_RUN_ROW, str(R.string.notification_detail_reason_other))).assertIsDisplayed()
    }

    @Test
    fun tappingANotRunRowSendsTheTraceEvent() {
        setContent(loaded(notRun = listOf(notRun("off", NotRunReason.Off))))

        scrollTo(NotificationDetailTestTags.RULES_NOT_RUN)
        composeRule.onNode(row(NotificationDetailTestTags.RULE_NOT_RUN_ROW, "Rule off")).performClick()

        events shouldContainExactly listOf(UiEvent.OnOpenRuleTraceClicked("off"))
    }

    @Test
    fun onlyFiveNotRunRowsShowUntilMoreIsTapped() {
        setContent(loaded(notRun = (1..7).map { notRun("$it", NotRunReason.Off) }))
        scrollTo(NotificationDetailTestTags.RULES_NOT_RUN)

        composeRule.onAllNodesWithTag(NotificationDetailTestTags.RULE_NOT_RUN_ROW).assertCountEquals(5)
        composeRule.onNodeWithText(str(R.string.notification_detail_not_run_more, 2)).performClick()
        composeRule.onAllNodesWithTag(NotificationDetailTestTags.RULE_NOT_RUN_ROW).assertCountEquals(7)
        scrollTo(NotificationDetailTestTags.NOT_RUN_MORE)
        composeRule.onNodeWithText(str(R.string.notification_detail_show_less)).performClick()
        composeRule.onAllNodesWithTag(NotificationDetailTestTags.RULE_NOT_RUN_ROW).assertCountEquals(5)
    }

    @Test
    fun noMoreButtonWithFiveOrFewerRows() {
        setContent(loaded(notRun = (1..5).map { notRun("$it", NotRunReason.Off) }))
        scrollTo(NotificationDetailTestTags.RULES_NOT_RUN)

        composeRule.onAllNodesWithTag(NotificationDetailTestTags.NOT_RUN_MORE).assertCountEquals(0)
    }

    @Test
    fun emptyStateKeepsItsTextWithoutItsOwnCreateButton() {
        setContent(loaded())

        scrollTo(NotificationDetailTestTags.NO_RULES_COVER)
        composeRule.onNodeWithText(str(R.string.notification_detail_not_run_empty_title, "Bank App")).assertIsDisplayed()
        composeRule.onAllNodesWithTag(NotificationDetailTestTags.CREATE_RULE_BUTTON).assertCountEquals(1)
    }

    @Test
    fun noEmptyStateWhenARuleRanOrOthersDidNotRun() {
        setContent(loaded(listOf(details("r1"))))
        composeRule.onAllNodesWithTag(NotificationDetailTestTags.NO_RULES_COVER).assertCountEquals(0)
    }

    @Test
    fun createRuleButtonInTheSummaryCardIsShownOnlyWhenNoRuleRan() {
        setContent(loaded())

        composeRule.onNodeWithTag(NotificationDetailTestTags.CREATE_RULE_BUTTON).assertIsDisplayed()
        composeRule.onNodeWithText(str(R.string.notification_detail_create_rule_from_notification)).performClick()

        events shouldContainExactly listOf(UiEvent.OnCreateRuleClicked)
    }

    @Test
    fun noCreateRuleButtonWhenARuleRan() {
        setContent(loaded(listOf(details("r1"))))

        composeRule.onAllNodesWithTag(NotificationDetailTestTags.CREATE_RULE_BUTTON).assertCountEquals(0)
    }

    @Test
    fun failedAnalysisShowsAMessageAndRetrySendsTheEvent() {
        setContent(loaded(notRunStatus = NotRunStatus.FAILED))

        scrollTo(NotificationDetailTestTags.NOT_RUN_RETRY)
        composeRule.onNodeWithText(str(R.string.notification_detail_not_run_failed)).assertIsDisplayed()
        composeRule.onNodeWithTag(NotificationDetailTestTags.NOT_RUN_RETRY).performClick()

        events shouldContainExactly listOf(UiEvent.OnRetryNotRunClicked)
    }

    @Test
    fun loadingAnalysisShowsProgressInsteadOfTheEmptyState() {
        setContent(loaded(notRunStatus = NotRunStatus.LOADING))

        scrollTo(NotificationDetailTestTags.NOT_RUN_LOADING)
        composeRule.onNode(hasTestTag(NotificationDetailTestTags.NOT_RUN_LOADING)).assertIsDisplayed()
        composeRule.onNode(hasContentDescription(str(R.string.notification_detail_not_run_loading_cd))).assertExists()
        composeRule.onAllNodesWithTag(NotificationDetailTestTags.NOT_RUN_RETRY).assertCountEquals(0)
        composeRule.onAllNodesWithTag(NotificationDetailTestTags.NO_RULES_COVER).assertCountEquals(0)
    }

    @Test
    fun failedAnalysisLeavesTheRestOfTheScreenUntouched() {
        setContent(loaded(listOf(details("r1")), notRunStatus = NotRunStatus.FAILED))

        composeRule.onNodeWithTag(NotificationDetailTestTags.HEADER).assertIsDisplayed()
        composeRule.onNodeWithTag(NotificationDetailTestTags.OUTCOME_SUMMARY).assertIsDisplayed()
        scrollTo(NotificationDetailTestTags.RULES_RAN)
        composeRule.onNodeWithTag(NotificationDetailTestTags.RULES_RAN).assertIsDisplayed()
        scrollTo(NotificationDetailTestTags.NOT_RUN_RETRY)
        composeRule.onNodeWithText(str(R.string.notification_detail_not_run_failed)).assertIsDisplayed()
    }

    // endregion

    // region full-screen states

    @Test
    fun loadingShowsTheSkeletonWithAnAccessibleDescriptionAndNoActions() {
        setContent(UiState(loadStatus = LoadStatus.LOADING))

        composeRule.onNodeWithTag(NotificationDetailTestTags.SKELETON).assertIsDisplayed()
        composeRule.onNode(hasContentDescription(str(R.string.notification_detail_loading_cd))).assertExists()
        composeRule.onAllNodesWithTag(NotificationDetailTestTags.HEADER).assertCountEquals(0)
        composeRule.onAllNodesWithContentDescription(str(R.string.notification_detail_more_options_cd)).assertCountEquals(0)
    }

    private fun assertGoneStateWithGoBack(status: LoadStatus) {
        setContent(UiState(loadStatus = status))

        composeRule.onNodeWithTag(NotificationDetailTestTags.GONE).assertIsDisplayed()
        composeRule.onNodeWithText(str(R.string.notification_detail_gone_title)).assertIsDisplayed()
        composeRule.onAllNodesWithText(str(R.string.notification_detail_retry)).assertCountEquals(0)
        composeRule.onAllNodesWithTag(NotificationDetailTestTags.LOAD_ERROR).assertCountEquals(0)
        composeRule.onNodeWithText(str(R.string.notification_detail_go_back)).performClick()
        events shouldContainExactly listOf(UiEvent.OnBackClicked)
    }

    @Test
    fun aMissingNotificationShowsTheFriendlyStateWithoutRetry() = assertGoneStateWithGoBack(LoadStatus.NOT_FOUND)

    @Test
    fun aNotificationDeletedWhileOpenShowsTheSameFriendlyState() = assertGoneStateWithGoBack(LoadStatus.DELETED)

    @Test
    fun aLoadFailureShowsTheErrorCardAndRetrySendsTheEvent() {
        setContent(UiState(loadStatus = LoadStatus.ERROR))

        composeRule.onNodeWithTag(NotificationDetailTestTags.LOAD_ERROR).assertIsDisplayed()
        composeRule.onNodeWithText(str(R.string.notification_detail_error_title)).assertIsDisplayed()
        composeRule.onAllNodesWithTag(NotificationDetailTestTags.GONE).assertCountEquals(0)
        composeRule.onNodeWithText(str(R.string.notification_detail_retry)).performClick()

        events shouldContainExactly listOf(UiEvent.OnRetryClicked)
    }

    private fun hasAnyDescendantText(text: String, substring: Boolean = false) = hasText(text, substring = substring) or hasAnyDescendant(hasText(text, substring = substring))

    // endregion

    // region overflow menu

    @Test
    fun overflowOffersEveryActionAndSendsItsEvent() {
        setContent(loaded(listOf(details("r1"))), isAppLaunchable = true)

        openMenu()
        composeRule.onNodeWithText(str(R.string.notification_detail_menu_open_app)).performClick()
        openMenu()
        composeRule.onNodeWithText(str(R.string.notification_detail_test_rules)).performClick()
        openMenu()
        composeRule.onNodeWithText(str(R.string.notification_detail_create_rule)).performClick()

        events shouldContainExactly listOf(
            UiEvent.OnOpenSourceAppClicked,
            UiEvent.OnTestRulesClicked,
            UiEvent.OnCreateRuleClicked,
        )
    }

    @Test
    fun overflowHidesCreateRuleWhenTheButtonIsShown() {
        setContent(loaded())

        openMenu()

        composeRule.onAllNodesWithText(str(R.string.notification_detail_create_rule)).assertCountEquals(0)
        composeRule.onNodeWithText(str(R.string.notification_detail_test_rules)).assertIsDisplayed()
    }

    @Test
    fun deleteAsksForConfirmationBeforeSendingTheEvent() {
        setContent(loaded(listOf(details("r1"))))

        openMenu()
        composeRule.onNodeWithText(str(R.string.notification_detail_menu_delete)).performClick()
        events.shouldBeEmpty()
        composeRule.onNodeWithText(str(R.string.notification_detail_delete_title)).assertIsDisplayed()
        composeRule.onNodeWithText(str(R.string.notification_detail_delete_confirm)).performClick()

        events shouldContainExactly listOf(UiEvent.OnDeleteNotificationClicked)
    }

    @Test
    fun rerunIsDisabledWhileItIsRunning() {
        setContent(loaded(listOf(details("r1")), isPreviewLoading = true))

        openMenu()

        composeRule.onNodeWithText(str(R.string.notification_detail_testing_rules)).assertIsNotEnabled()
    }

    @Test
    fun openAppIsHiddenWhenTheAppCannotBeLaunched() {
        setContent(loaded(listOf(details("r1"))), isAppLaunchable = false)

        openMenu()

        composeRule.onAllNodesWithText(str(R.string.notification_detail_menu_open_app)).assertCountEquals(0)
    }

    // endregion
}
