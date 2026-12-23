package dev.gaferneira.notificapp.features.ruledetails.viewmodel

import app.cash.turbine.test
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.notification.action.opennotification.AppLaunchTargets
import dev.gaferneira.notificapp.core.notification.action.opennotification.OpenNotificationCapability
import dev.gaferneira.notificapp.core.notification.outbound.OutboundReviewNotifier
import dev.gaferneira.notificapp.core.rulesharing.ExportedWebhook
import dev.gaferneira.notificapp.core.rulesharing.RuleExportAction
import dev.gaferneira.notificapp.core.rulesharing.RuleExporter
import dev.gaferneira.notificapp.core.rulesharing.RuleJsonCodec
import dev.gaferneira.notificapp.core.ui.UiText
import dev.gaferneira.notificapp.core.ui.navigation.NavigationHandler
import dev.gaferneira.notificapp.core.ui.navigation.Routes
import dev.gaferneira.notificapp.core.ui.navigation.Screen
import dev.gaferneira.notificapp.core.ui.security.OutboundAuthorization
import dev.gaferneira.notificapp.core.ui.security.OutboundDestinationLabel
import dev.gaferneira.notificapp.domain.model.ActionType
import dev.gaferneira.notificapp.domain.model.AppInfo
import dev.gaferneira.notificapp.domain.model.Notification
import dev.gaferneira.notificapp.domain.model.RuleAction
import dev.gaferneira.notificapp.domain.model.RuleExecution
import dev.gaferneira.notificapp.domain.model.RuleStats
import dev.gaferneira.notificapp.domain.model.SelectedApp
import dev.gaferneira.notificapp.domain.model.WEBHOOK_ID_KEY
import dev.gaferneira.notificapp.domain.model.Webhook
import dev.gaferneira.notificapp.domain.model.WebhookAuth
import dev.gaferneira.notificapp.domain.repository.RuleRepository
import dev.gaferneira.notificapp.features.ruledetails.contract.RuleDetailsContract.PickableNotification
import dev.gaferneira.notificapp.features.ruledetails.contract.RuleDetailsContract.UiEffect
import dev.gaferneira.notificapp.features.ruledetails.contract.RuleDetailsContract.UiEvent
import dev.gaferneira.notificapp.features.ruledetails.domain.RuleHealthIssue
import dev.gaferneira.notificapp.testutil.createTestAction
import dev.gaferneira.notificapp.testutil.createTestNotification
import dev.gaferneira.notificapp.testutil.createTestRule
import dev.gaferneira.notificapp.testutil.fakes.FakeDeviceCredentialStatus
import dev.gaferneira.notificapp.testutil.fakes.FakeNotificationRepository
import dev.gaferneira.notificapp.testutil.fakes.FakeOutboundReviewRepository
import dev.gaferneira.notificapp.testutil.fakes.FakeRuleExecutionRepository
import dev.gaferneira.notificapp.testutil.fakes.FakeRuleFileStore
import dev.gaferneira.notificapp.testutil.fakes.FakeRuleRepository
import dev.gaferneira.notificapp.testutil.fakes.FakeSelectedAppRepository
import dev.gaferneira.notificapp.testutil.fakes.FakeUserPreferencesRepository
import dev.gaferneira.notificapp.testutil.fakes.FakeWebhookRepository
import io.kotest.matchers.comparables.shouldBeGreaterThan
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import io.kotest.matchers.types.shouldBeInstanceOf
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RuleDetailsViewModelTest {
    private val reviews = FakeOutboundReviewRepository()
    private val credentialStatus = FakeDeviceCredentialStatus()
    private val reviewNotifier: OutboundReviewNotifier = mockk(relaxed = true)
    private fun outboundAuthorization() = OutboundAuthorization(credentialStatus, OutboundDestinationLabel(webhookRepository) { null }, reviews, reviewNotifier)

    private val openNotificationCapability: OpenNotificationCapability = mockk(relaxed = true)
    private val appLaunchTargets: AppLaunchTargets = mockk(relaxed = true)

    private val testDispatcher = StandardTestDispatcher()

    private lateinit var ruleRepository: FakeRuleRepository
    private lateinit var navigationHandler: NavigationHandler
    private lateinit var executionRepository: FakeRuleExecutionRepository
    private lateinit var notificationRepository: FakeNotificationRepository
    private lateinit var webhookRepository: FakeWebhookRepository
    private lateinit var fileStore: FakeRuleFileStore
    private lateinit var selectedAppRepository: FakeSelectedAppRepository
    private lateinit var userPreferencesRepository: FakeUserPreferencesRepository
    private lateinit var viewModel: RuleDetailsViewModel

    private val rule = createTestRule(id = "rule-1", name = "Bank payment", isActive = true)

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        ruleRepository = FakeRuleRepository(initial = listOf(rule))
        executionRepository = FakeRuleExecutionRepository()
        notificationRepository = FakeNotificationRepository()
        navigationHandler = mockk()
        coEvery { navigationHandler.goBack() } returns Unit
        coEvery { navigationHandler.navigate(any()) } returns Unit
        webhookRepository = FakeWebhookRepository()
        fileStore = FakeRuleFileStore()
        selectedAppRepository = FakeSelectedAppRepository()
        userPreferencesRepository = FakeUserPreferencesRepository()
        viewModel = RuleDetailsViewModel(ruleRepository, executionRepository, notificationRepository, selectedAppRepository, userPreferencesRepository, RuleExporter(webhookRepository), fileStore, outboundAuthorization(), navigationHandler, testDispatcher, openNotificationCapability, appLaunchTargets)
        viewModel.setRuleId("rule-1")
        testDispatcher.scheduler.advanceUntilIdle()
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Nested
    inner class LoadTests {

        @Test
        fun `observing an existing rule populates state and clears loading`() {
            // Then: the rule is shown
            val state = viewModel.uiState.value
            state.isLoading shouldBe false
            state.rule shouldBe rule
            state.error shouldBe null
        }

        @Test
        fun `state reflects edits made to the rule while the screen is open`() = runTest(testDispatcher) {
            // Given: the screen showing the rule

            // When: the rule is updated elsewhere (e.g. saved from the editor)
            ruleRepository.updateRule(rule.copy(name = "Renamed"))
            testDispatcher.scheduler.advanceUntilIdle()

            // Then: the new data is shown without reloading
            viewModel.uiState.value.rule?.name shouldBe "Renamed"
        }

        @Test
        fun `a failing observation sets a load error`() = runTest(testDispatcher) {
            // Given: a repository whose stream throws
            val failing = mockk<RuleRepository>()
            coEvery { failing.observeRule(any()) } returns flow { throw IllegalStateException("boom") }
            val vm = RuleDetailsViewModel(failing, executionRepository, notificationRepository, selectedAppRepository, userPreferencesRepository, RuleExporter(webhookRepository), fileStore, outboundAuthorization(), navigationHandler, testDispatcher, openNotificationCapability, appLaunchTargets)

            // When: observing
            vm.setRuleId("rule-1")
            testDispatcher.scheduler.advanceUntilIdle()

            // Then: the error state is exposed
            val state = vm.uiState.value
            state.isLoading shouldBe false
            state.rule shouldBe null
            state.error.shouldBeInstanceOf<UiText.StringResource>().id shouldBe R.string.rule_details_error_load
        }
    }

    @Nested
    inner class NavigationTests {

        @Test
        fun `edit navigates to the rule editor for this rule`() {
            // When
            viewModel.onEvent(UiEvent.OnEditClicked)
            testDispatcher.scheduler.advanceUntilIdle()

            // Then
            coVerify(exactly = 1) { navigationHandler.navigate(Routes.ruleEditor(ruleId = "rule-1")) }
        }

        @Test
        fun `activity log opens filtered to this rule, with test-mode runs for a dry-run rule`() {
            // Given
            ruleRepository.setRules(listOf(rule.copy(isDryRun = true)))
            testDispatcher.scheduler.advanceUntilIdle()

            // When
            viewModel.onEvent(UiEvent.OnActivityLogClicked)
            testDispatcher.scheduler.advanceUntilIdle()

            // Then
            coVerify(exactly = 1) { navigationHandler.navigate(Routes.activityLog(ruleId = "rule-1", includeDryRun = true)) }
        }

        @Test
        fun `back pops the screen`() {
            // When
            viewModel.onEvent(UiEvent.OnBackClicked)
            testDispatcher.scheduler.advanceUntilIdle()

            // Then
            coVerify(exactly = 1) { navigationHandler.goBack() }
        }
    }

    @Nested
    inner class ToggleTests {

        @Test
        fun `toggling flips the rule's active state`() {
            // When
            viewModel.onEvent(UiEvent.OnToggleActiveClicked)
            testDispatcher.scheduler.advanceUntilIdle()

            // Then: the observed rule is now inactive
            viewModel.uiState.value.rule?.isActive shouldBe false
        }
    }

    @Nested
    inner class ShareTests {

        @Test
        fun `share writes the rule file to the share cache and sends a ShareFile effect`() = runTest(testDispatcher) {
            viewModel.effect.test {
                // When
                viewModel.onEvent(UiEvent.OnShareClicked)
                testDispatcher.scheduler.advanceUntilIdle()

                // Then: custom extension, encoded JSON, no confirmation needed (no webhooks)
                awaitItem() shouldBe UiEffect.ShareFile("content://fake/Bank_payment.notificapp")
                fileStore.shared["Bank_payment.notificapp"] shouldBe RuleJsonCodec.encode(rule)
                viewModel.uiState.value.pendingExport shouldBe null
                cancelAndIgnoreRemainingEvents()
            }
        }

        @Test
        fun `a failing cache write sends an error message instead of sharing`() = runTest(testDispatcher) {
            fileStore.fail = true
            viewModel.effect.test {
                viewModel.onEvent(UiEvent.OnShareClicked)
                testDispatcher.scheduler.advanceUntilIdle()

                awaitItem().shouldBeInstanceOf<UiEffect.ShowMessage>().message
                    .shouldBeInstanceOf<UiText.StringResource>().id shouldBe R.string.rule_details_error_export
                cancelAndIgnoreRemainingEvents()
            }
        }
    }

    @Nested
    inner class SaveToFileTests {

        @Test
        fun `save to file asks the picker for a file name with the custom extension`() = runTest(testDispatcher) {
            viewModel.effect.test {
                viewModel.onEvent(UiEvent.OnSaveToFileClicked)
                testDispatcher.scheduler.advanceUntilIdle()

                awaitItem() shouldBe UiEffect.LaunchSaveFile("Bank_payment.notificapp")
                cancelAndIgnoreRemainingEvents()
            }
        }

        @Test
        fun `the chosen location receives the encoded rule and a success message is sent`() = runTest(testDispatcher) {
            viewModel.effect.test {
                viewModel.onEvent(UiEvent.OnSaveToFileClicked)
                testDispatcher.scheduler.advanceUntilIdle()
                awaitItem()

                // When: the picker returns a destination
                viewModel.onEvent(UiEvent.OnSaveLocationChosen("content://docs/1"))
                testDispatcher.scheduler.advanceUntilIdle()

                // Then
                fileStore.saved["content://docs/1"] shouldBe RuleJsonCodec.encode(rule)
                awaitItem().shouldBeInstanceOf<UiEffect.ShowMessage>().message
                    .shouldBeInstanceOf<UiText.StringResource>().id shouldBe R.string.rule_details_saved_to_file
                cancelAndIgnoreRemainingEvents()
            }
        }

        @Test
        fun `cancelling the picker writes nothing`() = runTest(testDispatcher) {
            viewModel.onEvent(UiEvent.OnSaveToFileClicked)
            testDispatcher.scheduler.advanceUntilIdle()

            viewModel.onEvent(UiEvent.OnSaveLocationChosen(null))
            testDispatcher.scheduler.advanceUntilIdle()

            fileStore.saved shouldBe emptyMap()
        }

        @Test
        fun `a failing write sends an error message`() = runTest(testDispatcher) {
            viewModel.effect.test {
                viewModel.onEvent(UiEvent.OnSaveToFileClicked)
                testDispatcher.scheduler.advanceUntilIdle()
                awaitItem().shouldBeInstanceOf<UiEffect.LaunchSaveFile>()
                fileStore.fail = true

                viewModel.onEvent(UiEvent.OnSaveLocationChosen("content://docs/1"))
                testDispatcher.scheduler.advanceUntilIdle()

                awaitItem().shouldBeInstanceOf<UiEffect.ShowMessage>().message
                    .shouldBeInstanceOf<UiText.StringResource>().id shouldBe R.string.rule_details_error_export
                cancelAndIgnoreRemainingEvents()
            }
        }
    }

    @Nested
    inner class ExportWithWebhookTests {

        private fun webhookViewModel(): RuleDetailsViewModel {
            val webhook = Webhook(id = "wh-1", name = "Hook", url = "https://example.com/hook", auth = WebhookAuth.BearerToken("top-secret"), headers = mapOf("X-Token" to "hdr-secret"))
            webhookRepository.setWebhooks(listOf(webhook))
            val webhookRule = createTestRule(
                id = "rule-1",
                name = "Bank payment",
                actions = listOf(createTestAction(type = ActionType.SEND_WEBHOOK, config = mapOf(WEBHOOK_ID_KEY to "wh-1"))),
            )
            val vm = RuleDetailsViewModel(FakeRuleRepository(listOf(webhookRule)), executionRepository, notificationRepository, selectedAppRepository, userPreferencesRepository, RuleExporter(webhookRepository), fileStore, outboundAuthorization(), navigationHandler, testDispatcher, openNotificationCapability, appLaunchTargets)
            vm.setRuleId("rule-1")
            testDispatcher.scheduler.advanceUntilIdle()
            return vm
        }

        @Test
        fun `share with a webhook asks for confirmation and writes nothing yet`() {
            val vm = webhookViewModel()

            vm.onEvent(UiEvent.OnShareClicked)
            testDispatcher.scheduler.advanceUntilIdle()

            val pending = vm.uiState.value.pendingExport.shouldNotBeNull()
            pending.action shouldBe RuleExportAction.SHARE
            pending.export.webhooks shouldBe listOf(ExportedWebhook("Hook", "https://example.com/hook"))
            fileStore.shared shouldBe emptyMap()
        }

        @Test
        fun `confirming shares the file, which carries the webhook redacted with a file-local ref`() = runTest(testDispatcher) {
            val vm = webhookViewModel()
            vm.onEvent(UiEvent.OnShareClicked)
            testDispatcher.scheduler.advanceUntilIdle()

            vm.effect.test {
                // When: the user confirms the warning
                vm.onEvent(UiEvent.OnExportConfirmed)
                testDispatcher.scheduler.advanceUntilIdle()

                // Then: the dialog closes and the JSON has the URL but no secret
                awaitItem().shouldBeInstanceOf<UiEffect.ShareFile>()
                vm.uiState.value.pendingExport shouldBe null
                val json = fileStore.shared.values.single()
                json shouldContain "\"webhook_ref\": \"webhook-1\""
                json shouldContain "https://example.com/hook"
                json shouldNotContain "top-secret"
                json shouldNotContain "hdr-secret"
                json shouldNotContain "wh-1"
                cancelAndIgnoreRemainingEvents()
            }
        }

        @Test
        fun `save with a webhook only opens the picker after confirmation`() = runTest(testDispatcher) {
            val vm = webhookViewModel()
            vm.effect.test {
                vm.onEvent(UiEvent.OnSaveToFileClicked)
                testDispatcher.scheduler.advanceUntilIdle()
                vm.uiState.value.pendingExport.shouldNotBeNull().action shouldBe RuleExportAction.SAVE
                expectNoEvents()

                vm.onEvent(UiEvent.OnExportConfirmed)
                testDispatcher.scheduler.advanceUntilIdle()

                awaitItem() shouldBe UiEffect.LaunchSaveFile("Bank_payment.notificapp")
                cancelAndIgnoreRemainingEvents()
            }
        }

        @Test
        fun `cancelling the warning aborts the export`() = runTest(testDispatcher) {
            val vm = webhookViewModel()
            vm.effect.test {
                vm.onEvent(UiEvent.OnShareClicked)
                testDispatcher.scheduler.advanceUntilIdle()

                vm.onEvent(UiEvent.OnExportCancelled)
                testDispatcher.scheduler.advanceUntilIdle()

                vm.uiState.value.pendingExport shouldBe null
                fileStore.shared shouldBe emptyMap()
                expectNoEvents()
                cancelAndIgnoreRemainingEvents()
            }
        }
    }

    @Nested
    inner class DuplicateTests {

        @Test
        fun `duplicating saves a copy with fresh ids and the suffix, keeping the original's state, then opens it`() {
            // Given: a live (not dry-run) rule with an action
            val original = createTestRule(
                id = "rule-1",
                name = "Bank payment",
                isActive = true,
                isDryRun = false,
                actions = listOf(createTestAction(id = "action-1", type = ActionType.DISMISS_NOTIFICATION)),
            )
            val repository = FakeRuleRepository(listOf(original))
            val vm = RuleDetailsViewModel(repository, executionRepository, notificationRepository, selectedAppRepository, userPreferencesRepository, RuleExporter(webhookRepository), fileStore, outboundAuthorization(), navigationHandler, testDispatcher, openNotificationCapability, appLaunchTargets)
            vm.setRuleId("rule-1")
            testDispatcher.scheduler.advanceUntilIdle()

            // When
            vm.onEvent(UiEvent.OnDuplicateClicked("(copy)"))
            testDispatcher.scheduler.advanceUntilIdle()

            // Then: a second rule exists with new ids, same action, same live state
            val copy = repository.currentRules().single { it.id != "rule-1" }
            copy.name shouldBe "Bank payment (copy)"
            copy.isDryRun shouldBe false
            copy.isActive shouldBe true
            copy.actions.single().id shouldNotBe "action-1"
            copy.actions.single().type shouldBe ActionType.DISMISS_NOTIFICATION
            repository.currentRules().first { it.id == "rule-1" } shouldBe original
            coVerify(exactly = 1) { navigationHandler.navigate(Routes.ruleDetails(ruleId = copy.id)) }
        }

        @Test
        fun `a failed duplicate sends an error message and does not navigate`() = runTest(testDispatcher) {
            val failing = mockk<RuleRepository>()
            coEvery { failing.observeRule(any()) } returns FakeRuleRepository(listOf(rule)).observeRule("rule-1")
            coEvery { failing.saveRule(any()) } returns Result.failure(IllegalStateException("db"))
            val vm = RuleDetailsViewModel(failing, executionRepository, notificationRepository, selectedAppRepository, userPreferencesRepository, RuleExporter(webhookRepository), fileStore, outboundAuthorization(), navigationHandler, testDispatcher, openNotificationCapability, appLaunchTargets)
            vm.setRuleId("rule-1")
            testDispatcher.scheduler.advanceUntilIdle()

            vm.effect.test {
                vm.onEvent(UiEvent.OnDuplicateClicked("(copy)"))
                testDispatcher.scheduler.advanceUntilIdle()

                awaitItem().shouldBeInstanceOf<UiEffect.ShowMessage>().message
                    .shouldBeInstanceOf<UiText.StringResource>().id shouldBe R.string.rule_details_error_duplicate
                coVerify(exactly = 0) { navigationHandler.navigate(any()) }
                cancelAndIgnoreRemainingEvents()
            }
        }
    }

    @Nested
    inner class DeleteTests {

        @Test
        fun `delete click shows the confirmation dialog without deleting`() {
            // When
            viewModel.onEvent(UiEvent.OnDeleteClicked)

            // Then
            viewModel.uiState.value.showDeleteConfirmation shouldBe true
            ruleRepository.currentRules() shouldBe listOf(rule)
        }

        @Test
        fun `dismissing the confirmation hides it and keeps the rule`() {
            // Given
            viewModel.onEvent(UiEvent.OnDeleteClicked)

            // When
            viewModel.onEvent(UiEvent.OnDeleteDismissed)

            // Then
            viewModel.uiState.value.showDeleteConfirmation shouldBe false
            ruleRepository.currentRules() shouldBe listOf(rule)
        }

        @Test
        fun `confirming deletes the rule and pops exactly once`() {
            // Given
            viewModel.onEvent(UiEvent.OnDeleteClicked)

            // When
            viewModel.onEvent(UiEvent.OnDeleteConfirmed)
            testDispatcher.scheduler.advanceUntilIdle()

            // Then: deleted, dialog closed, and the observer's null emission did not pop a second time
            ruleRepository.currentRules() shouldBe emptyList()
            viewModel.uiState.value.showDeleteConfirmation shouldBe false
            coVerify(exactly = 1) { navigationHandler.goBack() }
        }

        @Test
        fun `a failed delete keeps the screen and sends an error message`() = runTest(testDispatcher) {
            // Given: a repository whose delete fails
            val failing = mockk<RuleRepository>()
            coEvery { failing.observeRule(any()) } returns FakeRuleRepository(listOf(rule)).observeRule("rule-1")
            coEvery { failing.deleteRule(any()) } returns Result.failure(IllegalStateException("db"))
            val vm = RuleDetailsViewModel(failing, executionRepository, notificationRepository, selectedAppRepository, userPreferencesRepository, RuleExporter(webhookRepository), fileStore, outboundAuthorization(), navigationHandler, testDispatcher, openNotificationCapability, appLaunchTargets)
            vm.setRuleId("rule-1")
            testDispatcher.scheduler.advanceUntilIdle()

            vm.effect.test {
                // When
                vm.onEvent(UiEvent.OnDeleteConfirmed)
                testDispatcher.scheduler.advanceUntilIdle()

                // Then
                val effect = awaitItem().shouldBeInstanceOf<UiEffect.ShowMessage>()
                effect.message.shouldBeInstanceOf<UiText.StringResource>().id shouldBe R.string.rule_details_error_delete
                cancelAndIgnoreRemainingEvents()
            }
            coVerify(exactly = 0) { navigationHandler.goBack() }
        }
    }

    @Nested
    inner class ExternalDeletionTests {

        @Test
        fun `when the rule is deleted elsewhere the screen pops itself once`() = runTest(testDispatcher) {
            // Given: the screen showing the rule

            // When: the rule is deleted from the editor stacked above this screen
            ruleRepository.deleteRule("rule-1")
            testDispatcher.scheduler.advanceUntilIdle()

            // Then
            coVerify(exactly = 1) { navigationHandler.goBack() }
        }

        @Test
        fun `opening a rule id that does not exist pops the screen`() = runTest(testDispatcher) {
            // Given: a fresh ViewModel
            val vm = RuleDetailsViewModel(ruleRepository, executionRepository, notificationRepository, selectedAppRepository, userPreferencesRepository, RuleExporter(webhookRepository), fileStore, outboundAuthorization(), navigationHandler, testDispatcher, openNotificationCapability, appLaunchTargets)

            // When: it is pointed at a missing rule
            vm.setRuleId("missing")
            testDispatcher.scheduler.advanceUntilIdle()

            // Then
            coVerify(exactly = 1) { navigationHandler.goBack() }
        }
    }

    @Nested
    inner class GoLiveTests {

        private val dryRunRule = createTestRule(id = "rule-1", name = "Bank payment", isDryRun = true)

        private fun dryRunViewModel(repository: RuleRepository = ruleRepository): RuleDetailsViewModel {
            val vm = RuleDetailsViewModel(repository, executionRepository, notificationRepository, selectedAppRepository, userPreferencesRepository, RuleExporter(webhookRepository), fileStore, outboundAuthorization(), navigationHandler, testDispatcher, openNotificationCapability, appLaunchTargets)
            vm.setRuleId("rule-1")
            testDispatcher.scheduler.advanceUntilIdle()
            return vm
        }

        @Test
        fun `state exposes the dry-run flag so the banner shows only for dry-run rules`() {
            // Given: a live rule (default setup) and a dry-run rule
            val liveState = viewModel.uiState.value
            ruleRepository = FakeRuleRepository(initial = listOf(dryRunRule))
            val dryRunState = dryRunViewModel().uiState.value

            // Then
            liveState.rule?.isDryRun shouldBe false
            dryRunState.rule?.isDryRun shouldBe true
        }

        @Test
        fun `go live click opens the dialog without saving`() {
            // Given
            ruleRepository = FakeRuleRepository(initial = listOf(dryRunRule))
            val vm = dryRunViewModel()

            // When
            vm.onEvent(UiEvent.OnGoLiveClicked)

            // Then
            vm.uiState.value.showGoLiveConfirmation shouldBe true
            ruleRepository.currentRules() shouldBe listOf(dryRunRule)
        }

        @Test
        fun `dismissing the dialog closes it and keeps the rule in dry run`() {
            // Given
            ruleRepository = FakeRuleRepository(initial = listOf(dryRunRule))
            val vm = dryRunViewModel()
            vm.onEvent(UiEvent.OnGoLiveClicked)

            // When
            vm.onEvent(UiEvent.OnGoLiveDismissed)

            // Then
            vm.uiState.value.showGoLiveConfirmation shouldBe false
            ruleRepository.currentRules() shouldBe listOf(dryRunRule)
        }

        @Test
        fun `confirming saves the rule as live, refreshes updatedAt and emits success`() = runTest(testDispatcher) {
            // Given
            ruleRepository = FakeRuleRepository(initial = listOf(dryRunRule))
            val vm = dryRunViewModel()
            vm.onEvent(UiEvent.OnGoLiveClicked)

            vm.effect.test {
                // When
                vm.onEvent(UiEvent.OnGoLiveConfirmed)
                testDispatcher.scheduler.advanceUntilIdle()

                // Then
                val effect = awaitItem().shouldBeInstanceOf<UiEffect.ShowMessage>()
                effect.message.shouldBeInstanceOf<UiText.StringResource>().id shouldBe R.string.rule_details_go_live_success
                cancelAndIgnoreRemainingEvents()
            }
            val state = vm.uiState.value
            state.showGoLiveConfirmation shouldBe false
            state.isGoingLive shouldBe false
            // The observed rule is now live, so the banner disappears
            state.rule?.isDryRun shouldBe false
            state.rule?.updatedAt?.shouldBeGreaterThan(dryRunRule.updatedAt)
        }

        @Test
        fun `a failed save keeps the rule in dry run, closes the dialog and sends an error`() = runTest(testDispatcher) {
            // Given: a repository whose update fails
            val failing = mockk<RuleRepository>()
            coEvery { failing.observeRule(any()) } returns FakeRuleRepository(listOf(dryRunRule)).observeRule("rule-1")
            coEvery { failing.updateRule(any()) } returns Result.failure(IllegalStateException("db"))
            val vm = dryRunViewModel(failing)
            vm.onEvent(UiEvent.OnGoLiveClicked)

            vm.effect.test {
                // When
                vm.onEvent(UiEvent.OnGoLiveConfirmed)
                testDispatcher.scheduler.advanceUntilIdle()

                // Then
                val effect = awaitItem().shouldBeInstanceOf<UiEffect.ShowMessage>()
                effect.message.shouldBeInstanceOf<UiText.StringResource>().id shouldBe R.string.rule_details_error_go_live
                cancelAndIgnoreRemainingEvents()
            }
            val state = vm.uiState.value
            state.showGoLiveConfirmation shouldBe false
            state.isGoingLive shouldBe false
            state.rule?.isDryRun shouldBe true
        }

        @Test
        fun `confirming for a rule that is already live does nothing`() {
            // Given: the default live rule
            // When
            viewModel.onEvent(UiEvent.OnGoLiveConfirmed)
            testDispatcher.scheduler.advanceUntilIdle()

            // Then
            ruleRepository.currentRules() shouldBe listOf(rule)
        }
    }

    @Nested
    inner class StatsTests {

        private fun execution(id: String, createdAt: Long, wasDryRun: Boolean) = RuleExecution(
            id = id,
            notificationId = "n-$id",
            ruleId = "rule-1",
            ruleName = "Rule",
            wasDryRun = wasDryRun,
            createdAt = createdAt,
        )

        @Test
        fun `stats are loaded alongside the rule`() = runTest(testDispatcher) {
            // Given: three recorded matches, two of them in test mode
            val now = 100L * DAY_MS
            val repo = FakeRuleExecutionRepository().apply { this.now = now }
            repo.saveExecution(execution("e1", now - DAY_MS, wasDryRun = true), emptyMap(), emptyList())
            repo.saveExecution(execution("e2", now - 20 * DAY_MS, wasDryRun = true), emptyMap(), emptyList())
            repo.saveExecution(execution("e3", now - 40 * DAY_MS, wasDryRun = false), emptyMap(), emptyList())

            // When: the screen opens
            val vm = RuleDetailsViewModel(ruleRepository, repo, notificationRepository, selectedAppRepository, userPreferencesRepository, RuleExporter(webhookRepository), fileStore, outboundAuthorization(), navigationHandler, testDispatcher, openNotificationCapability, appLaunchTargets)
            vm.setRuleId("rule-1")
            testDispatcher.scheduler.advanceUntilIdle()

            // Then: aggregates are exposed in state
            vm.uiState.value.stats shouldBe RuleStats(
                totalMatches = 3,
                matchesLast7Days = 1,
                matchesLast30Days = 2,
                liveMatches = 1,
                testModeMatches = 2,
                lastTriggeredAt = now - DAY_MS,
            )
        }

        @Test
        fun `a rule that never matched exposes empty stats`() {
            // Given/When: no executions (default setup)
            // Then: stats are loaded and zeroed, so the UI can show its empty state
            viewModel.uiState.value.stats shouldBe RuleStats()
        }

        @Test
        fun `stats update live when a new match is recorded`() = runTest(testDispatcher) {
            // When: a match is recorded while the screen is open
            executionRepository.saveExecution(execution("e1", createdAt = 5L, wasDryRun = false), emptyMap(), emptyList())
            testDispatcher.scheduler.advanceUntilIdle()

            // Then
            viewModel.uiState.value.stats?.totalMatches shouldBe 1
        }

        @Test
        fun `a stats failure hides the section without breaking the screen`() {
            // Given: stats loading fails
            val repo = FakeRuleExecutionRepository().apply { statsError = IllegalStateException("db") }

            // When: the screen opens
            val vm = RuleDetailsViewModel(ruleRepository, repo, notificationRepository, selectedAppRepository, userPreferencesRepository, RuleExporter(webhookRepository), fileStore, outboundAuthorization(), navigationHandler, testDispatcher, openNotificationCapability, appLaunchTargets)
            vm.setRuleId("rule-1")
            testDispatcher.scheduler.advanceUntilIdle()

            // Then: the rule is shown, no error state, and there are no stats
            val state = vm.uiState.value
            state.rule shouldBe rule
            state.isLoading shouldBe false
            state.error shouldBe null
            state.stats shouldBe null
        }
    }

    private companion object {
        const val DAY_MS = 24L * 60 * 60 * 1000
    }

    @Nested
    inner class RuleCheckPickerTests {

        private fun notification(id: String, pkg: String, timestamp: Long) = createTestNotification(id = id, packageName = pkg, appName = pkg, title = "Title $id", timestamp = timestamp)

        private fun scopedViewModel(apps: List<AppInfo>?, includeMode: Boolean, notifications: List<Notification>): RuleDetailsViewModel {
            val scoped = createTestRule(id = "rule-1", targetApps = apps, isIncludeMode = includeMode)
            val vm = RuleDetailsViewModel(FakeRuleRepository(listOf(scoped)), executionRepository, FakeNotificationRepository(notifications), selectedAppRepository, userPreferencesRepository, RuleExporter(webhookRepository), fileStore, outboundAuthorization(), navigationHandler, testDispatcher, openNotificationCapability, appLaunchTargets)
            vm.setRuleId("rule-1")
            testDispatcher.scheduler.advanceUntilIdle()
            return vm
        }

        @Test
        fun `opening the picker lists recent notifications from the apps in scope, newest first`() = runTest(testDispatcher) {
            val vm = scopedViewModel(
                apps = listOf(AppInfo("com.bank", "Bank")),
                includeMode = true,
                notifications = listOf(notification("old", "com.bank", 1L), notification("other", "com.shop", 5L), notification("new", "com.bank", 9L)),
            )

            vm.onEvent(UiEvent.OnTestAgainstNotificationClicked)
            testDispatcher.scheduler.advanceUntilIdle()

            val picker = vm.uiState.value.notificationPicker.shouldNotBeNull()
            picker.isLoading shouldBe false
            picker.failed shouldBe false
            picker.notifications.map(PickableNotification::id) shouldBe listOf("new", "old")
        }

        @Test
        fun `a rule excluding an app does not offer that app's notifications`() = runTest(testDispatcher) {
            val vm = scopedViewModel(
                apps = listOf(AppInfo("com.shop", "Shop")),
                includeMode = false,
                notifications = listOf(notification("bank", "com.bank", 1L), notification("shop", "com.shop", 2L)),
            )

            vm.onEvent(UiEvent.OnTestAgainstNotificationClicked)
            testDispatcher.scheduler.advanceUntilIdle()

            vm.uiState.value.notificationPicker?.notifications?.map(PickableNotification::id) shouldBe listOf("bank")
        }

        @Test
        fun `the picker never offers more than 30 notifications`() = runTest(testDispatcher) {
            val many = (1..40).map { notification("n$it", "com.bank", it.toLong()) }
            val vm = scopedViewModel(apps = null, includeMode = true, notifications = many)

            vm.onEvent(UiEvent.OnTestAgainstNotificationClicked)
            testDispatcher.scheduler.advanceUntilIdle()

            vm.uiState.value.notificationPicker?.notifications?.size shouldBe 30
        }

        @Test
        fun `a failing load marks the picker as failed and keeps it open`() = runTest(testDispatcher) {
            val failing = FakeNotificationRepository().apply { backtestError = IllegalStateException("db") }
            val vm = RuleDetailsViewModel(ruleRepository, executionRepository, failing, selectedAppRepository, userPreferencesRepository, RuleExporter(webhookRepository), fileStore, outboundAuthorization(), navigationHandler, testDispatcher, openNotificationCapability, appLaunchTargets)
            vm.setRuleId("rule-1")
            testDispatcher.scheduler.advanceUntilIdle()

            vm.onEvent(UiEvent.OnTestAgainstNotificationClicked)
            testDispatcher.scheduler.advanceUntilIdle()

            val picker = vm.uiState.value.notificationPicker.shouldNotBeNull()
            picker.failed shouldBe true
            picker.isLoading shouldBe false
        }

        @Test
        fun `choosing a notification closes the picker and opens the rule trace`() = runTest(testDispatcher) {
            viewModel.onEvent(UiEvent.OnTestAgainstNotificationClicked)
            testDispatcher.scheduler.advanceUntilIdle()

            viewModel.onEvent(UiEvent.OnNotificationChosen("n-7"))
            testDispatcher.scheduler.advanceUntilIdle()

            viewModel.uiState.value.notificationPicker shouldBe null
            coVerify { navigationHandler.navigate(Routes.ruleTrace(ruleId = "rule-1", notificationId = "n-7")) }
        }

        @Test
        fun `dismissing the picker closes it without navigating`() = runTest(testDispatcher) {
            viewModel.onEvent(UiEvent.OnTestAgainstNotificationClicked)
            testDispatcher.scheduler.advanceUntilIdle()

            viewModel.onEvent(UiEvent.OnNotificationPickerDismissed)

            viewModel.uiState.value.notificationPicker shouldBe null
            coVerify(exactly = 0) { navigationHandler.navigate(match { it is Screen.RuleTrace }) }
        }
    }

    @Nested
    inner class HealthTests {

        private val bankScoped = createTestRule(id = "rule-1", name = "Bank payment", targetApps = listOf(AppInfo("com.bank", "Bank")))

        private fun healthViewModel(
            rule: dev.gaferneira.notificapp.domain.model.Rule,
            notifications: List<Notification> = emptyList(),
        ): RuleDetailsViewModel {
            val vm = RuleDetailsViewModel(
                FakeRuleRepository(listOf(rule)), executionRepository, FakeNotificationRepository(notifications),
                selectedAppRepository, userPreferencesRepository, RuleExporter(webhookRepository), fileStore, outboundAuthorization(), navigationHandler, testDispatcher, openNotificationCapability, appLaunchTargets,
            )
            vm.setRuleId(rule.id)
            testDispatcher.scheduler.advanceUntilIdle()
            return vm
        }

        @Test
        fun `a blocked open notification action is flagged and opens the editor`() = runTest(testDispatcher) {
            val vm = healthViewModel(rule.copy(actions = persistentListOf(RuleAction.createOpenNotification("open"))))

            vm.uiState.value.healthIssues shouldBe listOf(RuleHealthIssue.CannotOpenNotifications)
            vm.onEvent(UiEvent.OnHealthIssueClicked(RuleHealthIssue.CannotOpenNotifications))
            testDispatcher.scheduler.advanceUntilIdle()

            coVerify { navigationHandler.navigate(Routes.ruleEditor(rule.id)) }
        }

        @Test
        fun `an available alert keeps open notification healthy without automatic access`() = runTest(testDispatcher) {
            every { openNotificationCapability.canPrompt() } returns true
            val vm = healthViewModel(rule.copy(actions = persistentListOf(RuleAction.createOpenNotification("open"))))

            vm.uiState.value.healthIssues shouldBe emptyList()
        }

        @Test
        fun `turning notifications on elsewhere clears the open notification issue on resume`() = runTest(testDispatcher) {
            val vm = healthViewModel(rule.copy(actions = persistentListOf(RuleAction.createOpenNotification("open"))))
            vm.uiState.value.healthIssues shouldBe listOf(RuleHealthIssue.CannotOpenNotifications)

            every { openNotificationCapability.canPrompt() } returns true
            vm.onEvent(UiEvent.OnResume)
            testDispatcher.scheduler.advanceUntilIdle()

            vm.uiState.value.healthIssues shouldBe emptyList()
        }

        @Test
        fun `an Open an app action is flagged until its app is installed`() = runTest(testDispatcher) {
            every { openNotificationCapability.canPrompt() } returns true
            val action = RuleAction.createOpenApp("open-app", AppInfo("com.example.auth", "Authenticator"))
            val vm = healthViewModel(rule.copy(actions = persistentListOf(action)))
            vm.uiState.value.healthIssues shouldBe listOf(RuleHealthIssue.OpenAppMissing("Authenticator"))

            every { appLaunchTargets.canLaunch("com.example.auth") } returns true
            vm.onEvent(UiEvent.OnResume)
            testDispatcher.scheduler.advanceUntilIdle()

            vm.uiState.value.healthIssues shouldBe emptyList()
        }

        @Test
        fun `a rule on an unmonitored app is flagged`() = runTest(testDispatcher) {
            val vm = healthViewModel(bankScoped)

            vm.uiState.value.healthIssues shouldBe listOf(RuleHealthIssue.UnmonitoredApps(listOf("Bank")))
        }

        @Test
        fun `monitoring the app clears the issue live`() = runTest(testDispatcher) {
            val vm = healthViewModel(bankScoped)

            selectedAppRepository.setApps(listOf(SelectedApp("com.bank", "Bank")))
            testDispatcher.scheduler.advanceUntilIdle()

            vm.uiState.value.healthIssues shouldBe emptyList()
        }

        @Test
        fun `a disabled monitored app still counts as unmonitored`() = runTest(testDispatcher) {
            selectedAppRepository.setApps(listOf(SelectedApp("com.bank", "Bank", isEnabled = false)))

            healthViewModel(bankScoped).uiState.value.healthIssues shouldBe listOf(RuleHealthIssue.UnmonitoredApps(listOf("Bank")))
        }

        @Test
        fun `paused monitoring is flagged and clears when resumed`() = runTest(testDispatcher) {
            userPreferencesRepository.setMonitoringPaused(true)
            val vm = healthViewModel(rule)
            vm.uiState.value.healthIssues shouldBe listOf(RuleHealthIssue.MonitoringPaused)

            userPreferencesRepository.setMonitoringPaused(false)
            testDispatcher.scheduler.advanceUntilIdle()

            vm.uiState.value.healthIssues shouldBe emptyList()
        }

        @Test
        fun `an idle rule with a recent notification from its apps is flagged`() = runTest(testDispatcher) {
            selectedAppRepository.setApps(listOf(SelectedApp("com.bank", "Bank")))
            val recent = createTestNotification(id = "n1", packageName = "com.bank", timestamp = System.currentTimeMillis() - 1_000L)

            healthViewModel(bankScoped, listOf(recent)).uiState.value.healthIssues shouldBe listOf(RuleHealthIssue.Idle)
        }

        @Test
        fun `idle is not flagged when the only notification is older than 30 days`() = runTest(testDispatcher) {
            selectedAppRepository.setApps(listOf(SelectedApp("com.bank", "Bank")))
            val old = createTestNotification(id = "n1", packageName = "com.bank", timestamp = 1_000L)

            healthViewModel(bankScoped, listOf(old)).uiState.value.healthIssues shouldBe emptyList()
        }

        @Test
        fun `idle is not flagged when the rule matched recently`() = runTest(testDispatcher) {
            selectedAppRepository.setApps(listOf(SelectedApp("com.bank", "Bank")))
            val now = System.currentTimeMillis()
            executionRepository.now = now
            executionRepository.saveExecution(
                RuleExecution(id = "e1", notificationId = "n-e1", ruleId = "rule-1", ruleName = "Rule", wasDryRun = false, createdAt = now - 1_000L),
                emptyMap(),
                emptyList(),
            )
            val recent = createTestNotification(id = "n1", packageName = "com.bank", timestamp = now - 1_000L)

            healthViewModel(bankScoped, listOf(recent)).uiState.value.healthIssues shouldBe emptyList()
        }

        @Test
        fun `clicking each issue runs its action`() = runTest(testDispatcher) {
            viewModel.onEvent(UiEvent.OnHealthIssueClicked(RuleHealthIssue.UnmonitoredApps(listOf("Bank"))))
            viewModel.onEvent(UiEvent.OnHealthIssueClicked(RuleHealthIssue.MonitoringPaused))
            viewModel.onEvent(UiEvent.OnHealthIssueClicked(RuleHealthIssue.InvalidPattern))
            testDispatcher.scheduler.advanceUntilIdle()

            coVerify { navigationHandler.navigate(Routes.appSelection(isInitialSetup = false)) }
            coVerify { navigationHandler.navigate(Routes.settings()) }
            coVerify { navigationHandler.navigate(Routes.ruleEditor(ruleId = "rule-1")) }
        }

        @Test
        fun `clicking the idle issue opens the notification picker`() = runTest(testDispatcher) {
            viewModel.onEvent(UiEvent.OnHealthIssueClicked(RuleHealthIssue.Idle))
            testDispatcher.scheduler.advanceUntilIdle()

            viewModel.uiState.value.notificationPicker.shouldNotBeNull()
        }
    }

    @Nested
    inner class OutboundChangesTests {
        private fun outboundRule() = rule.copy(
            actions = kotlinx.collections.immutable.persistentListOf(createTestAction(type = ActionType.SEND_WEBHOOK, config = mapOf(WEBHOOK_ID_KEY to "orders"))),
        )

        @Test
        fun `going live waits for approval and then marks the rule`() = runTest(testDispatcher) {
            credentialStatus.secure = true
            ruleRepository.setRules(listOf(outboundRule().copy(isDryRun = true)))
            testDispatcher.scheduler.advanceUntilIdle()

            viewModel.effect.test {
                viewModel.onEvent(UiEvent.OnGoLiveClicked)
                viewModel.onEvent(UiEvent.OnGoLiveConfirmed)
                awaitItem().shouldBeInstanceOf<UiEffect.RequestDeviceCredential>()
                ruleRepository.currentRules().single().isDryRun shouldBe true

                viewModel.onEvent(UiEvent.DeviceCredentialResult(true))
                testDispatcher.scheduler.advanceUntilIdle()
                ruleRepository.currentRules().single().isDryRun shouldBe false
                reviews.pendingIds shouldBe setOf(rule.id)
                awaitItem() shouldBe UiEffect.ShowMessage(UiText.StringResource(R.string.rule_details_go_live_success))
            }
        }

        @Test
        fun `duplicating an armed rule prompts before writing a copy`() = runTest(testDispatcher) {
            credentialStatus.secure = true
            ruleRepository.setRules(listOf(outboundRule()))
            testDispatcher.scheduler.advanceUntilIdle()

            viewModel.effect.test {
                viewModel.onEvent(UiEvent.OnDuplicateClicked("(copy)"))
                awaitItem().shouldBeInstanceOf<UiEffect.RequestDeviceCredential>().ruleName shouldBe "${rule.name} (copy)"
                ruleRepository.currentRules().size shouldBe 1

                viewModel.onEvent(UiEvent.DeviceCredentialResult(true))
                testDispatcher.scheduler.advanceUntilIdle()
                val copy = ruleRepository.currentRules().single { it.id != rule.id }
                reviews.pendingIds shouldBe setOf(copy.id)
                copy.actions.single().config[WEBHOOK_ID_KEY] shouldBe "orders"
                awaitItem() shouldBe UiEffect.ShowMessage(UiText.StringResource(R.string.rule_details_outbound_copy_created, arrayOf(copy.name)))
                coVerify(exactly = 0) { navigationHandler.navigate(any()) }
            }
        }

        @Test
        fun `denying the details switch leaves it off`() = runTest(testDispatcher) {
            credentialStatus.secure = true
            val inactive = outboundRule().copy(isActive = false)
            ruleRepository.setRules(listOf(inactive))
            testDispatcher.scheduler.advanceUntilIdle()

            viewModel.effect.test {
                viewModel.onEvent(UiEvent.OnToggleActiveClicked)
                awaitItem().shouldBeInstanceOf<UiEffect.RequestDeviceCredential>()

                viewModel.onEvent(UiEvent.DeviceCredentialResult(false))
                awaitItem() shouldBe UiEffect.ShowMessage(UiText.StringResource(R.string.outbound_credential_denied))
                ruleRepository.currentRules().single() shouldBe inactive
                reviews.pendingIds shouldBe emptySet()
            }
        }

        @Test
        fun `opening the rule removes its review alert`() = runTest(testDispatcher) {
            ruleRepository.setRules(listOf(outboundRule()))
            testDispatcher.scheduler.advanceUntilIdle()

            verify { reviewNotifier.cancelReview(outboundRule().id) }
        }
    }
}
