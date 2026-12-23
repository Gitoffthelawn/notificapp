package dev.gaferneira.notificapp.core.notification

import dev.gaferneira.notificapp.core.extraction.RuleEngine
import dev.gaferneira.notificapp.core.notification.action.ActionDispatcher
import dev.gaferneira.notificapp.core.notification.action.ReadAloudActionExecutor
import dev.gaferneira.notificapp.core.notification.action.TtsController
import dev.gaferneira.notificapp.core.notification.action.WebhookPayloadBuilder
import dev.gaferneira.notificapp.domain.action.ActionExecutor
import dev.gaferneira.notificapp.domain.model.ActionOutcome
import dev.gaferneira.notificapp.domain.model.ActionType
import dev.gaferneira.notificapp.domain.model.ExtractedFields
import dev.gaferneira.notificapp.domain.model.MatchingCondition
import dev.gaferneira.notificapp.domain.model.MatchingOperator
import dev.gaferneira.notificapp.domain.model.Notification
import dev.gaferneira.notificapp.domain.model.READ_ALOUD_TEMPLATE_KEY
import dev.gaferneira.notificapp.domain.model.RuleAction
import dev.gaferneira.notificapp.domain.model.RuleField
import dev.gaferneira.notificapp.domain.model.WEBHOOK_FIELD_ID_PREFIX
import dev.gaferneira.notificapp.domain.model.WEBHOOK_ID_KEY
import dev.gaferneira.notificapp.domain.model.WEBHOOK_PAYLOAD_MODE_KEY
import dev.gaferneira.notificapp.domain.model.WEBHOOK_SELECTED_FIELDS_KEY
import dev.gaferneira.notificapp.domain.model.WEBHOOK_TEMPLATE_KEY
import dev.gaferneira.notificapp.domain.model.WebhookPayloadMode
import dev.gaferneira.notificapp.domain.repository.NotificationRepository
import dev.gaferneira.notificapp.domain.repository.RuleExecutionRepository
import dev.gaferneira.notificapp.domain.repository.RuleRepository
import dev.gaferneira.notificapp.testutil.createTestAction
import dev.gaferneira.notificapp.testutil.createTestCondition
import dev.gaferneira.notificapp.testutil.createTestField
import dev.gaferneira.notificapp.testutil.createTestMuteRepeatTracker
import dev.gaferneira.notificapp.testutil.createTestNotification
import dev.gaferneira.notificapp.testutil.createTestReleaseTracker
import dev.gaferneira.notificapp.testutil.createTestRule
import dev.gaferneira.notificapp.testutil.fakes.FakeUserPreferencesRepository
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test

/**
 * End-to-end: real [RuleEngine] + real [ActionDispatcher] proving that `{{field.<fieldId>}}`
 * template tokens (as the rule editor emits them) resolve to the extracted value, and that a
 * webhook FIELDS payload is keyed by the field's user-facing name.
 */
class ActionFieldTokenEndToEndTest {

    private class CapturingWebhookExecutor : ActionExecutor {
        val payloads = mutableListOf<String>()
        private val builder = WebhookPayloadBuilder()

        override suspend fun execute(notification: Notification, action: RuleAction, extractedFields: ExtractedFields): ActionOutcome {
            payloads += builder.build(notification, action, extractedFields)
            return ActionOutcome.SUCCESS
        }
    }

    private fun webhookAction(id: String, mode: WebhookPayloadMode, selected: String = "", template: String = "") = createTestAction(
        id = id,
        type = ActionType.SEND_WEBHOOK,
        config = mapOf(
            WEBHOOK_ID_KEY to "wh-1",
            WEBHOOK_PAYLOAD_MODE_KEY to mode.name,
            WEBHOOK_SELECTED_FIELDS_KEY to selected,
            WEBHOOK_TEMPLATE_KEY to template,
        ),
    )

    @Test
    fun `field id tokens resolve to extracted values and FIELDS payload is keyed by field name`() = runTest {
        // Given: a rule extracting "Amount" (id "field-uuid-1") with read-aloud + both webhook modes
        val dispatcherScope = StandardTestDispatcher(testScheduler)
        val tts = mockk<TtsController>()
        coEvery { tts.speak(any()) } returns Unit
        val webhook = CapturingWebhookExecutor()
        val dispatcher = ActionDispatcher(
            mapOf(
                ActionType.READ_ALOUD to javax.inject.Provider<ActionExecutor> { ReadAloudActionExecutor(tts) },
                ActionType.SEND_WEBHOOK to javax.inject.Provider<ActionExecutor> { webhook },
            ),
        )
        val field = createTestField(
            id = "field-uuid-1",
            name = "Amount",
            method = RuleField.ExtractionMethod.RegexPattern("\\d+"),
        )
        val rule = createTestRule(
            id = "rule-1",
            conditions = listOf(createTestCondition(condition = MatchingCondition.TITLE, operator = MatchingOperator.CONTAINS, value = "ICA")),
            actions = listOf(
                createTestAction(id = "save", type = ActionType.SAVE_DATA, fields = listOf(field)),
                createTestAction(
                    id = "speak",
                    type = ActionType.READ_ALOUD,
                    config = mapOf(READ_ALOUD_TEMPLATE_KEY to "Paid {{field.field-uuid-1}} kronor"),
                ),
                webhookAction("wh-fields", WebhookPayloadMode.FIELDS, selected = "${WEBHOOK_FIELD_ID_PREFIX}field-uuid-1"),
                webhookAction("wh-template", WebhookPayloadMode.TEMPLATE, template = """{"a":"{{field.field-uuid-1}}"}"""),
            ),
        )
        val notification = createTestNotification(title = "ICA Kvantum", content = "ICA Kvantum 123", rawContent = "ICA Kvantum 123")

        val notificationRepository = mockk<NotificationRepository>()
        val ruleRepository = mockk<RuleRepository>()
        val executionRepository = mockk<RuleExecutionRepository>()
        val deduplicator = mockk<NotificationDeduplicator>()
        coEvery { deduplicator.isDuplicate(notification) } returns false
        coEvery { notificationRepository.saveNotification(notification) } returns Result.success(Unit)
        coEvery { ruleRepository.getRulesForApp(notification.packageName) } returns Result.success(listOf(rule))
        coEvery { executionRepository.saveExecution(any(), any(), any()) } returns Result.success(Unit)
        val useCase = ProcessNotificationUseCase(
            deduplicator = deduplicator,
            notificationRepository = notificationRepository,
            ruleRepository = ruleRepository,
            ruleEngine = RuleEngine(),
            ruleExecutionRepository = executionRepository,
            actionDispatcher = dispatcher,
            releaseTracker = createTestReleaseTracker(),
            muteRepeatTracker = createTestMuteRepeatTracker(),
            userPreferencesRepository = FakeUserPreferencesRepository(),
            ioDispatcher = dispatcherScope,
        )

        // When
        useCase.invoke(notification)

        // Then
        coVerify(exactly = 1) { tts.speak("Paid 123 kronor") }
        webhook.payloads shouldBe listOf(
            """{"fields":{"Amount":"123"}}""",
            """{"a":"123"}""",
        )
    }
}
