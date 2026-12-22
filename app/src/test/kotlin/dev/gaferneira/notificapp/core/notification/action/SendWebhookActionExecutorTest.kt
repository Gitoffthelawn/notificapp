package dev.gaferneira.notificapp.core.notification.action

import dev.gaferneira.notificapp.core.notification.outbound.OnOutboundSentUseCase
import dev.gaferneira.notificapp.domain.model.ActionOutcome
import dev.gaferneira.notificapp.domain.model.ActionType
import dev.gaferneira.notificapp.domain.model.ExtractedFields
import dev.gaferneira.notificapp.domain.model.WEBHOOK_ID_KEY
import dev.gaferneira.notificapp.domain.model.Webhook
import dev.gaferneira.notificapp.domain.model.WebhookDelivery
import dev.gaferneira.notificapp.testutil.createTestAction
import dev.gaferneira.notificapp.testutil.createTestNotification
import dev.gaferneira.notificapp.testutil.createTestRule
import dev.gaferneira.notificapp.testutil.fakes.FakeWebhookRepository
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test

/**
 * Unit tests for [SendWebhookActionExecutor] covering: missing
 * `webhook_id` -> SKIPPED; happy path builds a payload and enqueues exactly once.
 */
class SendWebhookActionExecutorTest {

    private val payloadBuilder: WebhookPayloadBuilder = mockk()
    private val enqueuer: WebhookDeliveryEnqueuer = mockk()
    private val webhookRepository = FakeWebhookRepository(listOf(Webhook(id = "wh-1", name = "Hook", url = "https://example.com/hook")))
    private val onOutboundSent: OnOutboundSentUseCase = mockk(relaxUnitFun = true)
    private val executor = SendWebhookActionExecutor(payloadBuilder, enqueuer, webhookRepository, onOutboundSent)

    @Test
    fun `missing webhook_id yields SKIPPED and never builds a payload or enqueues`() = runTest {
        val notification = createTestNotification()
        val action = createTestAction(type = ActionType.SEND_WEBHOOK, config = emptyMap())

        val outcome = executor.execute(notification, action, ExtractedFields.EMPTY)

        outcome shouldBe ActionOutcome.SKIPPED
        coVerify(exactly = 0) { enqueuer.enqueue(any(), any(), any()) }
    }

    @Test
    fun `happy path builds the payload and enqueues it once, returning SUCCESS`() = runTest {
        val notification = createTestNotification()
        val action = createTestAction(type = ActionType.SEND_WEBHOOK, config = mapOf(WEBHOOK_ID_KEY to "wh-1"))
        every { payloadBuilder.build(notification, action, ExtractedFields.EMPTY) } returns """{"title":"hi"}"""
        coEvery { enqueuer.enqueue(any(), any(), any()) } returns Result.success(Unit)

        val rule = createTestRule(actions = listOf(action))
        val outcome = executor.execute(notification, action, ExtractedFields.EMPTY, rule)

        outcome shouldBe ActionOutcome.SUCCESS
        coVerify(exactly = 1) { onOutboundSent(rule, "Hook") }
        coVerify(exactly = 1) {
            enqueuer.enqueue(
                match<WebhookDelivery> { it.webhookId == "wh-1" && it.payload == """{"title":"hi"}""" },
                any(),
                any(),
            )
        }
    }

    @Test
    fun `a blank webhook name uses only the URL host for review`() = runTest {
        webhookRepository.setWebhooks(listOf(Webhook(id = "wh-1", name = " ", url = "https://example.com/private")))
        val action = createTestAction(type = ActionType.SEND_WEBHOOK, config = mapOf(WEBHOOK_ID_KEY to "wh-1"))
        val rule = createTestRule(actions = listOf(action))
        every { payloadBuilder.build(any(), action, ExtractedFields.EMPTY) } returns "{}"
        coEvery { enqueuer.enqueue(any(), any(), any()) } returns Result.success(Unit)

        executor.execute(createTestNotification(), action, ExtractedFields.EMPTY, rule) shouldBe ActionOutcome.SUCCESS

        coVerify(exactly = 1) { onOutboundSent(rule, "example.com") }
    }

    @Test
    fun `persistence failure yields FAILED`() = runTest {
        val notification = createTestNotification()
        val action = createTestAction(type = ActionType.SEND_WEBHOOK, config = mapOf(WEBHOOK_ID_KEY to "wh-1"))
        every { payloadBuilder.build(notification, action, ExtractedFields.EMPTY) } returns "{}"
        coEvery { enqueuer.enqueue(any(), any(), any()) } returns Result.failure(IllegalStateException())

        executor.execute(notification, action, ExtractedFields.EMPTY) shouldBe ActionOutcome.FAILED
        coVerify(exactly = 0) { onOutboundSent(any(), any()) }
    }

    @Test
    fun `a webhook that still needs setup yields SKIPPED and never builds a payload or enqueues`() = runTest {
        // Given: an imported webhook awaiting its credentials
        webhookRepository.setWebhooks(listOf(Webhook(id = "wh-1", name = "Hook", url = "https://example.com/hook", needsSetup = true)))
        val action = createTestAction(type = ActionType.SEND_WEBHOOK, config = mapOf(WEBHOOK_ID_KEY to "wh-1"))

        // When: executing the action
        val outcome = executor.execute(createTestNotification(), action, ExtractedFields.EMPTY)

        // Then: it is skipped without sending anything
        outcome shouldBe ActionOutcome.SKIPPED
        coVerify(exactly = 0) { payloadBuilder.build(any(), any(), any()) }
        coVerify(exactly = 0) { enqueuer.enqueue(any(), any()) }
    }
}
