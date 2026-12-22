package dev.gaferneira.notificapp.features.rules.viewmodel

import app.cash.turbine.test
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.notification.outbound.ForwardingNotificationStatus
import dev.gaferneira.notificapp.core.notification.outbound.OutboundReviewNotifier
import dev.gaferneira.notificapp.core.rulesharing.ExportedWebhook
import dev.gaferneira.notificapp.core.rulesharing.ExternalRuleFileInbox
import dev.gaferneira.notificapp.core.rulesharing.RuleExportAction
import dev.gaferneira.notificapp.core.rulesharing.RuleExporter
import dev.gaferneira.notificapp.core.rulesharing.RuleImportFailure
import dev.gaferneira.notificapp.core.rulesharing.RuleImportResolver
import dev.gaferneira.notificapp.core.rulesharing.RuleJsonCodec
import dev.gaferneira.notificapp.core.ui.Resource
import dev.gaferneira.notificapp.core.ui.UiText
import dev.gaferneira.notificapp.core.ui.security.OutboundAuthorization
import dev.gaferneira.notificapp.core.ui.security.OutboundDestinationLabel
import dev.gaferneira.notificapp.domain.model.ActionType
import dev.gaferneira.notificapp.domain.model.AppInfo
import dev.gaferneira.notificapp.domain.model.BroadcastExtra
import dev.gaferneira.notificapp.domain.model.BroadcastPreset
import dev.gaferneira.notificapp.domain.model.Rule
import dev.gaferneira.notificapp.domain.model.RuleAction
import dev.gaferneira.notificapp.domain.model.RuleExecution
import dev.gaferneira.notificapp.domain.model.RuleField
import dev.gaferneira.notificapp.domain.model.RuleMatchActivity
import dev.gaferneira.notificapp.domain.model.WEBHOOK_ID_KEY
import dev.gaferneira.notificapp.domain.model.Webhook
import dev.gaferneira.notificapp.domain.model.WebhookAuth
import dev.gaferneira.notificapp.domain.model.defaults
import dev.gaferneira.notificapp.domain.model.preferences.RulesFilterSettings
import dev.gaferneira.notificapp.domain.model.preferences.RulesSort
import dev.gaferneira.notificapp.domain.model.preferences.RulesStatusFilter
import dev.gaferneira.notificapp.domain.model.preferences.UserPreferences
import dev.gaferneira.notificapp.domain.repository.RuleRepository
import dev.gaferneira.notificapp.features.rules.contract.CategoryCount
import dev.gaferneira.notificapp.features.rules.contract.ForwardingCard
import dev.gaferneira.notificapp.features.rules.contract.RuleFilter
import dev.gaferneira.notificapp.features.rules.contract.RuleFilterChip
import dev.gaferneira.notificapp.features.rules.contract.RulesEffect
import dev.gaferneira.notificapp.features.rules.contract.RulesEvent
import dev.gaferneira.notificapp.testutil.createTestAction
import dev.gaferneira.notificapp.testutil.createTestField
import dev.gaferneira.notificapp.testutil.createTestRule
import dev.gaferneira.notificapp.testutil.fakes.FakeDeviceCredentialStatus
import dev.gaferneira.notificapp.testutil.fakes.FakeInsightsRepository
import dev.gaferneira.notificapp.testutil.fakes.FakeOutboundReviewRepository
import dev.gaferneira.notificapp.testutil.fakes.FakeRuleExecutionRepository
import dev.gaferneira.notificapp.testutil.fakes.FakeRuleFileStore
import dev.gaferneira.notificapp.testutil.fakes.FakeRuleRepository
import dev.gaferneira.notificapp.testutil.fakes.FakeUserPreferencesRepository
import dev.gaferneira.notificapp.testutil.fakes.FakeWebhookRepository
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.mockk.every
import io.mockk.mockk
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RulesViewModelTest {
    private val reviews = FakeOutboundReviewRepository()
    private val credentialStatus = FakeDeviceCredentialStatus()
    private val reviewNotifier: OutboundReviewNotifier = mockk(relaxed = true)
    private fun outboundAuthorization() = OutboundAuthorization(credentialStatus, OutboundDestinationLabel(webhookRepository) { null }, reviews, reviewNotifier)

    private var forwardingAvailability = ForwardingNotificationStatus.Availability.ENABLED
    private val forwardingStatus = ForwardingNotificationStatus { forwardingAvailability }

    private val testDispatcher = StandardTestDispatcher()

    private lateinit var ruleRepository: FakeRuleRepository
    private lateinit var preferences: FakeUserPreferencesRepository
    private lateinit var webhookRepository: FakeWebhookRepository
    private lateinit var fileStore: FakeRuleFileStore
    private lateinit var inbox: ExternalRuleFileInbox
    private lateinit var executionRepository: FakeRuleExecutionRepository
    private val insightsRepository = FakeInsightsRepository()
    private lateinit var viewModel: RulesViewModel

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        ruleRepository = FakeRuleRepository()
        preferences = FakeUserPreferencesRepository()
        webhookRepository = FakeWebhookRepository()
        fileStore = FakeRuleFileStore()
        inbox = ExternalRuleFileInbox()
        executionRepository = FakeRuleExecutionRepository()
        viewModel = newViewModel(preferences)
        testDispatcher.scheduler.advanceUntilIdle()
    }

    private fun newViewModel(prefs: FakeUserPreferencesRepository) = RulesViewModel(ruleRepository, executionRepository, insightsRepository, prefs, RuleImportResolver(webhookRepository), RuleExporter(webhookRepository), fileStore, outboundAuthorization(), reviews, forwardingStatus, inbox, testDispatcher)

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Nested
    inner class NavigationTests {

        @Test
        fun `clicking a rule sends a NavigateToRuleDetails effect`() = runTest(testDispatcher) {
            viewModel.effect.test {
                // When: tapping a rule row
                viewModel.onEvent(RulesEvent.OnRuleClick("rule-1"))
                testDispatcher.scheduler.advanceUntilIdle()

                // Then: it opens the read-only details screen, not the editor
                awaitItem() shouldBe RulesEffect.NavigateToRuleDetails("rule-1")
                cancelAndIgnoreRemainingEvents()
            }
        }

        @Test
        fun `adding a rule still sends a NavigateToRuleEditor effect with no id`() = runTest(testDispatcher) {
            viewModel.effect.test {
                // When: tapping the add action
                viewModel.onEvent(RulesEvent.OnAddRuleClick)
                testDispatcher.scheduler.advanceUntilIdle()

                // Then
                awaitItem() shouldBe RulesEffect.NavigateToRuleEditor()
                cancelAndIgnoreRemainingEvents()
            }
        }
    }

    @Nested
    inner class ImportTests {

        @Test
        fun `receiving valid rule text sets a preview with fresh identity and dry-run forced on`() {
            // Given: a rule exported while active and not in dry-run
            val rule = createTestRule(id = "rule-1", name = "Bank payment", isDryRun = false, isActive = false)
            val json = RuleJsonCodec.encode(rule)

            // When: the text is received (from a picked file or clipboard)
            viewModel.onEvent(RulesEvent.OnRuleTextReceived(json))

            // Then: the preview is forced into dry-run + active, with a freshly generated id
            val preview = viewModel.uiState.value.importPreview
            preview.shouldNotBeNull()
            preview.name shouldBe "Bank payment"
            preview.isDryRun shouldBe true
            preview.isActive shouldBe true
            (preview.id != "rule-1") shouldBe true
            viewModel.uiState.value.importError shouldBe null
        }

        @Test
        fun `receiving rule text with an unrecognized action surfaces it as skipped`() {
            // Given: a rule encoded normally, then tampered to carry an action type this app
            // version doesn't recognize (e.g. exported from a newer version) - a placeholder
            // token, not a real `ActionType` (see webhook-delivery's addition of `send_webhook`
            // as a genuinely recognized type)
            val rule = createTestRule(
                id = "rule-1",
                name = "Bank payment",
                actions = listOf(createTestAction(type = ActionType.SAVE_DATA)),
            )
            val json = RuleJsonCodec.encode(rule).replace("\"save_data\"", "\"some_future_action_type\"")

            // When: the text is received
            viewModel.onEvent(RulesEvent.OnRuleTextReceived(json))

            // Then: the preview still succeeds and reports the skipped action
            val state = viewModel.uiState.value
            state.importPreview.shouldNotBeNull()
            state.importSkippedActions shouldBe listOf("some_future_action_type")
        }

        @Test
        fun `receiving rule text with an unsupported field method surfaces it as skipped`() {
            // Given: a rule whose only field uses a method this app version can't run
            val rule = createTestRule(
                id = "rule-1",
                name = "Bank payment",
                actions = listOf(
                    createTestAction(
                        type = ActionType.SAVE_DATA,
                        fields = listOf(createTestField(name = "Legacy field", method = RuleField.ExtractionMethod.LineExtraction(1))),
                    ),
                ),
            )
            val json = RuleJsonCodec.encode(rule)
                .replace(Regex(""""type": "line_extraction",\s*"lineNumber": 1"""), """"type": "fixed_position", "startIndex": 0, "endIndex": 5""")

            // When: the text is received
            viewModel.onEvent(RulesEvent.OnRuleTextReceived(json))

            // Then: the preview still succeeds and reports the dropped field, cleared again on cancel
            viewModel.uiState.value.importPreview.shouldNotBeNull()
            viewModel.uiState.value.importSkippedFields shouldBe listOf("Legacy field")
            viewModel.onEvent(RulesEvent.OnImportCancelled)
            viewModel.uiState.value.importSkippedFields shouldBe emptyList()
        }

        @Test
        fun `receiving a rule with a target-less webhook action reports it as needing setup`() {
            // Given: a webhook action exported without its webhook
            val rule = createTestRule(
                id = "rule-1",
                name = "Hook",
                actions = listOf(createTestAction(type = ActionType.SEND_WEBHOOK, config = mapOf(WEBHOOK_ID_KEY to "src-wh"))),
            )

            // When: the text is received
            viewModel.onEvent(RulesEvent.OnRuleTextReceived(RuleJsonCodec.encode(rule)))

            // Then: it is reported, and cleared again on cancel
            viewModel.uiState.value.importNeedsSetupActions shouldBe listOf("send_webhook")
            viewModel.onEvent(RulesEvent.OnImportCancelled)
            viewModel.uiState.value.importNeedsSetupActions shouldBe emptyList()
        }

        @Test
        fun `receiving malformed rule text sets an import error and no preview`() {
            // When: receiving garbage input
            viewModel.onEvent(RulesEvent.OnRuleTextReceived("not json at all"))

            // Then: an error is set and there is no preview to confirm
            val state = viewModel.uiState.value
            state.importPreview shouldBe null
            state.importError.shouldBeInstanceOf<UiText.StringResource>().id shouldBe R.string.rules_import_invalid
        }

        @Test
        fun `a rule exported from a newer schema version sets a localized import error`() {
            // Given: an envelope from a future schema version
            val json = RuleJsonCodec.encode(createTestRule(name = "Bank payment"))
                .replace("\"schemaVersion\": 1", "\"schemaVersion\": 999")

            // When: the text is received
            viewModel.onEvent(RulesEvent.OnRuleTextReceived(json))

            // Then: the error is a string resource, not the codec's English message
            viewModel.uiState.value.importError.shouldBeInstanceOf<UiText.StringResource>().id shouldBe
                R.string.rules_import_error_newer_version
        }

        @Test
        fun `codec failures map to their localized messages`() {
            RuleImportFailure.MissingName().toImportErrorText()
                .shouldBeInstanceOf<UiText.StringResource>().id shouldBe R.string.rules_import_error_missing_name
            RuleImportFailure.UnknownValue("operator", "fuzzy").toImportErrorText()
                .shouldBeInstanceOf<UiText.StringResource>().id shouldBe R.string.rules_import_error_unknown_value
            RuleImportFailure.UnknownCombinator("any").toImportErrorText()
                .shouldBeInstanceOf<UiText.StringResource>().id shouldBe R.string.rules_import_error_unknown_combinator
            RuleImportFailure.InvalidSchedule("25:99").toImportErrorText()
                .shouldBeInstanceOf<UiText.StringResource>().id shouldBe R.string.rules_import_error_invalid_schedule
            RuleImportFailure.EmptyGroup().toImportErrorText()
                .shouldBeInstanceOf<UiText.StringResource>().id shouldBe R.string.rules_import_error_empty_group
            RuleImportFailure.NestedTooDeeply(5).toImportErrorText()
                .shouldBeInstanceOf<UiText.StringResource>().id shouldBe R.string.rules_import_error_too_deep
            IllegalStateException("boom").toImportErrorText()
                .shouldBeInstanceOf<UiText.StringResource>().id shouldBe R.string.rules_import_invalid
        }

        @Test
        fun `confirming import persists the preview and it appears in the observed stream`() = runTest(testDispatcher) {
            // Given: a decoded import preview
            val rule = createTestRule(id = "rule-1", name = "Bank payment")
            viewModel.onEvent(RulesEvent.OnRuleTextReceived(RuleJsonCodec.encode(rule)))
            val preview = viewModel.uiState.value.importPreview
            preview.shouldNotBeNull()

            // When: confirming the import
            viewModel.onEvent(RulesEvent.OnImportConfirmed)
            testDispatcher.scheduler.advanceUntilIdle()

            // Then: the preview clears and the rule is persisted, visible via the observed stream
            viewModel.uiState.value.importPreview shouldBe null
            ruleRepository.currentRules().single().name shouldBe "Bank payment"
        }

        private fun webhookRule() = createTestRule(
            id = "rule-1",
            name = "Hook rule",
            actions = listOf(createTestAction(type = ActionType.SEND_WEBHOOK, config = mapOf(WEBHOOK_ID_KEY to "src-wh"))),
        )

        private val sourceWebhook = Webhook(id = "src-wh", name = "Hook", url = "https://example.com/hook", auth = WebhookAuth.BearerToken("secret"))

        @Test
        fun `confirming an import with a webhook creates it as needs-setup and links the rule to it`() = runTest(testDispatcher) {
            // Given: a received file whose rule uses a webhook this device doesn't have
            viewModel.onEvent(RulesEvent.OnRuleTextReceived(RuleJsonCodec.encode(listOf(webhookRule()), listOf(sourceWebhook))))

            viewModel.effect.test {
                // When: confirming
                viewModel.onEvent(RulesEvent.OnImportConfirmed)
                testDispatcher.scheduler.advanceUntilIdle()

                // Then: a needs-setup webhook exists, the saved rule points at it, and the result reports it
                val created = webhookRepository.currentWebhooks().single()
                created.needsSetup shouldBe true
                created.auth shouldBe WebhookAuth.BearerToken("")
                ruleRepository.currentRules().single().actions.single().config[WEBHOOK_ID_KEY] shouldBe created.id
                awaitItem().shouldBeInstanceOf<RulesEffect.ShowSuccess>().message
                    .shouldBeInstanceOf<UiText.StringResource>().id shouldBe R.string.rules_imported_webhooks_need_setup
                cancelAndIgnoreRemainingEvents()
            }
        }

        @Test
        fun `a file with a missing format is rejected with a wrong-format error`() {
            // When: receiving JSON that is not a Notificapp rules file
            viewModel.onEvent(RulesEvent.OnRuleTextReceived("""{"schemaVersion": 1, "rules": []}"""))

            // Then
            viewModel.uiState.value.importPreview shouldBe null
            viewModel.uiState.value.importError.shouldBeInstanceOf<UiText.StringResource>().id shouldBe R.string.rules_import_error_wrong_format
        }

        @Test
        fun `a file with a dangling webhook ref is rejected`() {
            // Given: a file whose action references a webhook the file doesn't define
            val json = RuleJsonCodec.encode(listOf(webhookRule()), listOf(sourceWebhook)).replace("\"ref\": \"webhook-1\"", "\"ref\": \"other\"")

            // When
            viewModel.onEvent(RulesEvent.OnRuleTextReceived(json))

            // Then
            viewModel.uiState.value.importError.shouldBeInstanceOf<UiText.StringResource>().id shouldBe R.string.rules_import_error_webhook
        }

        @Test
        fun `cancelling import clears the preview without saving`() {
            // Given: a decoded import preview
            val rule = createTestRule(id = "rule-1", name = "Bank payment")
            viewModel.onEvent(RulesEvent.OnRuleTextReceived(RuleJsonCodec.encode(rule)))

            // When: cancelling
            viewModel.onEvent(RulesEvent.OnImportCancelled)

            // Then: the preview clears and nothing is saved
            viewModel.uiState.value.importPreview shouldBe null
            ruleRepository.currentRules() shouldBe emptyList()
        }

        @Test
        fun `dismissing the import error clears it`() {
            // Given: a failed decode
            viewModel.onEvent(RulesEvent.OnRuleTextReceived("not json"))
            viewModel.uiState.value.importError.shouldNotBeNull()

            // When: dismissing the error
            viewModel.onEvent(RulesEvent.OnDismissImportError)

            // Then: it clears
            viewModel.uiState.value.importError shouldBe null
        }
    }

    @Nested
    inner class ImportFromFileTests {

        @Test
        fun `a chosen file with a valid rule opens the import preview`() = runTest(testDispatcher) {
            // Given: a readable document holding a rules file
            fileStore.documents["content://doc/1"] = RuleJsonCodec.encode(createTestRule(name = "Shared"))

            // When: it is chosen (picker) or opened from outside the app
            viewModel.onEvent(RulesEvent.OnRuleFileChosen("content://doc/1"))
            testDispatcher.scheduler.advanceUntilIdle()

            // Then: same preview as the clipboard import, nothing saved yet
            viewModel.uiState.value.importPreview?.name shouldBe "Shared"
            viewModel.uiState.value.importError shouldBe null
            ruleRepository.currentRules() shouldBe emptyList()
        }

        @Test
        fun `a chosen file that is not a Notificapp file shows the wrong format error`() = runTest(testDispatcher) {
            // Given: valid JSON without the envelope format field (e.g. a plain .json file)
            fileStore.documents["content://doc/2"] = """{"schemaVersion": 1, "rules": []}"""

            viewModel.onEvent(RulesEvent.OnRuleFileChosen("content://doc/2"))
            testDispatcher.scheduler.advanceUntilIdle()

            viewModel.uiState.value.importError shouldBe UiText.StringResource(R.string.rules_import_error_wrong_format)
            viewModel.uiState.value.pendingImport shouldBe null
        }

        @Test
        fun `a chosen file that cannot be read shows the read error`() = runTest(testDispatcher) {
            // Given: a uri the store can't open
            viewModel.onEvent(RulesEvent.OnRuleFileChosen("content://doc/missing"))
            testDispatcher.scheduler.advanceUntilIdle()

            viewModel.uiState.value.importError shouldBe UiText.StringResource(R.string.rules_import_error_read)
            viewModel.uiState.value.pendingImport shouldBe null
        }

        @Test
        fun `a uri posted to the inbox is exposed for the screen to forward`() = runTest(testDispatcher) {
            viewModel.externalRuleFileUris.test {
                inbox.offer("content://doc/3")
                awaitItem() shouldBe "content://doc/3"
                cancelAndIgnoreRemainingEvents()
            }
        }
    }

    @Nested
    inner class ImportSelectionTests {

        private val hookA = Webhook(id = "wh-a", name = "A", url = "https://example.com/a")
        private val hookB = Webhook(id = "wh-b", name = "B", url = "https://example.com/b")

        private fun hookRule(id: String, name: String, webhookId: String) = createTestRule(
            id = id,
            name = name,
            actions = listOf(createTestAction(type = ActionType.SEND_WEBHOOK, config = mapOf(WEBHOOK_ID_KEY to webhookId))),
        )

        private fun receiveThreeRules() {
            val rules = listOf(hookRule("r1", "One", "wh-a"), hookRule("r2", "Two", "wh-b"), createTestRule(id = "r3", name = "Three"))
            viewModel.onEvent(RulesEvent.OnRuleTextReceived(RuleJsonCodec.encode(rules, listOf(hookA, hookB))))
        }

        private fun pendingIdOf(name: String) = viewModel.uiState.value.pendingImport!!.rules.first { it.name == name }.id

        @Test
        fun `a file with several rules needs a selection step with every rule checked`() {
            receiveThreeRules()

            val pending = viewModel.uiState.value.pendingImport.shouldNotBeNull()
            pending.needsSelection shouldBe true
            pending.selectedRuleIds shouldBe pending.rules.map { it.id }.toSet()
        }

        @Test
        fun `a single-rule file keeps the plain preview flow`() {
            viewModel.onEvent(RulesEvent.OnRuleTextReceived(RuleJsonCodec.encode(createTestRule(name = "Solo"))))

            viewModel.uiState.value.pendingImport.shouldNotBeNull().needsSelection shouldBe false
        }

        @Test
        fun `toggling a rule unchecks it and toggling again checks it back`() {
            receiveThreeRules()
            val id = pendingIdOf("Two")

            viewModel.onEvent(RulesEvent.OnImportRuleToggled(id))
            (id in viewModel.uiState.value.pendingImport!!.selectedRuleIds) shouldBe false

            viewModel.onEvent(RulesEvent.OnImportRuleToggled(id))
            (id in viewModel.uiState.value.pendingImport!!.selectedRuleIds) shouldBe true
        }

        @Test
        fun `select all unchecks everything when set to false and re-checks when true`() {
            receiveThreeRules()

            viewModel.onEvent(RulesEvent.OnImportSelectAllChanged(false))
            viewModel.uiState.value.pendingImport!!.selectedRuleIds shouldBe emptySet()

            viewModel.onEvent(RulesEvent.OnImportSelectAllChanged(true))
            viewModel.uiState.value.pendingImport!!.selectedRuleIds.size shouldBe 3
        }

        @Test
        fun `confirming imports only the selected rules and only the webhooks they use`() = runTest(testDispatcher) {
            receiveThreeRules()
            viewModel.onEvent(RulesEvent.OnImportRuleToggled(pendingIdOf("Two")))
            viewModel.onEvent(RulesEvent.OnImportRuleToggled(pendingIdOf("Three")))
            viewModel.uiState.value.pendingImport!!.selectedWebhooks.map { it.webhook.url } shouldBe listOf("https://example.com/a")

            viewModel.onEvent(RulesEvent.OnImportConfirmed)
            testDispatcher.scheduler.advanceUntilIdle()

            ruleRepository.currentRules().map { it.name } shouldBe listOf("One")
            webhookRepository.currentWebhooks().map { it.url } shouldBe listOf("https://example.com/a")
        }

        @Test
        fun `confirming with nothing selected does nothing and keeps the selection step open`() = runTest(testDispatcher) {
            receiveThreeRules()
            viewModel.onEvent(RulesEvent.OnImportSelectAllChanged(false))

            viewModel.onEvent(RulesEvent.OnImportConfirmed)
            testDispatcher.scheduler.advanceUntilIdle()

            viewModel.uiState.value.pendingImport.shouldNotBeNull()
            ruleRepository.currentRules() shouldBe emptyList()
        }
    }

    @Nested
    inner class MultiSelectAndExportTests {

        private val hook = Webhook(id = "wh-1", name = "Hook", url = "https://example.com/hook", auth = WebhookAuth.BearerToken("secret"))
        private val plain = createTestRule(id = "r1", name = "Plain rule")
        private val withHook = createTestRule(
            id = "r2",
            name = "Hook rule",
            actions = listOf(createTestAction(type = ActionType.SEND_WEBHOOK, config = mapOf(WEBHOOK_ID_KEY to "wh-1"))),
        )

        @BeforeEach
        fun seed() {
            webhookRepository.setWebhooks(listOf(hook))
            ruleRepository.setRules(listOf(plain, withHook))
            testDispatcher.scheduler.advanceUntilIdle()
        }

        private fun select(vararg ids: String) {
            ids.forEach { viewModel.onEvent(RulesEvent.OnRuleLongClick(it)) }
        }

        @Test
        fun `long press starts selection with that rule selected`() {
            select("r1")

            val state = viewModel.uiState.value
            state.isSelecting shouldBe true
            state.selectedRuleIds shouldBe setOf("r1")
        }

        @Test
        fun `tapping while selecting toggles instead of navigating, and emptying the selection exits the mode`() = runTest(testDispatcher) {
            viewModel.effect.test {
                select("r1")

                viewModel.onEvent(RulesEvent.OnRuleClick("r2"))
                viewModel.uiState.value.selectedRuleIds shouldBe setOf("r1", "r2")

                viewModel.onEvent(RulesEvent.OnRuleClick("r1"))
                viewModel.onEvent(RulesEvent.OnRuleClick("r2"))
                viewModel.uiState.value.isSelecting shouldBe false
                expectNoEvents()
                cancelAndIgnoreRemainingEvents()
            }
        }

        @Test
        fun `select all selects every visible rule`() {
            viewModel.onEvent(RulesEvent.OnSelectAllClicked)

            val state = viewModel.uiState.value
            state.isSelecting shouldBe true
            state.selectedRuleIds shouldBe setOf("r1", "r2")
        }

        @Test
        fun `select all respects the active search`() {
            viewModel.onEvent(RulesEvent.OnSearchQueryChange("zzz-no-match"))
            testDispatcher.scheduler.advanceUntilIdle()

            viewModel.onEvent(RulesEvent.OnSelectAllClicked)

            viewModel.uiState.value.isSelecting shouldBe false
        }

        @Test
        fun `delete asks for confirmation first and cancel keeps everything`() = runTest(testDispatcher) {
            select("r1")

            viewModel.onEvent(RulesEvent.OnDeleteSelectedClicked)
            viewModel.uiState.value.showDeleteConfirmation shouldBe true
            ruleRepository.currentRules().size shouldBe 2

            viewModel.onEvent(RulesEvent.OnDeleteSelectedCancelled)
            viewModel.uiState.value.showDeleteConfirmation shouldBe false
            viewModel.uiState.value.selectedRuleIds shouldBe setOf("r1")
            ruleRepository.currentRules().size shouldBe 2
        }

        @Test
        fun `confirming delete removes the selected rules, exits selection and reports the count`() = runTest(testDispatcher) {
            viewModel.effect.test {
                select("r1", "r2")
                viewModel.onEvent(RulesEvent.OnDeleteSelectedClicked)

                viewModel.onEvent(RulesEvent.OnDeleteSelectedConfirmed)
                testDispatcher.scheduler.advanceUntilIdle()

                ruleRepository.currentRules() shouldBe emptyList()
                viewModel.uiState.value.isSelecting shouldBe false
                viewModel.uiState.value.showDeleteConfirmation shouldBe false
                awaitItem() shouldBe RulesEffect.ShowSuccess(UiText.PluralResource(R.plurals.rules_bulk_deleted, 2, arrayOf(2)))
            }
        }

        @Test
        fun `a failed bulk delete keeps the rules and the selection and shows an error`() = runTest(testDispatcher) {
            viewModel.effect.test {
                select("r1")
                ruleRepository.bulkError = IllegalStateException("db")
                viewModel.onEvent(RulesEvent.OnDeleteSelectedClicked)

                viewModel.onEvent(RulesEvent.OnDeleteSelectedConfirmed)
                testDispatcher.scheduler.advanceUntilIdle()

                ruleRepository.currentRules().size shouldBe 2
                viewModel.uiState.value.selectedRuleIds shouldBe setOf("r1")
                awaitItem() shouldBe RulesEffect.ShowError(UiText.StringResource(R.string.rules_error_bulk_delete))
            }
        }

        @Test
        fun `enable and disable apply to every selected rule and exit selection`() = runTest(testDispatcher) {
            viewModel.effect.test {
                select("r1", "r2")

                viewModel.onEvent(RulesEvent.OnDisableSelectedClicked)
                testDispatcher.scheduler.advanceUntilIdle()
                ruleRepository.currentRules().none { it.isActive } shouldBe true
                viewModel.uiState.value.isSelecting shouldBe false
                awaitItem() shouldBe RulesEffect.ShowSuccess(UiText.PluralResource(R.plurals.rules_bulk_disabled, 2, arrayOf(2)))

                viewModel.onEvent(RulesEvent.OnSelectAllClicked)
                viewModel.onEvent(RulesEvent.OnEnableSelectedClicked)
                testDispatcher.scheduler.advanceUntilIdle()
                ruleRepository.currentRules().all { it.isActive } shouldBe true
                awaitItem() shouldBe RulesEffect.ShowSuccess(UiText.PluralResource(R.plurals.rules_bulk_enabled, 2, arrayOf(2)))
            }
        }

        @Test
        fun `a failed bulk enable keeps the selection and shows an error`() = runTest(testDispatcher) {
            viewModel.effect.test {
                select("r1")
                ruleRepository.bulkError = IllegalStateException("db")

                viewModel.onEvent(RulesEvent.OnEnableSelectedClicked)
                testDispatcher.scheduler.advanceUntilIdle()

                viewModel.uiState.value.selectedRuleIds shouldBe setOf("r1")
                awaitItem() shouldBe RulesEffect.ShowError(UiText.StringResource(R.string.rules_error_toggle))
            }
        }

        @Test
        fun `clearing the selection exits the mode`() {
            select("r1", "r2")

            viewModel.onEvent(RulesEvent.OnSelectionCleared)

            viewModel.uiState.value.isSelecting shouldBe false
            viewModel.uiState.value.selectedRuleIds shouldBe emptySet()
        }

        @Test
        fun `saving selected rules without webhooks opens the picker with the multi-rule file name`() = runTest(testDispatcher) {
            viewModel.effect.test {
                select("r1")
                viewModel.onEvent(RulesEvent.OnSaveSelectedClicked)
                testDispatcher.scheduler.advanceUntilIdle()

                awaitItem() shouldBe RulesEffect.LaunchSaveFile("Plain_rule.notificapp")
                cancelAndIgnoreRemainingEvents()
            }
        }

        @Test
        fun `the chosen location receives one file with all selected rules and the selection is cleared`() = runTest(testDispatcher) {
            viewModel.effect.test {
                select("r1", "r2")
                viewModel.onEvent(RulesEvent.OnSaveSelectedClicked)
                testDispatcher.scheduler.advanceUntilIdle()
                // With a webhook in the selection the user has to confirm first
                viewModel.onEvent(RulesEvent.OnExportConfirmed)
                testDispatcher.scheduler.advanceUntilIdle()
                awaitItem() shouldBe RulesEffect.LaunchSaveFile("notificapp-rules.notificapp")

                viewModel.onEvent(RulesEvent.OnSaveLocationChosen("content://docs/1"))
                testDispatcher.scheduler.advanceUntilIdle()

                val decoded = RuleJsonCodec.decode(fileStore.saved.getValue("content://docs/1")).getOrThrow()
                decoded.rules.map { it.rule.name }.toSet() shouldBe setOf("Plain rule", "Hook rule")
                decoded.webhooks.size shouldBe 1
                awaitItem().shouldBeInstanceOf<RulesEffect.ShowSuccess>().message
                    .shouldBeInstanceOf<UiText.StringResource>().id shouldBe R.string.rules_export_saved
                viewModel.uiState.value.isSelecting shouldBe false
                cancelAndIgnoreRemainingEvents()
            }
        }

        @Test
        fun `cancelling the picker keeps the selection and writes nothing`() = runTest(testDispatcher) {
            select("r1")
            viewModel.onEvent(RulesEvent.OnSaveSelectedClicked)
            testDispatcher.scheduler.advanceUntilIdle()

            viewModel.onEvent(RulesEvent.OnSaveLocationChosen(null))
            testDispatcher.scheduler.advanceUntilIdle()

            fileStore.saved shouldBe emptyMap()
            viewModel.uiState.value.selectedRuleIds shouldBe setOf("r1")
        }

        @Test
        fun `a failing write reports an error and keeps the selection`() = runTest(testDispatcher) {
            select("r1")
            viewModel.effect.test {
                viewModel.onEvent(RulesEvent.OnSaveSelectedClicked)
                testDispatcher.scheduler.advanceUntilIdle()
                awaitItem().shouldBeInstanceOf<RulesEffect.LaunchSaveFile>()
                fileStore.fail = true

                viewModel.onEvent(RulesEvent.OnSaveLocationChosen("content://docs/1"))
                testDispatcher.scheduler.advanceUntilIdle()

                awaitItem().shouldBeInstanceOf<RulesEffect.ShowError>().message
                    .shouldBeInstanceOf<UiText.StringResource>().id shouldBe R.string.rules_error_export
                viewModel.uiState.value.isSelecting shouldBe true
                cancelAndIgnoreRemainingEvents()
            }
        }

        @Test
        fun `sharing selected rules writes the cache file and sends a ShareFile effect`() = runTest(testDispatcher) {
            viewModel.effect.test {
                select("r1")
                viewModel.onEvent(RulesEvent.OnShareSelectedClicked)
                testDispatcher.scheduler.advanceUntilIdle()

                awaitItem() shouldBe RulesEffect.ShareFile("content://fake/Plain_rule.notificapp")
                viewModel.uiState.value.isSelecting shouldBe false
                cancelAndIgnoreRemainingEvents()
            }
        }

        @Test
        fun `a selection with a webhook asks for confirmation listing it before exporting`() {
            select("r2")

            viewModel.onEvent(RulesEvent.OnShareSelectedClicked)
            testDispatcher.scheduler.advanceUntilIdle()

            val pending = viewModel.uiState.value.pendingExport.shouldNotBeNull()
            pending.action shouldBe RuleExportAction.SHARE
            pending.export.webhooks shouldBe listOf(ExportedWebhook("Hook", "https://example.com/hook"))
            fileStore.shared shouldBe emptyMap()
        }

        @Test
        fun `a selection with an ntfy topic asks for confirmation before exporting`() {
            val config = BroadcastPreset.NTFY.defaults().copy(extras = listOf(BroadcastExtra("topic", "mine")))
            ruleRepository.setRules(listOf(createTestRule(id = "ntfy", actions = listOf(RuleAction.createSendBroadcast("a", config)))))
            testDispatcher.scheduler.advanceUntilIdle()
            select("ntfy")

            viewModel.onEvent(RulesEvent.OnShareSelectedClicked)
            testDispatcher.scheduler.advanceUntilIdle()

            viewModel.uiState.value.pendingExport.shouldNotBeNull().export.ntfyTopics shouldBe listOf("mine")
            fileStore.shared shouldBe emptyMap()
        }

        @Test
        fun `cancelling the webhook warning aborts the export and keeps the selection`() = runTest(testDispatcher) {
            select("r2")
            viewModel.onEvent(RulesEvent.OnShareSelectedClicked)
            testDispatcher.scheduler.advanceUntilIdle()

            viewModel.onEvent(RulesEvent.OnExportCancelled)
            testDispatcher.scheduler.advanceUntilIdle()

            viewModel.uiState.value.pendingExport shouldBe null
            viewModel.uiState.value.selectedRuleIds shouldBe setOf("r2")
            fileStore.shared shouldBe emptyMap()
        }

        @Test
        fun `exporting with an empty selection does nothing`() {
            viewModel.onEvent(RulesEvent.OnShareSelectedClicked)
            testDispatcher.scheduler.advanceUntilIdle()

            viewModel.uiState.value.pendingExport shouldBe null
            fileStore.shared shouldBe emptyMap()
        }
    }

    @Nested
    inner class AppFilterTests {

        private val excludeRule = createTestRule(
            id = "rule-1",
            isIncludeMode = false,
            targetApps = listOf(AppInfo("com.b", "App B")),
        )

        @Test
        fun `an exclude-mode rule that omits the app is hidden by default`() = runTest(testDispatcher) {
            // Given: an exclude-mode rule that omits com.a (it would run for com.a but never mentions it)
            ruleRepository.saveRule(excludeRule)
            testDispatcher.scheduler.advanceUntilIdle()

            // When: filtering by com.a without the global-rules toggle
            viewModel.onEvent(RulesEvent.OnFilterChange(RuleFilter(selectedApps = setOf("com.a"))))
            testDispatcher.scheduler.advanceUntilIdle()

            // Then
            viewModel.uiState.value.rules.getDataOrThrow() shouldBe persistentListOf()
        }

        @Test
        fun `an exclude-mode rule that omits the app is surfaced when include-global is on`() = runTest(testDispatcher) {
            ruleRepository.saveRule(excludeRule)
            testDispatcher.scheduler.advanceUntilIdle()

            viewModel.onEvent(
                RulesEvent.OnFilterChange(RuleFilter(selectedApps = setOf("com.a"), includeGlobalRules = true)),
            )
            testDispatcher.scheduler.advanceUntilIdle()

            viewModel.uiState.value.rules.getDataOrThrow() shouldBe persistentListOf(excludeRule)
        }

        @Test
        fun `an exclude-mode rule that lists the app is surfaced because it mentions it`() = runTest(testDispatcher) {
            ruleRepository.saveRule(excludeRule)
            testDispatcher.scheduler.advanceUntilIdle()

            viewModel.onEvent(RulesEvent.OnFilterChange(RuleFilter(selectedApps = setOf("com.b"))))
            testDispatcher.scheduler.advanceUntilIdle()

            viewModel.uiState.value.rules.getDataOrThrow() shouldBe persistentListOf(excludeRule)
        }
    }

    @Nested
    inner class ActiveFilterChipTests {

        @Test
        fun `removing a chip removes only that filter and keeps the rest and the sort`() = runTest(testDispatcher) {
            // Given
            val filter = RuleFilter(
                status = RuleFilter.Status.ENABLED,
                selectedCategories = setOf("Finance"),
                selectedApps = setOf("com.a"),
                sortBy = RuleFilter.SortBy.NAME_ASC,
            )
            viewModel.onEvent(RulesEvent.OnFilterChange(filter))
            testDispatcher.scheduler.advanceUntilIdle()

            // When
            viewModel.onEvent(RulesEvent.OnRemoveFilter(RuleFilterChip.Category("Finance")))
            testDispatcher.scheduler.advanceUntilIdle()

            // Then
            viewModel.uiState.value.filter shouldBe filter.copy(selectedCategories = emptySet())
        }

        @Test
        fun `removing the last app chip also turns include-global off`() = runTest(testDispatcher) {
            viewModel.onEvent(
                RulesEvent.OnFilterChange(RuleFilter(selectedApps = setOf("com.a"), includeGlobalRules = true)),
            )
            testDispatcher.scheduler.advanceUntilIdle()

            viewModel.onEvent(RulesEvent.OnRemoveFilter(RuleFilterChip.App("com.a")))
            testDispatcher.scheduler.advanceUntilIdle()

            viewModel.uiState.value.filter shouldBe RuleFilter()
        }

        @Test
        fun `clearing filters keeps the sort order`() = runTest(testDispatcher) {
            viewModel.onEvent(
                RulesEvent.OnFilterChange(
                    RuleFilter(status = RuleFilter.Status.DISABLED, sortBy = RuleFilter.SortBy.STATUS),
                ),
            )
            testDispatcher.scheduler.advanceUntilIdle()

            viewModel.onEvent(RulesEvent.OnClearFilters)
            testDispatcher.scheduler.advanceUntilIdle()

            viewModel.uiState.value.filter shouldBe RuleFilter(sortBy = RuleFilter.SortBy.STATUS)
        }
    }

    @Nested
    inner class FilterPersistenceTests {

        @Test
        fun `the applied filter is saved to preferences`() = runTest(testDispatcher) {
            // When
            viewModel.onEvent(
                RulesEvent.OnFilterChange(
                    RuleFilter(
                        status = RuleFilter.Status.ENABLED,
                        selectedCategories = setOf("Finance"),
                        includeUncategorized = true,
                        selectedApps = setOf("com.a"),
                        includeGlobalRules = true,
                        sortBy = RuleFilter.SortBy.NAME_DESC,
                    ),
                ),
            )
            testDispatcher.scheduler.advanceUntilIdle()

            // Then
            preferences.rulesFilters() shouldBe RulesFilterSettings(
                status = RulesStatusFilter.ENABLED,
                selectedCategories = listOf("Finance"),
                includeUncategorized = true,
                selectedApps = listOf("com.a"),
                includeGlobalRules = true,
                sortBy = RulesSort.NAME_DESC,
            )
        }

        @Test
        fun `removing a chip saves the new filter`() = runTest(testDispatcher) {
            viewModel.onEvent(RulesEvent.OnFilterChange(RuleFilter(status = RuleFilter.Status.DISABLED)))
            testDispatcher.scheduler.advanceUntilIdle()

            viewModel.onEvent(RulesEvent.OnRemoveFilter(RuleFilterChip.Status(RuleFilter.Status.DISABLED)))
            testDispatcher.scheduler.advanceUntilIdle()

            preferences.rulesFilters() shouldBe RulesFilterSettings()
        }

        @Test
        fun `a saved filter is restored on start`() = runTest(testDispatcher) {
            // Given: preferences from a previous process
            val saved = RulesFilterSettings(
                status = RulesStatusFilter.DISABLED,
                selectedCategories = listOf("Finance"),
                selectedApps = listOf("com.a"),
                includeGlobalRules = true,
                sortBy = RulesSort.UPDATED_RECENT,
            )

            // When: a new ViewModel starts
            val restored = newViewModel(FakeUserPreferencesRepository(UserPreferences(rulesFilterSettings = saved)))
            testDispatcher.scheduler.advanceUntilIdle()

            // Then
            restored.uiState.value.filter shouldBe RuleFilter(
                status = RuleFilter.Status.DISABLED,
                selectedCategories = setOf("Finance"),
                selectedApps = setOf("com.a"),
                includeGlobalRules = true,
                sortBy = RuleFilter.SortBy.UPDATED_RECENT,
            )
        }
    }

    @Nested
    inner class QuickFilterTests {

        private fun seed() {
            ruleRepository.setRules(
                listOf(
                    createTestRule(id = "live", category = "Finance", isActive = true),
                    createTestRule(id = "dry", category = "Finance", isActive = true, isDryRun = true),
                    createTestRule(id = "off", category = "Deliveries", isActive = false),
                    createTestRule(id = "none", category = null, isActive = true),
                ),
            )
            testDispatcher.scheduler.advanceUntilIdle()
        }

        @Test
        fun `quick filter counts are derived from all rules`() = runTest(testDispatcher) {
            seed()

            val quick = viewModel.uiState.value.quickFilters
            quick.allCount shouldBe 4
            quick.enabledCount shouldBe 3
            quick.dryRunCount shouldBe 1
            quick.disabledCount shouldBe 1
            quick.categories shouldBe listOf(CategoryCount("Deliveries", 1), CategoryCount("Finance", 2))
            quick.uncategorizedCount shouldBe 1
        }

        @Test
        fun `quick filter counts ignore the applied filter`() = runTest(testDispatcher) {
            seed()

            viewModel.onEvent(RulesEvent.OnQuickStatusSelected(RuleFilter.Status.DISABLED))
            testDispatcher.scheduler.advanceUntilIdle()

            viewModel.uiState.value.quickFilters.allCount shouldBe 4
        }

        @Test
        fun `selecting a quick status sets the filter and saves it`() = runTest(testDispatcher) {
            seed()

            viewModel.onEvent(RulesEvent.OnQuickStatusSelected(RuleFilter.Status.DRY_RUN))
            testDispatcher.scheduler.advanceUntilIdle()

            viewModel.uiState.value.filter.status shouldBe RuleFilter.Status.DRY_RUN
            (viewModel.uiState.value.rules as Resource.Success).data!!.map { it.id } shouldBe listOf("dry")
            preferences.rulesFilters().status shouldBe RulesStatusFilter.DRY_RUN
        }

        @Test
        fun `toggling a quick category adds then removes it and saves`() = runTest(testDispatcher) {
            seed()

            viewModel.onEvent(RulesEvent.OnQuickCategoryToggled("Finance"))
            testDispatcher.scheduler.advanceUntilIdle()
            viewModel.uiState.value.filter.selectedCategories shouldBe setOf("Finance")
            preferences.rulesFilters().selectedCategories shouldBe listOf("Finance")

            viewModel.onEvent(RulesEvent.OnQuickCategoryToggled("Finance"))
            testDispatcher.scheduler.advanceUntilIdle()
            viewModel.uiState.value.filter.selectedCategories shouldBe emptySet()
        }

        @Test
        fun `toggling the uncategorized quick category flips includeUncategorized`() = runTest(testDispatcher) {
            seed()

            viewModel.onEvent(RulesEvent.OnQuickCategoryToggled(null))
            testDispatcher.scheduler.advanceUntilIdle()
            viewModel.uiState.value.filter.includeUncategorized shouldBe true
            (viewModel.uiState.value.rules as Resource.Success).data!!.map { it.id } shouldBe listOf("none")

            viewModel.onEvent(RulesEvent.OnQuickCategoryToggled(null))
            testDispatcher.scheduler.advanceUntilIdle()
            viewModel.uiState.value.filter.includeUncategorized shouldBe false
        }

        @Test
        fun `clearing the app filter drops apps and the global-rules toggle but keeps the rest`() = runTest(testDispatcher) {
            viewModel.onEvent(
                RulesEvent.OnFilterChange(
                    RuleFilter(
                        status = RuleFilter.Status.ENABLED,
                        selectedApps = setOf("com.a"),
                        includeGlobalRules = true,
                    ),
                ),
            )
            testDispatcher.scheduler.advanceUntilIdle()

            viewModel.onEvent(RulesEvent.OnClearAppFilter)
            testDispatcher.scheduler.advanceUntilIdle()

            viewModel.uiState.value.filter shouldBe RuleFilter(status = RuleFilter.Status.ENABLED)
            preferences.rulesFilters().selectedApps shouldBe emptyList()
            preferences.rulesFilters().includeGlobalRules shouldBe false
        }

        @Test
        fun `a saved dry run status is restored`() = runTest(testDispatcher) {
            val saved = RulesFilterSettings(status = RulesStatusFilter.DRY_RUN)

            val restored = newViewModel(FakeUserPreferencesRepository(UserPreferences(rulesFilterSettings = saved)))
            testDispatcher.scheduler.advanceUntilIdle()

            restored.uiState.value.filter.status shouldBe RuleFilter.Status.DRY_RUN
        }
    }

    @Nested
    inner class ActivityTests {

        private val now = java.time.Instant.parse("2026-12-01T12:00:00Z")
        private val cutoff = now.toEpochMilli() - java.util.concurrent.TimeUnit.DAYS.toMillis(7)

        private fun execution(id: String, ruleId: String, createdAt: Long) = RuleExecution(
            id = id,
            notificationId = "n-$id",
            ruleId = ruleId,
            ruleName = ruleId,
            createdAt = createdAt,
        )

        @Test
        fun `exposes per-rule activity counting the last 7 days from the clock`() = runTest(testDispatcher) {
            executionRepository.setExecutions(
                "n",
                listOf(
                    execution("e1", "r1", cutoff + 1_000),
                    execution("e2", "r1", cutoff - 1_000),
                    execution("e3", "r2", cutoff - 5_000),
                ),
            )
            viewModel.clock = java.time.Clock.fixed(now, java.time.ZoneOffset.UTC)

            viewModel.onEvent(RulesEvent.LoadRules)
            testDispatcher.scheduler.advanceUntilIdle()

            viewModel.uiState.value.activity shouldBe mapOf(
                "r1" to RuleMatchActivity("r1", 1, cutoff + 1_000),
                "r2" to RuleMatchActivity("r2", 0, cutoff - 5_000),
            )
        }

        @Test
        fun `quiet rules are flagged and a failure only removes the flags`() = runTest(testDispatcher) {
            insightsRepository.quietRuleIds.value = Result.success(setOf("a"))
            testDispatcher.scheduler.advanceUntilIdle()
            viewModel.uiState.value.quietRuleIds shouldBe setOf("a")

            insightsRepository.quietRuleIds.value = Result.failure(IllegalStateException("db"))
            testDispatcher.scheduler.advanceUntilIdle()
            viewModel.uiState.value.quietRuleIds shouldBe emptySet()
        }

        @Test
        fun `an activity failure keeps the rules list and leaves activity empty`() = runTest(testDispatcher) {
            executionRepository.activityError = IllegalStateException("db")
            ruleRepository.setRules(listOf(createTestRule(id = "a")))

            viewModel.onEvent(RulesEvent.LoadRules)
            testDispatcher.scheduler.advanceUntilIdle()

            viewModel.uiState.value.activity shouldBe emptyMap()
            (viewModel.uiState.value.rules as Resource.Success).data!!.map { it.id } shouldBe listOf("a")
        }
    }

    @Nested
    inner class SearchAndClearTests {

        @Test
        fun `search matches name, description and category`() = runTest(testDispatcher) {
            // Given
            ruleRepository.saveRule(createTestRule(id = "a", name = "Alpha", description = "bank alerts", category = "Misc"))
            ruleRepository.saveRule(createTestRule(id = "b", name = "Beta", description = "x", category = "Finance"))
            ruleRepository.saveRule(createTestRule(id = "c", name = "Gamma", description = "x", category = "Misc"))
            testDispatcher.scheduler.advanceUntilIdle()

            // When / Then: description match
            viewModel.onEvent(RulesEvent.OnSearchQueryChange("bank"))
            testDispatcher.scheduler.advanceUntilIdle()
            viewModel.uiState.value.rules.getDataOrThrow().map { it.id } shouldBe listOf("a")

            // When / Then: category match
            viewModel.onEvent(RulesEvent.OnSearchQueryChange("finance"))
            testDispatcher.scheduler.advanceUntilIdle()
            viewModel.uiState.value.rules.getDataOrThrow().map { it.id } shouldBe listOf("b")
        }

        @Test
        fun `clearing filters resets search and filter but keeps all rules`() = runTest(testDispatcher) {
            // Given: a rule hidden by both a search query and a status filter
            ruleRepository.saveRule(createTestRule(id = "a", name = "Alpha", isActive = true))
            testDispatcher.scheduler.advanceUntilIdle()
            viewModel.onEvent(RulesEvent.OnSearchQueryChange("zzz"))
            viewModel.onEvent(RulesEvent.OnFilterChange(RuleFilter(status = RuleFilter.Status.DISABLED)))
            testDispatcher.scheduler.advanceUntilIdle()
            viewModel.uiState.value.rules.getDataOrThrow() shouldBe persistentListOf()
            viewModel.uiState.value.allRules.size shouldBe 1

            // When
            viewModel.onEvent(RulesEvent.OnClearFilters)
            testDispatcher.scheduler.advanceUntilIdle()

            // Then
            val state = viewModel.uiState.value
            state.searchQuery shouldBe ""
            state.filter shouldBe RuleFilter()
            state.rules.getDataOrThrow().map { it.id } shouldBe listOf("a")
        }
    }

    @Nested
    inner class LoadErrorTests {

        @Test
        fun `the list stays loading until the rules arrive`() = runTest(testDispatcher) {
            // Given: a database that has not answered yet
            val stored = MutableSharedFlow<List<Rule>>()
            val repository = mockk<RuleRepository>()
            every { repository.observeAllRules() } returns stored
            val vm = RulesViewModel(repository, executionRepository, insightsRepository, FakeUserPreferencesRepository(), RuleImportResolver(webhookRepository), RuleExporter(webhookRepository), fileStore, outboundAuthorization(), reviews, forwardingStatus, inbox, testDispatcher)
            testDispatcher.scheduler.advanceUntilIdle()

            // Then: it does not claim there are no rules
            vm.uiState.value.rules.shouldBeInstanceOf<Resource.Loading<*>>()

            // When: the rules arrive
            stored.emit(listOf(createTestRule(id = "a")))
            testDispatcher.scheduler.advanceUntilIdle()

            // Then
            vm.uiState.value.rules.getDataOrThrow().map { it.id } shouldBe listOf("a")
        }

        @Test
        fun `a failing rules stream surfaces an error state and retry recovers`() = runTest(testDispatcher) {
            // Given: a repository whose stream fails
            val repository = mockk<RuleRepository>()
            every { repository.observeAllRules() } returns flow { throw IllegalStateException("boom") }
            val vm = RulesViewModel(repository, executionRepository, insightsRepository, FakeUserPreferencesRepository(), RuleImportResolver(webhookRepository), RuleExporter(webhookRepository), fileStore, outboundAuthorization(), reviews, forwardingStatus, inbox, testDispatcher)
            testDispatcher.scheduler.advanceUntilIdle()
            vm.uiState.value.rules.shouldBeInstanceOf<Resource.Error<*>>()

            // When: the stream recovers and the user retries
            every { repository.observeAllRules() } returns flowOf(listOf(createTestRule(id = "a")))
            vm.onEvent(RulesEvent.LoadRules)
            testDispatcher.scheduler.advanceUntilIdle()

            // Then
            vm.uiState.value.rules.getDataOrThrow().map { it.id } shouldBe listOf("a")
        }
    }

    @Nested
    inner class OutboundRulesTests {
        private fun outboundRule(isActive: Boolean = false) = createTestRule(
            id = "outbound",
            name = "Forward orders",
            isActive = isActive,
            actions = listOf(createTestAction(type = ActionType.SEND_WEBHOOK, config = mapOf(WEBHOOK_ID_KEY to "orders"))),
        )

        @Test
        fun `outbound switch waits for approval and is marked for review on success`() = runTest(testDispatcher) {
            credentialStatus.secure = true
            val rule = outboundRule()
            ruleRepository.setRules(listOf(rule))
            testDispatcher.scheduler.advanceUntilIdle()

            viewModel.effect.test {
                viewModel.onEvent(RulesEvent.OnRuleToggleActive(rule.id))
                awaitItem().shouldBeInstanceOf<RulesEffect.RequestDeviceCredential>()
                ruleRepository.currentRules().single().isActive shouldBe false

                viewModel.onEvent(RulesEvent.DeviceCredentialResult(true))
                testDispatcher.scheduler.advanceUntilIdle()
                ruleRepository.currentRules().single().isActive shouldBe true
                reviews.pendingIds shouldBe setOf(rule.id)
            }
        }

        @Test
        fun `ordinary switch enables immediately on a secure device`() = runTest(testDispatcher) {
            credentialStatus.secure = true
            val rule = createTestRule(isActive = false)
            ruleRepository.setRules(listOf(rule))
            testDispatcher.scheduler.advanceUntilIdle()

            viewModel.effect.test {
                viewModel.onEvent(RulesEvent.OnRuleToggleActive(rule.id))
                testDispatcher.scheduler.advanceUntilIdle()
                ruleRepository.currentRules().single().isActive shouldBe true
                reviews.pendingIds shouldBe emptySet()
                expectNoEvents()
            }
        }

        @Test
        fun `denying a bulk prompt enables only ordinary rules`() = runTest(testDispatcher) {
            credentialStatus.secure = true
            val safe = createTestRule(id = "safe", isActive = false)
            val outbound = outboundRule()
            ruleRepository.setRules(listOf(safe, outbound))
            testDispatcher.scheduler.advanceUntilIdle()

            viewModel.effect.test {
                viewModel.onEvent(RulesEvent.OnSelectAllClicked)
                viewModel.onEvent(RulesEvent.OnEnableSelectedClicked)
                awaitItem() shouldBe RulesEffect.RequestBulkDeviceCredential(1)
                ruleRepository.currentRules().none { it.isActive } shouldBe true

                viewModel.onEvent(RulesEvent.DeviceCredentialResult(false))
                testDispatcher.scheduler.advanceUntilIdle()
                ruleRepository.currentRules().filter { it.isActive }.map { it.id } shouldBe listOf(safe.id)
                reviews.pendingIds shouldBe emptySet()
                awaitItem() shouldBe RulesEffect.ShowError(UiText.PluralResource(R.plurals.outbound_bulk_denied, 1, arrayOf(1)))
            }
        }

        @Test
        fun `blocked forwarding takes precedence and acknowledging the explainer hides it on subsequent visits`() = runTest(testDispatcher) {
            forwardingAvailability = ForwardingNotificationStatus.Availability.CHANNEL_BLOCKED
            ruleRepository.setRules(listOf(outboundRule(isActive = true)))
            viewModel.onEvent(RulesEvent.OnResume)
            testDispatcher.scheduler.advanceUntilIdle()
            viewModel.uiState.value.forwardingCard shouldBe ForwardingCard.BLOCKED

            forwardingAvailability = ForwardingNotificationStatus.Availability.ENABLED
            viewModel.onEvent(RulesEvent.OnResume)
            testDispatcher.scheduler.advanceUntilIdle()
            viewModel.uiState.value.forwardingCard shouldBe ForwardingCard.EXPLAINER

            viewModel.onEvent(RulesEvent.OnForwardingExplainerDismissed)
            testDispatcher.scheduler.advanceUntilIdle()
            viewModel.uiState.value.forwardingCard shouldBe null
            val reopened = newViewModel(preferences)
            testDispatcher.scheduler.advanceUntilIdle()
            reopened.uiState.value.forwardingCard shouldBe null
        }
    }
}
