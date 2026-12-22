package dev.gaferneira.notificapp.features.ruleeditor.ui

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.platform.app.InstrumentationRegistry
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.designsystem.theme.NotificappTheme
import dev.gaferneira.notificapp.domain.model.ActionType
import dev.gaferneira.notificapp.domain.model.AppInfo
import dev.gaferneira.notificapp.domain.model.MatchingCondition
import dev.gaferneira.notificapp.domain.model.MatchingOperator
import dev.gaferneira.notificapp.domain.model.RuleAction
import dev.gaferneira.notificapp.domain.model.RuleCondition
import dev.gaferneira.notificapp.features.ruleeditor.contract.RuleEditorContract.EditorMode
import dev.gaferneira.notificapp.features.ruleeditor.contract.RuleEditorContract.UiEvent
import dev.gaferneira.notificapp.features.ruleeditor.contract.RuleEditorContract.UiState
import dev.gaferneira.notificapp.features.ruleeditor.domain.EditorStep
import dev.gaferneira.notificapp.features.ruleeditor.domain.RuleUiModel
import dev.gaferneira.notificapp.features.ruleeditor.ui.components.ActionTypePickerContent
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentSetOf
import org.junit.Rule
import org.junit.Test

/**
 * Stateless rule editor content driven by fake state: the guided flow, the single page, the action
 * picker, the Read aloud sheet and the validation notices. Strings come from resources so the tests
 * are locale-independent; the ViewModels have their own unit tests.
 */
class RuleEditorScreenContentTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val resources get() = InstrumentationRegistry.getInstrumentation().targetContext.resources
    private val events = mutableListOf<UiEvent>()

    private fun str(id: Int, vararg args: Any) = resources.getString(id, *args)

    private val condition = RuleCondition.ContentMatchCondition(
        id = "c1",
        condition = MatchingCondition.TEXT_CONTENT,
        operator = MatchingOperator.CONTAINS,
        values = listOf("purchase"),
    )
    private val dismiss = RuleAction(id = "a1", type = ActionType.DISMISS_NOTIFICATION, isEnabled = true)
    private val bank = AppInfo("com.bank.app", "Bank")

    private val completeRule = RuleUiModel(
        id = "rule-1",
        name = "Bank alerts",
        targetApps = persistentListOf(bank),
        triggers = persistentListOf(condition),
        actions = persistentListOf(dismiss),
    )
    private val draftRule = completeRule.copy(id = null, name = "")

    private fun setContent(uiState: UiState) {
        composeRule.setContent {
            NotificappTheme {
                RuleEditorScreenContent(uiState = uiState, onEvent = { events += it })
            }
        }
    }

    private fun stepDescription(step: Int, label: Int) = str(R.string.rule_editor_step_description, step, 3, str(label))

    // region guided flow

    @Test
    fun guidedWhen_showsIndicatorAndSection_withBackHidden() {
        setContent(UiState(mode = EditorMode.GUIDED, rule = draftRule))

        composeRule.onNodeWithTag(RuleEditorTestTags.STEP_INDICATOR).assertIsDisplayed()
        composeRule.onNodeWithContentDescription(stepDescription(1, R.string.rule_editor_step_when)).assertIsDisplayed()
        composeRule.onNodeWithTag(RuleEditorTestTags.WHEN_SECTION).assertIsDisplayed()
        composeRule.onNodeWithText(str(R.string.rule_editor_section_when_help)).assertIsDisplayed()
        composeRule.onAllNodesWithText(str(R.string.rule_editor_action_previous)).assertCountEquals(0)
        composeRule.onNodeWithTag(RuleEditorTestTags.PRIMARY_ACTION).assertIsEnabled()
    }

    @Test
    fun guidedWhen_tooBroad_disablesNextAndExplainsWhy() {
        setContent(UiState(mode = EditorMode.GUIDED, rule = RuleUiModel()))

        composeRule.onNodeWithTag(RuleEditorTestTags.PRIMARY_ACTION).assertIsNotEnabled()
        composeRule.onNodeWithText(str(R.string.rule_editor_next_blocked_too_broad)).assertIsDisplayed()
    }

    @Test
    fun guidedWhen_addCondition_andNext_emitEvents() {
        setContent(UiState(mode = EditorMode.GUIDED, rule = draftRule))

        composeRule.onNodeWithTag(RuleEditorTestTags.ADD_CONDITION).performScrollTo().performClick()
        composeRule.onNodeWithTag(RuleEditorTestTags.PRIMARY_ACTION).performClick()

        events shouldContainExactly listOf(UiEvent.OnAddConditionClicked, UiEvent.OnNextStepClicked)
    }

    @Test
    fun guidedDo_withoutAction_blocksNextWithHint_andAddActionOpensPicker() {
        setContent(UiState(mode = EditorMode.GUIDED, currentStep = EditorStep.DO, rule = draftRule.copy(actions = persistentListOf())))

        composeRule.onNodeWithContentDescription(stepDescription(2, R.string.rule_editor_step_do)).assertIsDisplayed()
        composeRule.onNodeWithTag(RuleEditorTestTags.DO_SECTION).assertIsDisplayed()
        composeRule.onNodeWithTag(RuleEditorTestTags.PRIMARY_ACTION).assertIsNotEnabled()
        composeRule.onNodeWithText(str(R.string.rule_editor_next_blocked_action_required)).assertIsDisplayed()

        composeRule.onNodeWithTag(RuleEditorTestTags.ADD_ACTION).performScrollTo().performClick()
        events shouldContain UiEvent.OnAddActionClicked
    }

    @Test
    fun guidedDo_backGoesToPreviousStep() {
        setContent(UiState(mode = EditorMode.GUIDED, currentStep = EditorStep.DO, rule = draftRule))

        composeRule.onNodeWithTag(RuleEditorTestTags.SECONDARY_ACTION).performClick()

        events shouldContainExactly listOf(UiEvent.OnPreviousStepClicked)
    }

    @Test
    fun guidedReview_showsNameField_andSaveIsGatedOnName() {
        setContent(UiState(mode = EditorMode.GUIDED, currentStep = EditorStep.REVIEW, rule = draftRule))

        composeRule.onNodeWithContentDescription(stepDescription(3, R.string.rule_editor_step_review)).assertIsDisplayed()
        composeRule.onNodeWithTag(RuleEditorTestTags.PRIMARY_ACTION).assertIsNotEnabled()

        composeRule.onNodeWithTag(RuleEditorTestTags.NAME_FIELD).performScrollTo().performTextInput("Bank alerts")
        events shouldContain UiEvent.OnNameChange("Bank alerts")
    }

    @Test
    fun guidedReview_validDraft_savesFromTheBottomBar() {
        setContent(UiState(mode = EditorMode.GUIDED, currentStep = EditorStep.REVIEW, rule = draftRule.copy(name = "Bank alerts")))

        composeRule.onNodeWithTag(RuleEditorTestTags.PRIMARY_ACTION).assertIsEnabled().performClick()

        events shouldContainExactly listOf(UiEvent.OnSaveClicked)
    }

    // endregion

    // region single page

    @Test
    fun singlePage_showsEverySectionAndNoStepIndicator() {
        setContent(UiState(mode = EditorMode.SINGLE_PAGE, isExistingRule = true, rule = completeRule))

        composeRule.onNodeWithText(str(R.string.rule_editor_title_edit)).assertIsDisplayed()
        composeRule.onNodeWithTag(RuleEditorTestTags.NAME_FIELD).assertIsDisplayed()
        composeRule.onNodeWithTag(RuleEditorTestTags.WHEN_SECTION).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag(RuleEditorTestTags.DO_SECTION).performScrollTo().assertIsDisplayed()
        composeRule.onAllNodesWithText(str(R.string.rule_editor_action_next)).assertCountEquals(0)
        composeRule.onNodeWithTag(RuleEditorTestTags.STEP_INDICATOR).assertDoesNotExist()
    }

    @Test
    fun singlePage_editsName_andSavesOrCancels() {
        setContent(UiState(mode = EditorMode.SINGLE_PAGE, isExistingRule = true, rule = completeRule))

        composeRule.onNode(hasSetTextAction() and hasText("Bank alerts")).performTextInput("!")
        composeRule.onNodeWithTag(RuleEditorTestTags.PRIMARY_ACTION).assertIsEnabled().performClick()
        composeRule.onNodeWithTag(RuleEditorTestTags.SECONDARY_ACTION).performClick()

        events.first().shouldBeInstanceOf<UiEvent.OnNameChange>()
        events.filter { it !is UiEvent.OnNameChange } shouldContainExactly listOf(UiEvent.OnSaveClicked, UiEvent.OnBackClicked)
    }

    @Test
    fun singlePage_addConditionAndAddAction_emitEvents() {
        setContent(UiState(mode = EditorMode.SINGLE_PAGE, isExistingRule = true, rule = completeRule))

        composeRule.onNodeWithTag(RuleEditorTestTags.ADD_CONDITION).performScrollTo().performClick()
        composeRule.onNodeWithTag(RuleEditorTestTags.ADD_ACTION).performScrollTo().performClick()

        events shouldContainExactly listOf(UiEvent.OnAddConditionClicked, UiEvent.OnAddActionClicked)
    }

    @Test
    fun singlePage_invalidDraft_disablesSave() {
        setContent(UiState(mode = EditorMode.SINGLE_PAGE, isExistingRule = true, rule = completeRule.copy(name = "")))

        composeRule.onNodeWithTag(RuleEditorTestTags.PRIMARY_ACTION).assertIsNotEnabled()
    }

    // endregion

    // region validation

    @Test
    fun singlePage_attentionCard_listsBlockingIssues() {
        setContent(
            UiState(
                mode = EditorMode.SINGLE_PAGE,
                rule = RuleUiModel(),
                showAttentionCard = true,
            ),
        )

        composeRule.onNodeWithText(str(R.string.rule_editor_attention_title)).performScrollTo().assertIsDisplayed()
        // The same message is also shown inline under the Do section; only the card row is a button.
        composeRule.onNode(hasText(str(R.string.rule_editor_issue_action_required)) and hasClickAction()).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun singlePage_noConditionsOnChosenApps_showsInlineWarning() {
        setContent(
            UiState(
                mode = EditorMode.SINGLE_PAGE,
                isExistingRule = true,
                rule = completeRule.copy(triggers = persistentListOf()),
            ),
        )

        composeRule.onNodeWithText(str(R.string.rule_editor_warning_matches_all_of_apps)).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun guidedReview_withAttention_offersGoToStepButtons() {
        setContent(
            UiState(
                mode = EditorMode.GUIDED,
                currentStep = EditorStep.REVIEW,
                rule = RuleUiModel(name = "x"),
                showAttentionCard = true,
            ),
        )

        composeRule.onAllNodesWithText(str(R.string.rule_editor_attention_jump))[0].performScrollTo().performClick()

        events.single().shouldBeInstanceOf<UiEvent.OnIssueClicked>()
    }

    // endregion

    // region overlays

    @Test
    fun actionPicker_listsAvailableTypes_andReportsSelection() {
        val selected = mutableListOf<ActionType>()
        composeRule.setContent {
            NotificappTheme {
                ActionTypePickerContent(
                    configuredTypes = emptyList(),
                    collapsedGroups = persistentSetOf(),
                    onTypeSelected = { selected += it },
                    onToggleGroup = {},
                )
            }
        }

        composeRule.onNodeWithText(str(R.string.action_type_dismiss_label)).assertIsDisplayed()

        composeRule.onNodeWithText(str(R.string.action_type_dismiss_label)).performClick()
        selected shouldContainExactly listOf(ActionType.DISMISS_NOTIFICATION)
    }

    @Test
    fun readAloudSheet_confirmIsDisabledUntilTextIsTyped_thenSavesAnAction() {
        setContent(
            UiState(
                mode = EditorMode.SINGLE_PAGE,
                isExistingRule = true,
                rule = completeRule,
                isActionSheetVisible = true,
                pendingActionType = ActionType.READ_ALOUD,
            ),
        )

        composeRule.onNodeWithText(str(R.string.action_type_read_aloud_label)).assertIsDisplayed()
        // The editor's own "Add action" button sits behind the sheet, so tell the sheet's confirm apart by its missing tag.
        val confirm = hasText(str(R.string.rule_editor_action_add_action)) and !hasTestTag(RuleEditorTestTags.ADD_ACTION)
        composeRule.onNode(confirm).assertIsNotEnabled()

        composeRule.onNode(hasSetTextAction() and hasText(str(R.string.read_aloud_spoken_text))).performTextInput("New purchase")
        composeRule.onNode(confirm).assertIsEnabled().performClick()

        val saved = events.single().shouldBeInstanceOf<UiEvent.OnActionSaved>().action
        saved.type shouldBe ActionType.READ_ALOUD
    }

    @Test
    fun readAloudSheet_cancelDismissesIt() {
        setContent(
            UiState(
                mode = EditorMode.SINGLE_PAGE,
                isExistingRule = true,
                rule = completeRule,
                isActionSheetVisible = true,
                pendingActionType = ActionType.READ_ALOUD,
            ),
        )

        composeRule.onNode(hasText(str(R.string.rule_editor_action_cancel)) and !hasTestTag(RuleEditorTestTags.SECONDARY_ACTION)).performClick()

        events shouldContain UiEvent.OnDismissSheet
    }

    @Test
    fun discardDialog_keepEditingAndDiscardReportEvents() {
        setContent(UiState(mode = EditorMode.SINGLE_PAGE, isExistingRule = true, rule = completeRule, showUnsavedChangesDialog = true))

        composeRule.onNodeWithText(str(R.string.rule_editor_discard_title)).assertIsDisplayed()
        composeRule.onNodeWithText(str(R.string.rule_editor_discard_keep)).performClick()
        composeRule.onNodeWithText(str(R.string.rule_editor_discard_confirm)).performClick()

        events shouldContainExactly listOf(UiEvent.OnDiscardDismissed, UiEvent.OnDiscardConfirmed)
    }

    // endregion
}
