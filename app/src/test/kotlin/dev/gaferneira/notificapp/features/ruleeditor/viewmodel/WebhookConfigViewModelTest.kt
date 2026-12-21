package dev.gaferneira.notificapp.features.ruleeditor.viewmodel

import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.notification.action.WebhookPayloadBuilder
import dev.gaferneira.notificapp.core.ui.UiText
import dev.gaferneira.notificapp.core.ui.navigation.NavigationHandler
import dev.gaferneira.notificapp.domain.model.ActionType
import dev.gaferneira.notificapp.domain.model.HttpMethod
import dev.gaferneira.notificapp.domain.model.RuleAction
import dev.gaferneira.notificapp.domain.model.RuleField
import dev.gaferneira.notificapp.domain.model.WEBHOOK_BUILTIN_APP_NAME
import dev.gaferneira.notificapp.domain.model.WEBHOOK_BUILTIN_CONTENT
import dev.gaferneira.notificapp.domain.model.WEBHOOK_BUILTIN_TIMESTAMP
import dev.gaferneira.notificapp.domain.model.WEBHOOK_BUILTIN_TITLE
import dev.gaferneira.notificapp.domain.model.WEBHOOK_ID_KEY
import dev.gaferneira.notificapp.domain.model.WEBHOOK_PAYLOAD_MODE_KEY
import dev.gaferneira.notificapp.domain.model.WEBHOOK_REF_KEY
import dev.gaferneira.notificapp.domain.model.WEBHOOK_TEMPLATE_KEY
import dev.gaferneira.notificapp.domain.model.Webhook
import dev.gaferneira.notificapp.domain.model.WebhookPayloadConfig
import dev.gaferneira.notificapp.domain.model.WebhookPayloadMode
import dev.gaferneira.notificapp.domain.model.getWebhookId
import dev.gaferneira.notificapp.domain.model.getWebhookPayloadMode
import dev.gaferneira.notificapp.domain.model.getWebhookSelectedFields
import dev.gaferneira.notificapp.domain.model.getWebhookTemplate
import dev.gaferneira.notificapp.features.ruleeditor.contract.WebhookConfigContract.UiEvent
import dev.gaferneira.notificapp.testutil.createTestField
import dev.gaferneira.notificapp.testutil.fakes.FakeWebhookRepository
import io.kotest.matchers.shouldBe
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

/** Mirrors the ViewModel's private `DEFAULT_CHECKED_BUILTINS`. */
private val DEFAULT_CHECKED_BUILTIN_TOKENS = setOf(
    WEBHOOK_BUILTIN_TITLE,
    WEBHOOK_BUILTIN_CONTENT,
    WEBHOOK_BUILTIN_APP_NAME,
    WEBHOOK_BUILTIN_TIMESTAMP,
)

