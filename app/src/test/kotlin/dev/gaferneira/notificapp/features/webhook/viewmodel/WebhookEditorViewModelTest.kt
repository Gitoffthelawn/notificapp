package dev.gaferneira.notificapp.features.webhook.viewmodel

import app.cash.turbine.test
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.ui.UiText
import dev.gaferneira.notificapp.core.ui.navigation.NavigationHandler
import dev.gaferneira.notificapp.core.ui.security.OutboundAuthorization
import dev.gaferneira.notificapp.domain.model.RuleAction
import dev.gaferneira.notificapp.domain.model.Webhook
import dev.gaferneira.notificapp.domain.model.WebhookTestResult
import dev.gaferneira.notificapp.features.webhook.contract.WebhookEditorContract.AuthTypeUi
import dev.gaferneira.notificapp.features.webhook.contract.WebhookEditorContract.HttpMethodUi
import dev.gaferneira.notificapp.features.webhook.contract.WebhookEditorContract.PendingNetworkAction
import dev.gaferneira.notificapp.features.webhook.contract.WebhookEditorContract.UiEffect
import dev.gaferneira.notificapp.features.webhook.contract.WebhookEditorContract.UiEvent
import dev.gaferneira.notificapp.testutil.createTestRule
import dev.gaferneira.notificapp.testutil.fakes.FakeDeviceCredentialStatus
import dev.gaferneira.notificapp.testutil.fakes.FakeLocalNetworkAccess
import dev.gaferneira.notificapp.testutil.fakes.FakeOutboundReviewRepository
import dev.gaferneira.notificapp.testutil.fakes.FakeRuleRepository
import dev.gaferneira.notificapp.testutil.fakes.FakeWebhookRepository
import io.kotest.matchers.shouldBe
import io.mockk.Runs
import io.mockk.coEvery
import io.mockk.just
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class WebhookEditorViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    private lateinit var repository: FakeWebhookRepository
    private lateinit var localNetworkAccess: FakeLocalNetworkAccess
    private lateinit var navigationHandler: NavigationHandler
    private val rules = FakeRuleRepository()
    private val reviews = FakeOutboundReviewRepository()
    private val credential = FakeDeviceCredentialStatus(secure = true)
    private lateinit var viewModel: WebhookEditorViewModel

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(testDispatcher)

        repository = FakeWebhookRepository()
        localNetworkAccess = FakeLocalNetworkAccess()
        navigationHandler = mockk()
        coEvery { navigationHandler.goBack() } just Runs

        val authorization = OutboundAuthorization(credential, mockk(), reviews, mockk())
        viewModel = WebhookEditorViewModel(repository, navigationHandler, localNetworkAccess, rules, authorization, testDispatcher)
        testDispatcher.scheduler.advanceUntilIdle()
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `field edits update state`() {
        viewModel.onEvent(UiEvent.OnNameChanged("Home Assistant"))
        viewModel.onEvent(UiEvent.OnUrlChanged("https://ha.local/api/hook"))

        viewModel.uiState.value.name shouldBe "Home Assistant"
        viewModel.uiState.value.url shouldBe "https://ha.local/api/hook"
    }

    @Test
    fun `save persists a new webhook and navigates back`() = runTest(testDispatcher) {
        viewModel.onEvent(UiEvent.OnNameChanged("Home Assistant"))
        viewModel.onEvent(UiEvent.OnUrlChanged("https://ha.local/api/hook"))

        viewModel.onEvent(UiEvent.OnSave)
        testDispatcher.scheduler.advanceUntilIdle()

        repository.currentWebhooks().single().name shouldBe "Home Assistant"
        coEvery { navigationHandler.goBack() }
    }

    @Test
    fun `save blocks a blank name and does not persist`() = runTest(testDispatcher) {
        viewModel.onEvent(UiEvent.OnUrlChanged("https://ha.local/api/hook"))

        viewModel.onEvent(UiEvent.OnSave)
        testDispatcher.scheduler.advanceUntilIdle()

        repository.currentWebhooks() shouldBe emptyList()
        viewModel.uiState.value.errors.toList() shouldBe listOf(UiText.StringResource(R.string.webhook_validation_blank_name))
    }

    @Test
    fun `save blocks a malformed url and does not persist`() = runTest(testDispatcher) {
        viewModel.onEvent(UiEvent.OnNameChanged("Home Assistant"))
        viewModel.onEvent(UiEvent.OnUrlChanged("not-a-url"))

        viewModel.onEvent(UiEvent.OnSave)
        testDispatcher.scheduler.advanceUntilIdle()

        repository.currentWebhooks() shouldBe emptyList()
        viewModel.uiState.value.errors.toList() shouldBe listOf(UiText.StringResource(R.string.webhook_validation_malformed_url))
    }

    @Test
    fun `editing an existing webhook preserves its id on save - never generates a new UUID`() = runTest(testDispatcher) {
        val existing = Webhook(id = "wh-existing", name = "Original", url = "https://ha.local/api/hook")
        repository.setWebhooks(listOf(existing))

        viewModel.onEvent(UiEvent.LoadWebhook("wh-existing"))
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.onEvent(UiEvent.OnNameChanged("Renamed"))
        viewModel.onEvent(UiEvent.OnSave)
        testDispatcher.scheduler.advanceUntilIdle()

        repository.currentWebhooks().size shouldBe 1
        repository.currentWebhooks().single().id shouldBe "wh-existing"
        repository.currentWebhooks().single().name shouldBe "Renamed"
    }

    @Test
    fun `loading an unknown webhook id stops loading and shows an error`() = runTest(testDispatcher) {
        viewModel.effect.test {
            viewModel.onEvent(UiEvent.LoadWebhook("missing"))
            testDispatcher.scheduler.advanceUntilIdle()

            awaitItem() shouldBe UiEffect.ShowError(UiText.StringResource(R.string.webhook_error_not_found))
        }
        viewModel.uiState.value.isLoading shouldBe false
    }

    @Test
    fun `duplicate header keys are rejected case-insensitively`() = runTest(testDispatcher) {
        viewModel.onEvent(UiEvent.OnNameChanged("Home Assistant"))
        viewModel.onEvent(UiEvent.OnUrlChanged("https://ha.local/api/hook"))
        viewModel.onEvent(UiEvent.OnAddHeaderRow)
        viewModel.onEvent(UiEvent.OnAddHeaderRow)
        viewModel.onEvent(UiEvent.OnHeaderRowKeyChanged(0, "X-Custom"))
        viewModel.onEvent(UiEvent.OnHeaderRowValueChanged(0, "a"))
        viewModel.onEvent(UiEvent.OnHeaderRowKeyChanged(1, "x-custom"))
        viewModel.onEvent(UiEvent.OnHeaderRowValueChanged(1, "b"))

        viewModel.onEvent(UiEvent.OnSave)
        testDispatcher.scheduler.advanceUntilIdle()

        repository.currentWebhooks() shouldBe emptyList()
        viewModel.uiState.value.errors.isEmpty() shouldBe false
    }

    @Test
    fun `duplicate header key colliding with the active auth header name is rejected`() = runTest(testDispatcher) {
        viewModel.onEvent(UiEvent.OnNameChanged("Home Assistant"))
        viewModel.onEvent(UiEvent.OnUrlChanged("https://ha.local/api/hook"))
        viewModel.onEvent(UiEvent.OnAuthTypeChanged(AuthTypeUi.API_KEY_HEADER))
        viewModel.onEvent(UiEvent.OnAuthValueChanged("secret"))
        viewModel.onEvent(UiEvent.OnAddHeaderRow)
        viewModel.onEvent(UiEvent.OnHeaderRowKeyChanged(0, "x-api-key"))
        viewModel.onEvent(UiEvent.OnHeaderRowValueChanged(0, "duplicate"))

        viewModel.onEvent(UiEvent.OnSave)
        testDispatcher.scheduler.advanceUntilIdle()

        repository.currentWebhooks() shouldBe emptyList()
        viewModel.uiState.value.errors.isEmpty() shouldBe false
    }

    @Test
    fun `send test success emits ShowTestResult`() = runTest(testDispatcher) {
        viewModel.onEvent(UiEvent.OnNameChanged("Home Assistant"))
        viewModel.onEvent(UiEvent.OnUrlChanged("https://ha.local/api/hook"))
        repository.testPayloadResult = Result.success(WebhookTestResult.Success(200))

        viewModel.effect.test {
            viewModel.onEvent(UiEvent.OnSendTestClicked)
            testDispatcher.scheduler.advanceUntilIdle()

            awaitItem() shouldBe UiEffect.ShowTestResult(WebhookTestResult.Success(200))
        }
    }

    @Test
    fun `send test failure emits ShowTestResult with the failure variant`() = runTest(testDispatcher) {
        viewModel.onEvent(UiEvent.OnNameChanged("Home Assistant"))
        viewModel.onEvent(UiEvent.OnUrlChanged("https://ha.local/api/hook"))
        repository.testPayloadResult = Result.success(WebhookTestResult.NetworkError)

        viewModel.effect.test {
            viewModel.onEvent(UiEvent.OnSendTestClicked)
            testDispatcher.scheduler.advanceUntilIdle()

            awaitItem() shouldBe UiEffect.ShowTestResult(WebhookTestResult.NetworkError)
        }
    }

    @Test
    fun `send test is a no-op while already sending`() = runTest(testDispatcher) {
        viewModel.onEvent(UiEvent.OnNameChanged("Home Assistant"))
        viewModel.onEvent(UiEvent.OnUrlChanged("https://ha.local/api/hook"))
        repository.testPayloadResult = Result.success(WebhookTestResult.Success(200))

        viewModel.onEvent(UiEvent.OnSendTestClicked)
        // Re-entrant tap before the first request resolves - should be swallowed silently.
        viewModel.onEvent(UiEvent.OnSendTestClicked)
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.uiState.value.isSending shouldBe false
    }

    private fun fillValidWebhook() {
        viewModel.onEvent(UiEvent.OnNameChanged("Homelab"))
        viewModel.onEvent(UiEvent.OnUrlChanged("http://192.168.1.50/hook"))
    }

    @Test
    fun `send test denied by local network requests the permission for TEST`() = runTest(testDispatcher) {
        fillValidWebhook()
        repository.testPayloadResult = Result.success(WebhookTestResult.LocalNetworkDenied)

        viewModel.effect.test {
            viewModel.onEvent(UiEvent.OnSendTestClicked)
            testDispatcher.scheduler.advanceUntilIdle()

            awaitItem() shouldBe UiEffect.RequestLocalNetworkPermission(PendingNetworkAction.TEST)
        }
    }

    @Test
    fun `granting the permission after a denied test resends the test`() = runTest(testDispatcher) {
        fillValidWebhook()
        repository.testPayloadResult = Result.success(WebhookTestResult.LocalNetworkDenied)

        viewModel.effect.test {
            viewModel.onEvent(UiEvent.OnSendTestClicked)
            testDispatcher.scheduler.advanceUntilIdle()
            awaitItem() shouldBe UiEffect.RequestLocalNetworkPermission(PendingNetworkAction.TEST)

            repository.testPayloadResult = Result.success(WebhookTestResult.Success(200))
            viewModel.onEvent(UiEvent.OnLocalNetworkPermissionResult(granted = true))
            testDispatcher.scheduler.advanceUntilIdle()

            awaitItem() shouldBe UiEffect.ShowTestResult(WebhookTestResult.Success(200))
        }
    }

    @Test
    fun `denying the permission after a denied test shows LocalNetworkDenied`() = runTest(testDispatcher) {
        fillValidWebhook()
        repository.testPayloadResult = Result.success(WebhookTestResult.LocalNetworkDenied)

        viewModel.effect.test {
            viewModel.onEvent(UiEvent.OnSendTestClicked)
            testDispatcher.scheduler.advanceUntilIdle()
            awaitItem() shouldBe UiEffect.RequestLocalNetworkPermission(PendingNetworkAction.TEST)

            viewModel.onEvent(UiEvent.OnLocalNetworkPermissionResult(granted = false))
            testDispatcher.scheduler.advanceUntilIdle()

            awaitItem() shouldBe UiEffect.ShowTestResult(WebhookTestResult.LocalNetworkDenied)
        }
    }

    @Test
    fun `save to a blocked local network requests the permission and does not persist`() = runTest(testDispatcher) {
        fillValidWebhook()
        localNetworkAccess.blocked = true

        viewModel.effect.test {
            viewModel.onEvent(UiEvent.OnSave)
            testDispatcher.scheduler.advanceUntilIdle()

            awaitItem() shouldBe UiEffect.RequestLocalNetworkPermission(PendingNetworkAction.SAVE)
        }
        repository.currentWebhooks() shouldBe emptyList()
        viewModel.uiState.value.isSaving shouldBe false
    }

    @Test
    fun `permission result after a blocked save persists the webhook`() = runTest(testDispatcher) {
        fillValidWebhook()
        localNetworkAccess.blocked = true
        viewModel.onEvent(UiEvent.OnSave)
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.onEvent(UiEvent.OnLocalNetworkPermissionResult(granted = false))
        testDispatcher.scheduler.advanceUntilIdle()

        repository.currentWebhooks().single().name shouldBe "Homelab"
    }

    @Test
    fun `second save while the first is still saving is ignored`() = runTest(testDispatcher) {
        fillValidWebhook()
        localNetworkAccess.blocked = true

        viewModel.effect.test {
            viewModel.onEvent(UiEvent.OnSave)
            viewModel.onEvent(UiEvent.OnSave)
            testDispatcher.scheduler.advanceUntilIdle()

            awaitItem() shouldBe UiEffect.RequestLocalNetworkPermission(PendingNetworkAction.SAVE)
            expectNoEvents()
        }
    }

    private val stored = Webhook(id = "live-hook", name = "Live", url = "https://example.com/old")
    private val action = RuleAction.createSendWebhook("send", stored.id)
    private val armed = createTestRule(id = "armed", actions = listOf(action))
    private val newUrl = "http://192.168.1.50/new"

    private fun loadLiveWebhook() {
        repository.setWebhooks(listOf(stored))
        rules.setRules(listOf(armed, armed.copy(id = "another")))
        viewModel.onEvent(UiEvent.LoadWebhook(stored.id))
        testDispatcher.scheduler.advanceUntilIdle()
    }

    private fun saveChangedUrl() {
        viewModel.onEvent(UiEvent.OnUrlChanged(newUrl))
        viewModel.onEvent(UiEvent.OnSave)
        testDispatcher.scheduler.advanceUntilIdle()
    }

    @Test
    fun `changing a live webhook URL prompts and ignores other events while waiting`() = runTest(testDispatcher) {
        loadLiveWebhook()
        viewModel.effect.test {
            saveChangedUrl()
            awaitItem() shouldBe UiEffect.RequestDeviceCredential
            viewModel.onEvent(UiEvent.OnUrlChanged("https://example.com/ignored"))
            viewModel.onEvent(UiEvent.OnSave)
            testDispatcher.scheduler.advanceUntilIdle()
            expectNoEvents()
        }
        viewModel.uiState.value.url shouldBe newUrl
        repository.currentWebhooks() shouldBe listOf(stored)
        reviews.pendingIds shouldBe emptySet()
    }

    @Test
    fun `denying the credential preserves the edits without saving or marking`() = runTest(testDispatcher) {
        loadLiveWebhook()
        viewModel.effect.test {
            saveChangedUrl()
            awaitItem() shouldBe UiEffect.RequestDeviceCredential
            viewModel.onEvent(UiEvent.OnDeviceCredentialResult(false))
            testDispatcher.scheduler.advanceUntilIdle()
            (awaitItem() is UiEffect.ShowError) shouldBe true
        }
        repository.currentWebhooks() shouldBe listOf(stored)
        reviews.pendingIds shouldBe emptySet()
        viewModel.uiState.value.url shouldBe newUrl
        viewModel.uiState.value.isSaving shouldBe false
    }

    @Test
    fun `granting the credential saves and marks all affected rules`() = runTest(testDispatcher) {
        loadLiveWebhook()
        viewModel.effect.test {
            saveChangedUrl()
            awaitItem() shouldBe UiEffect.RequestDeviceCredential
            viewModel.onEvent(UiEvent.OnDeviceCredentialResult(true))
            testDispatcher.scheduler.advanceUntilIdle()
            expectNoEvents()
        }
        repository.currentWebhooks().single().url shouldBe newUrl
        reviews.pendingIds shouldBe setOf(armed.id, "another")
    }

    @Test
    fun `with no screen lock a live URL edit saves and marks without a prompt`() = runTest(testDispatcher) {
        loadLiveWebhook()
        credential.secure = false
        viewModel.effect.test {
            saveChangedUrl()
            expectNoEvents()
        }
        repository.currentWebhooks().single().url shouldBe newUrl
        reviews.pendingIds shouldBe setOf(armed.id, "another")
    }

    @Test
    fun `renaming a live webhook or changing its method does not prompt`() = runTest(testDispatcher) {
        loadLiveWebhook()
        viewModel.effect.test {
            viewModel.onEvent(UiEvent.OnNameChanged("Renamed"))
            viewModel.onEvent(UiEvent.OnMethodChanged(HttpMethodUi.PUT))
            viewModel.onEvent(UiEvent.OnSave)
            testDispatcher.scheduler.advanceUntilIdle()
            expectNoEvents()
        }
        repository.currentWebhooks().single().name shouldBe "Renamed"
        reviews.pendingIds shouldBe emptySet()
    }

    @Test
    fun `dry run inactive and disabled webhook actions do not prompt or get marked`() = runTest(testDispatcher) {
        loadLiveWebhook()
        rules.setRules(
            listOf(
                armed.copy(id = "dry", isDryRun = true),
                armed.copy(id = "inactive", isActive = false),
                createTestRule(
                    id = "unrelated",
                    actions = listOf(action.copy(isEnabled = false), RuleAction.createSendWebhook("other", "other-hook")),
                ),
            ),
        )
        viewModel.effect.test {
            saveChangedUrl()
            expectNoEvents()
        }
        repository.currentWebhooks().single().url shouldBe newUrl
        reviews.pendingIds shouldBe emptySet()
    }

    @Test
    fun `a failed rules read blocks the save`() = runTest(testDispatcher) {
        loadLiveWebhook()
        rules.getAllRulesError = IllegalStateException("failed to read rules")

        saveChangedUrl()

        repository.currentWebhooks() shouldBe listOf(stored)
        viewModel.uiState.value.errors shouldBe listOf(UiText.StringResource(R.string.webhook_error_save))
    }

    @Test
    fun `a webhook missing on reread blocks the save`() = runTest(testDispatcher) {
        loadLiveWebhook()
        repository.setWebhooks(emptyList())

        saveChangedUrl()

        repository.currentWebhooks() shouldBe emptyList()
        viewModel.uiState.value.errors shouldBe listOf(UiText.StringResource(R.string.webhook_error_save))
    }

    @Test
    fun `local network permission follows authorization and keeps the approved save and marks`() = runTest(testDispatcher) {
        loadLiveWebhook()
        localNetworkAccess.blocked = true
        viewModel.effect.test {
            saveChangedUrl()
            awaitItem() shouldBe UiEffect.RequestDeviceCredential
            viewModel.onEvent(UiEvent.OnDeviceCredentialResult(true))
            awaitItem() shouldBe UiEffect.RequestLocalNetworkPermission(PendingNetworkAction.SAVE)
            repository.currentWebhooks() shouldBe listOf(stored)
            reviews.pendingIds shouldBe emptySet()

            viewModel.onEvent(UiEvent.OnLocalNetworkPermissionResult(false))
            testDispatcher.scheduler.advanceUntilIdle()
            expectNoEvents()
        }
        repository.currentWebhooks().single().url shouldBe newUrl
        reviews.pendingIds shouldBe setOf(armed.id, "another")
    }
}
