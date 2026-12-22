package dev.gaferneira.notificapp.features.ruledetails.ui

import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.designsystem.theme.NotificappTheme
import dev.gaferneira.notificapp.core.ui.UiText
import dev.gaferneira.notificapp.core.ui.mapping.ui
import dev.gaferneira.notificapp.domain.model.ActionType
import dev.gaferneira.notificapp.domain.model.AppInfo
import dev.gaferneira.notificapp.domain.model.ConditionCombinator
import dev.gaferneira.notificapp.domain.model.LockedBehavior
import dev.gaferneira.notificapp.domain.model.MatchingCondition
import dev.gaferneira.notificapp.domain.model.MatchingOperator
import dev.gaferneira.notificapp.domain.model.RuleAction
import dev.gaferneira.notificapp.domain.model.RuleCondition
import dev.gaferneira.notificapp.domain.model.RuleField
import dev.gaferneira.notificapp.domain.model.RuleStats
import dev.gaferneira.notificapp.features.ruledetails.contract.RuleDetailsContract.NotificationPicker
import dev.gaferneira.notificapp.features.ruledetails.contract.RuleDetailsContract.PickableNotification
import dev.gaferneira.notificapp.features.ruledetails.contract.RuleDetailsContract.UiEvent
import dev.gaferneira.notificapp.features.ruledetails.contract.RuleDetailsContract.UiState
import dev.gaferneira.notificapp.features.ruledetails.domain.RuleHealthIssue
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toPersistentList
import org.junit.Rule
import org.junit.Test
import dev.gaferneira.notificapp.domain.model.Rule as RuleModel

/**
 * Stateless rule details content driven by fake [UiState]. Strings come from resources so the
 * tests are locale-independent; `RuleDetailsViewModel` logic has its own unit tests.
 */
class RuleDetailsScreenContentTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val resources get() = InstrumentationRegistry.getInstrumentation().targetContext.resources

    private val events = mutableListOf<UiEvent>()

    private fun str(id: Int, vararg args: Any) = resources.getString(id, *args)

    private fun setContent(uiState: UiState) {
        composeRule.setContent {
            NotificappTheme {
                RuleDetailsScreenContent(uiState = uiState, onEvent = { events += it })
            }
        }
    }

    private fun condition(id: String, value: String) = RuleCondition.ContentMatchCondition(
        id = id,
        condition = MatchingCondition.TEXT_CONTENT,
        operator = MatchingOperator.CONTAINS,
        values = listOf(value),
    )

    private fun rule(
        isActive: Boolean = true,
        isDryRun: Boolean = false,
        conditions: List<RuleCondition> = listOf(condition("c1", "payment")),
        logic: ConditionCombinator = ConditionCombinator.ALL,
    ) = RuleModel(
        id = "r1",
        name = "Bank alerts",
        description = "Extracts the amount from card payments.",
        category = "Finance",
        isActive = isActive,
        isDryRun = isDryRun,
        targetApps = persistentListOf(AppInfo("com.bank.app", "Bank App")),
        conditionLogic = logic,
        conditions = conditions.toPersistentList(),
        actions = persistentListOf(
            RuleAction.createSaveData(
                id = "a1",
                fields = persistentListOf(
                    RuleField(
                        id = "f1",
                        name = "Amount",
                        method = RuleField.ExtractionMethod.SmartAmountDetection(),
                        isRequired = true,
                    ),
                ),
            ),
            RuleAction.createFlashAlert(id = "a2", isEnabled = false),
        ),
        createdAt = 1_700_000_000_000L,
        updatedAt = 1_700_100_000_000L,
    )

    private val stats = RuleStats(
        totalMatches = 15,
        matchesLast7Days = 4,
        matchesLast30Days = 9,
        liveMatches = 3,
        testModeMatches = 12,
        lastTriggeredAt = 1_700_000_000_000L,
    )

    private fun loaded(rule: RuleModel = rule(), stats: RuleStats? = this.stats, vararg overrides: (UiState) -> UiState) = overrides.fold(UiState(rule = rule, stats = stats, isLoading = false)) { state, o -> o(state) }

    private fun inSheet(tag: String, text: String, substring: Boolean = false) = composeRule.onNode(hasText(text, substring = substring) and hasAnyAncestor(hasTestTag(tag)))

    private fun stepNode(tag: String, text: String, substring: Boolean = false) = composeRule.onNode(hasText(text, substring = substring) and hasAnyAncestor(hasTestTag(tag)), useUnmergedTree = true)

    private fun SemanticsNodeInteraction.clickAndExpect(event: UiEvent) {
        performClick()
        events shouldContainExactly listOf(event)
    }

    @Test
    fun heroShowsNameCategoryAndDescription() {
        setContent(loaded())

        composeRule.onNodeWithText("Bank alerts").assertIsDisplayed()
        composeRule.onNodeWithText("Finance").assertIsDisplayed()
        composeRule.onNodeWithText("Extracts the amount from card payments.").assertIsDisplayed()
    }

    @Test
    fun activeRuleShowsActiveRowWithSwitchOnAndNoGoLiveRow() {
        setContent(loaded())

        composeRule.onNodeWithText(str(R.string.rule_details_status_active)).assertIsDisplayed()
        composeRule.onNodeWithTag(RuleDetailsTestTags.TOGGLE_ROW).assertIsOn()
        composeRule.onAllNodesWithTag(RuleDetailsTestTags.GO_LIVE_ROW).assertCountEquals(0)
    }

    @Test
    fun dryRunRuleShowsTestingRowAndGoLiveRow() {
        setContent(loaded(rule(isDryRun = true)))

        composeRule.onNodeWithText(str(R.string.rule_details_status_testing)).assertIsDisplayed()
        composeRule.onNodeWithText(str(R.string.rule_details_status_testing_subtitle)).assertIsDisplayed()
        composeRule.onNodeWithTag(RuleDetailsTestTags.TOGGLE_ROW).assertIsOn()
        composeRule.onNodeWithTag(RuleDetailsTestTags.GO_LIVE_ROW).assertIsDisplayed()
    }

    @Test
    fun inactiveRuleShowsOffRowWithSwitchOff() {
        setContent(loaded(rule(isActive = false)))

        composeRule.onNodeWithText(str(R.string.rule_details_status_off)).assertIsDisplayed()
        composeRule.onNodeWithTag(RuleDetailsTestTags.TOGGLE_ROW).assertIsOff()
    }

    @Test
    fun clickingStatusRowSendsToggleEvent() {
        setContent(loaded())

        composeRule.onNodeWithTag(RuleDetailsTestTags.TOGGLE_ROW).clickAndExpect(UiEvent.OnToggleActiveClicked)
    }

    @Test
    fun clickingGoLiveRowSendsGoLiveEvent() {
        setContent(loaded(rule(isDryRun = true)))

        composeRule.onNodeWithTag(RuleDetailsTestTags.GO_LIVE_ROW).clickAndExpect(UiEvent.OnGoLiveClicked)
    }

    @Test
    fun activityTilesShowCounts() {
        setContent(loaded())

        composeRule.onNodeWithText(str(R.string.rule_details_stats_last_7_days)).assertIsDisplayed()
        composeRule.onNodeWithText("4").assertIsDisplayed()
        composeRule.onNodeWithText(str(R.string.rule_details_stats_last_30_days)).assertIsDisplayed()
        composeRule.onNodeWithText("9").assertIsDisplayed()
        composeRule.onNodeWithText(str(R.string.rule_details_stats_total)).assertIsDisplayed()
        composeRule.onNodeWithText("15").assertIsDisplayed()
    }

    @Test
    fun ruleWithoutMatchesShowsEmptyActivity() {
        setContent(loaded(stats = RuleStats()))

        composeRule.onNodeWithText(str(R.string.rule_details_stats_empty)).assertIsDisplayed()
        composeRule.onAllNodesWithTag(RuleDetailsTestTags.STATS).assertCountEquals(1)
    }

    @Test
    fun howItWorksShowsWhenDoStepsWithScopeConditionAndActionChips() {
        setContent(loaded())

        composeRule.onNodeWithText(str(R.string.rule_details_section_how).uppercase()).assertIsDisplayed()
        composeRule.onNodeWithText(str(R.string.rules_explainer_when_label).uppercase()).assertIsDisplayed()
        composeRule.onNodeWithText(str(R.string.rules_explainer_do_label).uppercase()).assertIsDisplayed()
        composeRule.onNodeWithText(str(R.string.rule_details_scope_include)).assertIsDisplayed()
        composeRule.onNodeWithText("Bank App").assertIsDisplayed()
        stepNode(RuleDetailsTestTags.CONDITIONS_ROW, "payment", substring = true).assertIsDisplayed()
        stepNode(RuleDetailsTestTags.ACTIONS_ROW, str(ActionType.SAVE_DATA.ui().labelRes)).assertIsDisplayed()
        val disabledFlash = str(R.string.rule_details_action_chip_disabled, str(ActionType.FLASH_ALERT.ui().labelRes), str(R.string.rule_details_action_disabled))
        stepNode(RuleDetailsTestTags.ACTIONS_ROW, disabledFlash).assertIsDisplayed()
    }

    @Test
    fun howItWorksHasNoSummarySentenceNorOldRows() {
        setContent(loaded())

        composeRule.onAllNodesWithText("When a notification", substring = true).assertCountEquals(0)
        composeRule.onAllNodesWithText("Conditions ·", substring = true).assertCountEquals(0)
        composeRule.onAllNodesWithText("Actions ·", substring = true).assertCountEquals(0)
    }

    @Test
    fun whenStepShowsLogicTwoConditionsAndMoreLine() {
        setContent(
            loaded(
                rule(
                    conditions = listOf(condition("c1", "payment"), condition("c2", "refund"), condition("c3", "transfer"), condition("c4", "deposit")),
                    logic = ConditionCombinator.ANY,
                ),
            ),
        )

        stepNode(RuleDetailsTestTags.CONDITIONS_ROW, str(R.string.rule_details_logic_any)).assertIsDisplayed()
        stepNode(RuleDetailsTestTags.CONDITIONS_ROW, "payment", substring = true).assertIsDisplayed()
        stepNode(RuleDetailsTestTags.CONDITIONS_ROW, "refund", substring = true).assertIsDisplayed()
        stepNode(RuleDetailsTestTags.CONDITIONS_ROW, str(R.string.rule_details_conditions_more, 2)).assertIsDisplayed()
        composeRule.onAllNodesWithText("transfer", substring = true).assertCountEquals(0)
    }

    @Test
    fun whenStepWithSingleConditionOmitsLogicAndMoreLine() {
        setContent(loaded())

        composeRule.onAllNodesWithText(str(R.string.rule_details_logic_all)).assertCountEquals(0)
        composeRule.onAllNodesWithText(str(R.string.rule_details_conditions_more, 0), substring = false).assertCountEquals(0)
    }

    @Test
    fun whenStepWithoutConditionsShowsNoConditionsText() {
        setContent(loaded(rule(conditions = emptyList())))

        stepNode(RuleDetailsTestTags.CONDITIONS_ROW, str(R.string.rule_details_no_conditions)).assertIsDisplayed()
    }

    @Test
    fun whenStepOpensSheetListingEveryConditionWithLogic() {
        setContent(loaded(rule(conditions = listOf(condition("c1", "payment"), condition("c2", "refund")))))

        composeRule.onNodeWithTag(RuleDetailsTestTags.CONDITIONS_ROW).performClick()

        composeRule.onNodeWithTag(RuleDetailsTestTags.CONDITIONS_SHEET).assertIsDisplayed()
        inSheet(RuleDetailsTestTags.CONDITIONS_SHEET, "payment", substring = true).assertIsDisplayed()
        inSheet(RuleDetailsTestTags.CONDITIONS_SHEET, "refund", substring = true).assertIsDisplayed()
        inSheet(RuleDetailsTestTags.CONDITIONS_SHEET, str(R.string.rule_details_logic_all)).assertIsDisplayed()
    }

    @Test
    fun conditionsSheetShowsAnyLogicForAnyCombinator() {
        setContent(
            loaded(
                rule(
                    conditions = listOf(condition("c1", "payment"), condition("c2", "refund")),
                    logic = ConditionCombinator.ANY,
                ),
            ),
        )

        composeRule.onNodeWithTag(RuleDetailsTestTags.CONDITIONS_ROW).performClick()

        inSheet(RuleDetailsTestTags.CONDITIONS_SHEET, str(R.string.rule_details_logic_any)).assertIsDisplayed()
    }

    @Test
    fun conditionsSheetOmitsLogicForSingleCondition() {
        setContent(loaded())

        composeRule.onNodeWithTag(RuleDetailsTestTags.CONDITIONS_ROW).performClick()

        composeRule.onNodeWithTag(RuleDetailsTestTags.CONDITIONS_SHEET).assertIsDisplayed()
        composeRule.onAllNodesWithText(str(R.string.rule_details_logic_all)).assertCountEquals(0)
    }

    @Test
    fun doStepOpensSheetWithLabelsDisabledMarkerAndExtractedFields() {
        setContent(loaded())

        composeRule.onNodeWithTag(RuleDetailsTestTags.ACTIONS_ROW).performClick()

        composeRule.onNodeWithTag(RuleDetailsTestTags.ACTIONS_SHEET).assertIsDisplayed()
        val saveLabel = str(ActionType.SAVE_DATA.ui().labelRes)
        val flashLabel = str(ActionType.FLASH_ALERT.ui().labelRes)
        inSheet(RuleDetailsTestTags.ACTIONS_SHEET, saveLabel).assertIsDisplayed()
        inSheet(RuleDetailsTestTags.ACTIONS_SHEET, flashLabel).assertIsDisplayed()
        inSheet(RuleDetailsTestTags.ACTIONS_SHEET, str(R.string.rule_details_action_disabled)).assertIsDisplayed()
        inSheet(RuleDetailsTestTags.ACTIONS_SHEET, str(R.string.rule_details_extracted_fields)).assertIsDisplayed()
        inSheet(RuleDetailsTestTags.ACTIONS_SHEET, "Amount (${str(R.string.rule_details_field_required)})").assertIsDisplayed()
    }

    @Test
    fun footerShowsCreatedAndUpdated() {
        setContent(loaded())

        composeRule.onNodeWithTag(RuleDetailsTestTags.METADATA).assertIsDisplayed()
        composeRule.onNode(hasTestTag(RuleDetailsTestTags.METADATA) and hasText("Created", substring = true))
            .assertIsDisplayed()
        composeRule.onNode(hasTestTag(RuleDetailsTestTags.METADATA) and hasText("Updated", substring = true))
            .assertIsDisplayed()
    }

    @Test
    fun typicalRuleFitsWithoutScrolling() {
        // Typical rule: active, a few matches, one condition, two actions. Everything down to the footer
        // must be visible with no scroll on the default test device.
        setContent(loaded())

        composeRule.onNodeWithTag(RuleDetailsTestTags.HERO).assertIsDisplayed()
        composeRule.onNodeWithTag(RuleDetailsTestTags.STATS).assertIsDisplayed()
        composeRule.onNodeWithTag(RuleDetailsTestTags.ACTIONS_ROW).assertIsDisplayed()
        composeRule.onNodeWithTag(RuleDetailsTestTags.METADATA).assertIsDisplayed()
    }

    @Test
    fun editButtonSendsEditEvent() {
        setContent(loaded())

        composeRule.onNodeWithText(str(R.string.rule_details_edit)).clickAndExpect(UiEvent.OnEditClicked)
    }

    @Test
    fun overflowMenuListsEntriesAndDeleteSendsDeleteClicked() {
        setContent(loaded())

        composeRule.onNodeWithContentDescription(str(R.string.rule_details_more_options)).performClick()

        composeRule.onNodeWithText(str(R.string.rule_details_save_to_file)).assertIsDisplayed()
        composeRule.onNodeWithText(str(R.string.rule_details_share)).assertIsDisplayed()
        composeRule.onNodeWithText(str(R.string.rule_details_duplicate)).assertIsDisplayed()
        composeRule.onNodeWithText(str(R.string.rule_details_delete)).clickAndExpect(UiEvent.OnDeleteClicked)
    }

    @Test
    fun deleteDialogConfirmSendsDeleteConfirmed() {
        setContent(loaded(overrides = arrayOf({ it.copy(showDeleteConfirmation = true) })))

        composeRule.onNodeWithText(str(R.string.rule_details_delete_title)).assertIsDisplayed()
        composeRule.onNode(
            hasText(str(R.string.rule_details_delete)) and hasAnyAncestor(isDialog()),
        ).clickAndExpect(UiEvent.OnDeleteConfirmed)
    }

    @Test
    fun loadingStateHidesContentAndActions() {
        setContent(UiState(isLoading = true))

        composeRule.onAllNodesWithTag(RuleDetailsTestTags.HERO).assertCountEquals(0)
        composeRule.onAllNodesWithText(str(R.string.rule_details_edit)).assertCountEquals(0)
        events.shouldBeEmpty()
    }

    @Test
    fun errorStateShowsMessageAndRetrySendsRetry() {
        setContent(UiState(isLoading = false, error = UiText.DynamicString("Failed to load rule")))

        composeRule.onNodeWithText("Failed to load rule").assertIsDisplayed()
        composeRule.onNodeWithText(str(R.string.rule_details_retry)).clickAndExpect(UiEvent.OnRetryClicked)
    }

    // region Health checks

    private fun withHealth(vararg issues: RuleHealthIssue) = loaded(overrides = arrayOf({ state: UiState -> state.copy(healthIssues = issues.toList()) }))

    @Test
    fun healthyRuleShowsNoHealthRows() {
        setContent(loaded())

        composeRule.onAllNodesWithTag(RuleDetailsTestTags.HEALTH_ROW).assertCountEquals(0)
        composeRule.onAllNodesWithTag(RuleDetailsTestTags.HEALTH_MORE).assertCountEquals(0)
    }

    @Test
    fun healthIssuesShowTheirMessages() {
        setContent(withHealth(RuleHealthIssue.MonitoringPaused, RuleHealthIssue.UnmonitoredApps(listOf("Bank App"))))

        composeRule.onNodeWithText(str(R.string.rule_details_health_monitoring_paused)).assertIsDisplayed()
        composeRule.onNodeWithText(resources.getQuantityString(R.plurals.rule_details_health_unmonitored, 1, 1, "Bank App")).assertIsDisplayed()
        composeRule.onAllNodesWithTag(RuleDetailsTestTags.HEALTH_ROW).assertCountEquals(2)
        composeRule.onAllNodesWithTag(RuleDetailsTestTags.HEALTH_MORE).assertCountEquals(0)
    }

    @Test
    fun manyUnmonitoredAppsUseThePluralMessage() {
        setContent(withHealth(RuleHealthIssue.UnmonitoredApps(listOf("A", "B", "C"))))

        composeRule.onNodeWithText(resources.getQuantityString(R.plurals.rule_details_health_unmonitored, 3, 3, "A")).assertIsDisplayed()
    }

    @Test
    fun clickingAHealthRowSendsItsIssue() {
        setContent(withHealth(RuleHealthIssue.InvalidPattern))

        composeRule.onNodeWithTag(RuleDetailsTestTags.HEALTH_ROW).clickAndExpect(UiEvent.OnHealthIssueClicked(RuleHealthIssue.InvalidPattern))
    }

    @Test
    fun healthShowsAtMostTwoRowsAndAMoreButtonThatOpensTheFullList() {
        setContent(withHealth(RuleHealthIssue.MonitoringPaused, RuleHealthIssue.InvalidPattern, RuleHealthIssue.EmptyAnchors, RuleHealthIssue.Idle))

        composeRule.onAllNodesWithTag(RuleDetailsTestTags.HEALTH_ROW).assertCountEquals(2)
        composeRule.onNodeWithTag(RuleDetailsTestTags.HEALTH_MORE).assertIsDisplayed()
        composeRule.onNodeWithText(str(R.string.rule_details_conditions_more, 2)).assertIsDisplayed()

        composeRule.onNodeWithTag(RuleDetailsTestTags.HEALTH_MORE).performClick()

        composeRule.onNodeWithTag(RuleDetailsTestTags.HEALTH_SHEET).assertIsDisplayed()
        inSheet(RuleDetailsTestTags.HEALTH_SHEET, str(R.string.rule_details_health_empty_anchors)).assertIsDisplayed()
        inSheet(RuleDetailsTestTags.HEALTH_SHEET, str(R.string.rule_details_health_idle)).assertIsDisplayed()
    }

    @Test
    fun choosingAnIssueInTheMoreSheetSendsIt() {
        setContent(withHealth(RuleHealthIssue.MonitoringPaused, RuleHealthIssue.InvalidPattern, RuleHealthIssue.Idle))
        composeRule.onNodeWithTag(RuleDetailsTestTags.HEALTH_MORE).performClick()

        inSheet(RuleDetailsTestTags.HEALTH_SHEET, str(R.string.rule_details_health_idle)).clickAndExpect(UiEvent.OnHealthIssueClicked(RuleHealthIssue.Idle))
    }

    @Test
    fun dryRunHealthRowsSitNextToTheSingleGoLiveRow() {
        setContent(loaded(rule(isDryRun = true), overrides = arrayOf({ state: UiState -> state.copy(healthIssues = listOf(RuleHealthIssue.Idle)) })))

        composeRule.onAllNodesWithTag(RuleDetailsTestTags.GO_LIVE_ROW).assertCountEquals(1)
        composeRule.onAllNodesWithTag(RuleDetailsTestTags.HEALTH_ROW).assertCountEquals(1)
    }

    // endregion

    // region Test against a notification

    private fun withPicker(picker: NotificationPicker) = loaded(overrides = arrayOf({ state: UiState -> state.copy(notificationPicker = picker) }))

    @Test
    fun overflowMenuTestAgainstNotificationSendsTheEvent() {
        setContent(loaded())
        composeRule.onNodeWithContentDescription(str(R.string.rule_details_more_options)).performClick()

        composeRule.onNodeWithText(str(R.string.rule_details_test_against_notification)).clickAndExpect(UiEvent.OnTestAgainstNotificationClicked)
    }

    @Test
    fun pickerListsNotificationsAndChoosingOneSendsItsId() {
        val items = listOf(
            PickableNotification("n1", "com.bank.app", "Bank App", "Payment of 10 EUR", 1_700_000_000_000L),
            PickableNotification("n2", "com.bank.app", "Bank App", null, 1_699_000_000_000L),
        )
        setContent(withPicker(NotificationPicker(isLoading = false, notifications = items)))

        composeRule.onNodeWithText(str(R.string.rule_details_notification_picker_title)).assertIsDisplayed()
        composeRule.onNodeWithText(str(R.string.rule_details_notification_picker_hint)).assertIsDisplayed()
        composeRule.onNode(hasText("Payment of 10 EUR")).assertIsDisplayed()
        composeRule.onNode(hasText("Payment of 10 EUR")).clickAndExpect(UiEvent.OnNotificationChosen("n1"))
    }

    @Test
    fun pickerRowWithoutTitleFallsBackToTheAppName() {
        val items = listOf(PickableNotification("n2", "com.bank.app", "Bank App", " ", 1_699_000_000_000L))
        setContent(withPicker(NotificationPicker(isLoading = false, notifications = items)))

        composeRule.onAllNodesWithText("Bank App").assertCountEquals(2) // the row title + the rule's scope chip
    }

    @Test
    fun pickerLoadingShowsNoRows() {
        setContent(withPicker(NotificationPicker(isLoading = true)))

        composeRule.onNodeWithText(str(R.string.rule_details_notification_picker_title)).assertIsDisplayed()
        composeRule.onAllNodesWithText(str(R.string.rule_details_notification_picker_empty)).assertCountEquals(0)
    }

    @Test
    fun pickerEmptyShowsTheEmptyMessage() {
        setContent(withPicker(NotificationPicker(isLoading = false)))

        composeRule.onNodeWithText(str(R.string.rule_details_notification_picker_empty)).assertIsDisplayed()
    }

    @Test
    fun pickerFailureShowsErrorAndRetrySendsTheOpenEvent() {
        setContent(withPicker(NotificationPicker(isLoading = false, failed = true)))

        composeRule.onNodeWithText(str(R.string.rule_details_notification_picker_error)).assertIsDisplayed()
        composeRule.onNodeWithText(str(R.string.rule_details_retry)).clickAndExpect(UiEvent.OnTestAgainstNotificationClicked)
    }

    // endregion

    // region open the notification

    @Test
    fun openNotificationChipSaysWhatTheActionDoes() {
        setContent(UiState(rule = openNotificationRule(), isLoading = false))

        composeRule.onNodeWithText(str(R.string.action_type_open_notification_label), useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun goLiveDialogSaysWhatOpenNotificationDoes() {
        composeRule.setContent { NotificappTheme { GoLiveDialogContent(rule = openNotificationRule()) } }

        composeRule.onNodeWithText(str(R.string.action_type_open_notification_label), useUnmergedTree = true).assertIsDisplayed()
    }

    private fun openNotificationRule() = rule().copy(
        actions = persistentListOf(RuleAction.createOpenNotification("open", LockedBehavior.SKIP)),
    )

    // endregion

    // region open an app

    @Test
    fun openAppChipNamesTheChosenApp() {
        setContent(UiState(rule = openAppRule(), isLoading = false))

        composeRule.onNodeWithText(str(R.string.open_app_action_name, "Authenticator"), useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun goLiveDialogNamesTheChosenApp() {
        composeRule.setContent { NotificappTheme { GoLiveDialogContent(rule = openAppRule()) } }

        composeRule.onNodeWithText(str(R.string.open_app_action_name, "Authenticator"), useUnmergedTree = true).assertIsDisplayed()
    }

    private fun openAppRule() = rule().copy(
        actions = persistentListOf(RuleAction.createOpenApp("open-app", AppInfo("com.example.auth", "Authenticator"))),
    )

    // endregion
}