@OptIn(ExperimentalCoroutinesApi::class)
class WebhookConfigViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    private lateinit var webhookRepository: FakeWebhookRepository
    private lateinit var navigationHandler: NavigationHandler
    private lateinit var viewModel: WebhookConfigViewModel

    private fun amountField(id: String = "field-amount") = createTestField(id = id, name = "Amount", method = RuleField.ExtractionMethod.RegexPattern(pattern = "\\d+"))

    private fun pendingWebhookInitialization() = UiEvent.Initialize(
        initial = RuleAction(
            id = "action-1",
            type = ActionType.SEND_WEBHOOK,
            config = mapOf(
                WEBHOOK_REF_KEY to "webhook-1",
                WEBHOOK_PAYLOAD_MODE_KEY to "TEMPLATE",
                WEBHOOK_TEMPLATE_KEY to """{"topic":"sample-topic","message":"{{content}}"}""",
            ),
        ),
        ruleFields = persistentListOf(amountField()),
    )

    private fun buildViewModel() = WebhookConfigViewModel(
        webhookRepository,
        WebhookPayloadBuilder(),
        navigationHandler,
        testDispatcher,
    )

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        webhookRepository = FakeWebhookRepository()
        navigationHandler = NavigationHandler()
        viewModel = buildViewModel()
        testDispatcher.scheduler.advanceUntilIdle()
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `ref-only action selects the pending template webhook and allows confirmation with a payload`() {
        viewModel.onEvent(pendingWebhookInitialization())

        val state = viewModel.uiState.value
        state.config.pendingWebhookRef shouldBe "webhook-1"
        state.config.webhookId shouldBe null
        state.selectedWebhookMethod shouldBe HttpMethod.POST
        state.canConfirm shouldBe true

        viewModel.onEvent(UiEvent.OnTemplateChanged(" "))

        viewModel.uiState.value.canConfirm shouldBe false
    }

    @Test
    fun `mapping pending template webhook to a rule action retains its ref and edited payload`() {
        viewModel.onEvent(pendingWebhookInitialization())

        val editedTemplate = """{"title":"{{title}}"}"""
        viewModel.onEvent(UiEvent.OnTemplateChanged(editedTemplate))
        viewModel.onEvent(UiEvent.OnModeChanged(WebhookPayloadMode.FIELDS))
        viewModel.onEvent(UiEvent.OnFieldToggled(amountField().id, checked = true))

        val action = viewModel.uiState.value.toRuleAction()
        action.config[WEBHOOK_REF_KEY] shouldBe "webhook-1"
        action.config.containsKey(WEBHOOK_ID_KEY) shouldBe false
        action.getWebhookPayloadMode() shouldBe WebhookPayloadMode.FIELDS
        action.getWebhookSelectedFields() shouldBe setOf("field.field-amount")
        action.getWebhookTemplate() shouldBe editedTemplate
    }

    @Test
    fun `selecting a saved webhook replaces the pending template webhook`() {
        viewModel.onEvent(pendingWebhookInitialization())

        viewModel.onEvent(UiEvent.OnWebhookSelected("wh-1"))

        val state = viewModel.uiState.value
        state.config.pendingWebhookRef shouldBe null
        val action = state.toRuleAction()
        action.getWebhookId() shouldBe "wh-1"
        action.config.containsKey(WEBHOOK_REF_KEY) shouldBe false
    }

    @Test
    fun `inline-created webhook replaces the pending template webhook`() = runTest(testDispatcher) {
        val initialization = pendingWebhookInitialization()
        viewModel.onEvent(initialization)

        viewModel.onEvent(UiEvent.OnCreateWebhookClicked)
        webhookRepository.saveWebhook(Webhook(id = "wh-1", name = "Home Assistant", url = "https://ha.local/api/hook"))
        testDispatcher.scheduler.advanceUntilIdle()
        viewModel.onEvent(initialization)

        val state = viewModel.uiState.value
        state.config.pendingWebhookRef shouldBe null
        val action = state.toRuleAction()
        action.getWebhookId() shouldBe "wh-1"
        action.config.containsKey(WEBHOOK_REF_KEY) shouldBe false
    }

    @Test
    fun `normal action still requires a webhook and round-trips the saved selection`() {
        viewModel.onEvent(UiEvent.Initialize(initial = null, ruleFields = persistentListOf()))

        viewModel.uiState.value.canConfirm shouldBe false

        val initial = RuleAction.createSendWebhook(
            id = "action-1",
            webhookId = "wh-1",
            payload = WebhookPayloadConfig(fields = setOf(WEBHOOK_BUILTIN_TITLE)),
        )
        viewModel.onEvent(UiEvent.Initialize(initial, ruleFields = persistentListOf()))

        val state = viewModel.uiState.value
        state.config.pendingWebhookRef shouldBe null
        state.canConfirm shouldBe true
        state.toRuleAction() shouldBe initial
    }

    @Test
    fun `mode toggle updates the config mode`() {
        viewModel.onEvent(UiEvent.Initialize(initial = null, ruleFields = emptyList<RuleField>().toImmutableList()))

        viewModel.onEvent(UiEvent.OnModeChanged(WebhookPayloadMode.TEMPLATE))

        viewModel.uiState.value.config.mode shouldBe WebhookPayloadMode.TEMPLATE
    }

    @Test
    fun `field selection toggles a field id in and out of the selected set`() {
        val field = amountField()
        viewModel.onEvent(UiEvent.Initialize(initial = null, ruleFields = listOf(field).toImmutableList()))

        viewModel.onEvent(UiEvent.OnFieldToggled(field.id, checked = false))
        viewModel.uiState.value.config.selectedFieldIds shouldBe emptySet()

        viewModel.onEvent(UiEvent.OnFieldToggled(field.id, checked = true))
        viewModel.uiState.value.config.selectedFieldIds shouldBe setOf(field.id)
    }

    @Test
    fun `template edit persists to the config and round-trips through the RuleAction mapping`() {
        viewModel.onEvent(UiEvent.Initialize(initial = null, ruleFields = emptyList<RuleField>().toImmutableList()))
        viewModel.onEvent(UiEvent.OnWebhookSelected("wh-1"))
        viewModel.onEvent(UiEvent.OnModeChanged(WebhookPayloadMode.TEMPLATE))

        viewModel.onEvent(UiEvent.OnTemplateChanged("""{"t":"{{title}}"}"""))

        viewModel.uiState.value.config.template shouldBe """{"t":"{{title}}"}"""
        val action = viewModel.uiState.value.toRuleAction()
        action.getWebhookId() shouldBe "wh-1"
        action.getWebhookPayloadMode() shouldBe WebhookPayloadMode.TEMPLATE
        action.getWebhookTemplate() shouldBe """{"t":"{{title}}"}"""
    }

    @Test
    fun `FIELDS mode selection persists to config`() {
        val field = amountField()
        viewModel.onEvent(UiEvent.Initialize(initial = null, ruleFields = listOf(field).toImmutableList()))
        viewModel.onEvent(UiEvent.OnWebhookSelected("wh-1"))

        val action = viewModel.uiState.value.toRuleAction()
        action.getWebhookSelectedFields() shouldBe setOf("field.${field.id}") + DEFAULT_CHECKED_BUILTIN_TOKENS
    }

    @Test
    fun `preview surfaces an unknown-token warning in TEMPLATE mode`() {
        viewModel.onEvent(UiEvent.Initialize(initial = null, ruleFields = emptyList<RuleField>().toImmutableList()))
        viewModel.onEvent(UiEvent.OnWebhookSelected("wh-1"))
        viewModel.onEvent(UiEvent.OnModeChanged(WebhookPayloadMode.TEMPLATE))
        viewModel.onEvent(UiEvent.OnTemplateChanged("""{"x":"{{totally_unknown}}"}"""))

        viewModel.onEvent(UiEvent.OnPreviewClicked)

        viewModel.uiState.value.previewWarning shouldBe UiText.StringResource(R.string.webhook_preview_unknown_tokens, arrayOf("{{totally_unknown}}"))
    }

    @Test
    fun `preview has no warning for a fully known TEMPLATE`() {
        viewModel.onEvent(UiEvent.Initialize(initial = null, ruleFields = emptyList<RuleField>().toImmutableList()))
        viewModel.onEvent(UiEvent.OnWebhookSelected("wh-1"))
        viewModel.onEvent(UiEvent.OnModeChanged(WebhookPayloadMode.TEMPLATE))
        viewModel.onEvent(UiEvent.OnTemplateChanged("""{"t":"{{title}}"}"""))

        viewModel.onEvent(UiEvent.OnPreviewClicked)

        viewModel.uiState.value.previewWarning shouldBe null
        viewModel.uiState.value.previewJson shouldBe """{"t":"Sample notification title"}"""
    }

    @Test
    fun `picker reflects webhooks observed from the repository`() = runTest(testDispatcher) {
        val webhook = Webhook(id = "wh-1", name = "Home Assistant", url = "https://ha.local/api/hook")
        webhookRepository.setWebhooks(listOf(webhook))
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.uiState.value.webhooks.map { it.id } shouldBe listOf("wh-1")
    }

    @Test
    fun `repeating initialize with the same arguments keeps the edits`() {
        val init = UiEvent.Initialize(initial = null, ruleFields = emptyList<RuleField>().toImmutableList())
        viewModel.onEvent(init)
        viewModel.onEvent(UiEvent.OnTemplateChanged("edited"))

        viewModel.onEvent(init)

        viewModel.uiState.value.config.template shouldBe "edited"
    }

    @Test
    fun `initialize after dismiss starts from defaults again`() {
        val init = UiEvent.Initialize(initial = null, ruleFields = emptyList<RuleField>().toImmutableList())
        viewModel.onEvent(init)
        viewModel.onEvent(UiEvent.OnTemplateChanged("edited"))
        viewModel.onEvent(UiEvent.OnSheetDismissed)

        viewModel.onEvent(init)

        viewModel.uiState.value.config.template shouldBe ""
    }

    @Test
    fun `initialize after confirm starts from defaults again`() {
        val init = UiEvent.Initialize(initial = null, ruleFields = emptyList<RuleField>().toImmutableList())
        viewModel.onEvent(init)
        viewModel.onEvent(UiEvent.OnTemplateChanged("edited"))
        viewModel.onEvent(UiEvent.OnConfirmClicked)

        viewModel.onEvent(init)

        viewModel.uiState.value.config.template shouldBe ""
    }
}
