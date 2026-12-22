package dev.gaferneira.notificapp

import app.cash.turbine.test
import dev.gaferneira.notificapp.core.backup.ExternalBackupFileInbox
import dev.gaferneira.notificapp.core.rulesharing.ExternalRuleFileInbox
import dev.gaferneira.notificapp.core.ui.UiText
import dev.gaferneira.notificapp.core.ui.messaging.AppMessenger
import dev.gaferneira.notificapp.core.ui.navigation.NavigationCommand
import dev.gaferneira.notificapp.core.ui.navigation.NavigationHandler
import dev.gaferneira.notificapp.core.ui.navigation.Screen
import dev.gaferneira.notificapp.core.ui.security.OutboundAuthorization
import dev.gaferneira.notificapp.domain.model.Rule
import dev.gaferneira.notificapp.domain.model.SelectedApp
import dev.gaferneira.notificapp.domain.repository.SelectedAppRepository
import dev.gaferneira.notificapp.testutil.fakes.FakeOutboundReviewRepository
import dev.gaferneira.notificapp.testutil.fakes.FakeRuleRepository
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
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
class MainViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private val repository: SelectedAppRepository = mockk()
    private val navigationHandler = NavigationHandler()
    private val messenger = AppMessenger()
    private val inbox = ExternalRuleFileInbox()
    private val backupInbox = ExternalBackupFileInbox()
    private val ruleRepository = FakeRuleRepository()
    private val reviews = FakeOutboundReviewRepository()
    private lateinit var viewModel: MainViewModel

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        viewModel = MainViewModel(repository, navigationHandler, messenger, inbox, backupInbox, ruleRepository, OutboundAuthorization(mockk(), mockk(), reviews, mockk(relaxed = true)))
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `starts with null appFlowState, meaning still checking`() {
        viewModel.appFlowState.value shouldBe null
    }

    @Test
    fun `create hint starts hidden so it never flashes before rules load`() {
        viewModel.showCreateHint.value shouldBe false
    }

    @Test
    fun `create hint shows while there are no rules and hides once one exists`() = runTest(testDispatcher) {
        viewModel.showCreateHint.test {
            awaitItem() shouldBe false // initial value, before the rules are read
            awaitItem() shouldBe true // no rules

            ruleRepository.setRules(listOf(Rule(id = "1", name = "First", description = null)))

            awaitItem() shouldBe false
        }
    }

    private fun savedApps() = Result.success(listOf(SelectedApp(packageName = "com.a", appName = "A", isEnabled = true)))

    @Test
    fun `first-time user without access resolves to ONBOARDING`() = runTest(testDispatcher) {
        coEvery { repository.getAllApps() } returns Result.success(emptyList())

        viewModel.recheckFlowState(isListenerEnabled = false)
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.appFlowState.value shouldBe AppFlowState.ONBOARDING
    }

    @Test
    fun `revoked access with saved apps resolves to MAIN_APP so Home can show its banner`() = runTest(testDispatcher) {
        coEvery { repository.getAllApps() } returns savedApps()

        viewModel.recheckFlowState(isListenerEnabled = false)
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.appFlowState.value shouldBe AppFlowState.MAIN_APP
    }

    @Test
    fun `no access and a failed repository read falls back to ONBOARDING`() = runTest(testDispatcher) {
        coEvery { repository.getAllApps() } returns Result.failure(IllegalStateException("db error"))

        viewModel.recheckFlowState(isListenerEnabled = false)
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.appFlowState.value shouldBe AppFlowState.ONBOARDING
    }

    @Test
    fun `access granted with apps resolves to MAIN_APP`() = runTest(testDispatcher) {
        coEvery { repository.getAllApps() } returns savedApps()

        viewModel.recheckFlowState(isListenerEnabled = true)
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.appFlowState.value shouldBe AppFlowState.MAIN_APP
    }

    @Test
    fun `access granted with zero saved apps resolves to APP_SELECTION, never Home`() = runTest(testDispatcher) {
        coEvery { repository.getAllApps() } returns Result.success(emptyList())

        viewModel.recheckFlowState(isListenerEnabled = true)
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.appFlowState.value shouldBe AppFlowState.APP_SELECTION
    }

    @Test
    fun `access granted with a failed repository read resolves to APP_SELECTION`() = runTest(testDispatcher) {
        coEvery { repository.getAllApps() } returns Result.failure(IllegalStateException("db error"))

        viewModel.recheckFlowState(isListenerEnabled = true)
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.appFlowState.value shouldBe AppFlowState.APP_SELECTION
    }

    @Test
    fun `granting access moves ONBOARDING to APP_SELECTION exactly once`() = runTest(testDispatcher) {
        coEvery { repository.getAllApps() } returns Result.success(emptyList())

        viewModel.appFlowState.test {
            awaitItem() shouldBe null
            viewModel.recheckFlowState(isListenerEnabled = false)
            awaitItem() shouldBe AppFlowState.ONBOARDING

            viewModel.recheckFlowState(isListenerEnabled = true)
            awaitItem() shouldBe AppFlowState.APP_SELECTION

            // A repeated resume re-check emits no duplicate transition
            viewModel.recheckFlowState(isListenerEnabled = true)
            testDispatcher.scheduler.advanceUntilIdle()
            expectNoEvents()
        }
    }

    @Test
    fun `a notification detail intent on cold launch waits for completed setup`() = runTest(testDispatcher) {
        coEvery { repository.getAllApps() } returns savedApps()
        viewModel.onNotificationDetailsRequested("notification-1")
        viewModel.recheckFlowState(isListenerEnabled = true)

        navigationHandler.navigationFlow.test {
            awaitItem() shouldBe NavigationCommand.Navigate(Screen.NotificationDetails("notification-1"))
            expectNoEvents()
        }
    }

    @Test
    fun `a notification detail intent during onboarding is ignored`() = runTest(testDispatcher) {
        coEvery { repository.getAllApps() } returns Result.success(emptyList())
        viewModel.onNotificationDetailsRequested("notification-1")
        viewModel.recheckFlowState(isListenerEnabled = false)
        testDispatcher.scheduler.advanceUntilIdle()

        navigationHandler.navigationFlow.test {
            expectNoEvents()
        }
    }

    @Test
    fun `only new notification detail intents can open after app selection completes`() = runTest(testDispatcher) {
        coEvery { repository.getAllApps() } returns Result.success(emptyList())
        viewModel.recheckFlowState(isListenerEnabled = true)
        testDispatcher.scheduler.advanceUntilIdle()

        navigationHandler.navigationFlow.test {
            viewModel.onNotificationDetailsRequested("during-selection")
            testDispatcher.scheduler.advanceUntilIdle()
            expectNoEvents()

            viewModel.onInitialAppSelectionComplete()
            viewModel.onNotificationDetailsRequested("after-selection")
            awaitItem() shouldBe NavigationCommand.Navigate(Screen.NotificationDetails("after-selection"))
            expectNoEvents()
        }
    }

    @Test
    fun `a blank notification detail intent is ignored even after setup`() = runTest(testDispatcher) {
        coEvery { repository.getAllApps() } returns savedApps()
        viewModel.recheckFlowState(isListenerEnabled = true)
        viewModel.onNotificationDetailsRequested("  ")
        testDispatcher.scheduler.advanceUntilIdle()

        navigationHandler.navigationFlow.test {
            expectNoEvents()
        }
    }

    @Test
    fun `a second notification detail intent sends another navigation command`() = runTest(testDispatcher) {
        coEvery { repository.getAllApps() } returns savedApps()
        viewModel.recheckFlowState(isListenerEnabled = true)

        navigationHandler.navigationFlow.test {
            viewModel.onNotificationDetailsRequested("notification-1")
            awaitItem() shouldBe NavigationCommand.Navigate(Screen.NotificationDetails("notification-1"))

            viewModel.onNotificationDetailsRequested("notification-2")
            awaitItem() shouldBe NavigationCommand.Navigate(Screen.NotificationDetails("notification-2"))
        }
    }

    @Test
    fun `safeguard notifications open Rules and the matching rule details`() = runTest(testDispatcher) {
        coEvery { repository.getAllApps() } returns savedApps()
        viewModel.recheckFlowState(isListenerEnabled = true)

        navigationHandler.navigationFlow.test {
            viewModel.onForwardingRulesRequested(null)
            awaitItem() shouldBe NavigationCommand.Navigate(Screen.Rules)

            viewModel.onForwardingRulesRequested("review-rule")
            awaitItem() shouldBe NavigationCommand.Navigate(Screen.RuleDetails("review-rule"))
        }
    }

    @Test
    fun `an external rules file after setup navigates to Rules and reaches the import inbox`() = runTest(testDispatcher) {
        coEvery { repository.getAllApps() } returns savedApps()
        viewModel.onExternalRuleFile("content://doc/1")
        viewModel.recheckFlowState(isListenerEnabled = true)
        testDispatcher.scheduler.advanceUntilIdle()

        navigationHandler.navigationFlow.test {
            awaitItem() shouldBe NavigationCommand.ClearAndNavigate(Screen.Rules)
            cancelAndIgnoreRemainingEvents()
        }
        inbox.uris.test {
            awaitItem() shouldBe "content://doc/1"
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `an external rules file during onboarding shows a message instead of importing`() = runTest(testDispatcher) {
        coEvery { repository.getAllApps() } returns Result.success(emptyList())
        viewModel.onExternalRuleFile("content://doc/1")
        viewModel.recheckFlowState(isListenerEnabled = false)
        testDispatcher.scheduler.advanceUntilIdle()

        messenger.messages.test {
            awaitItem() shouldBe UiText.StringResource(R.string.rules_import_finish_setup)
            cancelAndIgnoreRemainingEvents()
        }
        inbox.uris.test {
            expectNoEvents()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `an external backup file after setup lands on Backup above Settings and reaches the backup inbox`() = runTest(testDispatcher) {
        coEvery { repository.getAllApps() } returns savedApps()
        viewModel.onExternalBackupFile("content://doc/backup")
        viewModel.recheckFlowState(isListenerEnabled = true)
        testDispatcher.scheduler.advanceUntilIdle()

        navigationHandler.navigationFlow.test {
            awaitItem() shouldBe NavigationCommand.ClearAndNavigate(Screen.Settings)
            awaitItem() shouldBe NavigationCommand.Navigate(Screen.Backup)
            cancelAndIgnoreRemainingEvents()
        }
        backupInbox.uris.test {
            awaitItem() shouldBe "content://doc/backup"
            cancelAndIgnoreRemainingEvents()
        }
        inbox.uris.test {
            expectNoEvents()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `an external backup file during onboarding shows a message instead of opening Backup`() = runTest(testDispatcher) {
        coEvery { repository.getAllApps() } returns Result.success(emptyList())
        viewModel.onExternalBackupFile("content://doc/backup")
        viewModel.recheckFlowState(isListenerEnabled = false)
        testDispatcher.scheduler.advanceUntilIdle()

        messenger.messages.test {
            awaitItem() shouldBe UiText.StringResource(R.string.rules_import_finish_setup)
            cancelAndIgnoreRemainingEvents()
        }
        backupInbox.uris.test {
            expectNoEvents()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `tapping a review alert clears the requested review without relying on details initialization`() = runTest(testDispatcher) {
        coEvery { repository.getAllApps() } returns savedApps()
        reviews.markPending("review-rule").getOrThrow()
        reviews.markPending("other-rule").getOrThrow()
        viewModel.recheckFlowState(isListenerEnabled = true)

        viewModel.onForwardingRulesRequested("review-rule")
        testDispatcher.scheduler.advanceUntilIdle()

        reviews.pendingIds shouldBe setOf("other-rule")
    }
}
