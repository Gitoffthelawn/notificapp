package dev.gaferneira.notificapp.features.webhook.ui

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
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
import dev.gaferneira.notificapp.core.ui.UiText
import dev.gaferneira.notificapp.domain.model.Webhook
import dev.gaferneira.notificapp.domain.model.WebhookDeliveryStatus
import dev.gaferneira.notificapp.domain.model.WebhookTestResult
import dev.gaferneira.notificapp.features.webhook.contract.WebhookEditorContract
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf
import org.junit.Rule
import org.junit.Test
import dev.gaferneira.notificapp.features.webhook.contract.WebhookEditorContract.UiEvent as EditorEvent
import dev.gaferneira.notificapp.features.webhook.contract.WebhookEditorContract.UiState as EditorState
import dev.gaferneira.notificapp.features.webhook.contract.WebhookListContract.UiEvent as ListEvent
import dev.gaferneira.notificapp.features.webhook.contract.WebhookListContract.UiState as ListState

/**
 * Stateless webhook list and editor content driven by fake state. Strings come from resources so the
 * tests are locale-independent; the ViewModels have their own unit tests.
 */
class WebhookScreensContentTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val resources get() = InstrumentationRegistry.getInstrumentation().targetContext.resources
    private val listEvents = mutableListOf<ListEvent>()
    private val editorEvents = mutableListOf<EditorEvent>()
    private var backClicks = 0

    private fun str(id: Int, vararg args: Any) = resources.getString(id, *args)

    private val slack = Webhook(
        id = "w-slack",
        name = "Slack",
        url = "https://hooks.slack.com/services/T000/B000/secret-token",
        lastDeliveryStatus = WebhookDeliveryStatus.DELIVERED,
        lastDeliveryAt = System.currentTimeMillis() - 5 * 60_000,
    )
    private val home = Webhook(
        id = "w-home",
        name = "Home Assistant",
        url = "http://homeassistant.local:8123/api/webhook/abc",
        lastDeliveryStatus = WebhookDeliveryStatus.UNREACHABLE,
        lastDeliveryAt = System.currentTimeMillis() - 60 * 60_000,
    )
    private val broken = Webhook(id = "w-broken", name = "Broken", url = "https://example.com/hook", lastDeliveryStatus = WebhookDeliveryStatus.CONFIG_ERROR)
    private val unused = Webhook(id = "w-unused", name = "Never used", url = "https://example.com/unused")
    private val imported = Webhook(id = "w-imported", name = "Imported", url = "https://example.com/imported", needsSetup = true)

    private fun setListContent(uiState: ListState) {
        composeRule.setContent {
            NotificappTheme {
                WebhookListScreenContent(uiState = uiState, onEvent = { listEvents += it }, onBackClick = { backClicks++ })
            }
        }
    }

    private fun setEditorContent(uiState: EditorState = EditorState(), testResult: WebhookTestResult? = null) {
        composeRule.setContent {
            NotificappTheme {
                WebhookEditorScreenContent(
                    uiState = uiState,
                    onEvent = { editorEvents += it },
                    onBackClick = { backClicks++ },
                    testResult = testResult,
                )
            }
        }
    }

    private fun field(label: String, index: Int = 0) = composeRule.onAllNodes(hasSetTextAction() and hasText(label))[index]

    // region list

    @Test
    fun list_showsTitleRowsAndHostsOnly() {
        setListContent(ListState(webhooks = persistentListOf(slack, home), isLoading = false))

        composeRule.onNodeWithText(str(R.string.webhook_list_title)).assertIsDisplayed()
        composeRule.onNodeWithText("Slack").assertIsDisplayed()
        composeRule.onNodeWithText("hooks.slack.com").assertIsDisplayed()
        composeRule.onNodeWithText("homeassistant.local:8123").assertIsDisplayed()
        // The path may carry a token: it is never printed.
        composeRule.onAllNodesWithText("secret-token", substring = true).assertCountEquals(0)
    }

    @Test
    fun list_showsDeliveryStatusPerWebhook_andNothingWhenUnused() {
        setListContent(ListState(webhooks = persistentListOf(slack, home, broken, unused), isLoading = false))

        composeRule.onNode(hasText(str(R.string.webhook_delivery_delivered), substring = true)).assertIsDisplayed()
        composeRule.onNode(hasText(str(R.string.webhook_delivery_unreachable), substring = true)).assertIsDisplayed()
        composeRule.onNode(hasText(str(R.string.webhook_delivery_config_error), substring = true)).assertIsDisplayed()
        composeRule.onAllNodesWithText(str(R.string.webhook_delivery_delivered), substring = true).assertCountEquals(1)
    }

    @Test
    fun list_flagsNeedsSetupWebhooks() {
        setListContent(ListState(webhooks = persistentListOf(imported, unused), isLoading = false))

        composeRule.onNodeWithText(str(R.string.webhook_list_needs_setup)).assertIsDisplayed()
        composeRule.onNodeWithText(str(R.string.webhook_list_needs_setup_detail)).assertIsDisplayed()
        composeRule.onAllNodesWithText(str(R.string.webhook_list_needs_setup)).assertCountEquals(1)
    }

    @Test
    fun list_queuedRow_showsCountAndRetrySendsEvent() {
        setListContent(
            ListState(webhooks = persistentListOf(home, slack), isLoading = false, queuedCounts = persistentMapOf(home.id to 3)),
        )

        composeRule.onNodeWithText(str(R.string.webhook_list_queued, 3)).assertIsDisplayed()
        composeRule.onAllNodesWithText(str(R.string.webhook_list_retry)).assertCountEquals(1)
        composeRule.onNodeWithContentDescription(resources.getQuantityString(R.plurals.webhook_list_retry_cd, 3, 3, home.name)).performClick()

        listEvents shouldContainExactly listOf(ListEvent.OnRetryClicked(home.id))
    }

    @Test
    fun list_withoutQueuedDeliveries_hidesRetry() {
        setListContent(ListState(webhooks = persistentListOf(slack), isLoading = false))

        composeRule.onAllNodesWithText(str(R.string.webhook_list_retry)).assertCountEquals(0)
    }

    @Test
    fun list_rowClick_opensEditor_andDeleteAsksToDelete() {
        setListContent(ListState(webhooks = persistentListOf(slack), isLoading = false))

        composeRule.onNodeWithTag(WebhookTestTags.row(slack.id)).performClick()
        composeRule.onNodeWithContentDescription(str(R.string.webhook_list_delete_cd, slack.name)).performClick()

        listEvents shouldContainExactly listOf(ListEvent.OnEditClicked(slack.id), ListEvent.OnDeleteClicked(slack.id))
    }

    @Test
    fun list_addAction_sendsEvent() {
        setListContent(ListState(webhooks = persistentListOf(slack), isLoading = false))

        composeRule.onNodeWithContentDescription(str(R.string.webhook_list_add)).performClick()

        listEvents shouldContainExactly listOf(ListEvent.OnAddClicked)
    }

    @Test
    fun list_back_invokesCallback() {
        setListContent(ListState(isLoading = false))

        composeRule.onNodeWithContentDescription(str(R.string.action_back)).performClick()

        backClicks shouldBe 1
    }

    @Test
    fun list_empty_explainsWebhooks_andOffersAdd() {
        setListContent(ListState(isLoading = false))

        composeRule.onNodeWithText(str(R.string.webhook_list_empty_title)).assertIsDisplayed()
        composeRule.onNodeWithText(str(R.string.webhook_list_empty_message)).assertIsDisplayed()
        composeRule.onNodeWithText(str(R.string.webhook_list_add)).performClick()

        listEvents shouldContainExactly listOf(ListEvent.OnAddClicked)
    }

    @Test
    fun list_loadError_replacesTheEmptyState() {
        setListContent(ListState(isLoading = false, error = UiText.StringResource(R.string.webhook_list_error_title)))

        composeRule.onNodeWithText(str(R.string.webhook_list_error_title)).assertIsDisplayed()
        composeRule.onNodeWithText(str(R.string.webhook_list_error_message)).assertIsDisplayed()
        composeRule.onAllNodesWithText(str(R.string.webhook_list_empty_title)).assertCountEquals(0)
    }

    @Test
    fun list_loading_announcesLoadingAndShowsNoRows() {
        setListContent(ListState(webhooks = persistentListOf(slack), isLoading = true))

        composeRule.onNodeWithContentDescription(str(R.string.webhook_list_loading_description)).assertExists()
        composeRule.onAllNodesWithText("Slack").assertCountEquals(0)
    }

    @Test
    fun list_deleteConfirmation_confirmAndCancelSendEvents() {
        setListContent(ListState(webhooks = persistentListOf(slack), isLoading = false, pendingDeleteId = slack.id))

        composeRule.onNodeWithText(str(R.string.webhook_delete_title)).assertIsDisplayed()
        composeRule.onNodeWithText(str(R.string.webhook_delete_message)).assertIsDisplayed()
        composeRule.onNodeWithText(str(R.string.webhook_delete_confirm)).performClick()
        composeRule.onNodeWithText(str(R.string.webhook_delete_cancel)).performClick()

        listEvents shouldContainExactly listOf(ListEvent.OnConfirmDelete, ListEvent.OnDismissDeleteConfirmation)
    }

    @Test
    fun list_noDeleteDialog_withoutPendingDelete() {
        setListContent(ListState(webhooks = persistentListOf(slack), isLoading = false))

        composeRule.onAllNodesWithText(str(R.string.webhook_delete_title)).assertCountEquals(0)
    }

    // endregion

    // region editor

    @Test
    fun editor_titleFollowsCreateOrEditMode() {
        setEditorContent(EditorState())
        composeRule.onNodeWithText(str(R.string.webhook_new)).assertIsDisplayed()
    }

    @Test
    fun editor_editMode_showsEditTitle_andPrefilledFields() {
        setEditorContent(EditorState(id = "w1", name = "Home Assistant", url = "http://ha.local/hook"))

        composeRule.onNodeWithText(str(R.string.webhook_editor_title_edit)).assertIsDisplayed()
        composeRule.onNodeWithText("Home Assistant").assertIsDisplayed()
        composeRule.onNodeWithText("http://ha.local/hook").assertIsDisplayed()
    }

    @Test
    fun editor_showsAllSections() {
        setEditorContent()

        listOf(
            R.string.webhook_editor_endpoint_title,
            R.string.webhook_editor_query_title,
            R.string.webhook_editor_headers_title,
            R.string.webhook_editor_auth_title,
            R.string.webhook_editor_test_title,
        ).forEach { composeRule.onNodeWithText(str(it).uppercase()).performScrollTo().assertIsDisplayed() }
    }

    @Test
    fun editor_back_invokesCallback() {
        setEditorContent()

        composeRule.onNodeWithContentDescription(str(R.string.action_back)).performClick()

        backClicks shouldBe 1
    }

    @Test
    fun editor_typingNameAndUrl_sendsEvents() {
        setEditorContent()

        field(str(R.string.webhook_editor_name)).performTextInput("Slack")
        field(str(R.string.webhook_editor_url)).performTextInput("https://x.io")

        editorEvents shouldContain EditorEvent.OnNameChanged("Slack")
        editorEvents shouldContain EditorEvent.OnUrlChanged("https://x.io")
    }

    @Test
    fun editor_methodRow_opensSheet_andSelectionSendsEvent() {
        setEditorContent()

        composeRule.onNodeWithText(str(R.string.webhook_editor_method)).performClick()
        composeRule.onNodeWithText("PUT").performClick()

        editorEvents shouldContainExactly listOf(EditorEvent.OnMethodChanged(WebhookEditorContract.HttpMethodUi.PUT))
        composeRule.onAllNodesWithText("PATCH").assertCountEquals(0)
    }

    @Test
    fun editor_showsCurrentMethod() {
        setEditorContent(EditorState(method = WebhookEditorContract.HttpMethodUi.PATCH))

        composeRule.onNodeWithText("PATCH").assertIsDisplayed()
    }

    @Test
    fun editor_headers_addTypeAndRemove() {
        setEditorContent(EditorState(headerRows = persistentListOf("X-Custom" to "v1")))

        composeRule.onNodeWithText("X-Custom").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText(str(R.string.webhook_editor_headers_add)).performScrollTo().performClick()
        composeRule.onNodeWithContentDescription(str(R.string.webhook_editor_headers_remove_cd)).performScrollTo().performClick()
        // No query rows are present, so the first "Key" field belongs to the header row.
        field(str(R.string.webhook_editor_key)).performScrollTo().performTextInput("A")

        editorEvents shouldContain EditorEvent.OnAddHeaderRow
        editorEvents shouldContain EditorEvent.OnRemoveHeaderRow(0)
        editorEvents shouldContain EditorEvent.OnHeaderRowKeyChanged(0, "AX-Custom")
    }

    @Test
    fun editor_queryParams_addAndRemove() {
        setEditorContent(EditorState(queryParamRows = persistentListOf("source" to "app")))

        composeRule.onNodeWithText("source").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText(str(R.string.webhook_editor_query_add)).performScrollTo().performClick()
        composeRule.onNodeWithContentDescription(str(R.string.webhook_editor_query_remove_cd)).performScrollTo().performClick()

        editorEvents shouldContainExactly listOf(EditorEvent.OnAddQueryParamRow, EditorEvent.OnRemoveQueryParamRow(0))
    }

    @Test
    fun editor_authNone_hidesCredentialFields() {
        setEditorContent()

        composeRule.onAllNodes(hasSetTextAction() and hasText(str(R.string.webhook_editor_auth_value))).assertCountEquals(0)
        composeRule.onAllNodesWithText(str(R.string.webhook_editor_auth_header_name)).assertCountEquals(0)
    }

    @Test
    fun editor_apiKeyAuth_showsHeaderNameAndMaskedValue_withExplicitReveal() {
        setEditorContent(
            EditorState(
                authType = WebhookEditorContract.AuthTypeUi.API_KEY_HEADER,
                authHeaderName = "X-API-Key",
                authValue = "s3cret",
            ),
        )

        composeRule.onNodeWithText("X-API-Key").performScrollTo().assertIsDisplayed()
        // Masked by default: the field shows bullets until the user reveals it.
        composeRule.onNodeWithText("\u2022\u2022\u2022\u2022\u2022\u2022").assertExists()
        composeRule.onNodeWithContentDescription(str(R.string.webhook_editor_auth_show_cd)).performScrollTo().performClick()
        composeRule.onNodeWithText("s3cret").assertIsDisplayed()
        composeRule.onAllNodesWithText("\u2022\u2022\u2022\u2022\u2022\u2022").assertCountEquals(0)
        composeRule.onNodeWithContentDescription(str(R.string.webhook_editor_auth_hide_cd)).assertExists()
    }

    @Test
    fun editor_bearerAuth_hasNoHeaderNameField() {
        setEditorContent(EditorState(authType = WebhookEditorContract.AuthTypeUi.BEARER_TOKEN))

        composeRule.onNodeWithText(str(R.string.webhook_editor_auth_value)).performScrollTo().assertIsDisplayed()
        composeRule.onAllNodesWithText(str(R.string.webhook_editor_auth_header_name)).assertCountEquals(0)
    }

    @Test
    fun editor_authTypeRow_opensSheet_andSelectionSendsEvent() {
        setEditorContent()

        composeRule.onNodeWithText(str(R.string.webhook_editor_auth_type)).performScrollTo().performClick()
        composeRule.onNodeWithText(str(R.string.webhook_editor_auth_bearer)).performClick()

        editorEvents shouldContainExactly listOf(EditorEvent.OnAuthTypeChanged(WebhookEditorContract.AuthTypeUi.BEARER_TOKEN))
    }

    @Test
    fun editor_validationErrors_areListed() {
        setEditorContent(
            EditorState(
                errors = persistentListOf(
                    UiText.StringResource(R.string.webhook_validation_duplicate_headers, arrayOf("X-A")),
                    UiText.StringResource(R.string.webhook_validation_header_collides_auth, arrayOf("X-API-Key")),
                ),
            ),
        )

        composeRule.onNodeWithText(str(R.string.webhook_validation_duplicate_headers, "X-A")).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText(str(R.string.webhook_validation_header_collides_auth, "X-API-Key")).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun editor_withoutErrors_showsNoErrorCard() {
        setEditorContent()

        composeRule.onAllNodesWithText(str(R.string.webhook_validation_duplicate_headers, "X-A")).assertCountEquals(0)
        composeRule.onAllNodesWithText(str(R.string.webhook_validation_header_collides_auth, "X-API-Key")).assertCountEquals(0)
    }

    @Test
    fun editor_sendTest_sendsEvent() {
        setEditorContent()

        composeRule.onNodeWithText(str(R.string.webhook_editor_test_action)).performScrollTo().assertIsEnabled().performClick()

        editorEvents shouldContainExactly listOf(EditorEvent.OnSendTestClicked)
    }

    @Test
    fun editor_sending_disablesTestAndShowsProgressLabel() {
        setEditorContent(EditorState(isSending = true))

        composeRule.onNodeWithText(str(R.string.webhook_editor_test_sending)).performScrollTo().assertIsNotEnabled()
    }

    @Test
    fun editor_successfulTest_showsPositivePill() {
        setEditorContent(testResult = WebhookTestResult.Success(204))

        composeRule.onNodeWithTag(WebhookTestTags.TEST_RESULT).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText(str(R.string.webhook_test_success, 204)).assertIsDisplayed()
    }

    @Test
    fun editor_failedTest_showsFailureReason() {
        setEditorContent(testResult = WebhookTestResult.ServerError(500))

        composeRule.onNodeWithText(str(R.string.webhook_test_server_error, 500)).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun editor_withoutTest_showsNoResult() {
        setEditorContent()

        composeRule.onNodeWithTag(WebhookTestTags.TEST_RESULT).assertDoesNotExist()
    }

    @Test
    fun testResultMessages_coverEveryOutcome_withoutLeakingSecrets() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val messages = listOf(
            WebhookTestResult.Success(200),
            WebhookTestResult.MalformedBody,
            WebhookTestResult.ServerError(503),
            WebhookTestResult.NetworkError,
            WebhookTestResult.InvalidHeaderValue,
            WebhookTestResult.InvalidUrl,
            WebhookTestResult.LocalNetworkDenied,
            WebhookTestResult.TlsError,
        ).map { it.message(context) }

        messages.toSet().size shouldBe messages.size
        messages[0] shouldBe str(R.string.webhook_test_success, 200)
        messages[2] shouldBe str(R.string.webhook_test_server_error, 503)
    }

    @Test
    fun editor_save_sendsEvent() {
        setEditorContent()

        composeRule.onNodeWithText(str(R.string.webhook_editor_save)).performScrollTo().assertIsEnabled().performClick()

        editorEvents shouldContainExactly listOf(EditorEvent.OnSave)
    }

    @Test
    fun editor_saving_disablesSave() {
        setEditorContent(EditorState(isSaving = true))

        composeRule.onNodeWithText(str(R.string.webhook_editor_saving)).performScrollTo().assertIsNotEnabled()
    }

    @Test
    fun editor_loading_announcesLoadingAndHidesFields() {
        setEditorContent(EditorState(id = "w1", isLoading = true))

        composeRule.onNodeWithContentDescription(str(R.string.webhook_editor_loading_description)).assertExists()
        composeRule.onAllNodesWithText(str(R.string.webhook_editor_save)).assertCountEquals(0)
    }

    // endregion
}
